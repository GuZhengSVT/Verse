package org.verse.library.pack

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

/**
 * Writes spec-compliant schema-1 `.poepack` ZIP archives (docs/POEPACK.md) for local private
 * poem packs and shareable custom anthologies.
 */
object PackWriter {
    private const val FIXED_TIMESTAMP = 1704067200000L // 2024-01-01T00:00:00Z
    private const val MANIFEST_NAME = "manifest.json"
    private const val POEMS_NAME = "poems.jsonl"
    private const val TRANSLATIONS_NAME = "translations.jsonl"
    private val compactJson = Json { encodeDefaults = false }

    fun write(
        output: OutputStream,
        packId: String,
        name: String,
        contentVersion: String = "1.0.0",
        attribution: String = "Personal private pack",
        poems: List<PackPoem>,
        translations: List<PackTranslation> = emptyList(),
    ): PackManifest {
        require(poems.isNotEmpty()) { "Pack must contain at least one poem" }
        val languages = poems.map { it.lang }.distinct()
        val seenKeys = HashSet<String>(poems.size)
        for (poem in poems) {
            poem.validate(languages)
            require(seenKeys.add(poem.canonicalKey)) { "Duplicate canonical_key: ${poem.canonicalKey}" }
        }
        for (t in translations) {
            t.validate()
            require(t.canonicalKey in seenKeys) { "Translation references unknown poem: ${t.canonicalKey}" }
        }

        val poemsBytes = encodeJsonLines(poems) { compactJson.encodeToString(it) }
        val translationsBytes = if (translations.isNotEmpty()) {
            encodeJsonLines(translations) { compactJson.encodeToString(it) }
        } else null

        val shaMap = buildMap<String, String> {
            put(POEMS_NAME, sha256Hex(poemsBytes))
            if (translationsBytes != null) put(TRANSLATIONS_NAME, sha256Hex(translationsBytes))
        }
        val manifest = PackManifest(
            packId = packId,
            name = name.trim(),
            schemaVersion = 1,
            contentVersion = contentVersion,
            languages = languages,
            license = "Private",
            jurisdictionTier = "USER-PRIVATE",
            attribution = attribution.trim().ifBlank { "Personal private pack" },
            sha256 = shaMap,
        )
        manifest.validate()

        val manifestBytes = (compactJson.encodeToString(manifest) + "\n").encodeToByteArray()
        ZipOutputStream(output).use { zip ->
            writeEntry(zip, MANIFEST_NAME, manifestBytes)
            writeEntry(zip, POEMS_NAME, poemsBytes)
            if (translationsBytes != null) writeEntry(zip, TRANSLATIONS_NAME, translationsBytes)
        }
        return manifest
    }

    /**
     * Parses freeform pasted text into one or more [PackPoem] entries.
     * Separate multiple poems with a line containing `---`.
     * First non-blank line of each block is the title; an optional second line prefixed with
     * `Author:` / `作者：` sets the author; remaining lines form the verse body.
     */
    fun parseDraftPoems(
        rawText: String,
        defaultAuthor: String,
        lang: String,
        keyPrefix: String,
        era: String? = null,
    ): List<PackPoem> {
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = normalized.split(Regex("(?m)^\\s*---\\s*$"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val fallbackAuthor = defaultAuthor.trim().ifBlank { if (lang.startsWith("zh")) "佚名" else "Anonymous" }
        val cleanEra = era?.trim()?.takeIf { it.isNotEmpty() }

        return blocks.mapIndexedNotNull { idx, block ->
            val rawLines = block.split('\n')
            val firstIdx = rawLines.indexOfFirst { it.isNotBlank() }
            if (firstIdx < 0) return@mapIndexedNotNull null
            val title = rawLines[firstIdx].trim().removePrefix("#").trim().take(200)
            var cursor = firstIdx + 1
            var author = fallbackAuthor
            if (cursor < rawLines.size) {
                val candidate = rawLines[cursor].trim()
                val stripped = when {
                    candidate.startsWith("作者：") -> candidate.removePrefix("作者：").trim()
                    candidate.startsWith("作者:") -> candidate.removePrefix("作者:").trim()
                    candidate.startsWith("Author:", ignoreCase = true) -> candidate.substring(7).trim()
                    else -> null
                }
                if (!stripped.isNullOrEmpty()) {
                    author = stripped.take(120)
                    cursor++
                }
            }
            while (cursor < rawLines.size && rawLines[cursor].isBlank()) cursor++
            val bodyLines = rawLines.drop(cursor).dropLastWhile { it.isBlank() }
            val lines = if (bodyLines.any { it.isNotBlank() }) bodyLines else listOf(title)
            PackPoem(
                canonicalKey = "$keyPrefix:${idx + 1}",
                lang = lang,
                title = title.ifBlank { "Untitled ${idx + 1}" },
                author = author,
                lines = lines,
                era = cleanEra,
            )
        }
    }

    fun slugPackId(name: String, suffix: String): String {
        val cleaned = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(28)
            .ifEmpty { "private" }
        val safeSuffix = suffix.lowercase().replace(Regex("[^a-z0-9]"), "").take(12).ifEmpty { "1" }
        return "local.verse.$cleaned-$safeSuffix"
    }

    private fun <T> encodeJsonLines(items: List<T>, encode: (T) -> String): ByteArray {
        val out = ByteArrayOutputStream()
        for (item in items) {
            out.write(encode(item).encodeToByteArray())
            out.write('\n'.code)
        }
        return out.toByteArray()
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name).apply { time = FIXED_TIMESTAMP }
        zip.putNextEntry(entry)
        zip.write(data)
        zip.closeEntry()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xff
            out.append("0123456789abcdef"[v ushr 4])
            out.append("0123456789abcdef"[v and 0x0f])
        }
        return out.toString()
    }
}
