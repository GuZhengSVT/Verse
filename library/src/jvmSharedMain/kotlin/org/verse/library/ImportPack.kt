package org.verse.library

import java.io.File
import java.io.InputStream
import org.verse.library.pack.PackReader

/**
 * The caller owns the stream. Pass a private cache directory as sandbox.
 * Re-open the stream and pass the exact [ReplacementRequired.replacement]
 * after confirmation to replace an installed pack.
 */
suspend fun VerseLibrary.importPack(
    input: InputStream,
    sandbox: File,
    replace: PackReplacement? = null,
    onProgress: (ImportProgress) -> Unit = {},
): InstalledPack = PackReader(sandbox).read(input) { source ->
    install(source, replace, onProgress)
}
