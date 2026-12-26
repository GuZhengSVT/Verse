package org.verse.library

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.verse.library.pack.InvalidPackException
import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem
import org.verse.library.pack.PackSource
import org.verse.library.pack.PackTranslation
import org.verse.library.pack.PackWriter

class VerseLibraryTest {
    private val root = Files.createTempDirectory("verse-library").toFile()
    private val db = File(root, "verse.db")
    private val sandbox = File(root, "import_sandbox")
    private var library = openVerseLibrary(db)

    @AfterTest
    fun clean() {
        library.close()
        assertTrue(sandbox.listFiles().isNullOrEmpty())
        assertTrue(root.deleteRecursively())
    }

    private suspend fun importDemo() = File(System.getProperty("verse.demo")).inputStream().use {
        library.importPack(it, sandbox)
    }

    @Test
    fun pythonDemoSurvivesReopenAndPreservesLayoutAndCredits() = runBlocking {
        val pack = importDemo()
        assertEquals(2, pack.poemCount)
        library.close()
        library = openVerseLibrary(db)
        assertEquals(pack, library.packs().first().single())
        val results = library.poems().first()
        assertEquals(listOf("夜渡", "The Quiet Station"), results.map { it.title })
        val poem = assertNotNull(library.read(results.first().id))
        assertEquals(4, results.first().lineCount)
        assertEquals("", poem.poem.lines[2])
        assertTrue(poem.poem.lines[3].startsWith("  "))
        assertEquals("Verse · 演示译文", assertNotNull(poem.translation).translatorCredit)
        assertEquals("Night Ferry", assertNotNull(poem.translation).translatedTitle)
        assertEquals(results.last(), library.poems(limit = 1, offset = 1).first().single())
    }

    @Test
    fun searchesBothScriptsEnglishStemsAliasesAndTranslationsWithFacets() = runBlocking {
        importDemo()
        for (term in listOf("月", "明月", "明月先随", "明月先隨", "mooring", "NIGHT FERRY", "诗笺")) {
            assertEquals("夜渡", library.poems(term).first().single().title, term)
        }
        assertEquals("The Quiet Station", library.poems("WANDERING").first().single().title)
        assertEquals(2, library.poems("verse").first().size)
        val filters = LibraryFilter(
            lang = "zh-Hans", era = "当代", form = "新诗", theme = "水", anthology = "渡口与小站",
            maxLines = 4, author = "诗笺", packId = "org.verse.demo",
        )
        assertEquals("夜渡", library.poems("月", filters).first().single().title)
        assertTrue(library.poems("月", filters.copy(maxLines = 3)).first().isEmpty())
        assertTrue(library.poems(filter = filters.copy(theme = "' OR 1=1 --")).first().isEmpty())
        for (term in listOf("*", "\"\"*", "month OR 月", "月\" NOT 夜", "x".repeat(257), "月\u0000")) {
            assertTrue(library.poems(term).first().isEmpty(), term)
        }
    }

    @Test
    fun facetOptionsCountEnabledPoemsAndFollowPackState() = runBlocking {
        val pack = importDemo()
        val options = library.facetOptions().first()
        assertEquals(setOf(FacetOption("zh-Hans", 1), FacetOption("en", 1)), options.languages.toSet())
        assertEquals(listOf(FacetOption("渡口与小站", 2)), options.anthologies)
        assertEquals(setOf("月", "水", "Travel", "Night"), options.themes.map { it.value }.toSet())
        assertEquals(setOf("新诗", "Free Verse"), options.forms.map { it.value }.toSet())
        assertEquals(setOf("当代", "Contemporary"), options.eras.map { it.value }.toSet())
        val chinese = library.facetOptions(LibraryFilter(lang = "zh-Hans")).first()
        assertEquals(setOf("月", "水"), chinese.themes.map { it.value }.toSet())
        assertEquals(listOf(FacetOption("渡口与小站", 1)), chinese.anthologies)
        assertEquals(listOf(FacetOption(pack.manifest.packId, 1)), chinese.packs)
        assertEquals(options.languages, chinese.languages)
        val era = library.facetOptions(LibraryFilter(era = "当代", theme = "月")).first()
        assertEquals(chinese.themes, era.themes)
        assertEquals(listOf(FacetOption("zh-Hans", 1)), era.languages)
        assertEquals(listOf(FacetOption("en", 1)), library.languageOptions("wandering").first().languages)
        assertTrue(library.setEnabled(pack.manifest.packId, false))
        assertEquals(FacetOptions(), library.facetOptions().first())
    }

