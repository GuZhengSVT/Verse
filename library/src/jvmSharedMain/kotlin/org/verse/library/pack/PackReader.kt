package org.verse.library.pack

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val MANIFEST = "manifest.json"
private const val POEMS = "poems.jsonl"
private const val TRANSLATIONS = "translations.jsonl"
private const val MIB = 1024 * 1024
private const val MAX_ARCHIVE = 128L * MIB
private const val MAX_EXPANDED = 512L * MIB
private const val MAX_RATIO = 200
private const val MAX_RECORDS = 500_000
private const val MAX_MANIFEST = 64 * 1024
internal const val MAX_ROW_BYTES = MIB

/** [sandbox] must be private to the app. No entry is ever extracted to a path. */
class PackReader(private val sandbox: File) {
    /**
     * The caller owns [input]. Checksums are verified before [block]. Decode and
     * consume both streams inside one transaction so a late invalid row rolls back.
     */
    suspend fun <T> read(input: InputStream, block: suspend (PackSource) -> T): T = withContext(Dispatchers.IO) {
        Files.createDirectories(sandbox.toPath())
        val file = File.createTempFile("verse-", ".zip", sandbox)
        Closeable { Files.deleteIfExists(file.toPath()) }.use {
            file.outputStream().use { output ->
                input.forChunks(MAX_ARCHIVE) { bytes, length -> output.write(bytes, 0, length) }
            }
            val payloadSize = parsePack("ZIP") { checkDirectory(file) }
            parsePack("ZIP") { ZipFile(file) }.use { zip ->
                val source = parsePack("ZIP") { validate(zip, payloadSize) }
                currentCoroutineContext().ensureActive()
                block(source)
            }
        }
    }
}

// ZipFile allocates the central directory before callers can check entry count.
// Bound this metadata up front. Schema 1 fits in classic ZIP without ZIP64.
private fun checkDirectory(file: File) = RandomAccessFile(file, "r").use { archive ->
    require(archive.readInt() == 0x504b0304)
    val tail = ByteArray(minOf(archive.length(), 20L + 22 + 65535).toInt())
    archive.seek(archive.length() - tail.size)
    archive.readFully(tail)
    val bytes = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
    val end = (tail.size - 22 downTo 0).firstOrNull { i ->
        bytes.getInt(i) == 0x06054b50 && i + 22 + (bytes.getShort(i + 20).toInt() and 0xffff) == tail.size
    } ?: throw InvalidPackException("Missing ZIP directory")
    require(end < 20 || bytes.getInt(end - 20) != 0x07064b50) // no ZIP64 locator
    require(bytes.getInt(end + 4) == 0) // single disk
    val entries = bytes.getShort(end + 10).toInt()
    require(entries in 2..3 && bytes.getShort(end + 8).toInt() == entries)
    val size = bytes.getInt(end + 12)
    val start = bytes.getInt(end + 16)
    require(size in 1..MIB && start > 0 && start.toLong() + size == archive.length() - tail.size + end)
    start.toLong()
}

private suspend fun validate(zip: ZipFile, payloadSize: Long): PackSource {
    val entries = mutableMapOf<String, ZipEntry>()
    var compressed = 0L
    var expanded = 0L
    for (entry in zip.entries()) {
        require(entry.name == MANIFEST || entry.name == POEMS || entry.name == TRANSLATIONS)
        require(entries.put(entry.name, entry) == null)
        require(entry.size in 1..MAX_EXPANDED && entry.compressedSize in 1..MAX_ARCHIVE)
        require(entry.method == ZipEntry.STORED || entry.method == ZipEntry.DEFLATED)
        require(entry.size <= entry.compressedSize * MAX_RATIO)
        compressed += entry.compressedSize + 30 + entry.name.length // minimum local header and data
        expanded += entry.size
        require(compressed <= payloadSize && expanded <= MAX_EXPANDED)
    }
    val header = entries.remove(MANIFEST) ?: throw InvalidPackException("Missing manifest")
    require(header.size <= MAX_MANIFEST && POEMS in entries)
    val bytes = ByteArrayOutputStream()
    zip.checkedRead(header) { buffer, count -> bytes.write(buffer, 0, count) }
    val manifest = decodeRecord<PackManifest>(bytes.toByteArray(), bytes.size(), MANIFEST)
    manifest.validate()
    require(manifest.sha256.keys == entries.keys)
    for ((name, entry) in entries) {
        val hash = MessageDigest.getInstance("SHA-256")
        zip.checkedRead(entry) { buffer, count -> hash.update(buffer, 0, count) }
        if (hash.digest().toHexString() != manifest.sha256[name]) {
            throw InvalidPackException("SHA-256 mismatch in $name")
        }
    }
    return ZipSource(zip, manifest)
}

