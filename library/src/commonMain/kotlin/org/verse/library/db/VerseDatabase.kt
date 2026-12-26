package org.verse.library.db

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.RawQuery
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.RoomRawQuery
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.Flow
import org.verse.library.PoemSummary
import org.verse.library.EnabledPoemRef
import org.verse.library.ReadingTarget

@Database(
    entities = [
        PackRow::class, PoemRow::class, TranslationRow::class, FacetRow::class, FavoriteRow::class,
        ExcerptRow::class, CollectionRow::class, CollectionItemRow::class,
        AiTranslationRow::class, TombstoneRow::class,
        SearchDocument::class, ChineseIndex::class, EnglishIndex::class,
    ],
    version = 1,
)
@ConstructedBy(VerseConstructor::class)
internal abstract class VerseDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao
}

@Suppress("KotlinNoActualForExpect")
internal expect object VerseConstructor : RoomDatabaseConstructor<VerseDatabase> {
    override fun initialize(): VerseDatabase
}

internal fun RoomDatabase.Builder<VerseDatabase>.buildVerseDatabase() =
    setDriver(BundledSQLiteDriver()).build()

internal data class KeyAndId(val canonicalKey: String, val id: Long)
internal data class PoemLines(val id: Long, val lines: String)

internal data class FacetCount(val dimension: String, val value: String, val count: Int)

internal data class CollectionSummaryRow(
    val collectionId: String,
    val title: String,
    val description: String,
    val coverStyle: String,
    val updatedAt: Long,
    val itemCount: Int,
)

@Dao
internal interface LibraryDao {
    @Query("SELECT * FROM packs ORDER BY installed_at DESC, pack_id")
    fun observePacks(): Flow<List<PackRow>>

    @Query("SELECT * FROM packs WHERE pack_id = :id")
    suspend fun pack(id: String): PackRow?

    @Insert
    suspend fun insertPack(row: PackRow)

    @Query("UPDATE packs SET poem_count = :count WHERE pack_id = :id")
    suspend fun finishInstall(id: String, count: Int)

