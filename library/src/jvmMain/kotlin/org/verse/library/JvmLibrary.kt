package org.verse.library

import androidx.room3.Room
import org.verse.library.db.VerseDatabase
import org.verse.library.db.VerseConstructor
import org.verse.library.db.buildVerseDatabase
import java.io.File

fun openVerseLibrary(file: File): VerseLibrary =
    VerseLibrary(Room.databaseBuilder<VerseDatabase>(file.absolutePath, factory = VerseConstructor::initialize).buildVerseDatabase())
