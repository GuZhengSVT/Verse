package org.verse.library

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import org.verse.library.db.AiTranslationRow
import org.verse.library.db.CollectionItemRow
import org.verse.library.db.CollectionRow
import org.verse.library.db.ExcerptRow
import org.verse.library.db.FavoriteRow
import org.verse.library.db.PackRow
import org.verse.library.db.TombstoneRow
import org.verse.library.db.VerseDatabase
import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem
import org.verse.library.pack.PackTranslation
import kotlin.random.Random
import kotlin.time.Clock

class VerseLibrary internal constructor(internal val database: VerseDatabase) : AutoCloseable {
    private val dao = database.dao()

    fun packs(): Flow<List<InstalledPack>> = dao.observePacks().map { rows -> rows.map { it.installed() } }

    fun readingTarget(packId: String, canonicalKey: String): Flow<ReadingTarget?> =
        dao.observeReadingTarget(packId, canonicalKey)

    fun poems(
        query: String = "",
        filter: LibraryFilter = LibraryFilter(),
        limit: Int = 50,
        offset: Int = 0,
    ): Flow<List<PoemSummary>> = dao.observePoems(poemQuery(query, filter, limit, offset))

    /** Count alternatives for each facet with all the other filters applied. */
    fun facetOptions(filter: LibraryFilter = LibraryFilter()): Flow<FacetOptions> =
        observeOptions(facetQuery(filter))

    /** Search and the random deck do not inherit the library tab's selections. */
    fun languageOptions(query: String = "", filter: LibraryFilter = LibraryFilter()): Flow<FacetOptions> =
        observeOptions(facetQuery(filter, languagesOnly = true, query = query))

    private fun observeOptions(query: androidx.room3.RoomRawQuery) = dao.observeFacetCounts(query).map { rows ->
        val groups = rows.filter { it.value.isNotBlank() }
            .groupBy({ it.dimension }, { FacetOption(it.value, it.count) })
        FacetOptions(
            languages = groups["lang"].orEmpty(), eras = groups["era"].orEmpty(),
            forms = groups["form"].orEmpty(), themes = groups["theme"].orEmpty(),
            anthologies = groups["anthology"].orEmpty(),
            packs = groups["pack"].orEmpty(),
            lineLimits = groups["lines"].orEmpty().sortedBy { it.value.toInt() },
        )
    }

    /** Row ids identify the installed edition. Use canonicalKey for persistent user data. */
    suspend fun read(id: Long, translationIndex: Int = 0): Reading? = database.withReadTransaction {
        require(translationIndex >= 0)
        val row = dao.poem(id) ?: return@withReadTransaction null
        val pack = dao.pack(row.packId)?.takeIf { it.enabled } ?: return@withReadTransaction null
        val facets = dao.facets(id).groupBy({ it.dimension }, { it.value })
        val poem = PackPoem(
            canonicalKey = row.canonicalKey, lang = row.lang, title = row.title, author = row.author,
            lines = Json.decodeFromString(row.lines), subtitle = row.subtitle, authorEn = row.authorEn,
            era = row.era, form = row.form, themes = facets["theme"].orEmpty(),
            anthologies = facets["anthology"].orEmpty(), notes = Json.decodeFromString(row.notes),
            qualityScore = row.qualityScore, sourceUrl = row.sourceUrl,
        )
        // A pack can put many large renditions on one poem. Decode only the selected one.
        val count = dao.translationCount(id)
        if (translationIndex > 0 && translationIndex >= count) return@withReadTransaction null
        val translation = dao.translation(id, translationIndex)?.let {
            PackTranslation(
                row.canonicalKey, it.targetLang, it.provider, it.translatorCredit,
                Json.decodeFromString(it.translatedLines), it.translatedTitle, it.style, it.sourceUrl,
            )
        }
        Reading(pack.installed(), poem, translation, translationIndex, count)
    }

    /** Resolve canonical keys to currently enabled poem row ids (for excerpts / custom anthologies). */
    suspend fun resolveEnabledPoemIds(keys: Collection<String>): Map<String, Long> =
        resolveEnabledPoems(keys).mapValues { it.value.id }

    suspend fun resolveEnabledPoems(keys: Collection<String>): Map<String, EnabledPoemRef> {
        val unique = keys.distinct()
        if (unique.isEmpty()) return emptyMap()
        return buildMap(unique.size) {
            for (chunk in unique.chunked(400)) {
                for (pair in dao.resolveEnabledKeys(chunk)) put(pair.canonicalKey, pair)
            }
        }
    }

    suspend fun setEnabled(packId: String, enabled: Boolean) = dao.setEnabled(packId, enabled) == 1

    suspend fun uninstall(packId: String) = dao.uninstall(packId) == 1