    @Query("UPDATE packs SET enabled = :enabled WHERE pack_id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean): Int

    @Query("DELETE FROM packs WHERE pack_id = :id")
    suspend fun uninstall(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPoems(rows: List<PoemRow>): List<Long>

    @Query("SELECT canonical_key AS canonicalKey, id FROM poems WHERE pack_id = :packId AND canonical_key IN (:keys)")
    suspend fun resolveKeys(packId: String, keys: List<String>): List<KeyAndId>

    @Query(
        """
        SELECT p.canonical_key AS canonicalKey, MIN(p.id) AS id, p.lang
        FROM poems p JOIN packs b ON b.pack_id = p.pack_id
        WHERE b.enabled = 1 AND p.canonical_key IN (:keys)
        GROUP BY p.canonical_key
        """,
    )
    suspend fun resolveEnabledKeys(keys: List<String>): List<EnabledPoemRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTranslations(rows: List<TranslationRow>): List<Long>

    @Insert
    suspend fun insertFacets(rows: List<FacetRow>)

    @Insert
    suspend fun index(rows: List<SearchDocument>)

    @RawQuery(observedEntities = [PackRow::class, PoemRow::class, FavoriteRow::class])
    fun observePoems(query: RoomRawQuery): Flow<List<PoemSummary>>

    @RawQuery
    suspend fun poemPage(query: RoomRawQuery): List<PoemSummary>

    @Query("SELECT id, lines_json AS lines FROM poems WHERE id IN (:ids)")
    suspend fun previewLines(ids: List<Long>): List<PoemLines>

    @RawQuery
    suspend fun singlePoem(query: RoomRawQuery): PoemSummary?

    @Query("SELECT * FROM poems WHERE id = :id")
    suspend fun poem(id: Long): PoemRow?

    @Query("""
        SELECT p.id, p.pack_id AS packId, p.canonical_key AS canonicalKey, p.title, p.author, b.enabled, p.lang
        FROM poems p JOIN packs b ON b.pack_id = p.pack_id
        WHERE p.pack_id = :packId AND p.canonical_key = :key
        LIMIT 1
    """)
    fun observeReadingTarget(packId: String, key: String): Flow<ReadingTarget?>

    @Query("SELECT COUNT(*) FROM translations WHERE poem_id = :id")
    suspend fun translationCount(id: Long): Int

    @Query("SELECT * FROM translations WHERE poem_id = :id ORDER BY target_lang, provider LIMIT 1 OFFSET :position")
    suspend fun translation(id: Long, position: Int): TranslationRow?

    @Query("SELECT * FROM poem_facets WHERE poem_id = :id ORDER BY dimension, value")
    suspend fun facets(id: Long): List<FacetRow>

    @RawQuery(observedEntities = [PackRow::class, PoemRow::class, FacetRow::class, FavoriteRow::class, SearchDocument::class])
    fun observeFacetCounts(query: RoomRawQuery): Flow<List<FacetCount>>

    @Query("SELECT * FROM favorites ORDER BY added_at DESC, canonical_key")
    fun observeFavorites(): Flow<List<FavoriteRow>>

    @Query(
        """
        SELECT p.id, p.pack_id AS packId, b.name AS packName, p.canonical_key AS canonicalKey,
               p.lang, p.title, p.author, p.era, p.preview, p.line_count AS lineCount, 1 AS favorite
        FROM favorites f
        JOIN poems p ON p.id = (
            SELECT MIN(candidate.id) FROM poems candidate JOIN packs source ON source.pack_id = candidate.pack_id
            WHERE candidate.canonical_key = f.canonical_key AND source.enabled = 1
        )
        JOIN packs b ON b.pack_id = p.pack_id
        """,
    )
    fun observeAvailableFavorites(): Flow<List<PoemSummary>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun saveFavorite(row: FavoriteRow)

    @Query("DELETE FROM favorites WHERE canonical_key = :key")
    suspend fun removeFavorite(key: String)

    // Excerpts -------------------------------------------------------------------------------

    @Query("SELECT * FROM excerpts ORDER BY created_at DESC, excerpt_id")
    fun observeExcerpts(): Flow<List<ExcerptRow>>

    @Query("SELECT * FROM excerpts WHERE canonical_key = :key ORDER BY created_at DESC, excerpt_id")
    fun observeExcerptsForPoem(key: String): Flow<List<ExcerptRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcerpt(row: ExcerptRow)

    @Query("UPDATE excerpts SET user_note = :note, updated_at = MAX(:now, updated_at + 1) WHERE excerpt_id = :id")
    suspend fun updateExcerptNote(id: String, note: String?, now: Long): Int

    @Query("SELECT updated_at FROM excerpts WHERE excerpt_id = :id")
    suspend fun excerptUpdatedAt(id: String): Long?

    @Query("DELETE FROM excerpts WHERE excerpt_id = :id")
    suspend fun deleteExcerpt(id: String): Int

    // Custom anthologies ---------------------------------------------------------------------

    @Query(
        """
        SELECT c.collection_id AS collectionId, c.title, c.description,
               c.cover_style AS coverStyle, c.updated_at AS updatedAt,
               COUNT(i.canonical_key) AS itemCount
        FROM collections c
        LEFT JOIN collection_items i ON i.collection_id = c.collection_id
        GROUP BY c.collection_id
        ORDER BY c.updated_at DESC, c.collection_id
        """,
    )
    fun observeCollections(): Flow<List<CollectionSummaryRow>>

    @Query("SELECT * FROM collections WHERE collection_id = :id")
    suspend fun collection(id: String): CollectionRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(row: CollectionRow)

    @Query("UPDATE collections SET title = :title, description = :description, cover_style = :coverStyle, updated_at = :updatedAt WHERE collection_id = :id")
    suspend fun updateCollection(id: String, title: String, description: String, coverStyle: String, updatedAt: Long): Int

    @Query("UPDATE collections SET updated_at = :updatedAt WHERE collection_id = :id")
    suspend fun touchCollection(id: String, updatedAt: Long)

    @Query("DELETE FROM collections WHERE collection_id = :id")
    suspend fun deleteCollection(id: String): Int

    @Query("SELECT * FROM collection_items WHERE collection_id = :id ORDER BY sort_order ASC, added_at ASC")
    fun observeCollectionItems(id: String): Flow<List<CollectionItemRow>>

    @Query("SELECT * FROM collection_items WHERE collection_id = :id ORDER BY sort_order ASC, added_at ASC")
    suspend fun collectionItemsSnapshot(id: String): List<CollectionItemRow>

    @Query("SELECT collection_id FROM collection_items WHERE canonical_key = :key")
    fun observeCollectionIdsForPoem(key: String): Flow<List<String>>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM collection_items WHERE collection_id = :id")
    suspend fun nextSortOrder(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollectionItem(row: CollectionItemRow): Long

    @Query("DELETE FROM collection_items WHERE collection_id = :collectionId AND canonical_key = :key")
    suspend fun removeCollectionItem(collectionId: String, key: String): Int

    @Query("UPDATE collection_items SET sort_order = :order WHERE collection_id = :collectionId AND canonical_key = :key")
    suspend fun setItemOrder(collectionId: String, key: String, order: Int)

    // AI translation cache -------------------------------------------------------------------

    @Query("SELECT * FROM ai_translations WHERE canonical_key = :key ORDER BY created_at DESC, source_hash, config_hash")
    fun observeAiTranslations(key: String): Flow<List<AiTranslationRow>>

    @Query("""
        SELECT EXISTS(SELECT 1 FROM ai_translations WHERE canonical_key = :key
            AND source_hash = :sourceHash AND config_hash = :configHash)
    """)
    suspend fun hasAiTranslation(key: String, sourceHash: String, configHash: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiTranslation(row: AiTranslationRow)

    @Query(
        """
        DELETE FROM ai_translations
        WHERE canonical_key = :key AND target_lang = :targetLang AND provider = :provider AND style = :style AND model = :model
            AND source_hash = :sourceHash AND config_hash = :configHash
        """,
    )
    suspend fun deleteAiTranslation(
        key: String, targetLang: String, provider: String, style: String, model: String,
        sourceHash: String, configHash: String,
    ): Int

    // Personal asset snapshot & tombstones (sync) --------------------------------------------

    @Query("SELECT * FROM favorites ORDER BY added_at DESC, canonical_key")
    suspend fun allFavorites(): List<FavoriteRow>

    @Query("SELECT * FROM excerpts ORDER BY created_at DESC, excerpt_id")
    suspend fun allExcerpts(): List<ExcerptRow>

    @Query("SELECT * FROM collections ORDER BY updated_at DESC, collection_id")
    suspend fun allCollections(): List<CollectionRow>

    @Query("SELECT * FROM collection_items ORDER BY collection_id, sort_order ASC, added_at ASC")
    suspend fun allCollectionItems(): List<CollectionItemRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(row: FavoriteRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionItem(row: CollectionItemRow)

    @Query("DELETE FROM collection_items WHERE collection_id = :collectionId")
    suspend fun clearCollectionItems(collectionId: String)

    @Query("SELECT * FROM tombstones")
    suspend fun allTombstones(): List<TombstoneRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTombstone(row: TombstoneRow)

    @Query("DELETE FROM tombstones WHERE kind = :kind AND item_key = :key")
    suspend fun deleteTombstone(kind: String, key: String)
}
