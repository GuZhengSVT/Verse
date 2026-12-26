package org.verse.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.verse.library.pack.InvalidPackException

private const val LIMIT = 64 * 1024 * 1024
private const val CHUNK = 65536
private val magic = "SQLite format 3\u0000".encodeToByteArray()

private fun reject(): Nothing = throw InvalidPackException("Invalid or incomplete SQLite pack")

/** Remove orphaned temp archives left behind if the process was killed mid-import. */
internal fun cleanStaleImportSandbox(cacheDir: File) {
    val dir = File(cacheDir, "import_sandbox")
    if (!dir.isDirectory) return
    dir.listFiles()?.forEach { file ->
        val name = file.name
        if (file.isFile && (name.startsWith("converted-") || name.startsWith("external-") || name.startsWith("verse-"))) {
            file.delete()
        }
    }
}

// Caller runs on Dispatchers.IO. Only the conversion is timed, not the Room transaction.
internal suspend fun Context.withPackStream(input: InputStream, consume: suspend (InputStream) -> Unit) {
    val source = input.buffered()
    source.mark(magic.size)
    val sqlite = magic.all { source.read() == it.toInt() }
    source.reset()
    if (!sqlite) return consume(source)

    val dir = File(cacheDir, "import_sandbox").apply { mkdirs() }
    val archive = File.createTempFile("converted-", ".zip", dir)
    try {
        val staged = File.createTempFile("external-", ".db", dir)
        try {
            staged.outputStream().use { output ->
                val buf = ByteArray(CHUNK)
                var remaining = LIMIT
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = source.read(buf)
                    if (n < 0) break
                    if (n == 0 || n > remaining) reject()
                    output.write(buf, 0, n)
                    remaining -= n
                }
            }
            ParcelFileDescriptor.open(staged, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                if (!staged.delete()) reject()
                withTimeoutOrNull(35_000) { convert(fd, archive) } ?: reject()
            }
        } finally {
            staged.delete()
        }
        archive.inputStream().use { consume(it) }
    } finally {
        archive.delete()
    }
}

private suspend fun Context.convert(source: ParcelFileDescriptor, archive: File) {
    val connected = CompletableDeferred<IBinder>()
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) { connected.complete(service) }
        override fun onServiceDisconnected(name: ComponentName) { connected.completeExceptionally(EOFException()) }
        override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)
        override fun onNullBinding(name: ComponentName) = onServiceDisconnected(name)
    }
    val intent = Intent(this, SqlitePackService::class.java)
    if (!bindService(intent, connection, Context.BIND_AUTO_CREATE)) reject()
    try {
        val binder = connected.await()
        val (read, write) = ParcelFileDescriptor.createPipe()
        read.use {
            write.use {
                val message = Parcel.obtain()
                try {
                    message.writeInterfaceToken(PROTOCOL)
                    message.writeFileDescriptor(source.fileDescriptor)
                    message.writeFileDescriptor(write.fileDescriptor)
                    if (!binder.transact(IBinder.FIRST_CALL_TRANSACTION, message, null, IBinder.FLAG_ONEWAY)) reject()
                } finally {
                    message.recycle()
                }
            }
            // Treat the isolated reader as untrusted. No paths, SQL, ZIP headers or
            // allocation sizes from it are passed on to the installed library.
            val ctx = currentCoroutineContext()
            val poll = StructPollfd().apply {
                fd = read.fileDescriptor
                events = OsConstants.POLLIN.toShort()
            }
            val pipe = object : InputStream() {
                override fun read(): Int {
                    val one = ByteArray(1)
                    return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 255
                }
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    if (length == 0) return 0
                    while (true) {
                        ctx.ensureActive()
                        if (Os.poll(arrayOf(poll), 150) == 0) continue
                        val n = Os.read(poll.fd, bytes, offset, length)
                        return if (n == 0) -1 else n
                    }
                }
            }
            try {
                DataInputStream(pipe.buffered(CHUNK)).use { frames ->
                    ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                        zip.setLevel(0)
                        unpack(frames, zip)
                    }
                }
            } catch (_: EOFException) {
                reject()
            }
        }
    } finally {
        unbindService(connection)
    }
}

private fun unpack(frames: DataInputStream, zip: ZipOutputStream) {
    val names = listOf("manifest.json", "poems.jsonl", "translations.jsonl")
    val buf = ByteArray(CHUNK)
    var remaining = LIMIT
    var current = 0
    var previous = 0
    while (true) {
        val header = frames.readInt()
        if (header == 0) {
            if (current < 2 || frames.read() != -1) reject()
            zip.closeEntry()
            return
        }
        val type = header ushr 24
        val size = header and 0xffffff
        if (type !in 1..3 || size !in 1..CHUNK || size > remaining) reject()
        if (type == current + 1) {
            zip.putNextEntry(ZipEntry(names[type - 1]))
            current = type
        } else if (type != current || type == 1 || previous != CHUNK) reject()
        frames.readFully(buf, 0, size)
        zip.write(buf, 0, size)
        remaining -= size
        previous = size
    }
}