    suspend fun uninstallPacks(ids: Set<String>): Int = database.withWriteTransaction {
        ids.sumOf { dao.uninstall(it) }
    }

    // Favorites ------------------------------------------------------------------------------

    fun favorites(): Flow<List<Favorite>> = dao.observeFavorites().map { rows ->
        rows.map { Favorite(it.canonicalKey, it.title, it.author, it.addedAt) }
    }

    /** One available edition per favorite. Disabled and missing works keep their saved snapshots. */
    fun availableFavorites(): Flow<List<PoemSummary>> = dao.observeAvailableFavorites()

    suspend fun addFavorite(id: Long): Boolean = database.withWriteTransaction {
        val poem = dao.poem(id) ?: return@withWriteTransaction false
        dao.deleteTombstone(TombstoneKind.FAVORITE, poem.canonicalKey)
        dao.saveFavorite(FavoriteRow(poem.canonicalKey, poem.title, poem.author, nowMillis()))
        true
    }

    suspend fun removeFavorite(canonicalKey: String) = database.withWriteTransaction {
        dao.removeFavorite(canonicalKey)
        dao.upsertTombstone(TombstoneRow(TombstoneKind.FAVORITE, canonicalKey, nowMillis()))
    }

    // Excerpts -------------------------------------------------------------------------------

    fun excerpts(): Flow<List<Excerpt>> = dao.observeExcerpts().map { rows -> rows.map { it.toModel() } }

    fun excerptsForPoem(canonicalKey: String): Flow<List<Excerpt>> =
        dao.observeExcerptsForPoem(canonicalKey).map { rows -> rows.map { it.toModel() } }

    suspend fun saveExcerpt(
        poemId: Long,
        selectedText: String,
        startLine: Int,
        endLine: Int,
        userNote: String? = null,
        aiExplanation: String? = null,
    ): Excerpt? = database.withWriteTransaction {
        val cleaned = selectedText.trim()
        require(cleaned.isNotEmpty()) { "Excerpt text cannot be blank" }
        require(startLine >= 0 && endLine >= startLine) { "Invalid line range" }
        val poem = dao.poem(poemId) ?: return@withWriteTransaction null
        val note = userNote?.trim()?.takeIf { it.isNotEmpty() }
        val explanation = aiExplanation?.trim()?.takeIf { it.isNotEmpty() }
        val row = ExcerptRow(
            excerptId = newId("exc"),
            canonicalKey = poem.canonicalKey,
            title = poem.title,
            author = poem.author,
            lang = poem.lang,
            selectedText = cleaned,
            startLine = startLine,
            endLine = endLine,
            userNote = note,
            aiExplanation = explanation,
            createdAt = nowMillis(),
        )
        dao.upsertExcerpt(row)
        row.toModel()
    }

    suspend fun updateExcerptNote(excerptId: String, userNote: String?): Boolean =
        dao.updateExcerptNote(excerptId, userNote?.trim()?.takeIf { it.isNotEmpty() }, nowMillis()) == 1

    suspend fun deleteExcerpt(excerptId: String): Boolean = database.withWriteTransaction {
        val lastEdit = dao.excerptUpdatedAt(excerptId) ?: return@withWriteTransaction false
        dao.deleteExcerpt(excerptId)
        dao.upsertTombstone(TombstoneRow(TombstoneKind.EXCERPT, excerptId, maxOf(lastEdit, nowMillis())))
        true
    }

    // Custom anthologies ---------------------------------------------------------------------

    fun anthologies(): Flow<List<Anthology>> = dao.observeCollections().map { rows ->
        rows.map { Anthology(it.collectionId, it.title, it.description, it.coverStyle, it.itemCount, it.updatedAt) }
    }

    suspend fun createAnthology(title: String, description: String = "", coverStyle: String = "paper"): Anthology {
        val cleaned = title.trim()
        require(cleaned.isNotEmpty()) { "Anthology title cannot be blank" }
        val now = nowMillis()
        val row = CollectionRow(newId("col"), cleaned, description.trim(), coverStyle.ifBlank { "paper" }, now)
        dao.upsertCollection(row)
        return Anthology(row.collectionId, row.title, row.description, row.coverStyle, 0, now)
    }

    suspend fun updateAnthology(collectionId: String, title: String, description: String, coverStyle: String): Boolean {
        val cleaned = title.trim()
        require(cleaned.isNotEmpty()) { "Anthology title cannot be blank" }
        return dao.updateCollection(collectionId, cleaned, description.trim(), coverStyle.ifBlank { "paper" }, nowMillis()) == 1
    }

