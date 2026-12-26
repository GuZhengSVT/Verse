package org.verse.library

import androidx.room3.RoomRawQuery

private fun Char.isHan() =
    this in '\u3400'..'\u9fff' || this in '\uf900'..'\ufaff' || this in '\ud840'..'\ud88f'

// Keep original lines untouched. Only the search copy uses simplified, separated Han tokens.
internal fun String.searchText(): String {
    if (none { it.isHan() }) return this
    return buildString {
        var i = 0
        while (i < this@searchText.length) {
            val c = this@searchText[i++]
            if (!c.isHan()) {
                append(c)
                continue
            }
            if (isNotEmpty() && last() != ' ') append(' ')
            if (c.isHighSurrogate() && i < this@searchText.length && this@searchText[i].isLowSurrogate()) {
                append(c).append(this@searchText[i++])
            } else {
                append(hanFold[c] ?: c)
            }
            append(' ')
        }
    }
}

// Search, daily recommendations and the deck must all see the same eligible rows.
internal fun StringBuilder.appendPoemScope(filter: LibraryFilter, args: MutableList<String>) {
    append(" WHERE p.pack_id IN (SELECT pack_id FROM packs WHERE enabled = 1)")
    fun where(condition: String, value: String?) {
        if (value != null) {
            append(" AND ").append(condition)
            args += value
        }
    }
    where("p.pack_id = ?", filter.packId)
    where("p.lang = ?", filter.lang)
    where("p.era = ?", filter.era)
    where("p.form = ?", filter.form)
    where("p.author = ?", filter.author)
    where("p.line_count <= ?", filter.maxLines?.toString())
    where("p.id IN (SELECT poem_id FROM poem_facets WHERE dimension = 'theme' AND value = ?)", filter.theme)
    where("p.id IN (SELECT poem_id FROM poem_facets WHERE dimension = 'anthology' AND value = ?)", filter.anthology)
    if (filter.favoritesOnly) append(" AND p.canonical_key IN (SELECT canonical_key FROM favorites)")
}

private fun String.searchIndex() = if (any { it.isHan() }) "poems_fts_zh" else "poems_fts_en"

private fun StringBuilder.appendMatch(term: String, index: String, args: MutableList<String>) {
    if (term.length > 256 || '\u0000' in term || term.none { it.isLetterOrDigit() || it.isHan() }) {
        append(" AND 0")
    } else {
        append(" AND $index MATCH ?")
        args += "\"" + term.searchText().replace("\"", "\"\"") + "\""
    }
}

/** One snapshot for all dimensions. Only fixed column names enter SQL, never filter values. */
internal fun facetQuery(filter: LibraryFilter, languagesOnly: Boolean = false, query: String = ""): RoomRawQuery {
    val args = mutableListOf<String>()
    val sql = buildString {
        fun count(dimension: String, value: String, scope: LibraryFilter, join: String = "") {
            if (isNotEmpty()) append(" UNION ALL ")
            append("SELECT '$dimension' AS dimension, $value AS value, COUNT(*) AS count FROM poems p")
            append(join)
            appendPoemScope(scope, args)
            if (query.isNotBlank()) {
                // One poem may match both its own text and one or more translations.
                val term = query.trim()
                val index = term.searchIndex()
                append(" AND p.id IN (SELECT d.poem_id FROM $index JOIN search_documents d ON d.id = $index.rowid WHERE 1")
                appendMatch(term, index, args)
                append(")")
            }
            append(" AND $value IS NOT NULL GROUP BY $value")
        }
        count("lang", "p.lang", filter.copy(lang = null))
        if (!languagesOnly) {
            count("era", "p.era", filter.copy(era = null))
            count("form", "p.form", filter.copy(form = null))
            count("pack", "p.pack_id", filter.copy(packId = null))
            count("theme", "f.value", filter.copy(theme = null),
                " JOIN poem_facets f ON f.poem_id = p.id AND f.dimension = 'theme'")
            count("anthology", "f.value", filter.copy(anthology = null),
                " JOIN poem_facets f ON f.poem_id = p.id AND f.dimension = 'anthology'")
            count("lines", "CAST(l.n AS TEXT)", filter.copy(maxLines = null),
                " JOIN (SELECT 8 AS n UNION ALL SELECT 14 UNION ALL SELECT 28) l ON p.line_count <= l.n")
        }
        append(" ORDER BY 1, 3 DESC, 2")
    }
    return RoomRawQuery(sql) { statement ->
        args.forEachIndexed { i, value -> statement.bindText(i + 1, value) }
    }
}

internal fun poemQuery(
    query: String, filter: LibraryFilter, limit: Int, offset: Int, poemId: Long? = null,
    afterId: Long? = null,
): RoomRawQuery {
    require(limit > 0 && offset >= 0)
    val term = query.trim()
    val args = mutableListOf<String>()
    val index = term.searchIndex()
    val sql = buildString {
        // Select and rank narrow ids before fetching the requested page of display text.
        append("WITH page AS MATERIALIZED (SELECT p.id")
        if (term.isNotEmpty()) {
            append(", min($index.rank) AS score FROM $index JOIN search_documents d ON d.id = $index.rowid")
            append(" JOIN poems p ON p.id = d.poem_id")
        } else append(" FROM poems p")
        appendPoemScope(filter, args)
        if (afterId != null) {
            require(term.isEmpty() && offset == 0)
            append(" AND p.id > ?")
            args += afterId.toString()
        }
        if (poemId != null) {
            append(" AND p.id = ?")
            args += poemId.toString()
        }
        if (term.isNotEmpty()) {
            appendMatch(term, index, args)
            append(" AND $index.rank MATCH 'bm25(10.0, 5.0, 2.0, 1.0)'")
        }
        // Several translations can match the same poem. Retain its best document score.
        if (term.isNotEmpty()) append(" GROUP BY p.id ORDER BY score, p.id")
        else append(" ORDER BY p.id")
        append(" LIMIT ? OFFSET ?) ")
        append("""
            SELECT p.id, p.pack_id AS packId, b.name AS packName, p.canonical_key AS canonicalKey,
                   p.lang, p.title, p.author, p.era, p.preview, p.line_count AS lineCount,
                   (f.canonical_key IS NOT NULL) AS favorite
            FROM page JOIN poems p ON p.id = page.id JOIN packs b ON b.pack_id = p.pack_id
            LEFT JOIN favorites f ON f.canonical_key = p.canonical_key
        """.trimIndent())
        append(if (term.isNotEmpty()) " ORDER BY page.score, p.id" else " ORDER BY p.id")
    }
    return RoomRawQuery(sql) { statement ->
        args.forEachIndexed { i, value -> statement.bindText(i + 1, value) }
        statement.bindLong(args.size + 1, limit.toLong())
        statement.bindLong(args.size + 2, offset.toLong())
    }
}
