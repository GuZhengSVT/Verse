package org.verse.library

import android.content.Context
import androidx.room3.Room
import org.verse.library.db.VerseDatabase
import org.verse.library.db.VerseConstructor
import org.verse.library.db.buildVerseDatabase

fun openVerseLibrary(context: Context): VerseLibrary {
    val db = Room.databaseBuilder<VerseDatabase>(context.applicationContext, "verse_library.db", factory = VerseConstructor::initialize)
    return VerseLibrary(db.buildVerseDatabase())
}