private suspend inline fun ZipFile.checkedRead(entry: ZipEntry, consume: (ByteArray, Int) -> Unit) {
    val crc = CRC32()
    val size = getInputStream(entry).use { stream ->
        stream.forChunks(entry.size) { buffer, count ->
            crc.update(buffer, 0, count)
            consume(buffer, count)
        }
    }
    require(size == entry.size && crc.value == entry.crc)
}

private suspend inline fun InputStream.forChunks(limit: Long, consume: (ByteArray, Int) -> Unit): Long {
    val buffer = ByteArray(32 * 1024)
    var size = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = read(buffer)
        if (n < 0) return size
        if (n == 0) throw IOException("Input stream made no progress")
        size += n
        if (size > limit) throw InvalidPackException("Size limit exceeded")
        consume(buffer, n)
    }
}

private class ZipSource(private val zip: ZipFile, override val manifest: PackManifest) : PackSource {
    override suspend fun readPoems(consume: suspend (PackPoem) -> Unit) {
        records(zip.getEntry(POEMS), { it.validate(manifest.languages) }, consume)
    }

    override suspend fun readTranslations(consume: suspend (PackTranslation) -> Unit) {
        val entry = zip.getEntry(TRANSLATIONS) ?: return
        records(entry, { it.validate() }, consume)
    }

    private suspend inline fun <reified T> records(
        entry: ZipEntry,
        validate: (T) -> Unit,
        consume: suspend (T) -> Unit,
    ) {
        var number = 0
        zip.getInputStream(entry).use { stream ->
            stream.forEachLine(entry.size) { bytes, length ->
                currentCoroutineContext().ensureActive()
                if (++number > MAX_RECORDS) throw InvalidPackException("Too many records in ${entry.name}")
                val label = "${entry.name}:$number"
                val row = decodeRecord<T>(bytes, length, label)
                parsePack(label) { validate(row) }
                consume(row)
            }
        }
    }
}

// BufferedReader.readLine() can allocate the entire entry before a length check.
private suspend inline fun InputStream.forEachLine(limit: Long, consume: (ByteArray, Int) -> Unit) {
    val row = ByteArray(MAX_ROW_BYTES + 1) // allow CR before LF
    var length = 0
    forChunks(limit) { bytes, count ->
        var start = 0
        for (i in 0..count) {
            if (i < count && bytes[i] != 10.toByte()) continue
            if (length + i - start > row.size) throw InvalidPackException("JSONL row too long")
            bytes.copyInto(row, length, start, i)
            length += i - start
            if (i < count) {
                if (length > 0 && row[length - 1] == 13.toByte()) length--
                consume(row, length)
                length = 0
            }
            start = i + 1
        }
    }
    if (length > 0) consume(row, length)
}

// Keep consumer failures (notably cancellation and database errors) outside this boundary.
internal inline fun <T> parsePack(label: String, parse: () -> T): T = try {
    parse()
} catch (e: IOException) {
    throw InvalidPackException("Unreadable $label", e)
} catch (e: IllegalArgumentException) {
    throw InvalidPackException("Invalid $label", e)
}
