package org.verse.library.pack

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class PackReaderTest {
    private val sandbox = Files.createTempDirectory("pack-test-").toFile()
    private val reader = PackReader(sandbox)
    private val poem = PackPoem("zh:test", "zh-Hant", "有光", "甲", listOf("  月光", "", "歸去"))
    private val translation = PackTranslation(poem.canonicalKey, "en", "preset:test", "A", listOf("  Moonlight"))

    @AfterTest
    fun clean() {
        assertTrue(sandbox.delete(), "Unexpected files in sandbox: ${sandbox.list()?.toList()}")
    }

    @Test
    fun readsInAnyZipOrderWithExactBytesAndPreservesLineStructure() = runBlocking {
        val second = poem.copy(canonicalKey = "𠮷".repeat(256), title = "The \"literal\": \u005c\u005c", qualityScore = 0.25)
        val data = Json.encodeToString(poem) + "\r\n" + Json.encodeToString(second)
        val input = object : ByteArrayInputStream(archive(data.encodeToByteArray(), Json.encodeToString(translation) + "\n")) {
            var closed = false
            override fun close() { closed = true }
        }
        val poems = mutableListOf<PackPoem>()
        val translated = mutableListOf<PackTranslation>()
        val result = reader.read(input) { pack ->
            pack.readPoems { poems.add(it) }
            pack.readTranslations { translated.add(it) }
            pack.manifest.name
        }
        assertEquals("Test", result)
        assertEquals(listOf(poem, second), poems)
        assertEquals(listOf(translation), translated)
        assertFalse(input.closed)
    }

    @Test
    fun rejectsBadHeadersDirectoriesAndNonWhitelistedFilesBeforeConsumption() = runBlocking {
        val valid = archive()
        val duplicate = archive(extra = "boems.jsonl").toString(Charsets.ISO_8859_1)
            .replace("boems.jsonl", "poems.jsonl").toByteArray(Charsets.ISO_8859_1)
        for (data in listOf(
            byteArrayOf(), "SQLite format 3\u0000".toByteArray(), valid.copyOf(valid.size - 1),
            valid.clone().also { it[0] = 0 }, archive(extra = "../poems.jsonl"), archive(extra = "poems.sqlite"),
            archive(extra = "/manifest.json"), archive(extra = "folder/"), duplicate,
        )) rejectBeforeCallback(data)
    }

    @Test
    fun requiresEveryDigestAndChecksAllFilesBeforeCallback() = runBlocking {
        rejectBeforeCallback(archive { it.copy(sha256 = emptyMap()) })
        rejectBeforeCallback(archive { it.copy(sha256 = it.sha256 + ("poems.jsonl" to "1".repeat(64))) })
        rejectBeforeCallback(archive { it.copy(sha256 = it.sha256 + ("extra" to "1".repeat(64))) })
        rejectBeforeCallback(archive(translated = Json.encodeToString(translation)) {
            it.copy(sha256 = it.sha256 + ("translations.jsonl" to "0".repeat(64)))
        })
    }

    @Test
    fun rejectsInvalidManifestAndOvercompressedData() = runBlocking {
        rejectBeforeCallback(archive { it.copy(packId = "org.Bad") })
        rejectBeforeCallback(archive { it.copy(packId = "org.-bad") })
        rejectBeforeCallback(archive { it.copy(schemaVersion = 2) })
        rejectBeforeCallback(archive { it.copy(languages = listOf("zh-Hant", "zh-Hant")) })
        rejectBeforeCallback(archive { it.copy(languages = listOf("es_ES")) })
        rejectBeforeCallback(archive { it.copy(attribution = " ") })
        rejectBeforeCallback(archive(ByteArray(256 * 1024) { 32 }))
        rejectBeforeCallback(archive(byteArrayOf()))
    }

    @Test
    fun rejectsInvalidUtf8JsonAndPoemFields() = runBlocking {
        val valid = Json.encodeToString(poem)
        val invalid = listOf(
            poem.copy(canonicalKey = "x\ty"), poem.copy(canonicalKey = "𠮷".repeat(257)), poem.copy(lang = "en"),
            poem.copy(title = " "), poem.copy(author = "a\u0000"), poem.copy(lines = listOf("one\ntwo")),
            poem.copy(lines = listOf(" ", "")), poem.copy(themes = listOf("A", "A")), poem.copy(qualityScore = 101.0),
        ).map { Json.encodeToString(it) } + listOf(
            "\n$valid", "$valid\n\n", "{}", "$valid trailing", "\uFEFF$valid", valid.replace("有光", "\\ud800"),
            """{"tit\u006ce":"again",${valid.drop(1)}""", """{"x":1,${valid.drop(1)}""",
            """{"quality_score":"1",${valid.drop(1)}""", """{"quality_score":01,${valid.drop(1)}""",
        )
        for (row in invalid) rejectRecord(archive(row.toByteArray()))
        rejectRecord(archive(valid.toByteArray() + byteArrayOf(0xff.toByte())))
    }

    @Test
    fun rejectsNonPresetAndInvalidTranslations() = runBlocking {
        for (row in listOf(
            translation.copy(provider = "azure"), translation.copy(provider = "preset:"),
            translation.copy(translatorCredit = ""), translation.copy(targetLang = "es-"),
            translation.copy(translatedLines = emptyList()),
        )) rejectRecord(archive(translated = Json.encodeToString(row)))
    }

    @Test
    fun limitsActualInflatedBytesEvenWhenDirectoryClaimsSmallerEntries() = runBlocking {
        val data = archive()
        val central = data.toString(Charsets.ISO_8859_1).indexOf("PK\u0001\u0002")
        check(central > 0)
        data.fill(0, central + 24, central + 28)
        data[central + 24] = 1
        rejectBeforeCallback(data)
    }

    @Test
    fun limitsRowsByUtf8BytesBeforeDecoding() = runBlocking {
        val raw = Json.encodeToString(poem).toByteArray()
        val full = raw + ByteArray(1024 * 1024 - raw.size) { 32 }
        reader.read(archive(full + "\r\n".toByteArray(), compress = false).inputStream()) { pack ->
            pack.readPoems { assertEquals(poem, it) }
            pack.readTranslations { error("No translations expected") }
        }
        for (suffix in listOf(" ", " \n", " \r\n")) {
            rejectRecord(archive(full + suffix.toByteArray(), compress = false))
        }
    }

    @Test
    fun preservesCallbackFailureAndCancelsBetweenRows() = runBlocking {
        val exception = IOException("consumer")
        val thrown = assertFailsWith<IOException> {
            reader.read(archive().inputStream()) { it.readPoems { throw exception } }
        }
        assertEquals(exception.message, thrown.message)
        val two = (Json.encodeToString(poem) + "\n").repeat(2)
        var count = 0
        val job = launch {
            reader.read(archive(two.toByteArray()).inputStream()) { pack ->
                pack.readPoems {
                    count++
                    cancel()
                }
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, count)
    }

    private suspend fun rejectBeforeCallback(data: ByteArray) {
        assertFailsWith<InvalidPackException> {
            reader.read(data.inputStream()) { error("Block entered before validation") }
        }
    }

    private suspend fun rejectRecord(data: ByteArray) {
        assertFailsWith<InvalidPackException> {
            reader.read(data.inputStream()) { pack ->
                pack.readPoems { }
                pack.readTranslations { }
            }
        }
    }

    private fun archive(
        poems: ByteArray = Json.encodeToString(poem).toByteArray(),
        translated: String? = null,
        extra: String? = null,
        compress: Boolean = true,
        transform: (PackManifest) -> PackManifest = { it },
    ): ByteArray {
        val files = mutableMapOf("poems.jsonl" to poems)
        translated?.let { files["translations.jsonl"] = it.toByteArray() }
        val manifest = PackManifest(
            "org.verse.demo", "Test", 1, "1.0", listOf("zh-Hant"), "Private", "USER-PRIVATE", "A",
            files.mapValues { MessageDigest.getInstance("SHA-256").digest(it.value).toHexString() },
        )
        files["manifest.json"] = Json.encodeToString(transform(manifest)).toByteArray()
        extra?.let { files[it] = "extra".toByteArray() }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in files) {
                val entry = ZipEntry(name)
                if (!compress) {
                    entry.method = ZipEntry.STORED
                    entry.size = content.size.toLong()
                    entry.crc = CRC32().apply { update(content) }.value
                }
                zip.putNextEntry(entry)
                zip.write(content)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
