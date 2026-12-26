package org.verse.library.pack

/** Readable only during the reader's scoped callback. Poems precede translations. */
interface PackSource {
    val manifest: PackManifest
    suspend fun readPoems(consume: suspend (PackPoem) -> Unit)
    suspend fun readTranslations(consume: suspend (PackTranslation) -> Unit)
}

class InvalidPackException(message: String, cause: Throwable? = null) : Exception(message, cause)
