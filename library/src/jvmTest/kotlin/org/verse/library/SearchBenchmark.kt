package org.verse.library

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.system.measureNanoTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem

/** Opt-in desktop smoke benchmark. Synthetic fixtures never enter the app or a published pack. */
fun main() = runBlocking {
    val root = Files.createTempDirectory("verse-bench").toFile()
    try {
        val input = File(root, "synthetic.poepack")
        val db = File(root, "verse.db")
        val count = 100_000
        createPack(input, count)
        openVerseLibrary(db).use { library ->
            val elapsed = measureNanoTime {
                input.inputStream().use { check(library.importPack(it, root).poemCount == count) }
            }
            println("JVM, $count poems, ${input.length()} compressed bytes, import ${elapsed / 1_000_000} ms")
            val queries = listOf("月", "明月", "雲影", "夜渡", "wandering", "snow")
            val results = queries.associateWith { mutableListOf<Long>() }
            repeat(23) { run ->
                for ((query, times) in results) {
                    val nanos = measureNanoTime { check(library.poems(query, limit = 40).first().isNotEmpty()) }
                    if (run >= 3) times += nanos
                }
            }
            for ((query, times) in results) {
                times.sort()
                println("$query p50 ${times[9] / 1e6} ms, p95 ${times[18] / 1e6} ms")
            }
        }
        println("Database after close: ${db.length()} bytes")
    } finally {
        root.deleteRecursively()
    }
}

private fun createPack(file: File, count: Int) {
    ZipOutputStream(file.outputStream().buffered()).use { zip ->
        zip.putNextEntry(ZipEntry("poems.jsonl"))
        val hash = MessageDigest.getInstance("SHA-256")
        repeat(count) { i ->
            val poem = if (i % 2 == 0) {
                val title = if (i % 70 == 0) "夜渡" else "归舟"
                val moon = if (i % 8 == 0) "明月" else "月"
                val sky = if (i % 36 == 0) "云影" else "星光"
                PackPoem("zh:$i", "zh-Hans", "$title $i", "诗人 ${i % 143}", listOf(
                    "渡口收起了最后一盏灯。", "纸船掬起$moon，", "沿着$sky，", "漂向第 ${i % 313} 座桥。",
                ))
            } else {
                val weather = if (i % 41 == 0) "snow" else "rain"
                PackPoem("en:$i", "en", "Train $i", "Poet ${i % 173}", listOf(
                    "A moth wandered through", "the paper timetable", "and the $weather", "at platform ${i % 211}.",
                ))
            }
            val line = (Json.encodeToString(poem) + "\n").encodeToByteArray()
            hash.update(line)
            zip.write(line)
        }
        zip.closeEntry()
        val manifest = PackManifest(
            "org.verse.bench", "Test", 1, "1", listOf("zh-Hans", "en"), "Private", "USER-PRIVATE",
            "Local test data", mapOf("poems.jsonl" to hash.digest().toHexString()),
        )
        zip.putNextEntry(ZipEntry("manifest.json"))
        zip.write(Json.encodeToString(manifest).encodeToByteArray())
        zip.closeEntry()
    }
}
