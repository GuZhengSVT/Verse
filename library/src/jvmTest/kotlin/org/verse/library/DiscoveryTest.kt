package org.verse.library

import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem
import org.verse.library.pack.PackSource
import org.verse.library.pack.PackTranslation

class DiscoveryTest {
    private val folder = Files.createTempDirectory("verse-discovery").toFile()
    private val db = File(folder, "library.db")
    private var library = openVerseLibrary(db)
    private val day = LocalDate.of(2026, 12, 23)
    private val salt = "salt".encodeToByteArray()
    private val first = "org.verse.a"
    private val second = "org.verse.b"
    private val plain = PackPoem("a", "en", "Lake", "Poet", listOf("water"))
    private val snowy = plain.copy(canonicalKey = "b", title = "Snow", themes = listOf("snow"))

    @AfterTest
    fun clean() {
        library.close()
        assertTrue(folder.deleteRecursively())
    }

    @Test
    fun dailyIsStableAcrossRestartsAndReversedInstallationAndRecordOrder() = runBlocking {
        add(second, listOf(plain, snowy))
        add(first, listOf(snowy, plain))
        val scope = setOf(second, first)
        val pick = assertNotNull(library.dailyPoem(day, salt, scope))
        assertEquals("b", pick.canonicalKey)
        assertEquals(first, pick.packId)
        library.close()
        library = openVerseLibrary(db)
        assertEquals(pick, library.dailyPoem(day, salt, scope))
        library.uninstall(first)
        library.uninstall(second)
        add(first, listOf(plain, snowy))
        add(second, listOf(snowy, plain))
        val after = assertNotNull(library.dailyPoem(day, salt, scope.reversed().toSet()))
        assertNotEquals(pick.id, after.id)
        assertEquals(pick.copy(id = after.id), after)
    }

    @Test
    fun dateSaltAndSeasonalWeightDetermineThePick() = runBlocking {
        val reader = "reader".encodeToByteArray()
        val scope = setOf(first)
        add(first, listOf(plain, snowy))
        // Fixed test vectors. The second variate on Dec 23 with 'salt' is between 1/2 and 2/3.
        assertEquals("b", library.dailyPoem(day, salt, scope)?.canonicalKey)
        assertEquals("a", library.dailyPoem(day, reader, scope)?.canonicalKey)
        assertEquals("b", library.dailyPoem(day.plusDays(1), reader, scope)?.canonicalKey)
        library.uninstall(first)
        add(first, listOf(plain, snowy.copy(themes = listOf("Summer"))))
        assertEquals("a", library.dailyPoem(day, salt, scope)?.canonicalKey)
        assertTrue(dailyWeight(80.0, 14, false) > dailyWeight(50.0, 14, false))
        assertTrue(dailyWeight(50.0, 14, false) > dailyWeight(50.0, 15, false))
        assertTrue(dailyWeight(50.0, 28, false) > dailyWeight(50.0, 29, false))
        assertTrue(dailyWeight(0.0, 100, false) > 0)
    }

    @Test
    fun emptyDisabledAndUnselectedPacksAreExcluded() = runBlocking {
        val scope = setOf(first)
        assertNull(library.dailyPoem(day, salt, scope))
        assertFailsWith<IllegalArgumentException> { library.dailyPoem(day, byteArrayOf(), scope) }
        add(first, listOf(plain))
        add(second, listOf(snowy))
        assertNull(library.dailyPoem(day, salt, emptySet()))
        assertNull(library.randomDeck(packIds = emptySet()).draw())
        assertNull(library.dailyPoem(day, salt, scope, LibraryFilter(packId = second)))
        assertEquals(first, library.randomDeck(packIds = scope).draw()?.packId)
        library.setEnabled(first, false)
        assertNull(library.dailyPoem(day, salt, scope))
        assertNull(library.randomDeck(packIds = scope).draw())
        assertEquals(second, library.dailyPoem(day, salt, scope + second)?.packId)
    }

    @Test
    fun bothAlgorithmsUseTheLibraryFiltersAndLiveFavoriteState() = runBlocking {
        val short = snowy.copy(era = "Modern", form = "Lyric", anthologies = listOf("Winter"))
        val long = short.copy(canonicalKey = "long", lines = List(15) { "line" })
        add(first, listOf(plain, long, short))
        val scope = setOf(first)
        val filter = LibraryFilter(
            lang = "en", era = "Modern", form = "Lyric", theme = "snow", anthology = "Winter",
            maxLines = 14, author = "Poet", favoritesOnly = true,
        )
        val deck = library.randomDeck(filter, scope)
        assertNull(deck.draw())
        val id = library.poems(filter = filter.copy(favoritesOnly = false)).first().single().id
        library.addFavorite(id)
        val daily = assertNotNull(library.dailyPoem(day, salt, scope, filter))
        assertEquals(daily, deck.draw())
        assertEquals(id, deck.draw()?.id)
        assertNull(deck.back())
        library.removeFavorite("b")
        assertNull(deck.draw())
        assertNull(library.dailyPoem(day, salt, scope, filter))
        assertNull(library.randomDeck(LibraryFilter(theme = "' OR 1=1 --")).draw())
    }

    @Test
    fun drawWithoutReplacementAndRetainExactlyFiftyPreviousCards() = runBlocking {
        val poems = List(141) { plain.copy(canonicalKey = "poem-$it") }
        add(first, poems)
        add(second, poems.take(4))
        val deck = library.randomDeck(random = Random(42))
        val round = List(poems.size) { assertNotNull(deck.draw()) }
        assertEquals(poems.size, round.distinctBy { it.canonicalKey }.size)
        assertTrue(round.all { it.packId == first })
        val replay = library.randomDeck(random = Random(42))
        assertEquals(round, List(poems.size) { replay.draw() })
        assertNotEquals(round.last().canonicalKey, deck.draw()?.canonicalKey)
        assertEquals(round.takeLast(50).reversed(), List(50) { deck.back() })
        assertNull(deck.back())
    }

    @Test
    fun disabledHistoryAndUninstalledCandidatesCannotReappear() = runBlocking {
        add(first, listOf(plain))
        add(second, listOf(snowy))
        val deck = library.randomDeck(random = Random(7))
        val one = assertNotNull(deck.draw())
        val two = assertNotNull(deck.draw())
        library.setEnabled(one.packId, false)
        assertNull(deck.back())
        assertEquals(two, deck.draw())
        library.uninstall(two.packId)
        assertNull(deck.draw())
        library.setEnabled(one.packId, true)
        assertEquals(one, deck.draw())
    }

    @Test
    fun simultaneousRequestsDrawDifferentCardsFromTheSameRound() = runBlocking {
        add(first, List(40) { plain.copy(canonicalKey = "poem-$it") })
        val deck = library.randomDeck(random = Random(1))
        val cards = List(40) { async(Dispatchers.Default) { assertNotNull(deck.draw()) } }.awaitAll()
        assertEquals(40, cards.distinctBy { it.id }.size)
    }

    private suspend fun add(packId: String, poems: List<PackPoem>) {
        library.install(object : PackSource {
            override val manifest = PackManifest(
                packId, packId, 1, "1", listOf("en"), "Private", "USER-PRIVATE", "Test", emptyMap(),
            )

            override suspend fun readPoems(consume: suspend (PackPoem) -> Unit) {
                for (poem in poems) consume(poem)
            }

            override suspend fun readTranslations(consume: suspend (PackTranslation) -> Unit) = Unit
        }, null) {}
    }
}
