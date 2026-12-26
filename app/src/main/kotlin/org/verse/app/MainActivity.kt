package org.verse.app

import org.verse.app.ui.inkDisplay
import org.verse.app.ui.LocalInkDisplay
import org.verse.app.ui.inkOutline

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.viewModels
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import org.verse.app.ui.AboutScreen
import org.verse.app.ui.DisplaySettingsScreen
import org.verse.app.ui.PackSettingsScreen
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import org.verse.app.ui.AnthologyDetailScreen
import org.verse.app.ui.CollectionsScreen
import org.verse.app.ui.ContinuousShape
import org.verse.app.ui.DeckScreen
import org.verse.app.ui.FloatingTabBar
import org.verse.app.ui.FontsScreen
import org.verse.app.ui.GlassSource
import org.verse.app.ui.LibraryScreen
import org.verse.app.ui.LocalReduceTransparency
import org.verse.app.ui.ProfileScreen
import org.verse.app.ui.ReaderScreen
import org.verse.app.ui.SearchScreen
import org.verse.app.ui.ShareCardScreen
import org.verse.app.ui.SyncScreen
import org.verse.app.ui.TodayScreen
import org.verse.app.ui.TranslationSettingsScreen
import org.verse.app.ui.Verse
import org.verse.app.ui.VerseMotion
import org.verse.app.ui.VerseRadius
import org.verse.app.ui.VerseSpace
import org.verse.app.ui.VerseTheme
import org.verse.app.ui.VerseType
import org.verse.app.ui.palette
import org.verse.app.ui.rememberGlassState
import org.verse.app.ui.rememberPoemFont