    @Test
    fun reimportRequiresConsentAndDisableAndRemovalKeepPersonalData() = runBlocking {
        val pack = importDemo()
        val packId = pack.manifest.packId
        val id = library.poems("明月").first().single().id
        library.addFavorite(id)
        assertTrue(library.poems(filter = LibraryFilter(favoritesOnly = true)).first().single().favorite)
        library.setEnabled(packId, false)
        assertTrue(library.poems("月").first().isEmpty())
        assertNull(library.read(id))
        val required = assertFailsWith<ReplacementRequired> { importDemo() }.replacement
        assertFalse(required.previous.enabled)
        File(System.getProperty("verse.demo")).inputStream().use { library.importPack(it, sandbox, required) }
        assertFalse(library.packs().first().single().enabled)
        library.setEnabled(packId, true)
        assertTrue(library.poems("月").first().single().favorite)
        assertTrue(library.uninstall(packId))
        assertTrue(library.packs().first().isEmpty())
        assertTrue(library.poems("mooring").first().isEmpty())
        assertEquals("夜渡", library.favorites().first().single().title)
        importDemo()
        assertTrue(library.poems("月").first().single().favorite)
        library.removeFavorite("demo:zh:night-ferry")
        assertFalse(library.poems("月").first().single().favorite)
    }

    @Test
    fun duplicateAfterFirstBatchRollsBackOldEditionAndSearch() = runBlocking {
        val old = importDemo()
        val poems = List(500) { sample.copy(canonicalKey = "key$it") }
        val source = Sample(old.manifest.copy(contentVersion = "2"), poems + poems.first())
        val progress = mutableListOf<ImportProgress>()
        assertFailsWith<InvalidPackException> {
            library.install(source, PackReplacement(old, source.manifest), progress::add)
        }
        assertEquals(listOf(ImportProgress(500, 0)), progress)
        assertEquals(old, library.packs().first().single())
        assertTrue(library.poems("夢").first().isEmpty())
        assertEquals("夜渡", library.poems("mooring").first().single().title)
    }

