package org.verse.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.verse.library.PersonalAssetSync
import org.verse.library.PersonalSnapshot

/** Apply the same UTF-8 byte budget to imported, exported and remote snapshots. */
internal object SnapshotIo {
    private const val LIMIT = 16 * 1024 * 1024

    fun read(input: InputStream): PersonalSnapshot {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(count > 0 && count <= LIMIT - out.size()) { "Invalid or oversized snapshot" }
            out.write(buffer, 0, count)
        }
        return PersonalAssetSync.decode(out.toByteArray().decodeToString(throwOnInvalidSequence = true))
    }

    fun encode(snapshot: PersonalSnapshot): ByteArray =
        PersonalAssetSync.encode(snapshot).encodeToByteArray().also {
            require(it.size <= LIMIT) { "Snapshot exceeds 16 MiB" }
        }
}
