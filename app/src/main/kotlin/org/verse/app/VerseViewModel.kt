package org.verse.app

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.verse.library.AiTranslation
import org.verse.library.Anthology
import org.verse.library.AnthologyItem
import org.verse.library.Excerpt
import org.verse.library.Favorite
import org.verse.library.FacetOptions
import org.verse.library.ImportProgress
import org.verse.library.LibraryFilter
import org.verse.library.MarkdownExport
import org.verse.library.PackReplacement
import org.verse.library.PoemDeck
import org.verse.library.PoemSummary
import org.verse.library.Reading
import org.verse.library.ReplacementRequired
import org.verse.library.SearchMatch
import org.verse.library.dailyPoem
import org.verse.library.importPack
import org.verse.library.openVerseLibrary
import org.verse.library.pack.InvalidPackException
import org.verse.library.pack.PackWriter
import org.verse.library.poemWindows
import org.verse.library.randomDeck

class VerseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !Process.isIsolated()) {
            runCatching { cleanStaleImportSandbox(cacheDir) }
        }
    }

    val library by lazy { openVerseLibrary(this) }
    val prefs by lazy { PrefStore(this) }
    val fonts by lazy { FontStore(this) }
    val credentials by lazy { SecureCredentialStore(this) }
}

internal const val PAGE_SIZE = 40

data class ShareCardDraft(
    val title: String,
    val author: String,
    val era: String?,
    val lang: String,
    val lines: List<String>,
    val translatedLines: List<String> = emptyList(),
    val translatedLang: String? = null,
    val translatorCredit: String? = null,
)

/** Screens pushed above the four tabs. The tab root is the empty stack. */
sealed interface Route {
    data object Search : Route
    data class Reader(val id: Long, val query: String? = null, val resume: Boolean = false) : Route
    data object Deck : Route
    data object Packs : Route
    data object Display : Route
    data object About : Route
    data object Fonts : Route
    data object TranslationSettings : Route
    data object Sync : Route
    data class ShareCard(val draft: ShareCardDraft) : Route
    data class AnthologyDetail(val id: String) : Route
}

enum class Tab { TODAY, LIBRARY, COLLECTIONS, PROFILE }

data class Paged(val items: List<PoemSummary> = emptyList(), val hasMore: Boolean = false, val loading: Boolean = true)

data class PoemCard(val summary: PoemSummary, val lines: List<String>, val totalLines: Int, val form: String?)

data class FavoriteItem(val favorite: Favorite, val poem: PoemSummary?)

data class ExcerptItem(val excerpt: Excerpt, val poemId: Long?)

data class AnthologyItemView(val item: AnthologyItem, val poemId: Long?, val lang: String?)

data class ReaderState(val route: Route.Reader, val reading: Reading, val sourceHash: String, val hitLines: Set<Int>)

internal data class Confirmation(val change: PackReplacement, val answer: CompletableDeferred<Boolean>)
internal data class ImportStatus(val index: Int, val total: Int, val counts: ImportProgress)
internal data class ImportFailure(val file: String, val message: Int)
internal data class ImportReport(val imported: Int, val skipped: Int, val failures: List<ImportFailure>)

