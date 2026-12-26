package org.verse.library.pack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PackManifest(
    @SerialName("pack_id") val packId: String,
    val name: String,
    @SerialName("schema_version") val schemaVersion: Int,
    @SerialName("content_version") val contentVersion: String,
    val languages: List<String>,
    val license: String,
    @SerialName("jurisdiction_tier") val jurisdictionTier: String,
    val attribution: String,
    val sha256: Map<String, String>,
    @SerialName("source_url") val sourceUrl: String? = null,
)

@Serializable
data class PackPoem(
    @SerialName("canonical_key") val canonicalKey: String,
    val lang: String,
    val title: String,
    val author: String,
    val lines: List<String>,
    val subtitle: String? = null,
    @SerialName("author_en") val authorEn: String? = null,
    val era: String? = null,
    val form: String? = null,
    val themes: List<String> = emptyList(),
    val anthologies: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    @SerialName("quality_score") val qualityScore: Double = 50.0,
    @SerialName("source_url") val sourceUrl: String? = null,
)

@Serializable
data class PackTranslation(
    @SerialName("canonical_key") val canonicalKey: String,
    @SerialName("target_lang") val targetLang: String,
    val provider: String,
    @SerialName("translator_credit") val translatorCredit: String,
    @SerialName("translated_lines") val translatedLines: List<String>,
    @SerialName("translated_title") val translatedTitle: String? = null,
    val style: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
)
