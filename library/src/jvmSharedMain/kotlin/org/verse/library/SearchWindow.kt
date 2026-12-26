package org.verse.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import org.verse.library.db.LibraryDao

data class PoemWindow(val items: List<PoemSummary>, val hasMore: Boolean)

/** Load original lines in small batches only for ranked results needing context.
 * Translation-only matches and cross-line phrases can retain the first-line preview. */
private suspend fun LibraryDao.addPreviews(rows: List<PoemSummary>, match: SearchMatch?): List<PoemSummary> {
    if (match == null) return rows
    val candidates = rows.filter {
        match.ranges(it.preview).isEmpty() && match.ranges(it.title).isEmpty() && match.ranges(it.author).isEmpty()
    }
    if (candidates.isEmpty()) return rows
    val snippets = mutableMapOf<Long, String>()
    for (batch in candidates.chunked(6)) {
        for (source in previewLines(batch.map { it.id })) {
            match.preview(Json.decodeFromString<List<String>>(source.lines))?.let { snippets[source.id] = it }
        }
    }
    return rows.map { row -> snippets[row.id]?.let { row.copy(preview = it) } ?: row }
}

/**
 * Subscribe once per filter. Page requests only hydrate the missing suffix. Pack, poem
 * or favorite changes invalidate the whole window, including its ordering and cursor.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun VerseLibrary.poemWindows(
    query: String,
    filter: LibraryFilter,
    visibleCounts: Flow<Int>,
): Flow<PoemWindow> {
    val dao = database.dao()
    val ranked = query.isNotBlank()
    val match = if (ranked) SearchMatch(query) else null
    return database.invalidationTracker.createFlow("packs", "poems", "favorites").flatMapLatest {
        flow {
            var items = emptyList<PoemSummary>()
            var nextId: Long? = null
            visibleCounts.distinctUntilChanged().collect { count ->
                require(count in 1 until Int.MAX_VALUE)
                val append = items.isNotEmpty() && nextId != null && count > items.size
                val start = if (append) items.size else 0
                // Plain browsing is ordered by row id. FTS uses (best score, id), so its
                // offset belongs inside the narrow ranked CTE before joining display text.
                val rows = dao.poemPage(poemQuery(
                    query, filter, limit = count - start + 1,
                    offset = if (ranked) start else 0,
                    afterId = if (append && !ranked) items.last().id else null,
                ))
                // A write can commit before its invalidation notification arrives.
                val reset = append && rows.firstOrNull()?.id != nextId
                val page = if (reset) dao.poemPage(poemQuery(query, filter, count + 1, 0)) else rows
                val keep = append && !reset
                val size = if (keep) count - start else count
                nextId = page.getOrNull(size)?.id
                val added = dao.addPreviews(page.take(size), match)
                items = if (keep) items + added else added
                emit(PoemWindow(items, nextId != null))
            }
        }
    }.flowOn(Dispatchers.Default)
}