    @Test
    fun cancellationAfterFirstBatchLeavesNoRows() = runBlocking {
        val source = Sample(manifest, List(501) { sample.copy(canonicalKey = "key$it") })
        var written = 0
        val job = launch {
            library.install(source, null) {
                written = it.poems
                cancel()
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(500, written)
        assertTrue(library.packs().first().isEmpty())
        assertTrue(library.poems("夢").first().isEmpty())
    }

    @Test
    fun duplicateOrForeignTranslationsCannotLeakBetweenPacks() = runBlocking {
        library.install(Sample(manifest, listOf(sample)), null) {}
        val other = manifest.copy(packId = "org.verse.other")
        val translated = PackTranslation("same", "en", "preset:v1", "Test", listOf("Dreams"))
        assertFailsWith<InvalidPackException> {
            library.install(Sample(other, listOf(sample.copy(canonicalKey = "other")), listOf(translated)), null) {}
        }
        assertFailsWith<InvalidPackException> {
            library.install(Sample(other, listOf(sample), listOf(translated, translated)), null) {}
        }
        library.install(Sample(other, listOf(sample), listOf(translated, translated.copy(provider = "preset:v2"))), null) {}
        assertEquals(2, library.poems("梦").first().size)
        assertEquals(2, library.poems("cafe").first().size)
        val match = library.poems("dream").first().single()
        assertEquals("org.verse.other", match.packId)
        val first = assertNotNull(library.read(match.id))
        assertEquals(2, first.translationCount)
        assertEquals("preset:v1", first.translation?.provider)
        assertEquals("preset:v2", library.read(match.id, 1)?.translation?.provider)
        assertNull(library.read(match.id, 2))
        assertTrue(library.uninstall("org.verse.other"))
        assertTrue(library.poems("dream").first().isEmpty())
        assertEquals(manifest.packId, library.poems("夢").first().single().packId)
    }

    @Test
    fun liveResultsReflectCommittedChangesIncludingFavoritesAndDisable() = runBlocking {
        val updates = Channel<List<PoemSummary>>(Channel.CONFLATED)
        val job = launch { library.poems("明月").collect { updates.send(it) } }
        try {
            withTimeout(5_000) {
                assertTrue(updates.receive().isEmpty())
                importDemo()
                val poem = updates.receive().single()
                assertFalse(poem.favorite)
                library.addFavorite(poem.id)
                assertTrue(updates.receive().single().favorite)
                library.setEnabled(poem.packId, false)
                assertTrue(updates.receive().isEmpty())
            }
        } finally {
            job.cancel()
        }
    }

    @Test
    fun confirmationIsBoundToBothEditionsAndCannotOverwriteAnotherUpdate() = runBlocking {
        val old = importDemo()
        val accepted = assertFailsWith<ReplacementRequired> { importDemo() }.replacement
        val changed = Sample(old.manifest.copy(contentVersion = "changed"), listOf(sample))
        assertFailsWith<ReplacementRequired> { library.install(changed, accepted) {} }
        library.setEnabled(old.manifest.packId, false)
        assertFailsWith<ReplacementRequired> {
            File(System.getProperty("verse.demo")).inputStream().use { library.importPack(it, sandbox, accepted) }
        }
        assertEquals(old.copy(enabled = false), library.packs().first().single())
    }

    @Test
    fun excerptsAndCustomAnthologiesSurvivePackLifecycleAndExportMarkdown() = runBlocking {
        val pack = importDemo()
        val poems = library.poems().first()
        val zhPoem = poems.first { it.title == "夜渡" }
        val enPoem = poems.first { it.title == "The Quiet Station" }

        // Save, edit, and resolve an excerpt
        val excerpt = assertNotNull(
            library.saveExcerpt(zhPoem.id, "明月先随空桨行。", 1, 1, "秋夜江景"),
        )
        assertEquals("夜渡", excerpt.title)
        assertEquals("秋夜江景", excerpt.userNote)
        assertEquals(1, library.excerpts().first().size)
        assertEquals(1, library.excerptsForPoem(zhPoem.canonicalKey).first().size)
        assertTrue(library.updateExcerptNote(excerpt.id, "江上月色"))
        assertEquals("江上月色", library.excerpts().first().single().userNote)

        // Create custom anthology, add poems, reorder, and check membership
        val anthology = library.createAnthology("夜色诗选", "深夜独读的几首小诗", "sage")
        assertTrue(library.addToAnthology(anthology.id, zhPoem.id))
        assertTrue(library.addToAnthology(anthology.id, enPoem.id))
        assertEquals(listOf(zhPoem.canonicalKey, enPoem.canonicalKey), library.anthologyItems(anthology.id).first().map { it.canonicalKey })
        assertEquals(setOf(anthology.id), library.anthologyIdsForPoem(zhPoem.canonicalKey).first())
        assertEquals(2, library.anthologies().first().single().itemCount)

        assertTrue(library.moveAnthologyItem(anthology.id, enPoem.canonicalKey, -1))
        assertEquals(listOf(enPoem.canonicalKey, zhPoem.canonicalKey), library.anthologyItems(anthology.id).first().map { it.canonicalKey })

        // Resolve enabled poem IDs while enabled vs disabled
        val resolvedBefore = library.resolveEnabledPoemIds(listOf(zhPoem.canonicalKey, enPoem.canonicalKey))
        assertEquals(2, resolvedBefore.size)
        library.setEnabled(pack.manifest.packId, false)
        assertTrue(library.resolveEnabledPoemIds(listOf(zhPoem.canonicalKey)).isEmpty())
        // Soft-linked excerpts and anthology items remain intact when pack is disabled
        assertEquals(1, library.excerpts().first().size)
        assertEquals(2, library.anthologyItems(anthology.id).first().size)

        // Markdown export
        library.setEnabled(pack.manifest.packId, true)
        val mdExcerpts = MarkdownExport.excerptsToMarkdown(library.excerpts().first())
        assertTrue("## 夜渡 — 诗笺" in mdExcerpts)
        assertTrue("> 明月先随空桨行。" in mdExcerpts)
        assertTrue("江上月色" in mdExcerpts)

        val currentAnthology = library.anthologies().first().single()
        val items = library.anthologyItems(anthology.id).first()
        val liveIds = library.resolveEnabledPoemIds(items.map { it.canonicalKey })
        val pairs = items.map { item -> item to liveIds[item.canonicalKey]?.let { library.read(it)?.poem } }
        val mdAnthology = MarkdownExport.anthologyToMarkdown(currentAnthology, pairs)
        assertTrue("# 夜色诗选" in mdAnthology)
        assertTrue("## 1. The Quiet Station" in mdAnthology)
        assertTrue("## 2. 夜渡" in mdAnthology)

        // Update & cascade delete
        assertTrue(library.updateAnthology(anthology.id, "深夜诗笺", "修订序言", "ink"))
        assertEquals("深夜诗笺", library.anthologies().first().single().title)
        assertTrue(library.deleteAnthology(anthology.id))
        assertTrue(library.anthologies().first().isEmpty())
        assertTrue(library.anthologyItems(anthology.id).first().isEmpty())
        assertTrue(library.deleteExcerpt(excerpt.id))
        assertTrue(library.excerpts().first().isEmpty())
    }

    @Test
    fun aiTranslationsPersistAcrossPackLifecycleAndReadingTargetTracksPackKey() = runBlocking {
        importDemo()
        val poem = library.poems("夜渡").first().single()
        val target = assertNotNull(library.readingTarget(poem.packId, poem.canonicalKey).first())
        assertEquals(poem.id, target.id)
        assertEquals(poem.lang, target.lang)
        val ref = library.resolveEnabledPoems(listOf(poem.canonicalKey)).getValue(poem.canonicalKey)
        assertEquals(poem.lang, ref.lang)
        assertEquals(poem.id, ref.id)
        assertTrue(target.enabled)

        val saved = library.saveAiTranslation(
            canonicalKey = poem.canonicalKey,
            targetLang = "en",
            provider = "openai",
            style = "poetic",
            model = "gpt-4o",
            translatorCredit = "OpenAI · Poetic (gpt-4o)",
            translatedTitle = "Crossing by Night",
            translatedLines = listOf("The bright moon glides ahead of empty oars."),
            sourceHash = "src-hash-v1",
            configHash = "cfg-hash-v1",
        )
        assertEquals("Crossing by Night", saved.translatedTitle)
        assertTrue(library.hasAiTranslation(poem.canonicalKey, "src-hash-v1", "cfg-hash-v1"))
        assertEquals(1, library.aiTranslations(poem.canonicalKey).first().size)

        assertTrue(library.uninstall(poem.packId))
        assertNull(library.readingTarget(poem.packId, poem.canonicalKey).first())
        assertEquals(1, library.aiTranslations(poem.canonicalKey).first().size)

        assertTrue(
            library.deleteAiTranslation(
                poem.canonicalKey, "en", "openai", "poetic", "gpt-4o", "src-hash-v1", "cfg-hash-v1",
            ),
        )
        assertTrue(library.aiTranslations(poem.canonicalKey).first().isEmpty())
    }

    @Test
    fun personalSnapshotMergesTwoDevicesWithTombstonesWithoutResurrectingDeletes() = runBlocking {
        importDemo()
        val poems = library.poems().first()
        val zh = poems.first { it.title == "夜渡" }
        val en = poems.first { it.title == "The Quiet Station" }

        // Device A creates favorites, an excerpt with AI explanation, and an anthology
        library.addFavorite(zh.id)
        library.addFavorite(en.id)
        val exc = assertNotNull(
            library.saveExcerpt(zh.id, "明月先随空桨行。", 1, 1, "江月", "字面本义：明月随空桨前行。"),
        )
        val col = library.createAnthology("旅途诗选", "夜间读诗", "mist")
        library.addToAnthology(col.id, zh.id)

        val snapA = library.exportPersonalSnapshot()
        val encoded = PersonalAssetSync.encode(snapA)
        val decoded = PersonalAssetSync.decode(encoded)
        assertEquals(2, decoded.favorites.size)
        assertEquals("字面本义：明月随空桨前行。", decoded.excerpts.single().aiExplanation)

        // Device B deletes en favorite with a newer tombstone and adds its own anthology
        val remote = decoded.copy(
            exportedAt = decoded.exportedAt + 10_000,
            favorites = decoded.favorites.filter { it.canonicalKey != en.canonicalKey },
            anthologies = decoded.anthologies + SyncAnthology(
                id = "col_remote_1",
                title = "远端诗单",
                description = "来自另一台设备",
                coverStyle = "clay",
                updatedAt = decoded.exportedAt + 5_000,
                items = listOf(SyncAnthologyItem(en.canonicalKey, en.title, en.author, 0, decoded.exportedAt + 5_000)),
            ),
            tombstones = decoded.tombstones + SyncTombstone(TombstoneKind.FAVORITE, en.canonicalKey, decoded.exportedAt + 8_000),
        )

        val merged = library.mergePersonalSnapshot(remote)
        assertEquals(1, merged.favoritesCount)
        assertEquals(zh.canonicalKey, library.favorites().first().single().canonicalKey)
        assertEquals(1, merged.excerptsCount)
        assertEquals(exc.id, library.excerpts().first().single().id)
        assertEquals(2, merged.anthologiesCount)
        assertEquals(setOf("旅途诗选", "远端诗单"), library.anthologies().first().map { it.title }.toSet())
    }

    @Test
    fun packWriterProducesSpecCompliantPrivatePackAcceptedByPackReader() = runBlocking {
        val raw = """
            江雪草稿
            作者：自撰
            千山鸟飞绝，
            万径人踪灭。
            ---
            Autumn Walk
            Author: Local Draft

            Leaves drift along the quiet lane.
        """.trimIndent()
        val poems = PackWriter.parseDraftPoems(raw, defaultAuthor = "佚名", lang = "zh-Hans", keyPrefix = "local:test", era = "当代")
        assertEquals(2, poems.size)
        assertEquals("江雪草稿", poems[0].title)
        assertEquals("自撰", poems[0].author)
        assertEquals("Autumn Walk", poems[1].title)
        assertEquals("Local Draft", poems[1].author)

        val out = ByteArrayOutputStream()
        val packId = PackWriter.slugPackId("My Notes", "v1")
        val written = PackWriter.write(out, packId = packId, name = "私人诗稿", poems = poems)
        assertEquals("USER-PRIVATE", written.jurisdictionTier)

        val installed = library.importPack(ByteArrayInputStream(out.toByteArray()), sandbox)
        assertEquals(2, installed.poemCount)
        val fetched = library.poems("千山").first().single()
        assertEquals("江雪草稿", fetched.title)
        assertEquals("自撰", fetched.author)
    }

    @Test
    fun personalSnapshotV1PreservesClearedExcerptNotesTombstoneTiesAndRejectsOtherVersions(): Unit = runBlocking {
        importDemo()
        val zh = library.poems("夜渡").first().single()
        val created = assertNotNull(
            library.saveExcerpt(zh.id, "明月先随空桨行。", 1, 1, "旧随感", "旧释义"),
        )
        assertEquals(created.createdAt, created.updatedAt)

        // Clearing userNote bumps updatedAt strictly above previous value
        assertTrue(library.updateExcerptNote(created.id, ""))
        val cleared = library.excerpts().first().single()
        assertNull(cleared.userNote)
        assertTrue(cleared.updatedAt > created.createdAt)

        // v1 snapshot encodes cleared note; merging an older remote note must NOT resurrect old text
        val localSnap = library.exportPersonalSnapshot()
        assertEquals(1, localSnap.schemaVersion)
        val olderRemote = localSnap.copy(
            excerpts = listOf(
                localSnap.excerpts.single().copy(
                    userNote = "旧设备残留随感",
                    updatedAt = cleared.updatedAt - 1,
                ),
            ),
        )
        library.mergePersonalSnapshot(olderRemote)
        assertNull(library.excerpts().first().single().userNote)

        // Tie-breaking: tombstone at identical timestamp wins over excerpt record
        val tiedDelete = localSnap.copy(
            excerpts = emptyList(),
            tombstones = listOf(SyncTombstone(TombstoneKind.EXCERPT, created.id, cleared.updatedAt)),
        )
        library.mergePersonalSnapshot(tiedDelete)
        assertTrue(library.excerpts().first().isEmpty())

        // Reject unsupported snapshot versions and excerpts missing updated_at
        assertFailsWith<IllegalArgumentException> {
            PersonalAssetSync.decode("""{"schema_version":2,"exported_at":0}""")
        }
        assertFailsWith<Exception> {
            PersonalAssetSync.decode(
                """{"schema_version":1,"exported_at":0,"excerpts":[{"id":"e1","canonical_key":"k","title":"t","author":"a","lang":"zh-Hans","selected_text":"x","start_line":0,"end_line":0,"created_at":1}]}""",
            )
        }
    }

    @Test
    fun searchWindowPaginatesDeterministicallyAcrossPages() = runBlocking {
        val poems = (1..7).map { i ->
            PackPoem(
                canonicalKey = "page:zh:$i",
                lang = "zh-Hans",
                title = "明月诗$i",
                author = "诗笺",
                lines = listOf("第${i}首", "夜色与明月同行。"),
            )
        }
        val out = ByteArrayOutputStream()
        PackWriter.write(out, packId = "org.verse.pages", name = "分页测试", poems = poems)
        library.importPack(ByteArrayInputStream(out.toByteArray()), sandbox)

        val visible = MutableStateFlow(3)
        val browse = mutableListOf<PoemWindow>()
        val job = launch {
            library.poemWindows("", LibraryFilter(), visible).take(3).toList(browse)
        }
        withTimeout(5_000) {
            while (browse.isEmpty()) kotlinx.coroutines.delay(10)
            assertEquals(3, browse[0].items.size)
            assertTrue(browse[0].hasMore)
            visible.value = 6
            while (browse.size < 2) kotlinx.coroutines.delay(10)
            assertEquals(6, browse[1].items.size)
            assertTrue(browse[1].hasMore)
            visible.value = 10
            job.join()
        }
        assertEquals(7, browse[2].items.size)
        assertFalse(browse[2].hasMore)
        assertEquals(7, browse[2].items.map { it.canonicalKey }.toSet().size)

        // FTS ranked search window also pages cleanly with hit-line preview
        val ftsWindow = library.poemWindows("明月", LibraryFilter(), MutableStateFlow(4)).first()
        assertEquals(4, ftsWindow.items.size)
        assertTrue(ftsWindow.hasMore)
        assertTrue(ftsWindow.items.all { "明月" in it.title || "明月" in it.preview })
    }

    private val sample = PackPoem("same", "zh-Hant", "夢", "Café", listOf("記夢"))
    private val manifest = PackManifest(
        "org.verse.one", "Test", 1, "1", listOf("zh-Hant"), "Private", "USER-PRIVATE", "Test", emptyMap(),
    )

    private class Sample(
        override val manifest: PackManifest,
        val poems: List<PackPoem>,
        val translations: List<PackTranslation> = emptyList(),
    ) : PackSource {
        override suspend fun readPoems(consume: suspend (PackPoem) -> Unit) {
            for (poem in poems) consume(poem)
        }

        override suspend fun readTranslations(consume: suspend (PackTranslation) -> Unit) {
            for (translation in translations) consume(translation)
        }
    }
}
