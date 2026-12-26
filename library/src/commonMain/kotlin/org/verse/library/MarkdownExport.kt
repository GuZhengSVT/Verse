package org.verse.library

import org.verse.library.pack.PackPoem

/**
 * Plain-text Markdown exporters for Obsidian, Notion, and flomo workflows (PLAN §2.2 Module 8).
 */
object MarkdownExport {
    fun excerptsToMarkdown(excerpts: List<Excerpt>, heading: String = "Verse Excerpts"): String = buildString {
        appendLine("# $heading")
        appendLine()
        for (item in excerpts) {
            appendLine("## ${item.title} — ${item.author}")
            appendLine()
            for (line in item.selectedText.lines()) {
                appendLine("> $line")
            }
            if (!item.userNote.isNullOrBlank()) {
                appendLine()
                appendLine(item.userNote.trim())
            }
            if (!item.aiExplanation.isNullOrBlank()) {
                appendLine()
                appendLine(item.aiExplanation.trim())
            }
            appendLine()
            appendLine("---")
            appendLine()
        }
    }.trimEnd() + "\n"

    fun anthologyToMarkdown(
        anthology: Anthology,
        items: List<Pair<AnthologyItem, PackPoem?>>,
    ): String = buildString {
        appendLine("# ${anthology.title}")
        if (anthology.description.isNotBlank()) {
            appendLine()
            appendLine(anthology.description.trim())
        }
        appendLine()
        for ((index, pair) in items.withIndex()) {
            val (item, poem) = pair
            val byline = listOfNotNull(poem?.era, item.author, poem?.form).joinToString(" · ")
            appendLine("## ${index + 1}. ${item.title}")
            appendLine("*$byline*")
            appendLine()
            if (poem != null) {
                for (line in poem.lines) {
                    if (line.isBlank()) appendLine(">")
                    else appendLine("> $line")
                }
            } else {
                appendLine("> *(Poem currently unavailable — re-enable or re-import its pack)*")
            }
            appendLine()
        }
    }.trimEnd() + "\n"
}
