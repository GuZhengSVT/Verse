package org.verse.library

import org.verse.library.pack.PackManifest
import org.verse.library.pack.PackPoem
import org.verse.library.pack.PackTranslation

data class InstalledPack(
    val manifest: PackManifest,
    val poemCount: Int,
    val enabled: Boolean,
    val installedAt: Long,
)

data class PoemSummary(
    val id: Long,
    val packId: String,
    val packName: String,
    val canonicalKey: String,
    val lang: String,
    val title: String,
    val author: String,
    val era: String?,
    val preview: String,
    val lineCount: Int,
    val favorite: Boolean,
)

data class Reading(
    val pack: InstalledPack,
    val poem: PackPoem,
    val translation: PackTranslation?,
    val translationIndex: Int,
    val translationCount: Int,
)

data class Favorite(val canonicalKey: String, val title: String, val author: String, val addedAt: Long)

/** Lightweight mapping for a saved reading position. Row ids change when a pack is replaced. */
data class ReadingTarget(
    val id: Long,
    val packId: String,
    val canonicalKey: String,
    val title: String,
    val author: String,
    val enabled: Boolean,
    val lang: String,
)

data class EnabledPoemRef(val canonicalKey: String, val id: Long, val lang: String)

data class Excerpt(
    val id: String,
    val canonicalKey: String,
    val title: String,
    val author: String,
    val lang: String,
    val selectedText: String,
    val startLine: Int,
    val endLine: Int,
    val userNote: String?,
    val createdAt: Long,
    val aiExplanation: String? = null,
    val updatedAt: Long = createdAt,
)

data class AiTranslation(
    val canonicalKey: String,
    val targetLang: String,
    val provider: String,
    val style: String,
    val model: String,
    val translatorCredit: String,
    val translatedTitle: String?,
    val translatedLines: List<String>,
    val createdAt: Long,
    val sourceHash: String = "",
    val configHash: String = "",
)

data class Anthology(
    val id: String,
    val title: String,
    val description: String,
    val coverStyle: String,
    val itemCount: Int,
    val updatedAt: Long,
)

data class AnthologyItem(
    val collectionId: String,
    val canonicalKey: String,
    val title: String,
    val author: String,
    val sortOrder: Int,
    val addedAt: Long,
)

data class LibraryFilter(
    val packId: String? = null,
    val lang: String? = null,
    val era: String? = null,
    val form: String? = null,
    val theme: String? = null,
    val anthology: String? = null,
    val author: String? = null,
    val maxLines: Int? = null,
    val favoritesOnly: Boolean = false,
)

data class ImportProgress(val poems: Int, val translations: Int)

/** A facet value among enabled packs, most common first. */
data class FacetOption(val value: String, val count: Int)

data class FacetOptions(
    val languages: List<FacetOption> = emptyList(),
    val eras: List<FacetOption> = emptyList(),
    val forms: List<FacetOption> = emptyList(),
    val themes: List<FacetOption> = emptyList(),
    val anthologies: List<FacetOption> = emptyList(),
    val packs: List<FacetOption> = emptyList(),
    val lineLimits: List<FacetOption> = emptyList(),
)