    suspend fun deleteAnthology(collectionId: String): Boolean = database.withWriteTransaction {
        val removed = dao.deleteCollection(collectionId) == 1
        if (removed) dao.upsertTombstone(TombstoneRow(TombstoneKind.ANTHOLOGY, collectionId, nowMillis()))
        removed
    }

    fun anthologyItems(collectionId: String): Flow<List<AnthologyItem>> = dao.observeCollectionItems(collectionId).map { rows ->
        rows.map { AnthologyItem(it.collectionId, it.canonicalKey, it.title, it.author, it.sortOrder, it.addedAt) }
    }

    fun anthologyIdsForPoem(canonicalKey: String): Flow<Set<String>> =
        dao.observeCollectionIdsForPoem(canonicalKey).map { it.toSet() }

    suspend fun addToAnthology(collectionId: String, poemId: Long): Boolean = database.withWriteTransaction {
        dao.collection(collectionId) ?: return@withWriteTransaction false
        val poem = dao.poem(poemId) ?: return@withWriteTransaction false
        val order = dao.nextSortOrder(collectionId)
        val now = nowMillis()
        val inserted = dao.insertCollectionItem(
            CollectionItemRow(collectionId, poem.canonicalKey, poem.title, poem.author, order, now),
        )
        if (inserted != -1L) dao.touchCollection(collectionId, now)
        true
    }

    suspend fun removeFromAnthology(collectionId: String, canonicalKey: String): Boolean = database.withWriteTransaction {
        val removed = dao.removeCollectionItem(collectionId, canonicalKey) == 1
        if (removed) dao.touchCollection(collectionId, nowMillis())
        removed
    }

    suspend fun moveAnthologyItem(collectionId: String, canonicalKey: String, delta: Int): Boolean = database.withWriteTransaction {
        if (delta == 0) return@withWriteTransaction false
        val items = dao.collectionItemsSnapshot(collectionId).toMutableList()
        val from = items.indexOfFirst { it.canonicalKey == canonicalKey }
        if (from < 0) return@withWriteTransaction false
        val to = (from + delta).coerceIn(0, items.lastIndex)
        if (to == from) return@withWriteTransaction false
        val moved = items.removeAt(from)
        items.add(to, moved)
        items.forEachIndexed { index, item ->
            dao.setItemOrder(collectionId, item.canonicalKey, index)
        }
        dao.touchCollection(collectionId, nowMillis())
        true
    }

    // AI translation cache -------------------------------------------------------------------

    fun aiTranslations(canonicalKey: String): Flow<List<AiTranslation>> =
        dao.observeAiTranslations(canonicalKey).map { rows -> rows.map { it.toModel() } }

    suspend fun hasAiTranslation(canonicalKey: String, sourceHash: String, configHash: String): Boolean =
        sourceHash.isNotEmpty() && configHash.isNotEmpty() && dao.hasAiTranslation(canonicalKey, sourceHash, configHash)

    suspend fun saveAiTranslation(
        canonicalKey: String,
        targetLang: String,
        provider: String,
        style: String,
        model: String,
        translatorCredit: String,
        translatedTitle: String?,
        translatedLines: List<String>,
        sourceHash: String = "",
        configHash: String = "",
    ): AiTranslation {
        val cleanedLines = translatedLines.ifEmpty { listOf("") }
        val row = AiTranslationRow(
            canonicalKey = canonicalKey,
            targetLang = targetLang,
            provider = provider,
            style = style,
            model = model,
            translatorCredit = translatorCredit,
            translatedTitle = translatedTitle?.trim()?.takeIf { it.isNotEmpty() },
            translatedLines = Json.encodeToString(cleanedLines),
            createdAt = nowMillis(),
            sourceHash = sourceHash,
            configHash = configHash,
        )
        dao.upsertAiTranslation(row)
        return row.toModel()
    }

    suspend fun deleteAiTranslation(
        canonicalKey: String,
        targetLang: String,
        provider: String,
        style: String,
        model: String,
        sourceHash: String = "",
        configHash: String = "",
    ): Boolean = dao.deleteAiTranslation(canonicalKey, targetLang, provider, style, model, sourceHash, configHash) == 1

    // Personal asset snapshot & merge (WebDAV & local backup) --------------------------------

