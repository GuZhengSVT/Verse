package org.verse.app

import android.app.Instrumentation
import android.content.*
import android.os.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.verse.library.*
import org.verse.library.pack.InvalidPackException

class SqliteDeviceRun : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { start() }
    override fun onStart() {
        val report = Bundle()
        try {
            startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            runBlocking(Dispatchers.IO) { verify() }
            report.putString("result", "PASS")
            finish(-1, report)
        } catch (t: Throwable) {
            report.putString("failure", t.stackTraceToString().take(4000))
            finish(0, report)
        }
    }

    private fun log(msg: String) = sendStatus(1, Bundle().apply { putString("step", msg) })

    private suspend fun verify() {
        val app = targetContext.applicationContext as VerseApplication
        check(app.packageName == "org.verse.app.sandbox")
        val library = app.library
        val dir = File(app.cacheDir, "import_sandbox")
        var progress = 0
        suspend fun load(file: String, replacement: PackReplacement? = null, cancel: Boolean = false) {
            progress = 0
            val job = currentCoroutineContext().job
            log("load $file ${replacement != null}")
            File(app.filesDir, "$file.sqlite").inputStream().use { input ->
                app.withPackStream(input) { zip ->
                    library.importPack(zip, dir, replacement) {
                        progress = it.poems
                        log("progress $progress")
                        if (cancel && progress > 0) job.cancel()
                    }
                }
            }
        }
        for (lang in listOf("zh", "en")) {
            if (library.packs().first().none { it.manifest.packId == "org.verse.$lang-core-classics" }) {
                log("import $lang")
                load(lang)
            }
        }
        val packs = library.packs().first()
        check(packs.map { it.poemCount }.sorted() == listOf(1357, 2982))
        val rows = library.poems(limit = 5000).first()
        check(rows.size == packs.sumOf { it.poemCount })
        val zh = library.poems("明月", limit = 5000).first()
        val en = library.poems("love", limit = 5000).first()
        check(zh.isNotEmpty() && en.isNotEmpty())
        val first = zh.first()
        check(library.addFavorite(first.id))
        val favorites = library.favorites().first()
        log("poems=${rows.size} 明月=${zh.size} love=${en.size}")
        suspend fun unchanged() {
            check(dir.listFiles()?.isEmpty() == true)
            check(library.packs().first() == packs)
            check(library.poems(limit = 5000).first() == rows.map { it.copy(favorite = it.canonicalKey in favorites.map { f -> f.canonicalKey }) })
            check(library.favorites().first() == favorites)
            check(library.poems("明月", limit = 5000).first().map { it.id } == zh.map { it.id })
            check(library.poems("love", limit = 5000).first().map { it.id } == en.map { it.id })
        }
        for (file in listOf("broken", "schema", "digest", "short")) {
            try { load(file); error("accepted $file") }
            catch (_: InvalidPackException) { check(progress == 0) }
            unchanged()
            log("$file rejected and unchanged")
        }
        for (file in listOf("late","zh")) {
            val approval = try { load(file); error("missing confirmation") }
                catch (e: ReplacementRequired) { e.replacement }
            try {
                supervisorScope {
                    withTimeout(15000) { async { load(file, approval, file == "zh") }.await() }
                }
                error("unexpected commit")
            } catch (e: TimeoutCancellationException) { error("rollback timed out") }
            catch (e: InvalidPackException) { check(file == "late" && progress >= 1000) }
            catch (e: CancellationException) { check(file == "zh" && progress > 0) }
            unchanged()
            log("$file rollback after $progress records")
        }
    
        stallReader(app)
        unchanged()
        try { load("en"); error("failed to restart") } catch (_: ReplacementRequired) { }
        unchanged()
        log("rebind after isolated process death OK")
    }

    // Stop draining the output. Only the isolated service should die at its deadline.
    private suspend fun stallReader(app: Context) {
        val ready = CompletableDeferred<IBinder>()
        val death = CompletableDeferred<Unit>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) { ready.complete(service) }
            override fun onServiceDisconnected(name: ComponentName) {}
        }
        check(app.bindService(Intent(app, SqlitePackService::class.java), connection, Context.BIND_AUTO_CREATE))
        try {
            val service = withTimeout(5000) { ready.await() }
            service.linkToDeath({ death.complete(Unit) }, 0)
            val (read, write) = ParcelFileDescriptor.createPipe()
            read.use {
                write.use {
                    ParcelFileDescriptor.open(File(app.filesDir,"zh.sqlite"),ParcelFileDescriptor.MODE_READ_ONLY).use { input ->
                        val data = Parcel.obtain()
                        try {
                            data.writeInterfaceToken(PROTOCOL)
                            data.writeFileDescriptor(input.fileDescriptor)
                            data.writeFileDescriptor(write.fileDescriptor)
                            check(service.transact(IBinder.FIRST_CALL_TRANSACTION, data, null, IBinder.FLAG_ONEWAY))
                        } finally { data.recycle() }
                    }
                }
                log("waiting for isolated reader watchdog")
                val start = SystemClock.elapsedRealtime()
                withTimeout(40000) { death.await() }
                val elapsed = SystemClock.elapsedRealtime() - start
                check(elapsed >= 29000)
                log("isolated process exited after $elapsed ms")
            }
        } finally { app.unbindService(connection) }
    }
}
