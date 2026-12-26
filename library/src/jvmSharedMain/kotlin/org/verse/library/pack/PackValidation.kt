package org.verse.library.pack

import kotlinx.serialization.json.Json

private val languageTag = Regex("[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-(?:[A-Z]{2}|[0-9]{3}))?")

fun isPoemLanguage(tag: String): Boolean = languageTag.matches(tag)

private val segment = Regex("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")
private val digest = Regex("[a-f0-9]{64}")
private val number = Regex("""-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?""")

internal inline fun <reified T> decodeRecord(bytes: ByteArray, length: Int, label: String): T = parsePack(label) {
    require(length in 1..MAX_ROW_BYTES)
    val text = bytes.decodeToString(endIndex = length, throwOnInvalidSequence = true)
    require(!text.startsWith('\uFEFF'))
    checkJsonMembers(text)
    Json.decodeFromString<T>(text)
}

// kotlinx.serialization permits repeated keys and quoted numbers. Schema 1's
// only nested object is sha256, whose filenames cannot be root member names.
internal fun checkJsonMembers(json: String) {
    val seen = mutableSetOf<String>()
    var i = 0
    while (i < json.length) {
        if (json[i++] != '"') continue
        val start = i
        var escaped = false
        while (i < json.length && json[i] != '"') {
            require(json[i] >= ' ')
            if (json[i++] == '\\') {
                escaped = true
                i++
            }
        }
        require(i < json.length)
        val end = i++
        while (i < json.length && json[i].isWhitespace()) i++
        if (i >= json.length || json[i] != ':') continue
        val name = if (escaped) Json.decodeFromString<String>(json.substring(start - 1, end + 1))
            else json.substring(start, end)
        require(seen.add(name))
        i++
        if (name == "schema_version" || name == "quality_score") {
            val last = json.indexOfAny(charArrayOf(',', '}'), i)
            require(last >= i)
            val value = json.substring(i, last).trim()
            require(if (name == "schema_version") value == "1" else number.matches(value))
        }
    }
}

internal fun PackManifest.validate() {
    packId.text(255)
    require('.' in packId && packId.split('.').all { segment.matches(it) })
    require(schemaVersion == 1)
    require(languages.isNotEmpty() && languages.size == languages.toSet().size)
    require(languages.all(::isPoemLanguage))
    require(sha256.values.all { digest.matches(it) })
    name.text(256)
    contentVersion.text(64)
    license.text(256)
    jurisdictionTier.text(64)
    attribution.text(16384)
    sourceUrl?.text(2048)
}

internal fun PackPoem.validate(packLanguages: List<String>) {
    canonicalKey.identifier()
    require(lang in packLanguages && qualityScore in 0.0..100.0)
    title.text(1024)
    subtitle?.text(1024)
    author.text(256)
    authorEn?.text(256)
    era?.text(256)
    form?.text(256)
    sourceUrl?.text(2048)
    for (tags in listOf(themes, anthologies)) {
        require(tags.size <= 128 && tags.size == tags.toSet().size)
        tags.forEach { it.text(256) }
    }
    require(notes.size <= 4096)
    notes.forEach { it.text(8192, blank = true) }
    lines.validateLines()
}

internal fun PackTranslation.validate() {
    canonicalKey.identifier()
    require(isPoemLanguage(targetLang))
    provider.identifier()
    require(provider.startsWith("preset:") && provider.length > "preset:".length)
    translatorCredit.text(1024)
    translatedTitle?.text(1024)
    style?.text(256)
    sourceUrl?.text(2048)
    translatedLines.validateLines()
}

private fun List<String>.validateLines() {
    require(size in 1..8192 && any { it.isNotBlank() })
    for (line in this) {
        line.text(8192, blank = true)
        require('\r' !in line && '\n' !in line)
    }
}

private fun String.identifier() {
    text(256)
    require(none { it.isISOControl() || it.isWhitespace() })
}

private fun String.text(limit: Int, blank: Boolean = false) {
    require(blank || isNotBlank())
    var count = 0
    var i = 0
    while (i < length) {
        val code = codePointAt(i)
        require(++count <= limit && code != 0 && code !in 0xd800..0xdfff)
        i += Character.charCount(code)
    }
}
