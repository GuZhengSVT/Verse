package org.verse.library

import java.io.File
import kotlinx.coroutines.runBlocking

/** Keep the local editorial library separate from all generated build and test output. */
fun main(args: Array<String>) = runBlocking {
    require(args.size >= 2) { "Expected a local database path and at least one .poepack" }
    val path = File(args.first()).absoluteFile
    val sandbox = path.resolveSibling("import_sandbox")
    path.parentFile.mkdirs()
    openVerseLibrary(path).use { library ->
        for (input in args.drop(1).map(::File)) {
            try {
                var translations = 0
                val installed = input.inputStream().use { stream ->
                    library.importPack(stream, sandbox) { translations = it.translations }
                }
                println("Installed ${installed.manifest.packId} · ${installed.poemCount} poems · $translations translations")
            } catch (existing: ReplacementRequired) {
                val change = existing.replacement
                if (change.previous.manifest != change.incoming) {
                    error("Refusing to overwrite ${change.incoming.packId} in $path. Choose another local database.")
                }
                println("Already installed ${change.incoming.packId} · ${change.previous.poemCount} poems")
            }
        }
    }
    println(path)
}
