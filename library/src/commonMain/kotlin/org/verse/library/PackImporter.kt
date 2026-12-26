package org.verse.library

import androidx.room3.withWriteTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import org.verse.library.db.FacetRow
import org.verse.library.db.LibraryDao
import org.verse.library.db.PackRow
import org.verse.library.db.PoemRow
import org.verse.library.db.SearchDocument
import org.verse.library.db.TranslationRow
import org.verse.library.pack.InvalidPackException
import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem
import org.verse.library.pack.PackSource
import org.verse.library.pack.PackTranslation

data class PackReplacement(val previous: InstalledPack, val incoming: PackManifest)

class ReplacementRequired(val replacement: PackReplacement) : Exception("Pack already installed")

/**
 * A batch bounds heap use, not transaction scope. FK cascades, indexes, and the
 * previous edition all roll back together on failure, including cancellation.
 */
internal suspend fun VerseLibrary.install(
    source: PackSource,
    replace: PackReplacement?,
    onProgress: (ImportProgress) -> Unit,
): InstalledPack = database.withWriteTransaction {
    val dao = database.dao()
    val m = source.manifest
    val previous = dao.pack(m.packId)
    if (previous != null) {
        val change = PackReplacement(previous.installed(), m)
        if (replace != change) throw ReplacementRequired(change)
        dao.uninstall(m.packId)
    } else if (replace != null) {
        throw InvalidPackException("The selected edition changed before confirmation")
    }

    val row = PackRow(
        m.packId, m.name, m.schemaVersion, m.contentVersion, Json.encodeToString(m.languages),
        m.license, m.jurisdictionTier, m.attribution, m.sourceUrl, Json.encodeToString(m.sha256),
        poemCount = 0, enabled = previous?.enabled ?: true, installedAt = nowMillis(),
    )
    dao.insertPack(row)
    var poems = 0
    var translations = 0
    batches(source::readPoems, PackPoem::sizeEstimate) { batch ->
        dao.writePoems(m.packId, batch)
        poems += batch.size
        onProgress(ImportProgress(poems, translations))
    }
    if (poems == 0) throw InvalidPackException("Empty pack")
    batches(source::readTranslations, { it.translatedLines.textSize() }) { batch ->
        dao.writeTranslations(m.packId, batch)
        translations += batch.size
        onProgress(ImportProgress(poems, translations))
    }
    dao.finishInstall(m.packId, poems)
    currentCoroutineContext().ensureActive()
    InstalledPack(m, poems, row.enabled, row.installedAt)
}

private suspend fun LibraryDao.writePoems(packId: String, batch: List<PackPoem>) {
    val ids = insertPoems(batch.map { p ->
        PoemRow(
            packId = packId, canonicalKey = p.canonicalKey, lang = p.lang, title = p.title,
            subtitle = p.subtitle, author = p.author, authorEn = p.authorEn, era = p.era, form = p.form,
            lines = Json.encodeToString(p.lines), lineCount = p.lines.count { it.isNotBlank() },
            preview = p.lines.first { it.isNotBlank() }.take(160).dropLastWhile { it.isHighSurrogate() },
            notes = Json.encodeToString(p.notes), qualityScore = p.qualityScore, sourceUrl = p.sourceUrl,
        )
    })
    if (ids.any { it == -1L }) throw InvalidPackException("Duplicate canonical_key")
    val tags = mutableListOf<FacetRow>()
    index(batch.mapIndexed { i, p ->
        val id = ids[i]
        p.themes.forEach { tags += FacetRow(id, "theme", it) }
        p.anthologies.forEach { tags += FacetRow(id, "anthology", it) }
        SearchDocument(
            poemId = id,
            title = listOfNotNull(p.title, p.subtitle).joinToString("\n").searchText(),
            author = listOfNotNull(p.author, p.authorEn).joinToString("\n").searchText(),
            body = p.lines.joinToString("\n").searchText(),
        )
    })
    if (tags.isNotEmpty()) insertFacets(tags)
}

private suspend fun LibraryDao.writeTranslations(packId: String, batch: List<PackTranslation>) {
    val ids = resolveKeys(packId, batch.map { it.canonicalKey }).associate { it.canonicalKey to it.id }
    val rows = batch.map { t ->
        val id = ids[t.canonicalKey] ?: throw InvalidPackException("Translation without a poem in this pack")
        TranslationRow(
            id, t.targetLang, t.provider, t.translatorCredit, t.translatedTitle,
            Json.encodeToString(t.translatedLines), t.style, t.sourceUrl,
        )
    }
    if (insertTranslations(rows).any { it == -1L }) throw InvalidPackException("Duplicate translation")
    index(batch.map { t ->
        val text = t.translatedTitle.orEmpty() + "\n" + t.translatedLines.joinToString("\n")
        SearchDocument(poemId = ids.getValue(t.canonicalKey), translation = text.searchText())
    })
}

private fun List<String>.textSize() = sumOf { it.length + 16 }

private fun PackPoem.sizeEstimate() =
    lines.textSize() + notes.textSize() + themes.textSize() + anthologies.textSize() + title.length

private suspend fun <T> batches(
    read: suspend (suspend (T) -> Unit) -> Unit,
    sizeOf: (T) -> Int,
    write: suspend (List<T>) -> Unit,
) {
    val batch = ArrayList<T>(500)
    var size = 0
    suspend fun flush() {
        if (batch.isEmpty()) return
        currentCoroutineContext().ensureActive()
        write(batch)
        batch.clear()
        size = 0
    }
    read {
        batch += it
        size += sizeOf(it)
        if (batch.size == 500 || size >= 256 * 1024) flush()
    }
    flush()
}