@OptIn(ExperimentalCoroutinesApi::class)
internal class VerseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VerseApplication
    private val library = app.library
    private val store = app.prefs
    private val fontStore = app.fonts
    private val credentials = app.credentials
    private val active = SharingStarted.WhileSubscribed(5_000)

    val prefs: StateFlow<Prefs> = store.prefs
    val fonts = fontStore.fonts
    val configuredKeys: StateFlow<Set<String>> = credentials.configuredKeys
    val notice = MutableStateFlow<Int?>(null)

    // Navigation -----------------------------------------------------------------------------

    val tab = MutableStateFlow(Tab.TODAY)
    val stack = MutableStateFlow<List<Route>>(emptyList())

    fun push(route: Route) {
        if (stack.value.lastOrNull() == route) return
        if (route is Route.Reader) loadReader(route, 0)
        if (route is Route.Deck) startDeck(deckLanguage.value)
        if (route is Route.AnthologyDetail) activeAnthologyId.value = route.id
        stack.update { it + route }
    }

    fun pop() {
        val leavingReader = stack.value.lastOrNull() is Route.Reader
        val next = stack.value.dropLast(1)
        stack.value = next
        if (leavingReader) {
            clearReader()
            next.filterIsInstance<Route.Reader>().lastOrNull()?.let { loadReader(it, 0) }
        }
        val topAnthology = next.filterIsInstance<Route.AnthologyDetail>().lastOrNull()
        activeAnthologyId.value = topAnthology?.id
    }

    // Library data ----------------------------------------------------------------------------

    val packs = library.packs()
        .catch { notice.value = R.string.library_error }
        .stateIn(viewModelScope, active, emptyList())

    val deckFacets = library.languageOptions()
        .catch { emit(FacetOptions()) }
        .stateIn(viewModelScope, active, FacetOptions())

    val libraryFilter = MutableStateFlow(LibraryFilter())
    val libraryFacets = libraryFilter.flatMapLatest { filter ->
        library.facetOptions(filter)
            .catch { notice.value = R.string.library_error; emit(FacetOptions()) }
            .map { filter to it }
    }.stateIn(viewModelScope, active, LibraryFilter() to FacetOptions())

    private val libraryPages = MutableStateFlow(1)

    val libraryResults = libraryFilter
        .flatMapLatest { filter -> paged("", filter, libraryPages) }
        .stateIn(viewModelScope, active, Paged())

    fun setLibraryFilter(filter: LibraryFilter) {
        libraryPages.value = 1
        libraryFilter.value = filter
    }

    fun loadMoreLibrary() {
        loadMore(libraryResults.value, libraryPages)
    }

    private fun loadMore(result: Paged, pages: MutableStateFlow<Int>) {
        val loaded = result.items.size / PAGE_SIZE
        if (result.hasMore) pages.compareAndSet(loaded, loaded + 1)
    }

    private fun paged(query: String, filter: LibraryFilter, pages: StateFlow<Int>): Flow<Paged> {
        return library.poemWindows(query, filter, pages.map { it * PAGE_SIZE }).map { window ->
            Paged(window.items, hasMore = window.hasMore, loading = false)
        }.catch {
            notice.value = R.string.library_error
            emit(Paged(loading = false))
        }
    }

    // Search ----------------------------------------------------------------------------------

    val searchText = MutableStateFlow("")
    val searchFilter = MutableStateFlow(LibraryFilter())
    private val searchPages = MutableStateFlow(1)

    private val searchScope = combine(searchText, searchFilter) { t, f -> t.trim() to f }

    val searchFacets = searchScope.flatMapLatest { (text, filter) ->
        flow {
            if (text.isNotEmpty()) delay(120)
            emitAll(library.languageOptions(text, filter))
        }.catch { emit(FacetOptions()) }
    }.stateIn(viewModelScope, active, FacetOptions())

    val searchResults = searchScope
        .flatMapLatest { (text, filter) ->
            if (text.isEmpty()) flowOf(Paged(loading = false))
            else flow {
                emit(Paged(loading = true))
                delay(120)
                emitAll(paged(text, filter, searchPages))
            }
        }
        .stateIn(viewModelScope, active, Paged(loading = false))

    fun setSearch(text: String) {
        if (text.length > 256) return
        searchPages.value = 1
        searchText.value = text
    }

    fun setSearchFilter(filter: LibraryFilter) {
        searchPages.value = 1
        searchFilter.value = filter
    }

    fun loadMoreSearch() {
        loadMore(searchResults.value, searchPages)
    }

    fun remember(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        store.update { p -> p.copy(history = (listOf(q) + p.history.filter { it != q }).take(12)) }
    }

    fun clearHistory() = store.update { it.copy(history = emptyList()) }

    // Favorites -------------------------------------------------------------------------------

    val favoriteKeys = library.favorites().map { list -> list.mapTo(HashSet()) { it.canonicalKey } }
        .catch { emit(HashSet()) }
        .stateIn(viewModelScope, active, emptySet())

    val favorites = combine(library.favorites(), library.availableFavorites()) { favs, poems ->
        val byKey = poems.associateBy { it.canonicalKey }
        favs.map { FavoriteItem(it, byKey[it.canonicalKey]) }
    }.catch {
        notice.value = R.string.library_error
        emit(emptyList())
    }.stateIn(viewModelScope, active, emptyList())

    fun toggleFavorite(id: Long, canonicalKey: String) = action {
        if (canonicalKey in favoriteKeys.value) library.removeFavorite(canonicalKey)
        else if (!library.addFavorite(id)) notice.value = R.string.unavailable
    }

    // Excerpts & Custom Anthologies -----------------------------------------------------------

    private val enabledPackStamp = packs
        .map { list -> list.filter { it.enabled }.map { it.manifest.packId to it.installedAt } }
        .distinctUntilChanged()

    val excerpts: StateFlow<List<ExcerptItem>> = combine(library.excerpts(), enabledPackStamp) { list, _ ->
        val resolved = library.resolveEnabledPoemIds(list.map { it.canonicalKey })
        list.map { ExcerptItem(it, resolved[it.canonicalKey]) }
    }.catch {
        notice.value = R.string.library_error
        emit(emptyList())
    }.stateIn(viewModelScope, active, emptyList())

    val anthologies: StateFlow<List<Anthology>> = library.anthologies()
        .catch {
            notice.value = R.string.library_error
            emit(emptyList())
        }
        .stateIn(viewModelScope, active, emptyList())

    private val activeAnthologyId = MutableStateFlow<String?>(null)

    val activeAnthologyItems: StateFlow<List<AnthologyItemView>> = activeAnthologyId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else combine(library.anthologyItems(id), enabledPackStamp) { items, _ ->
                val resolved = library.resolveEnabledPoems(items.map { it.canonicalKey })
                items.map { item ->
                    val poem = resolved[item.canonicalKey]
                    AnthologyItemView(item, poem?.id, poem?.lang)
                }
            }
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, active, emptyList())

    fun saveExcerpt(
        poemId: Long,
        selectedText: String,
        startLine: Int,
        endLine: Int,
        userNote: String?,
        aiExplanation: String? = null,
    ) = action {
        val created = library.saveExcerpt(poemId, selectedText, startLine, endLine, userNote, aiExplanation)
        notice.value = if (created != null) R.string.excerpt_saved else R.string.unavailable
    }

    fun updateExcerptNote(excerptId: String, userNote: String?) = action {
        if (library.updateExcerptNote(excerptId, userNote)) notice.value = R.string.excerpt_updated
    }

    fun deleteExcerpt(excerptId: String) = action {
        library.deleteExcerpt(excerptId)
    }

    fun createAnthology(title: String, description: String, coverStyle: String, initialPoemId: Long? = null) = action {
        val created = library.createAnthology(title, description, coverStyle)
        if (initialPoemId != null) {
            library.addToAnthology(created.id, initialPoemId)
            notice.value = R.string.added_to_anthology
        } else {
            notice.value = R.string.anthology_created
        }
    }

    fun updateAnthology(collectionId: String, title: String, description: String, coverStyle: String) = action {
        if (library.updateAnthology(collectionId, title, description, coverStyle)) {
            notice.value = R.string.anthology_updated
        }
    }

    fun deleteAnthology(collectionId: String) = action {
        if (library.deleteAnthology(collectionId)) {
            if (activeAnthologyId.value == collectionId) pop()
        }
    }

    fun togglePoemInAnthology(collectionId: String, poemId: Long, canonicalKey: String, currentlyIn: Boolean) = action {
        if (currentlyIn) {
            library.removeFromAnthology(collectionId, canonicalKey)
        } else {
            if (library.addToAnthology(collectionId, poemId)) notice.value = R.string.added_to_anthology
            else notice.value = R.string.unavailable
        }
    }

    fun removeFromAnthology(collectionId: String, canonicalKey: String) = action {
        library.removeFromAnthology(collectionId, canonicalKey)
    }

    fun moveAnthologyItem(collectionId: String, canonicalKey: String, delta: Int) = action {
        library.moveAnthologyItem(collectionId, canonicalKey, delta)
    }

    fun buildExcerptsMarkdown(heading: String): String =
        MarkdownExport.excerptsToMarkdown(excerpts.value.map { it.excerpt }, heading)

    suspend fun buildAnthologyMarkdown(collectionId: String): Pair<String, String>? {
        val anthology = anthologies.value.find { it.id == collectionId } ?: return null
        val views = activeAnthologyItems.value
        val pairs = views.map { view ->
            view.item to view.poemId?.let { library.read(it)?.poem }
        }
        return anthology.title to MarkdownExport.anthologyToMarkdown(anthology, pairs)
    }

    suspend fun buildAnthologyPack(collectionId: String, outDir: File): Pair<String, File>? = withContext(Dispatchers.IO) {
        val anthology = anthologies.value.find { it.id == collectionId } ?: return@withContext null
        val poems = activeAnthologyItems.value.mapNotNull { view ->
            view.poemId?.let { library.read(it)?.poem }
        }
        if (poems.isEmpty()) return@withContext null
        outDir.mkdirs()
        val slug = PackWriter.slugPackId(anthology.title, anthology.id.takeLast(6))
        val outFile = File(outDir, "${slug}.poepack")
        FileOutputStream(outFile).use { fos ->
            PackWriter.write(
                output = fos,
                packId = slug,
                name = anthology.title,
                attribution = anthology.description.ifBlank { "Exported custom anthology" },
                poems = poems,
            )
        }
        anthology.title to outFile
    }

    // Today -----------------------------------------------------------------------------------

    private val today = MutableStateFlow(LocalDate.now())

    fun refreshDate() {
        today.value = LocalDate.now()
        WidgetUpdater.refreshAll(app)
    }

    val daily: StateFlow<PoemCard?> = combine(
        packs.map { list -> list.filter { it.enabled }.map { it.manifest.packId to it.installedAt } }.distinctUntilChanged(),
        today,
    ) { enabled, date -> enabled to date }
        .mapLatest { (enabled, date) ->
            if (enabled.isEmpty()) return@mapLatest null
            val summary = library.dailyPoem(date, store.dailySalt, enabled.mapTo(HashSet()) { it.first }) ?: return@mapLatest null
            card(summary, 8)
        }
        .catch { emit(null) }
        .stateIn(viewModelScope, active, null)

    private suspend fun card(summary: PoemSummary, maxLines: Int): PoemCard? {
        val reading = library.read(summary.id) ?: return null
        val lines = reading.poem.lines
        // Prefer ending on a stanza break rather than mid-stanza.
        var cut = minOf(lines.size, maxLines)
        if (cut < lines.size) {
            val stanza = lines.subList(0, cut).indexOfLast { it.isBlank() }
            if (stanza >= 2) cut = stanza
        }
        return PoemCard(summary, lines.take(cut).dropLastWhile { it.isBlank() }, lines.count { it.isNotBlank() }, reading.poem.form)
    }

    // Reader ----------------------------------------------------------------------------------

    val lastRead = prefs.map { it.lastRead?.copy(line = 0) }.distinctUntilChanged()
        .flatMapLatest { saved ->
            if (saved == null) return@flatMapLatest flowOf(null)
            library.readingTarget(saved.packId, saved.canonicalKey).map { found ->
                if (found == null) return@map null
                val resolved = LastRead(found.id, found.title, found.author, found.packId, found.canonicalKey)
                // Preserve the anchor when hidden. Re-enabling/reinstalling this exact pack restores it.
                if (resolved != saved && prefs.value.lastRead?.copy(line = 0) == saved) {
                    store.update { it.copy(lastRead = resolved.copy(line = it.lastRead?.line ?: 0)) }
                }
                found.takeIf { it.enabled }
            }
        }.catch { emit(null) }.stateIn(viewModelScope, active, null)

    fun saveReadingLine(id: Long, line: Int) {
        val current = reader.value ?: return
        if (current.route.id == id) store.saveReadingLine(id, line.coerceIn(0, current.reading.poem.lines.size))
    }

    val reader = MutableStateFlow<ReaderState?>(null)
    val readerAnthologyIds: StateFlow<Set<String>> = reader
        .map { it?.reading?.poem?.canonicalKey }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key == null) flowOf(emptySet()) else library.anthologyIdsForPoem(key)
        }
        .catch { emit(emptySet()) }
        .stateIn(viewModelScope, active, emptySet())
    val readerAiTranslations: StateFlow<List<AiTranslation>> = reader
        .map { it?.reading?.poem?.canonicalKey }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key == null) flowOf(emptyList()) else library.aiTranslations(key)
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, active, emptyList())
    private var readJob: Job? = null

    // BYOK AI translation & contextual explanation state --------------------------------------

    val translating = MutableStateFlow(false)
    val streamingTranslation = MutableStateFlow("")
    val translateError = MutableStateFlow<String?>(null)
    private var translateJob: Job? = null

    val explaining = MutableStateFlow(false)
    val explainText = MutableStateFlow("")
    val explainError = MutableStateFlow<String?>(null)
    private var explainJob: Job? = null

    fun isTranslationProviderConfigured(): Boolean =
        TranslationEngine.isConfigured(prefs.value.translation, credentials)

    fun isAiExplainerConfigured(): Boolean =
        TranslationEngine.isAiExplainerConfigured(prefs.value.translation, credentials)

    fun translateActivePoem(targetLang: String, style: PromptStyle) {
        val current = reader.value ?: return
        if (translating.value) return
        val currentPoem = current.reading.poem
        val config = prefs.value.translation
        val configHash = config.translationHash(targetLang, style)
        translating.value = true
        streamingTranslation.value = ""
        translateError.value = null
        translateJob = viewModelScope.launch {
            try {
                // Room may already have committed a result before the UI flow observes it.
                if (library.hasAiTranslation(currentPoem.canonicalKey, current.sourceHash, configHash)) {
                    notice.value = R.string.cached_offline_badge
                    return@launch
                }
                val out = TranslationEngine.translatePoem(
                    poem = currentPoem,
                    targetLang = targetLang,
                    style = style,
                    config = config,
                    creds = credentials,
                    onDelta = { partial -> if (isActive) streamingTranslation.value = partial },
                )
                library.saveAiTranslation(
                    canonicalKey = currentPoem.canonicalKey,
                    targetLang = out.targetLang,
                    provider = out.provider,
                    style = out.style,
                    model = out.model,
                    translatorCredit = out.credit,
                    translatedTitle = out.translatedTitle,
                    translatedLines = out.translatedLines,
                    sourceHash = current.sourceHash,
                    configHash = configHash,
                )
                notice.value = R.string.translation_saved
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) translateError.value = app.getString(R.string.translation_failed)
            } finally {
                if (isActive) translating.value = false
            }
        }
    }

    fun deleteAiTranslation(ai: AiTranslation) = action {
        library.deleteAiTranslation(
            ai.canonicalKey, ai.targetLang, ai.provider, ai.style, ai.model, ai.sourceHash, ai.configHash,
        )
    }

    fun explainSelection(phrase: String, stanzaContext: String) {
        val currentPoem = reader.value?.reading?.poem ?: return
        explainJob?.cancel()
        explaining.value = true
        explainText.value = ""
        explainError.value = null
        val localeTag = AppLocales.current(app).ifBlank { app.resources.configuration.locales[0]?.toLanguageTag().orEmpty() }
        explainJob = viewModelScope.launch {
            try {
                val full = TranslationEngine.explainSelection(
                    poem = currentPoem,
                    selectedText = phrase,
                    stanzaContext = stanzaContext,
                    uiLocale = localeTag,
                    config = prefs.value.translation,
                    creds = credentials,
                    onDelta = { partial -> if (isActive) explainText.value = partial },
                )
                explainText.value = full
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) explainError.value = app.getString(R.string.translation_failed)
            } finally {
                if (isActive) explaining.value = false
            }
        }
    }

    fun clearExplain() {
        explainJob?.cancel()
        explaining.value = false
        explainText.value = ""
        explainError.value = null
    }

    // Encrypted credentials & WebDAV / local backup -------------------------------------------

    private val vaultWrites = Dispatchers.IO.limitedParallelism(1)

    private fun changeSecrets(message: Int, operation: () -> Unit) {
        viewModelScope.launch(vaultWrites) {
            try {
                operation()
                notice.value = message
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice.value = R.string.secret_write_failed
            }
        }
    }

    fun saveSecret(key: String, value: String?) {
        val binding = if (key.substringBefore('@') == CredentialKey.WEBDAV_PASSWORD) {
            syncStatus.value = null
            prefs.value.webDav.credential
        } else prefs.value.translation.credential
        if (value != null && key != binding.key) {
            notice.value = R.string.secret_rebind
            return
        }
        changeSecrets(if (value.isNullOrBlank()) R.string.key_cleared else R.string.key_saved) {
            credentials.put(key, value)
        }
    }

    fun clearAllSecrets() = changeSecrets(R.string.all_keys_cleared, credentials::clearAll)

    val syncing = MutableStateFlow(false)
    val syncStatus = MutableStateFlow<String?>(null)

    fun updateWebDav(transform: (WebDavConfig) -> WebDavConfig) {
        if (syncing.value) return
        syncStatus.value = null
        store.update { it.copy(webDav = transform(it.webDav).copy(lastSyncedAt = 0L)) }
    }

    private suspend fun webDavPassword(cfg: WebDavConfig): String = withContext(Dispatchers.IO) {
        cfg.credential.read(credentials) ?: throw IOException()
    }

    fun testWebDav() {
        if (syncing.value) return
        val cfg = prefs.value.webDav
        syncing.value = true
        syncStatus.value = null
        viewModelScope.launch {
            try {
                WebDavSync.testConnection(cfg, webDavPassword(cfg))
                syncStatus.value = app.getString(R.string.webdav_test_ok)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncStatus.value = (e as? WebDavException)?.message ?: app.getString(R.string.webdav_failed)
            } finally {
                syncing.value = false
            }
        }
    }

    fun syncWebDav() {
        if (syncing.value) return
        val cfg = prefs.value.webDav
        syncing.value = true
        syncStatus.value = null
        viewModelScope.launch {
            try {
                val res = WebDavSync.sync(library, cfg, webDavPassword(cfg))
                val now = System.currentTimeMillis()
                store.update { it.copy(webDav = it.webDav.copy(lastSyncedAt = now)) }
                syncStatus.value = formatSyncSummary(res.favoritesCount, res.excerptsCount, res.anthologiesCount)
                notice.value = R.string.webdav_sync_done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncStatus.value = (e as? WebDavException)?.message ?: app.getString(R.string.webdav_failed)
            } finally {
                syncing.value = false
            }
        }
    }

    fun exportLocalBackup(uri: Uri) = viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                val payload = SnapshotIo.encode(library.exportPersonalSnapshot())
                app.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(payload)
                } ?: throw IOException()
            }
            notice.value = R.string.backup_exported
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice.value = R.string.card_export_failed
        }
    }

    fun importLocalBackup(uri: Uri) = viewModelScope.launch {
        try {
            val remote = withContext(Dispatchers.IO) {
                app.contentResolver.openInputStream(uri)?.use { SnapshotIo.read(it) }
                    ?: throw IOException()
            }
            val res = library.mergePersonalSnapshot(remote)
            syncStatus.value = formatSyncSummary(res.favoritesCount, res.excerptsCount, res.anthologiesCount)
            notice.value = R.string.backup_restored
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice.value = R.string.backup_invalid
        }
    }

    private fun formatSyncSummary(favs: Int, excs: Int, cols: Int): String {
        val res = app.resources
        return app.getString(
            R.string.webdav_sync_summary,
            res.getQuantityString(R.plurals.favorites_count, favs, favs),
            res.getQuantityString(R.plurals.excerpts, excs, excs),
            res.getQuantityString(R.plurals.anthologies, cols, cols),
        )
    }

    fun createPrivatePack(name: String, author: String, lang: String, rawText: String) = viewModelScope.launch {
        try {
            val suffix = UUID.randomUUID().toString().replace("-", "")
            val packId = PackWriter.slugPackId(name, suffix)
            val poems = PackWriter.parseDraftPoems(
                rawText = rawText,
                defaultAuthor = author,
                lang = lang,
                keyPrefix = "private:$suffix",
            )
            if (poems.isEmpty()) {
                notice.value = R.string.invalid_pack
                return@launch
            }
            withContext(Dispatchers.IO) {
                val out = ByteArrayOutputStream()
                PackWriter.write(out, packId = packId, name = name, poems = poems)
                library.importPack(ByteArrayInputStream(out.toByteArray()), File(app.cacheDir, "import_sandbox"))
            }
            WidgetUpdater.refreshAll(app)
            notice.value = R.string.private_pack_created
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice.value = R.string.invalid_pack
        }
    }

    private fun clearReader() {
        readJob?.cancel()
        reader.value = null
        clearExplain()
        translateJob?.cancel()
        translating.value = false
        streamingTranslation.value = ""
        translateError.value = null
    }

    private fun loadReader(route: Route.Reader, translationIndex: Int) {
        if (reader.value?.route != route) clearReader() else readJob?.cancel()
        readJob = action {
            val reading = library.read(route.id, translationIndex)
            if (reading == null) {
                notice.value = R.string.unavailable
                if (stack.value.lastOrNull() == route) pop()
                return@action
            }
            val loaded = withContext(Dispatchers.Default) {
                val hitLines = route.query?.let { SearchMatch(it).hitLines(reading.poem.lines) }.orEmpty()
                ReaderState(route, reading, reading.poem.translationSourceHash(), hitLines)
            }
            val resume = route.resume || reader.value?.route == route
            store.update { prefs ->
                val last = prefs.lastRead
                val line = if (resume && last?.id == route.id) last.line.coerceIn(0, reading.poem.lines.size) else 0
                prefs.copy(lastRead = LastRead(
                    route.id, reading.poem.title, reading.poem.author,
                    reading.pack.manifest.packId, reading.poem.canonicalKey, line,
                ))
            }
            reader.value = loaded
        }
    }

    fun changeTranslation(index: Int) {
        val current = reader.value ?: return
        loadReader(current.route, index)
    }

    // Serendipity deck ------------------------------------------------------------------------

    val deckLanguage = MutableStateFlow<String?>(null)
    val deckCard = MutableStateFlow<PoemCard?>(null)
    val deckEmpty = MutableStateFlow(false)
    val deckDepth = MutableStateFlow(0)
    private var deck: PoemDeck? = null
    private var deckJob: Job? = null

    fun startDeck(lang: String?) {
        deckLanguage.value = lang
        deck = library.randomDeck(LibraryFilter(lang = lang))
        deckDepth.value = 0
        deckCard.value = null
        drawCard()
    }

    fun drawCard() {
        val current = deck ?: return
        deckJob?.cancel()
        deckJob = action {
            val next = current.draw()
            deckEmpty.value = next == null
            val hadCard = deckCard.value != null
            deckCard.value = next?.let { card(it, 12) }
            if (next != null && hadCard) deckDepth.update { minOf(it + 1, 50) }
        }
    }

    fun previousCard() {
        val current = deck ?: return
        deckJob?.cancel()
        deckJob = action {
            val previous = current.back() ?: return@action
            deckCard.value = card(previous, 12)
            deckDepth.update { (it - 1).coerceAtLeast(0) }
        }
    }

    // Packs -----------------------------------------------------------------------------------

    private var importJob: Job? = null
    val progress = MutableStateFlow<ImportStatus?>(null)
    val confirmation = MutableStateFlow<Confirmation?>(null)
    val importReport = MutableStateFlow<ImportReport?>(null)

    private suspend fun readPack(uri: Uri, change: PackReplacement?, status: ImportStatus) {
        withContext(Dispatchers.IO) {
            val stream = app.contentResolver.openInputStream(uri) ?: throw IOException()
            stream.use { input ->
                app.withPackStream(input) { pack ->
                    library.importPack(pack, File(app.cacheDir, "import_sandbox"), change) { counts ->
                        progress.value = status.copy(counts = counts)
                    }
                }
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty() || importJob?.isActive == true) return
        val files = uris.distinct()
        importJob = viewModelScope.launch {
            var imported = 0
            val failures = mutableListOf<ImportFailure>()
            try {
                for ((index, uri) in files.withIndex()) {
                    ensureActive()
                    val status = ImportStatus(index + 1, files.size, ImportProgress(0, 0))
                    progress.value = status
                    try {
                        try {
                            readPack(uri, null, status)
                        } catch (e: ReplacementRequired) {
                            // Close the file and transaction before waiting for the user's choice.
                            val request = Confirmation(e.replacement, CompletableDeferred())
                            confirmation.value = request
                            val replace = request.answer.await()
                            confirmation.value = null
                            if (!replace) continue
                            readPack(uri, request.change, status)
                        }
                        imported++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val message = when (e) {
                            is InvalidPackException, is ReplacementRequired -> R.string.invalid_pack
                            is IOException, is SecurityException -> R.string.cannot_read
                            else -> R.string.library_error
                        }
                        val name = uri.lastPathSegment?.substringAfterLast('/')?.take(128).orEmpty()
                        failures.add(ImportFailure("${index + 1}. $name", message))
                    }
                }
            } finally {
                confirmation.value = null
                progress.value = null
                if (imported > 0) {
                    setLibraryFilter(LibraryFilter())
                    WidgetUpdater.refreshAll(app)
                }
                when {
                    files.size > 1 -> importReport.value = ImportReport(imported, files.size - imported - failures.size, failures)
                    failures.isNotEmpty() -> notice.value = failures.first().message
                    imported > 0 -> notice.value = R.string.imported
                }
            }
        }
    }

    fun cancelImport() = importJob?.cancel()

    fun setEnabled(id: String, enabled: Boolean) = action {
        library.setEnabled(id, enabled)
        WidgetUpdater.refreshAll(app)
    }

    fun removePacks(ids: Set<String>) = action {
        if (library.uninstallPacks(ids) > 0) {
            if (libraryFilter.value.packId in ids) setLibraryFilter(libraryFilter.value.copy(packId = null))
            if (searchFilter.value.packId in ids) setSearchFilter(searchFilter.value.copy(packId = null))
            WidgetUpdater.refreshAll(app)
        }
    }

    // Settings and fonts ----------------------------------------------------------------------

    fun updatePrefs(transform: (Prefs) -> Prefs) {
        val before = prefs.value
        store.update(transform)
        val after = prefs.value
        if (before.inkDisplay != after.inkDisplay || before.appearance != after.appearance || before.palette != after.palette ||
            before.zhFont != after.zhFont || before.enFont != after.enFont
        ) WidgetUpdater.refreshAll(app)
    }

    private var fontImport: Job? = null

    fun importFonts(uris: List<Uri>) {
        if (fontImport?.isActive == true) return
        val files = uris.distinct()
        fontImport = viewModelScope.launch {
            var imported = 0
            val failures = mutableListOf<ImportFailure>()
            for ((index, uri) in files.withIndex()) {
                try {
                    if (fontStore.import(uri)) imported++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val name = uri.lastPathSegment?.substringAfterLast('/')?.take(128).orEmpty()
                    failures += ImportFailure("${index + 1}. $name", (e as? FontRejected)?.reason ?: R.string.font_invalid)
                }
            }
            if (imported > 0) WidgetUpdater.refreshAll(app)
            when {
                files.size > 1 || imported == 0 && failures.isEmpty() ->
                    importReport.value = ImportReport(imported, files.size - imported - failures.size, failures)
                else -> notice.value = failures.firstOrNull()?.message ?: R.string.font_imported
            }
        }
    }

    fun deleteFont(name: String) {
        fontStore.delete(name)
        updatePrefs { p ->
            p.copy(zhFont = p.zhFont.takeIf { it != name }, enFont = p.enFont.takeIf { it != name })
        }
    }

    fun fontFile(name: String?): File? = fontStore.file(name)

    private fun action(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice.value = R.string.library_error
        }
    }
}
