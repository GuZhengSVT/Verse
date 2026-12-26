package org.verse.library.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Fts5
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(tableName = "packs")
internal data class PackRow(
    @PrimaryKey @ColumnInfo(name = "pack_id") val packId: String,
    val name: String,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    @ColumnInfo(name = "content_version") val contentVersion: String,
    val languages: String,
    val license: String,
    @ColumnInfo(name = "jurisdiction_tier") val jurisdictionTier: String,
    val attribution: String,
    @ColumnInfo(name = "source_url") val sourceUrl: String?,
    val sha256: String,
    @ColumnInfo(name = "poem_count") val poemCount: Int,
    val enabled: Boolean,
    @ColumnInfo(name = "installed_at") val installedAt: Long,
)

@Entity(
    tableName = "poems",
    foreignKeys = [ForeignKey(
        entity = PackRow::class, parentColumns = ["pack_id"], childColumns = ["pack_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [
        Index(value = ["pack_id", "canonical_key"], unique = true),
        Index("canonical_key"), Index("lang"), Index("author"), Index("era"), Index("form"),
    ],
)
internal data class PoemRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "pack_id") val packId: String,
    @ColumnInfo(name = "canonical_key") val canonicalKey: String,
    val lang: String,
    val title: String,
    val author: String,
    val subtitle: String?,
    @ColumnInfo(name = "author_en") val authorEn: String?,
    val era: String?,
    val form: String?,
    @ColumnInfo(name = "lines_json") val lines: String,
    @ColumnInfo(name = "line_count") val lineCount: Int,
    val preview: String,
    @ColumnInfo(name = "notes_json") val notes: String,
    @ColumnInfo(name = "quality_score") val qualityScore: Double,
    @ColumnInfo(name = "source_url") val sourceUrl: String?,
)

@Entity(
    tableName = "translations",
    primaryKeys = ["poem_id", "target_lang", "provider"],
    foreignKeys = [ForeignKey(
        entity = PoemRow::class, parentColumns = ["id"], childColumns = ["poem_id"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class TranslationRow(
    @ColumnInfo(name = "poem_id") val poemId: Long,
    @ColumnInfo(name = "target_lang") val targetLang: String,
    val provider: String,
    @ColumnInfo(name = "translator_credit") val translatorCredit: String,
    @ColumnInfo(name = "translated_title") val translatedTitle: String?,
    @ColumnInfo(name = "translated_lines_json") val translatedLines: String,
    val style: String?,
    @ColumnInfo(name = "source_url") val sourceUrl: String?,
)

@Entity(
    tableName = "poem_facets",
    primaryKeys = ["poem_id", "dimension", "value"],
    indices = [Index("dimension", "value", "poem_id")],
    foreignKeys = [ForeignKey(
        entity = PoemRow::class, parentColumns = ["id"], childColumns = ["poem_id"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class FacetRow(
    @ColumnInfo(name = "poem_id") val poemId: Long,
    val dimension: String,
    val value: String,
)

// A favorite survives a pack being disabled, replaced or uninstalled.
@Entity(tableName = "favorites")
internal data class FavoriteRow(
    @PrimaryKey @ColumnInfo(name = "canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

// Saved line excerpts and personal notes, soft-linked by canonical_key.
@Entity(
    tableName = "excerpts",
    indices = [Index("canonical_key"), Index("created_at")],
)
internal data class ExcerptRow(
    @PrimaryKey @ColumnInfo(name = "excerpt_id") val excerptId: String,
    @ColumnInfo(name = "canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    val lang: String,
    @ColumnInfo(name = "selected_text") val selectedText: String,
    @ColumnInfo(name = "start_line") val startLine: Int,
    @ColumnInfo(name = "end_line") val endLine: Int,
    @ColumnInfo(name = "user_note") val userNote: String?,
    @ColumnInfo(name = "ai_explanation") val aiExplanation: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long = createdAt,
)

// Cached BYOK / AI translations, independent of pack uninstall lifecycle (PLAN_REVIEW §1).
@Entity(
    tableName = "ai_translations",
    primaryKeys = ["canonical_key", "target_lang", "provider", "style", "model", "source_hash", "config_hash"],
    indices = [Index("canonical_key")],
)
internal data class AiTranslationRow(
    @ColumnInfo(name = "canonical_key") val canonicalKey: String,
    @ColumnInfo(name = "target_lang") val targetLang: String,
    val provider: String,
    val style: String,
    val model: String,
    @ColumnInfo(name = "translator_credit") val translatorCredit: String,
    @ColumnInfo(name = "translated_title") val translatedTitle: String?,
    @ColumnInfo(name = "translated_lines_json") val translatedLines: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "source_hash") val sourceHash: String,
    @ColumnInfo(name = "config_hash") val configHash: String,
)

// Soft-delete tombstones for decentralized WebDAV / snapshot conflict resolution (PLAN §4.4).
@Entity(
    tableName = "tombstones",
    primaryKeys = ["kind", "item_key"],
)
internal data class TombstoneRow(
    val kind: String,
    @ColumnInfo(name = "item_key") val itemKey: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long,
)

// User-curated custom anthologies (PLAN §2.2 Module 8).
@Entity(tableName = "collections")
internal data class CollectionRow(
    @PrimaryKey @ColumnInfo(name = "collection_id") val collectionId: String,
    val title: String,
    val description: String,
    @ColumnInfo(name = "cover_style") val coverStyle: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "collection_items",
    primaryKeys = ["collection_id", "canonical_key"],
    indices = [Index("collection_id", "sort_order"), Index("canonical_key")],
    foreignKeys = [ForeignKey(
        entity = CollectionRow::class,
        parentColumns = ["collection_id"],
        childColumns = ["collection_id"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class CollectionItemRow(
    @ColumnInfo(name = "collection_id") val collectionId: String,
    @ColumnInfo(name = "canonical_key") val canonicalKey: String,
    val title: String,
    val author: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

// Each original and each rendition has an independent document. Both FTS tables
// use Room's external-content triggers, including deletes cascaded from poems.
@Entity(
    tableName = "search_documents",
    indices = [Index("poem_id")],
    foreignKeys = [ForeignKey(
        entity = PoemRow::class, parentColumns = ["id"], childColumns = ["poem_id"],
        onDelete = ForeignKey.CASCADE,
    )],
)
internal data class SearchDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "poem_id") val poemId: Long,
    val title: String = "",
    val author: String = "",
    val body: String = "",
    val translation: String = "",
)

@Entity(tableName = "poems_fts_zh")
@Fts5(contentEntity = SearchDocument::class, contentRowId = "id", tokenizer = "unicode61")
internal data class ChineseIndex(
    val title: String, val author: String, val body: String, val translation: String,
)

@Entity(tableName = "poems_fts_en")
@Fts5(
    contentEntity = SearchDocument::class, contentRowId = "id",
    tokenizer = "porter", tokenizerArgs = ["unicode61", "remove_diacritics", "1"],
)
internal data class EnglishIndex(
    val title: String, val author: String, val body: String, val translation: String,
)
