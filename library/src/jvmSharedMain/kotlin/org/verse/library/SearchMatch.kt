package org.verse.library

import java.text.Normalizer

/** Presentation only. FTS5 decides membership and rank. Always return offsets in the original text. */
class SearchMatch(query: String) {
    private val needle = fold(query.trim())
    private val wordStem = needle.takeIf { it.length >= 4 && it.all { c -> c in 'a'..'z' } }?.let(::stem)

    fun ranges(text: String): List<IntRange> {
        if (needle.isEmpty() || text.isBlank()) return emptyList()
        val offsets = IntArray(text.length + 1)
        val normalized = fold(text, offsets)
        fun original(start: Int, end: Int) = offsets[start] until offsets[end]
        return buildList {
            if (wordStem != null) {
                // A lightweight visual fallback for e.g. wandering / wandered.
                for (word in latinWord.findAll(normalized)) {
                    if (word.value == needle || stem(word.value) == wordStem) {
                        add(original(word.range.first, word.range.last + 1))
                    }
                }
            } else {
                var cursor = 0
                while (cursor < normalized.length) {
                    val hit = normalized.indexOf(needle, cursor)
                    if (hit < 0) break
                    cursor = hit + needle.length
                    add(original(hit, cursor))
                }
            }
        }
    }

    fun hitLines(lines: List<String>): Set<Int> = lines.indices.filterTo(linkedSetOf()) { ranges(lines[it]).isNotEmpty() }

    internal fun preview(lines: List<String>): String? {
        for (line in lines) {
            val hit = ranges(line).firstOrNull() ?: continue
            if (line.length <= 160) return line
            val start = (hit.first - 18).coerceAtLeast(0).let { if (line[it].isLowSurrogate()) it - 1 else it }
            val slice = line.substring(start, minOf(start + 160, line.length)).dropLastWhile { it.isHighSurrogate() }
            return (if (start == 0) "" else "…") + slice + (if (start + slice.length < line.length) "…" else "")
        }
        return null
    }

    companion object {
        private val latinWord = Regex("[a-z]+")
        private val suffixes = listOf("ingly", "edly", "ing", "ied", "ies", "ed", "ly", "s")

        private fun stem(word: String): String {
            val suffix = suffixes.firstOrNull { word.length >= it.length + 3 && word.endsWith(it) }
            return if (suffix == null) word else word.dropLast(suffix.length)
        }

        private fun fold(text: String, offsets: IntArray? = null): String = buildString(text.length) {
            text.forEachIndexed { index, raw ->
                if (Character.getType(raw) == Character.NON_SPACING_MARK.toInt()) return@forEachIndexed
                val c = raw.lowercaseChar()
                offsets?.set(length, index)
                append(when (c) {
                    in '\u3400'..'\u9fff', in '\uf900'..'\ufaff' -> hanFold[c] ?: c
                    in '\u00c0'..'\u024f', in '\u1e00'..'\u1eff' ->
                        Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
                    else -> c
                })
            }
            offsets?.set(length, text.length)
        }
    }
}
