package org.verse.app

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class LocalFont(val name: String, val file: File, val bytes: Long)

class FontRejected(val reason: Int) : Exception()

// Retain a former selection when its external file is imported after an upgrade.
internal fun externalFontName(key: String?) = when (key) {
    "builtin:song" -> "思源宋体 CN.otf"
    "builtin:wenkai" -> "霞鹜文楷轻便版.ttf"
    "builtin:newsreader" -> "Newsreader.ttf"
    "builtin:ebgaramond" -> "EB Garamond.ttf"
    "builtin:literata" -> "Literata.ttf"
    else -> key
}

class FontStore(context: Context) {
    private val app = context.applicationContext
    private val dir = File(app.filesDir, "fonts")
    private val state = MutableStateFlow(scan())
    val fonts: StateFlow<List<LocalFont>> = state.asStateFlow()

    fun file(name: String?): File? = name?.let { n -> state.value.firstOrNull { it.name == n }?.file }

    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val resolver = app.contentResolver
        var display = "font"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { display = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        val ext = display.substringAfterLast('.', "").lowercase()
        if (ext !in setOf("ttf", "otf")) throw FontRejected(R.string.font_bad_type)
        if (size > MAX_BYTES) throw FontRejected(R.string.font_too_large)
        val base = display.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").trim().take(60).ifEmpty { "font" }
        dir.mkdirs()
        val temp = File.createTempFile("import", ".$ext", app.cacheDir)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException()
            input.use { stream ->
                temp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = stream.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw FontRejected(R.string.font_too_large)
                        out.write(buffer, 0, n)
                    }
                }
            }
            // Compare only equal-sized files. Renamed copies also count as duplicates.
            val candidates = fonts.value.filter { it.bytes == temp.length() }
            if (candidates.isNotEmpty()) {
                val digest = temp.digest()
                if (candidates.any { it.file.digest().contentEquals(digest) }) return@withContext false
            }
            // Typeface.Builder returns null for anything the system font stack cannot parse.
            Typeface.Builder(temp).build() ?: throw FontRejected(R.string.font_invalid)
            var target = File(dir, "$base.$ext")
            var i = 2
            while (target.exists()) target = File(dir, "$base $i.$ext").also { i++ }
            if (!temp.renameTo(target)) {
                temp.copyTo(target)
            }
            refresh()
            true
        } finally {
            temp.delete()
        }
    }

    fun delete(name: String) {
        File(dir, name).takeIf { it.parentFile == dir }?.delete()
        refresh()
    }

    private fun File.digest(): ByteArray {
        val hash = java.security.MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                hash.update(buffer, 0, count)
            }
        }
        return hash.digest()
    }

    private fun refresh() {
        state.value = scan()
    }

    private fun scan(): List<LocalFont> =
        dir.listFiles { f -> f.isFile && f.extension.lowercase() in setOf("ttf", "otf") }
            ?.sortedBy { it.name.lowercase() }
            ?.map { LocalFont(it.name, it, it.length()) }
            .orEmpty()

    private companion object {
        const val MAX_BYTES = 40L * 1024 * 1024
    }
}
