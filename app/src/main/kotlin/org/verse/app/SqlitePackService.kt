package org.verse.app

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal const val PROTOCOL = "org.verse.sqlite.v1"

/** No path, user database, network configuration or callback is supplied to this process. */
class SqlitePackService : Service() {
    private external fun extract(input: Int, output: Int)
    private val busy = AtomicBoolean()

    private val reader = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(PROTOCOL)
            if (getCallingUid() == Process.myUid() || !busy.compareAndSet(false, true)) return false
            try {
                val input = data.readFileDescriptor() ?: return false
                input.use {
                    val output = data.readFileDescriptor() ?: return false
                    output.use {
                        // Bound time outside SQLite's instruction counter too. Only this
                        // isolated process can reach the watchdog.
                        val watchdog = thread(isDaemon = true) {
                            try {
                                Thread.sleep(30_000)
                                Process.killProcess(Process.myPid())
                            } catch (_: InterruptedException) { }
                        }
                        try {
                            System.loadLibrary("verse_extract")
                            extract(input.fd, output.fd)
                        } finally {
                            watchdog.interrupt()
                        }
                    }
                }
                return true
            } finally {
                busy.set(false)
            }
        }
    }
    override fun onBind(intent: Intent): IBinder = reader
}