    suspend fun exportPersonalSnapshot(): PersonalSnapshot = database.withReadTransaction {
        val itemsByCol = dao.allCollectionItems().groupBy { it.collectionId }
        PersonalSnapshot(
            schemaVersion = PersonalAssetSync.SCHEMA_VERSION,
            exportedAt = nowMillis(),
            favorites = dao.allFavorites().map {
                SyncFavorite(it.canonicalKey, it.title, it.author, it.addedAt)
            },
            excerpts = dao.allExcerpts().map {
                SyncExcerpt(
                    id = it.excerptId,
                    canonicalKey = it.canonicalKey,
                    title = it.title,
                    author = it.author,
                    lang = it.lang,
                    selectedText = it.selectedText,
                    startLine = it.startLine,
                    endLine = it.endLine,
                    userNote = it.userNote,
                    aiExplanation = it.aiExplanation,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                )
            },
            anthologies = dao.allCollections().map { col ->
                SyncAnthology(
                    id = col.collectionId,
                    title = col.title,
                    description = col.description,
                    coverStyle = col.coverStyle,
                    updatedAt = col.updatedAt,
                    items = itemsByCol[col.collectionId].orEmpty().map { item ->
                        SyncAnthologyItem(item.canonicalKey, item.title, item.author, item.sortOrder, item.addedAt)
                    },
                )
            },
            tombstones = dao.allTombstones().map { SyncTombstone(it.kind, it.itemKey, it.deletedAt) },
        )
    }

    suspend fun mergePersonalSnapshot(remote: PersonalSnapshot): SyncMergeResult = database.withWriteTransaction {
        val local = exportPersonalSnapshot()
        val merged = PersonalAssetSync.merge(local, remote)

        // Apply merged favorites
        val localFavKeys = local.favorites.mapTo(HashSet()) { it.canonicalKey }
        val mergedFavKeys = merged.snapshot.favorites.mapTo(HashSet()) { it.canonicalKey }
        for (removed in localFavKeys - mergedFavKeys) dao.removeFavorite(removed)
        for (fav in merged.snapshot.favorites) {
            dao.upsertFavorite(FavoriteRow(fav.canonicalKey, fav.title, fav.author, fav.addedAt))
        }

        // Apply merged excerpts
        val localExcIds = local.excerpts.mapTo(HashSet()) { it.id }
        val mergedExcIds = merged.snapshot.excerpts.mapTo(HashSet()) { it.id }
        for (removed in localExcIds - mergedExcIds) dao.deleteExcerpt(removed)
        for (exc in merged.snapshot.excerpts) {
            dao.upsertExcerpt(
                ExcerptRow(
                    excerptId = exc.id,
                    canonicalKey = exc.canonicalKey,
                    title = exc.title,
                    author = exc.author,
                    lang = exc.lang,
                    selectedText = exc.selectedText,
                    startLine = exc.startLine,
                    endLine = exc.endLine,
                    userNote = exc.userNote,
                    aiExplanation = exc.aiExplanation,
                    createdAt = exc.createdAt,
                    updatedAt = exc.updatedAt,
                ),
            )
        }

        // Apply merged anthologies & items
        val localColIds = local.anthologies.mapTo(HashSet()) { it.id }
        val mergedColIds = merged.snapshot.anthologies.mapTo(HashSet()) { it.id }
        for (removed in localColIds - mergedColIds) dao.deleteCollection(removed)
        for (col in merged.snapshot.anthologies) {
            dao.upsertCollection(CollectionRow(col.id, col.title, col.description, col.coverStyle, col.updatedAt))
            dao.clearCollectionItems(col.id)
            col.items.forEachIndexed { idx, item ->
                dao.upsertCollectionItem(
                    CollectionItemRow(col.id, item.canonicalKey, item.title, item.author, idx, item.addedAt),
                )
            }
        }

        // Apply merged tombstones
        for (tomb in merged.snapshot.tombstones) {
            dao.upsertTombstone(TombstoneRow(tomb.kind, tomb.itemKey, tomb.deletedAt))
        }
        merged
    }

    override fun close() = database.close()
}

internal fun nowMillis() = Clock.System.now().toEpochMilliseconds()

private fun newId(prefix: String): String {
    val time = nowMillis().toString(36)
    val rand = Random.nextLong(0, Long.MAX_VALUE).toString(36).padStart(8, '0').take(8)
    return "${prefix}_${time}_$rand"
}

private fun ExcerptRow.toModel() = Excerpt(
    excerptId, canonicalKey, title, author, lang, selectedText, startLine, endLine, userNote, createdAt, aiExplanation, updatedAt,
)

private fun AiTranslationRow.toModel() = AiTranslation(
    canonicalKey = canonicalKey,
    targetLang = targetLang,
    provider = provider,
    style = style,
    model = model,
    translatorCredit = translatorCredit,
    translatedTitle = translatedTitle,
    translatedLines = Json.decodeFromString(translatedLines),
    createdAt = createdAt,
    sourceHash = sourceHash,
    configHash = configHash,
)

internal fun PackRow.installed() = InstalledPack(
    PackManifest(
        packId, name, schemaVersion, contentVersion, Json.decodeFromString(languages),
        license, jurisdictionTier, attribution, Json.decodeFromString(sha256), sourceUrl,
    ),
    poemCount, enabled, installedAt,
)
