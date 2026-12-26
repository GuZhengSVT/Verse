package org.verse.library

import androidx.room3.PooledConnection
import androidx.room3.withReadTransaction
import androidx.sqlite.SQLiteStatement
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Random
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** Generate once per profile and persist locally. Readers and widgets should reuse the same salt. */
fun newDailySalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

/** Deterministic for the same local date, salt, and eligible content regardless of installation order. */
suspend fun VerseLibrary.dailyPoem(
    date: LocalDate,
    userSalt: ByteArray,
    packIds: Set<String>,
    filter: LibraryFilter = LibraryFilter(),
): PoemSummary? {
    require(userSalt.isNotEmpty()) { "A persistent local salt is required" }
    val selected = packIds.toSet()
    if (selected.isEmpty()) return null
    val hash = MessageDigest.getInstance("SHA-256")
    hash.update(date.toString().encodeToByteArray())
    val random = Random(ByteBuffer.wrap(hash.digest(userSalt)).long)
    return database.withReadTransaction {
        // Weighted reservoir sampling needs only the current winner and the running weight.
        var total = 0.0
        var winner: Long? = null
        forCandidates(filter, selected, seasonalThemes(date.monthValue)) { row ->
            val weight = dailyWeight(row.getDouble(2), row.getLong(3), row.getLong(4) != 0L)
            total += weight
            if (random.nextDouble() * total < weight) winner = row.getLong(0)
        }
        winner?.let { card(it, filter) }
    }
}

internal fun dailyWeight(quality: Double, lines: Long, seasonal: Boolean): Double {
    val lengthFactor = when {
        lines <= 14 -> 2.0
        lines <= 28 -> 1.5
        else -> 1.0
    }
    return (50 + quality) * lengthFactor * (if (seasonal) 2 else 1)
}

private fun seasonalThemes(month: Int): List<String> = when (month) {
    in 3..5 -> listOf("春", "春天", "春季", "春景", "春风", "春風", "春雨", "桃花", "清明", "Spring")
    in 6..8 -> listOf("夏", "夏天", "夏季", "夏日", "夏夜", "荷花", "蝉", "蟬", "Summer")
    in 9..11 -> listOf("秋", "秋天", "秋季", "秋思", "秋月", "中秋", "Autumn", "Fall", "Harvest")
    else -> listOf("冬", "冬天", "冬季", "冬夜", "冬日", "雪", "冬雪", "梅", "Winter", "Snow", "Frost") +
        if (month == 12) listOf("Christmas", "圣诞", "聖誕") else emptyList()
}

/** A new filter starts a new deck. Null selects all enabled packs, an empty set selects none. */
fun VerseLibrary.randomDeck(
    filter: LibraryFilter = LibraryFilter(),
    packIds: Set<String>? = null,
    random: Random = Random(),
): PoemDeck = PoemDeck(this, filter, packIds?.toSet(), random)

class PoemDeck internal constructor(
    private val library: VerseLibrary,
    private val filter: LibraryFilter,
    private val packIds: Set<String>?,
    private val random: Random,
) {
    private val mutex = Mutex()
    private val history = ArrayDeque<Long>()
    private var current: PoemSummary? = null
    private var ids = LongArray(0)
    private var remaining = 0

    /** Shuffle without replacement. A missing or newly ineligible id invalidates the snapshot. */
    suspend fun draw(): PoemSummary? = mutex.withLock {
        val next = library.database.withReadTransaction {
            deal() ?: run {
                var size = 0
                forCandidates(filter, packIds) { row ->
                    if (size == ids.size) ids = ids.copyOf(maxOf(128, size * 2))
                    ids[size++] = row.getLong(0)
                }
                remaining = size
                deal()
            }
        }
        if (next != null) {
            current?.takeIf { it.canonicalKey != next.canonicalKey }?.let {
                if (history.size == 50) history.removeFirst()
                history.addLast(it.id)
            }
            current = next
        }
        next
    }

    /** Skip unavailable cards. If there is no previous card the current one is unchanged. */
    suspend fun back(): PoemSummary? = mutex.withLock {
        library.database.withReadTransaction {
            while (history.isNotEmpty()) {
                val previous = library.card(history.last(), filter)
                history.removeLast()
                if (previous != null) {
                    current = previous
                    return@withReadTransaction previous
                }
            }
            null
        }
    }

    private suspend fun deal(): PoemSummary? {
        if (remaining == 0) return null
        var slot = random.nextInt(remaining)
        var card = library.card(ids[slot], filter) ?: return null
        if (remaining > 1 && card.canonicalKey == current?.canonicalKey) {
            // At the boundary between rounds choose uniformly among all other slots.
            slot = (slot + 1 + random.nextInt(remaining - 1)) % remaining
            card = library.card(ids[slot], filter) ?: return null
        }
        ids[slot] = ids[--remaining]
        return card
    }
}

private suspend fun VerseLibrary.card(id: Long, filter: LibraryFilter) =
    database.dao().singlePoem(poemQuery("", filter, limit = 1, offset = 0, poemId = id))

// Stream narrow rows in stable order. An enabled canonical work has one vote even when
// multiple selected packs contain it. The lexicographically first eligible pack supplies it.
private suspend fun PooledConnection.forCandidates(
    filter: LibraryFilter,
    packIds: Set<String>?,
    themes: List<String>? = null,
    consume: (SQLiteStatement) -> Unit,
) {
    if (packIds?.isEmpty() == true) return
    val args = mutableListOf<String>()
    val sql = buildString {
        append("SELECT p.id, p.canonical_key")
        if (themes != null) {
            append(", p.quality_score, p.line_count, p.id IN (")
            append("SELECT poem_id FROM poem_facets WHERE dimension = 'theme'")
            append(" AND value COLLATE NOCASE IN (SELECT value FROM json_each(?)))")
            args += Json.encodeToString(themes)
        }
        append(" FROM poems p")
        appendPoemScope(filter, args)
        if (packIds != null) {
            append(" AND p.pack_id IN (SELECT value FROM json_each(?))")
            args += Json.encodeToString(packIds)
        }
        append(" ORDER BY p.canonical_key, p.pack_id")
    }
    val context = currentCoroutineContext()
    usePrepared(sql) { row ->
        args.forEachIndexed { i, value -> row.bindText(i + 1, value) }
        var previousKey: String? = null
        while (row.step()) {
            context.ensureActive()
            val key = row.getText(1)
            if (key == previousKey) continue
            consume(row)
            previousKey = key
        }
    }
}
