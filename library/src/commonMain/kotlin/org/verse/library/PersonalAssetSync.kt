package org.verse.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.Json

object TombstoneKind {
    const val FAVORITE = "favorite"
    const val EXCERPT = "excerpt"
    const val ANTHOLOGY = "anthology"
}

@Serializable
data class SyncFavorite(
    @SerialName("canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    @SerialName("added_at") val addedAt: Long,
)

@Serializable
data class SyncExcerpt(
    val id: String,
    @SerialName("canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    val lang: String,
    @SerialName("selected_text") val selectedText: String,
    @SerialName("start_line") val startLine: Int,
    @SerialName("end_line") val endLine: Int,
    @SerialName("user_note") val userNote: String? = null,
    @SerialName("ai_explanation") val aiExplanation: String? = null,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
)

@Serializable
data class SyncAnthologyItem(
    @SerialName("canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("added_at") val addedAt: Long,
)

@Serializable
data class SyncAnthology(
    val id: String,
    val title: String,
    val description: String = "",
    @SerialName("cover_style") val coverStyle: String = "paper",
    @SerialName("updated_at") val updatedAt: Long,
    val items: List<SyncAnthologyItem> = emptyList(),
)

@Serializable
data class SyncTombstone(
    val kind: String,
    @SerialName("item_key") val itemKey: String,
    @SerialName("deleted_at") val deletedAt: Long,
)

@Serializable
data class PersonalSnapshot(
    @Required @SerialName("schema_version") val schemaVersion: Int = PersonalAssetSync.SCHEMA_VERSION,
    @SerialName("exported_at") val exportedAt: Long = 0L,
    val favorites: List<SyncFavorite> = emptyList(),
    val excerpts: List<SyncExcerpt> = emptyList(),
    val anthologies: List<SyncAnthology> = emptyList(),
    val tombstones: List<SyncTombstone> = emptyList(),
)

data class SyncMergeResult(
    val snapshot: PersonalSnapshot,
    val favoritesCount: Int,
    val excerptsCount: Int,
    val anthologiesCount: Int,
)

/**
 * Record-level timestamp + tombstone conflict merge for decentralized personal-asset sync
 * (WebDAV & local JSON backups, PLAN §4.4).
 */
object PersonalAssetSync {
    const val SCHEMA_VERSION = 1
    private const val LAST_MILLIS_YEAR_9999 = 253_402_300_799_999L

    // A tie between real edits favors an explicit clear. Remaining tie-breaks are order-independent.
    private val excerptOrder = compareBy<SyncExcerpt>(
        { it.updatedAt }, { it.createdAt },
        { it.updatedAt > it.createdAt && it.userNote == null },
        { it.userNote }, { it.aiExplanation }, { it.canonicalKey }, { it.selectedText },
        { it.startLine }, { it.endLine }, { it.title }, { it.author }, { it.lang },
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(snapshot: PersonalSnapshot): String = json.encodeToString(snapshot)

    fun decode(raw: String): PersonalSnapshot {
        val parsed = json.decodeFromString<PersonalSnapshot>(raw)
        require(parsed.schemaVersion == SCHEMA_VERSION) {
            "Unsupported snapshot schema version: ${parsed.schemaVersion}"
        }
        require(parsed.excerpts.all { it.createdAt >= 0 && it.updatedAt in it.createdAt..LAST_MILLIS_YEAR_9999 }) {
            "Invalid excerpt timestamp"
        }
        return parsed
    }

    fun merge(local: PersonalSnapshot, remote: PersonalSnapshot): SyncMergeResult {
        // Combine tombstones keeping the latest deletion timestamp per (kind, itemKey).
        val tombMap = LinkedHashMap<Pair<String, String>, SyncTombstone>()
        for (t in local.tombstones + remote.tombstones) {
            val k = t.kind to t.itemKey
            val prev = tombMap[k]
            if (prev == null || t.deletedAt > prev.deletedAt) tombMap[k] = t
        }

        // Merge favorites: keep latest addedAt unless a newer tombstone deleted it.
        val favMap = LinkedHashMap<String, SyncFavorite>()
        for (f in local.favorites + remote.favorites) {
            val prev = favMap[f.canonicalKey]
            if (prev == null || f.addedAt > prev.addedAt) favMap[f.canonicalKey] = f
        }
        val mergedFavs = favMap.values.filter { fav ->
            val tomb = tombMap[TombstoneKind.FAVORITE to fav.canonicalKey]
            tomb == null || fav.addedAt > tomb.deletedAt
        }.sortedByDescending { it.addedAt }

        // Take the whole winning record, including a deliberately cleared note.
        val excMap = LinkedHashMap<String, SyncExcerpt>()
        for (e in local.excerpts + remote.excerpts) {
            val prev = excMap[e.id]
            if (prev == null || excerptOrder.compare(e, prev) > 0) {
                excMap[e.id] = e
            }
        }
        val mergedExcerpts = excMap.values.filter { exc ->
            val tomb = tombMap[TombstoneKind.EXCERPT to exc.id]
            tomb == null || exc.updatedAt > tomb.deletedAt
        }.sortedWith(compareByDescending<SyncExcerpt> { it.createdAt }.thenBy { it.id })

        // Merge custom anthologies by collection id + updatedAt, respecting tombstones.
        val colMap = LinkedHashMap<String, SyncAnthology>()
        for (c in local.anthologies + remote.anthologies) {
            val prev = colMap[c.id]
            if (prev == null || c.updatedAt > prev.updatedAt) {
                colMap[c.id] = c
            } else if (c.updatedAt == prev.updatedAt && c.items.size > prev.items.size) {
                colMap[c.id] = c
            }
        }
        val mergedAnthologies = colMap.values.filter { col ->
            val tomb = tombMap[TombstoneKind.ANTHOLOGY to col.id]
            tomb == null || col.updatedAt > tomb.deletedAt
        }.sortedByDescending { it.updatedAt }

        val mergedSnapshot = PersonalSnapshot(
            schemaVersion = SCHEMA_VERSION,
            exportedAt = maxOf(local.exportedAt, remote.exportedAt, nowMillis()),
            favorites = mergedFavs,
            excerpts = mergedExcerpts,
            anthologies = mergedAnthologies,
            tombstones = tombMap.values.toList(),
        )
        return SyncMergeResult(
            snapshot = mergedSnapshot,
            favoritesCount = mergedFavs.size,
            excerptsCount = mergedExcerpts.size,
            anthologiesCount = mergedAnthologies.size,
        )
    }
}