class MainActivity : ComponentActivity() {
    private val model by viewModels<VerseViewModel>()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetIntent(intent)
        setContent {
            val prefs by model.prefs.collectAsStateWithLifecycle()
            val stack by model.stack.collectAsStateWithLifecycle()
            val inkDisplay = prefs.inkDisplay
            val systemDark = isSystemInDarkTheme()
            val dark = !inkDisplay && when (prefs.appearance) {
                Appearance.SYSTEM -> systemDark
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            val topRoute = stack.lastOrNull()
            val darkBars = !inkDisplay && if (topRoute is Route.Reader) {
                prefs.reader.theme.palette(dark, prefs.palette.colors(dark)).dark
            } else {
                dark
            }
            DisposableEffect(darkBars) {
                val style = if (darkBars) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            CompositionLocalProvider(
                LocalInkDisplay provides inkDisplay,
                LocalReduceTransparency provides (inkDisplay || prefs.reduceTransparency),
            ) {
                VerseTheme(dark = dark, palette = prefs.palette) {
                    VerseApp(model = model, dark = dark)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val poemId = intent?.getLongExtra(EXTRA_OPEN_POEM_ID, -1L) ?: -1L
        if (poemId > 0L) {
            intent?.removeExtra(EXTRA_OPEN_POEM_ID)
            model.push(Route.Reader(poemId))
        }
    }

    override fun onResume() {
        super.onResume()
        model.refreshDate()
    }
}

@Composable
private fun VerseApp(model: VerseViewModel, dark: Boolean) {
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val fonts by model.fonts.collectAsStateWithLifecycle()
    val packs by model.packs.collectAsStateWithLifecycle()
    val libraryFacets by model.libraryFacets.collectAsStateWithLifecycle()
    val tab by model.tab.collectAsStateWithLifecycle()
    val stack by model.stack.collectAsStateWithLifecycle()
    val daily by model.daily.collectAsStateWithLifecycle()
    val lastRead by model.lastRead.collectAsStateWithLifecycle()
    val libraryFilter by model.libraryFilter.collectAsStateWithLifecycle()
    val libraryResults by model.libraryResults.collectAsStateWithLifecycle()
    val searchText by model.searchText.collectAsStateWithLifecycle()
    val searchFilter by model.searchFilter.collectAsStateWithLifecycle()
    val searchResults by model.searchResults.collectAsStateWithLifecycle()
    val favoriteKeys by model.favoriteKeys.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val excerpts by model.excerpts.collectAsStateWithLifecycle()
    val anthologies by model.anthologies.collectAsStateWithLifecycle()
    val activeAnthologyItems by model.activeAnthologyItems.collectAsStateWithLifecycle()
    val readerState by model.reader.collectAsStateWithLifecycle()
    val readerAnthologyIds by model.readerAnthologyIds.collectAsStateWithLifecycle()
    val readerAiTranslations by model.readerAiTranslations.collectAsStateWithLifecycle()
    val configuredKeys by model.configuredKeys.collectAsStateWithLifecycle()
    val translating by model.translating.collectAsStateWithLifecycle()
    val streamingTranslation by model.streamingTranslation.collectAsStateWithLifecycle()
    val translateError by model.translateError.collectAsStateWithLifecycle()
    val explaining by model.explaining.collectAsStateWithLifecycle()
    val explainText by model.explainText.collectAsStateWithLifecycle()
    val explainError by model.explainError.collectAsStateWithLifecycle()
    val syncing by model.syncing.collectAsStateWithLifecycle()
    val syncStatus by model.syncStatus.collectAsStateWithLifecycle()
    val deckLanguage by model.deckLanguage.collectAsStateWithLifecycle()
    val deckCard by model.deckCard.collectAsStateWithLifecycle()
    val deckEmpty by model.deckEmpty.collectAsStateWithLifecycle()
    val deckDepth by model.deckDepth.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val report by model.importReport.collectAsStateWithLifecycle()
    val confirmation by model.confirmation.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val excerptsHeading = stringResource(R.string.segment_excerpts)
    val zhFont = rememberPoemFont(prefs.zhFont, model.fontFile(prefs.zhFont), fonts.fallbackFile(prefs.zhFont))
    val enFont = rememberPoemFont(prefs.enFont, model.fontFile(prefs.enFont))

    val snackbarHost = remember { SnackbarHostState() }
    val noticeText = notice?.let { stringResource(it) }
    LaunchedEffect(notice, noticeText) {
        val id = notice ?: return@LaunchedEffect
        snackbarHost.showSnackbar(noticeText ?: return@LaunchedEffect)
        model.notice.compareAndSet(id, null)
    }

    val packPicker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        model.importFiles(uris)
    }
    val fontPicker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) model.importFonts(uris)
    }
    val backupExporter = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) model.exportLocalBackup(uri)
    }
    val backupImporter = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) model.importLocalBackup(uri)
    }
    val addPack = { packPicker.launch(arrayOf("*/*")) }
    val addFont = { fontPicker.launch(arrayOf("font/*", "application/octet-stream", "*/*")) }

    // Preserve scroll positions across the four tabs.
    val todayList = rememberLazyListState()
    val libraryList = rememberLazyListState()
    val collectionsList = rememberLazyListState()
    val profileList = rememberLazyListState()

    var compactBar by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { compactBar = false }
    val tabScrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f) compactBar = true
                else if (available.y > 12f) compactBar = false
                return Offset.Zero
            }
        }
    }

    // Predictive Back drives live scale/translation on the top pushed screen (PLAN §3.3).
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = stack.isNotEmpty()) { events ->
        try {
            events.collect { event -> if (!prefs.inkDisplay) backProgress = event.progress }
            backProgress = 0f
            model.pop()
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        }
    }

    val barGlass = rememberGlassState()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(Verse.colors.background)) {
        // Base layer: 4 tabs + floating Liquid Glass bottom bar
        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(tabScrollWatcher)
                .semantics { if (stack.isNotEmpty()) hideFromAccessibility() },
        ) {
            GlassSource(barGlass, Modifier.fillMaxSize()) {
                ScreenContent(tab, "tab-content") { activeTab ->
                    when (activeTab) {
                        Tab.TODAY -> TodayScreen(
                            packs = packs,
                            daily = daily,
                            favoriteKeys = favoriteKeys,
                            lastRead = lastRead,
                            zhFont = zhFont,
                            enFont = enFont,
                            listState = todayList,
                            onOpenPoem = { id -> model.push(Route.Reader(id)) },
                            onContinueReading = { id -> model.push(Route.Reader(id, resume = true)) },
                            onToggleFavorite = model::toggleFavorite,
                            onOpenDeck = { model.push(Route.Deck) },
                            onAddPack = addPack,
                            onOpenProfile = { model.tab.value = Tab.PROFILE },
                        )
                        Tab.LIBRARY -> LibraryScreen(
                            packs = packs,
                            facets = libraryFacets.second.takeIf { libraryFacets.first == libraryFilter }
                                ?: org.verse.library.FacetOptions(),
                            filter = libraryFilter,
                            paged = libraryResults,
                            zhFont = zhFont,
                            enFont = enFont,
                            listState = libraryList,
                            onFilter = model::setLibraryFilter,
                            onLoadMore = model::loadMoreLibrary,
                            onOpenPoem = { id -> model.push(Route.Reader(id)) },
                            onAddPack = addPack,
                            onOpenProfile = { model.tab.value = Tab.PROFILE },
                        )
                        Tab.COLLECTIONS -> CollectionsScreen(
                            favorites = favorites,
                            excerpts = excerpts,
                            anthologies = anthologies,
                            zhFont = zhFont,
                            enFont = enFont,
                            listState = collectionsList,
                            onOpenPoem = { id -> model.push(Route.Reader(id)) },
                            onRemoveFavorite = { key -> model.toggleFavorite(-1L, key) },
                            onUpdateExcerptNote = model::updateExcerptNote,
                            onDeleteExcerpt = model::deleteExcerpt,
                            onShareExcerptCard = { draft -> model.push(Route.ShareCard(draft)) },
                            onExportExcerptsMarkdown = {
                                val md = model.buildExcerptsMarkdown(excerptsHeading)
                                if (!ShareCardExport.shareMarkdown(context, md, excerptsHeading)) {
                                    model.notice.value = R.string.card_export_failed
                                }
                            },
                            onCreateAnthology = { t, d, c -> model.createAnthology(t, d, c) },
                            onOpenAnthology = { id -> model.push(Route.AnthologyDetail(id)) },
                            onBrowseLibrary = { model.tab.value = Tab.LIBRARY },
                        )
                        Tab.PROFILE -> ProfileScreen(
                            packs = packs,
                            prefs = prefs,
                            hasWebDavPassword = prefs.webDav.credential.isSaved(configuredKeys),
                            listState = profileList,
                            onOpenPacks = { model.push(Route.Packs) },
                            onOpenDisplay = { model.push(Route.Display) },
                            onOpenAbout = { model.push(Route.About) },
                            onOpenTranslationSettings = { model.push(Route.TranslationSettings) },
                            onOpenSync = { model.push(Route.Sync) },
                        )
                    }
                }
            }

            FloatingTabBar(
                current = tab,
                onSelect = { model.tab.value = it },
                onSearch = { model.push(Route.Search) },
                glass = barGlass,
                compact = !inkDisplay && compactBar,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Overlay stack: Search, Reader, Serendipity Deck, Font Workshop
        val top = stack.lastOrNull()
        ScreenContent(top, "overlay-route") { route ->
            if (route != null) {
                val scale = 1f - 0.08f * backProgress
                val corner = (28f * backProgress).dp
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = backProgress * 44.dp.toPx()
                        }
                        .clip(ContinuousShape(corner)),
                ) {
                    when (route) {
                        Route.Search -> SearchScreen(
                            query = searchText,
                            filter = searchFilter,
                            facets = model.searchFacets.collectAsStateWithLifecycle().value,
                            results = searchResults,
                            history = prefs.history,
                            zhFont = zhFont,
                            enFont = enFont,
                            onQueryChange = model::setSearch,
                            onFilterChange = model::setSearchFilter,
                            onLoadMore = model::loadMoreSearch,
                            onOpenPoem = { id, q ->
                                model.remember(q)
                                model.push(Route.Reader(id, query = q))
                            },
                            onClearHistory = model::clearHistory,
                            onBack = model::pop,
                        )
                        is Route.Reader -> key(route) {
                            val activePoem = readerState?.reading?.poem
                            val isFav = activePoem != null && activePoem.canonicalKey in favoriteKeys
                            val providerReady = remember(prefs.translation, configuredKeys) {
                                model.isTranslationProviderConfigured()
                            }
                            val explainerReady = remember(prefs.translation, configuredKeys) {
                                model.isAiExplainerConfigured()
                            }
                            ReaderScreen(
                                state = readerState,
                                savedLine = prefs.lastRead?.takeIf { it.id == route.id }?.line ?: 0,
                                onSaveLine = model::saveReadingLine,
                                favorite = isFav,
                                anthologies = anthologies,
                                poemAnthologyIds = readerAnthologyIds,
                                aiTranslations = readerAiTranslations.filter { it.canonicalKey == activePoem?.canonicalKey },
                                translationConfig = prefs.translation,
                                providerConfigured = providerReady,
                                aiExplainerConfigured = explainerReady,
                                translating = translating,
                                streamingTranslation = streamingTranslation,
                                translateError = translateError,
                                explaining = explaining,
                                explainText = explainText,
                                explainError = explainError,
                                readerPrefs = prefs.reader,
                                darkChrome = dark,
                                zhFont = zhFont,
                                enFont = enFont,
                                onBack = model::pop,
                                onToggleFavorite = {
                                    val st = readerState ?: return@ReaderScreen
                                    model.toggleFavorite(st.route.id, st.reading.poem.canonicalKey)
                                },
                                onToggleAnthology = { colId, currentlyIn ->
                                    val st = readerState ?: return@ReaderScreen
                                    model.togglePoemInAnthology(colId, st.route.id, st.reading.poem.canonicalKey, currentlyIn)
                                },
                                onCreateAnthology = { title, desc, cover ->
                                    val st = readerState ?: return@ReaderScreen
                                    model.createAnthology(title, desc, cover, initialPoemId = st.route.id)
                                },
                                onSaveExcerpt = { text, start, end, note, aiExp ->
                                    val st = readerState ?: return@ReaderScreen
                                    model.saveExcerpt(st.route.id, text, start, end, note, aiExp)
                                },
                                onShareCard = { draft -> model.push(Route.ShareCard(draft)) },
                                onChangeTranslation = model::changeTranslation,
                                onRunTranslate = model::translateActivePoem,
                                onDeleteAiTranslation = model::deleteAiTranslation,
                                onExplainPhrase = model::explainSelection,
                                onClearExplain = model::clearExplain,
                                onUpdateReaderPrefs = { transform -> model.updatePrefs { it.copy(reader = transform(it.reader)) } },
                                onOpenFonts = { model.push(Route.Fonts) },
                                onOpenTranslationSettings = { model.push(Route.TranslationSettings) },
                            )
                        }
                        is Route.ShareCard -> ShareCardScreen(
                            draft = route.draft,
                            zhFont = zhFont,
                            enFont = enFont,
                            onNotice = { msg -> model.notice.value = msg },
                            onBack = model::pop,
                        )
                        is Route.AnthologyDetail -> {
                            val activeAnthology = anthologies.find { it.id == route.id }
                            AnthologyDetailScreen(
                                zhFont = zhFont,
                                enFont = enFont,
                                anthology = activeAnthology,
                                items = activeAnthologyItems,
                                onOpenPoem = { id -> model.push(Route.Reader(id)) },
                                onMoveItem = { key, delta -> model.moveAnthologyItem(route.id, key, delta) },
                                onRemoveItem = { key -> model.removeFromAnthology(route.id, key) },
                                onEditAnthology = { title, desc, cover -> model.updateAnthology(route.id, title, desc, cover) },
                                onDeleteAnthology = { model.deleteAnthology(route.id) },
                                onExportMarkdown = {
                                    scope.launch {
                                        val exported = withContext(Dispatchers.IO) { model.buildAnthologyMarkdown(route.id) }
                                        if (exported == null || !ShareCardExport.shareMarkdown(context, exported.second, exported.first)) {
                                            model.notice.value = R.string.card_export_failed
                                        }
                                    }
                                },
                                onExportPack = {
                                    scope.launch {
                                        val dir = File(context.cacheDir, "shared")
                                        val exported = model.buildAnthologyPack(route.id, dir)
                                        if (exported == null || !ShareCardExport.sharePack(context, exported.second, exported.first)) {
                                            model.notice.value = R.string.card_export_failed
                                        }
                                    }
                                },
                                onBack = model::pop,
                            )
                        }
                        Route.Deck -> DeckScreen(
                            card = deckCard,
                            empty = deckEmpty,
                            depth = deckDepth,
                            selectedLang = deckLanguage,
                            languages = model.deckFacets.collectAsStateWithLifecycle().value.languages,
                            favorite = deckCard?.summary?.canonicalKey in favoriteKeys,
                            zhFont = zhFont,
                            enFont = enFont,
                            onSelectLanguage = model::startDeck,
                            onNext = model::drawCard,
                            onPrevious = model::previousCard,
                            onOpenPoem = { id -> model.push(Route.Reader(id)) },
                            onToggleFavorite = model::toggleFavorite,
                            onBack = model::pop,
                        )
                        Route.Packs -> PackSettingsScreen(
                            packs = packs,
                            onAddPack = addPack,
                            onCreatePrivatePack = model::createPrivatePack,
                            onSetEnabled = model::setEnabled,
                            onUninstall = model::removePacks,
                            onBack = model::pop,
                        )
                        Route.Display -> DisplaySettingsScreen(
                            zhFont = zhFont,
                            enFont = enFont,
                            prefs = prefs,
                            fonts = fonts,
                            onUpdatePrefs = model::updatePrefs,
                            onOpenFonts = { model.push(Route.Fonts) },
                            onBack = model::pop,
                        )
                        Route.About -> AboutScreen(onBack = model::pop)
                        Route.Fonts -> FontsScreen(
                            fonts = fonts,
                            selectedZh = prefs.zhFont?.takeIf { model.fontFile(it) != null },
                            selectedEn = prefs.enFont?.takeIf { model.fontFile(it) != null },
                            zhFont = zhFont,
                            enFont = enFont,
                            onSelectZh = { name -> model.updatePrefs { it.copy(zhFont = name) } },
                            onSelectEn = { name -> model.updatePrefs { it.copy(enFont = name) } },
                            onImportFont = addFont,
                            onDeleteFont = model::deleteFont,
                            onBack = model::pop,
                        )
                        Route.TranslationSettings -> TranslationSettingsScreen(
                            config = prefs.translation,
                            configuredKeys = configuredKeys,
                            onUpdateConfig = { transform -> model.updatePrefs { it.copy(translation = transform(it.translation)) } },
                            onSaveSecret = model::saveSecret,
                            onClearAllSecrets = model::clearAllSecrets,
                            onBack = model::pop,
                        )
                        Route.Sync -> SyncScreen(
                            config = prefs.webDav,
                            configuredKeys = configuredKeys,
                            syncing = syncing,
                            syncStatus = syncStatus,
                            onUpdateConfig = model::updateWebDav,
                            onSavePassword = model::saveSecret,
                            onTestConnection = model::testWebDav,
                            onSyncNow = model::syncWebDav,
                            onExportBackup = { backupExporter.launch("verse-backup.json") },
                            onImportBackup = { backupImporter.launch(arrayOf("application/json", "*/*")) },
                            onBack = model::pop,
                        )
                    }
                }
            }
        }

        // Floating Snackbar clearing the tab bar
        SnackbarHost(
            hostState = snackbarHost,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = navBottom + if (top == null) VerseSpace.barHeight + 26.dp else 20.dp,
                    start = 20.dp,
                    end = 20.dp,
                ),
        ) { data ->
            val shape = ContinuousShape(VerseRadius.swatch)
            Box(
                Modifier
                    .shadow(if (inkDisplay) 0.dp else if (dark) 12.dp else 6.dp, shape, ambientColor = Verse.colors.scrim, spotColor = Verse.colors.scrim)
                    .clip(shape)
                    .background(Verse.colors.elevated)
                    .border(0.5.dp, Verse.colors.separator, shape)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(data.visuals.message, style = VerseType.subhead, color = Verse.colors.label)
            }
        }
    }

    // Import progress modal
    progress?.takeIf { confirmation == null }?.let { batch ->
        val status = batch.counts
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = {},
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (batch.total > 1) Text(stringResource(R.string.batch_progress, batch.index, batch.total))
                    if (status.poems == 0) {
                        Text(stringResource(R.string.checking))
                    } else {
                        Text(
                            stringResource(
                                R.string.progress,
                                pluralStringResource(R.plurals.poems, status.poems, status.poems),
                                pluralStringResource(R.plurals.translations, status.translations, status.translations),
                            ),
                        )
                    }
                    if (!inkDisplay) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { model.cancelImport() }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    report?.let { result ->
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { model.importReport.value = null },
            title = { Text(stringResource(R.string.batch_result)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.batch_summary, result.imported, result.skipped, result.failures.size))
                    result.failures.forEach { failure ->
                        Text(failure.file + "\n" + stringResource(failure.message))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { model.importReport.value = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }

    // Replacement confirmation modal (bound to previous & incoming manifests)
    confirmation?.let { request ->
        val old = request.change.previous.manifest
        val new = request.change.incoming
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { request.answer.complete(false) },
            title = { Text(stringResource(R.string.replace_title, old.name)) },
            text = { Text(stringResource(R.string.replace_body, old.packId, old.contentVersion, new.contentVersion)) },
            confirmButton = {
                Button(onClick = { request.answer.complete(true) }) {
                    Text(stringResource(R.string.replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { request.answer.complete(false) }) {
                    Text(stringResource(if ((progress?.total ?: 0) > 1) R.string.skip_pack else R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun <T> ScreenContent(target: T, label: String, content: @Composable (T) -> Unit) {
    if (inkDisplay) {
        androidx.compose.runtime.key(target) { content(target) }
    } else {
        val fade = VerseMotion.quick<Float>()
        AnimatedContent(
            targetState = target,
            transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
            label = label,
        ) { content(it) }
    }
}
