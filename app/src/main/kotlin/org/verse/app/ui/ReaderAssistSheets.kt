package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.verse.app.PromptStyle
import org.verse.app.R
import org.verse.app.ReaderPrefs
import org.verse.app.ShareCardDraft
import org.verse.app.TranslationConfig
import org.verse.app.TranslationEngine
import org.verse.app.TranslationLayout
import org.verse.app.TranslationProviderId
import org.verse.app.translationHash
import org.verse.library.AiTranslation
import org.verse.library.pack.PackPoem

/** Unified translation model displayed inside ReaderScreen (preset pack rendition or cached BYOK/AI rendition). */
data class ActiveTranslation(
    val targetLang: String,
    val credit: String,
    val translatedTitle: String?,
    val translatedLines: List<String>,
    val isAi: Boolean,
)

/**
 * Partial-height Apple HIG frosted sheet for offline notes + BYOK AI contextual explanation
 * (PLAN §2.2 Module 6). Opens at ~45% height so the poem stays visible above, expandable to 85%.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextExplainSheet(
    poem: PackPoem,
    initialLineIndex: Int,
    initialPhrase: String,
    poemFont: FontFamily,
    aiConfigured: Boolean,
    explaining: Boolean,
    aiText: String,
    aiError: String?,
    onRequestAi: (phrase: String, stanzaContext: String) -> Unit,
    onClearAi: () -> Unit,
    onSaveExcerpt: (phrase: String, lineIndex: Int, explanation: String?) -> Unit,
    onMakeCard: (ShareCardDraft) -> Unit,
    onOpenTranslationSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val nonBlankIndices = remember(poem.canonicalKey) {
        poem.lines.mapIndexedNotNull { idx, line -> idx.takeIf { line.isNotBlank() } }
    }
    var activeLineIndex by remember(poem.canonicalKey, initialLineIndex) {
        val valid = initialLineIndex.takeIf { it in poem.lines.indices && poem.lines[it].isNotBlank() }
            ?: nonBlankIndices.firstOrNull() ?: 0
        mutableIntStateOf(valid)
    }
    var phrase by remember(poem.canonicalKey, initialPhrase, initialLineIndex) {
        mutableStateOf(initialPhrase.ifBlank { poem.lines.getOrNull(activeLineIndex).orEmpty().trim() })
    }
    val stanzaContext = remember(poem.canonicalKey, activeLineIndex) {
        extractStanzaContext(poem.lines, activeLineIndex)
    }
    val offlineNotes = remember(poem.canonicalKey, phrase) {
        TranslationEngine.lookupOfflineNotes(poem, phrase)
    }

    // Opening the offline notes must never send a poem to a provider or incur a charge.
    DisposableEffect(poem.canonicalKey) {
        onDispose { onClearAi() }
    }

    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        shape = SheetShape,
        containerColor = colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.context_explain_title),
                    style = VerseType.title3,
                    color = colors.label,
                    modifier = Modifier.weight(1f),
                )
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }

            // Quick line selector strip so readers can inspect any line without leaving the sheet
            if (nonBlankIndices.size > 1) {
                LazyRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VerseSpace.page, vertical = 6.dp),
                    state = rememberLazyListState(nonBlankIndices.indexOf(activeLineIndex).coerceAtLeast(0)),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(nonBlankIndices, key = { _, idx -> idx }) { pos, idx ->
                        val picked = idx == activeLineIndex
                        val linePreview = poem.lines[idx].trim().take(12)
                        Box(
                            Modifier
                                .heightIn(min = 36.dp)
                                .clip(CapsuleShape)
                                .background(if (picked) colors.accent else colors.fill)
                                .clickable {
                                    haptics(Haptic.Tick)
                                    onClearAi()
                                    activeLineIndex = idx
                                    phrase = poem.lines[idx].trim()
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${pos + 1}. $linePreview",
                                style = VerseType.caption.copy(fontFamily = poemFont, fontWeight = FontWeight.Medium),
                                color = if (picked) Color.White else colors.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Editable selected phrase field
            OutlinedTextField(
                value = phrase,
                textStyle = VerseType.body.copy(fontFamily = poemFont),
                onValueChange = {
                    if (it.length <= 160 || it.length < phrase.length) {
                        onClearAi()
                        phrase = it
                    }
                },
                label = { Text(stringResource(R.string.context_phrase_label)) },
                singleLine = false,
                maxLines = 2,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 6.dp),
            )

            // 1. Offline Notes section (always works in airplane mode)
            SectionHeader(stringResource(R.string.offline_notes_section))
            Column(
                Modifier
                    .padding(horizontal = VerseSpace.page)
                    .fillMaxWidth()
                    .clip(GroupShape)
                    .background(colors.surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (offlineNotes.isNotEmpty()) {
                    offlineNotes.forEach { match ->
                        Text(match.note, style = VerseType.subhead, color = colors.label)
                    }
                } else if (poem.notes.isNotEmpty()) {
                    Text(
                        stringResource(R.string.offline_notes_general),
                        style = VerseType.caption,
                        color = colors.secondaryLabel,
                    )
                    poem.notes.take(3).forEach { note ->
                        Text(note, style = VerseType.footnote, color = colors.secondaryLabel)
                    }
                } else {
                    Text(
                        stringResource(R.string.offline_notes_empty),
                        style = VerseType.footnote,
                        color = colors.secondaryLabel,
                    )
                }
            }

            // 2. BYOK AI Literary Context Explanation section
            SectionHeader(stringResource(R.string.ai_explain_section))
            Column(
                Modifier
                    .padding(horizontal = VerseSpace.page)
                    .fillMaxWidth()
                    .clip(GroupShape)
                    .background(colors.surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    !aiConfigured -> {
                        Text(
                            stringResource(R.string.ai_explain_unconfigured),
                            style = VerseType.subhead,
                            color = colors.secondaryLabel,
                        )
                        SecondaryButton(
                            text = stringResource(R.string.configure_translation_engines),
                            icon = VerseIcons.Key,
                            onClick = {
                                onDismiss()
                                onOpenTranslationSettings()
                            },
                        )
                    }
                    else -> {
                        if (explaining) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!inkDisplay) CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                )
                                Text(
                                    stringResource(R.string.ai_streaming),
                                    style = VerseType.footnote,
                                    color = colors.secondaryLabel,
                                )
                            }
                        }
                        if (aiText.isNotBlank()) {
                            Text(
                                aiText,
                                style = VerseType.subhead.copy(lineHeight = 23.sp),
                                color = colors.label,
                            )
                        }
                        if (!aiError.isNullOrBlank()) {
                            Text(
                                aiError,
                                style = VerseType.footnote,
                                color = colors.destructive,
                            )
                        }
                        if (!explaining) {
                            SecondaryButton(
                                text = stringResource(if (aiText.isBlank()) R.string.ai_explain_now else R.string.ai_explain_again),
                                icon = VerseIcons.Sparkle,
                                onClick = {
                                    if (phrase.isBlank()) return@SecondaryButton
                                    haptics(Haptic.Tick)
                                    onRequestAi(phrase, stanzaContext)
                                },
                            )
                        }
                    }
                }
            }

            // Footer actions: Save as Excerpt (with explanation) or Make Share Card
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.excerpt_make_card),
                    icon = VerseIcons.Share,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (phrase.isBlank()) return@SecondaryButton
                        haptics(Haptic.Tick)
                        onMakeCard(
                            ShareCardDraft(
                                title = poem.title,
                                author = poem.author,
                                era = poem.era,
                                lang = poem.lang,
                                lines = phrase.lines().filter { it.isNotBlank() }.ifEmpty { listOf(phrase) },
                            ),
                        )
                    },
                )
                PrimaryButton(
                    text = stringResource(R.string.save_as_excerpt),
                    icon = VerseIcons.Quote,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (phrase.isBlank()) return@PrimaryButton
                        haptics(Haptic.Confirm)
                        val explanationToSave = aiText.takeIf { it.isNotBlank() && !explaining && aiError == null }
                            ?: offlineNotes.joinToString("\n") { it.note }.takeIf { it.isNotBlank() }
                        onSaveExcerpt(phrase, activeLineIndex, explanationToSave)
                    },
                )
            }
        }
    }
}

/**
 * Translation control sheet in Reader: switches layout, chooses among preset renditions and
 * cached BYOK/AI renditions, or triggers a fresh BYOK/AI SSE streaming translation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderTranslationSheet(
    poem: PackPoem,
    readerPrefs: ReaderPrefs,
    translationConfig: TranslationConfig,
    presetCount: Int,
    presetIndex: Int,
    presetCredit: String?,
    aiTranslations: List<AiTranslation>,
    history: List<AiTranslation>,
    selectedAiKey: String?,
    providerConfigured: Boolean,
    translating: Boolean,
    streamingPreview: String,
    translateError: String?,
    onSelectLayout: (TranslationLayout) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSelectAi: (AiTranslation) -> Unit,
    onDeleteAi: (AiTranslation) -> Unit,
    onRunTranslate: (targetLang: String, style: PromptStyle) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val uiLanguage = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val defaultTarget = remember(poem.canonicalKey, translationConfig.targetLang, uiLanguage) {
        TranslationEngine.resolveTargetLang(poem.lang, translationConfig.targetLang, uiLanguage)
    }
    var targetLang by remember(poem.canonicalKey, defaultTarget) { mutableStateOf(defaultTarget) }
    var style by remember(translationConfig.promptStyle) { mutableStateOf(translationConfig.promptStyle) }
    val recipe = remember(translationConfig, targetLang, style) { translationConfig.translationHash(targetLang, style) }
    val cached = aiTranslations.firstOrNull { it.configHash == recipe }

    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.translation_sheet_title),
                    style = VerseType.title3,
                    color = colors.label,
                    modifier = Modifier.weight(1f),
                )
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }

            // Display layout segmented control
            if (presetCount > 0 || aiTranslations.isNotEmpty()) {
                SectionHeader(stringResource(R.string.translation_layout))
                Box(Modifier.padding(horizontal = VerseSpace.page)) {
                    SegmentedControl(
                        options = listOf(
                            stringResource(R.string.translation_below),
                            stringResource(R.string.translation_interlinear),
                            stringResource(R.string.translation_hidden),
                        ),
                        selected = readerPrefs.translation.ordinal,
                        onSelect = { idx ->
                            haptics(Haptic.Tick)
                            onSelectLayout(TranslationLayout.entries[idx])
                        },
                    )
                }
            }

            // Preset & Cached AI renditions list
            if (presetCount > 0 || aiTranslations.isNotEmpty()) {
                SectionHeader(stringResource(R.string.available_translations))
                val rows = buildList<@Composable () -> Unit> {
                    if (presetCount > 0) {
                        add {
                            val active = selectedAiKey == null
                            GroupRow(
                                title = presetCredit ?: stringResource(R.string.preset_translation),
                                subtitle = if (presetCount > 1) {
                                    stringResource(R.string.next_translation, presetIndex + 1, presetCount)
                                } else stringResource(R.string.offline_preset_badge),
                                icon = VerseIcons.Pack,
                                onClick = {
                                    haptics(Haptic.Tick)
                                    val next = if (active && presetCount > 1) (presetIndex + 1) % presetCount else presetIndex
                                    onSelectPreset(next)
                                },
                                trailing = {
                                    if (active) VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 18.dp)
                                },
                            )
                        }
                    }
                    aiTranslations.forEach { ai ->
                        val active = selectedAiKey == ai.configHash
                        add {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics(Haptic.Tick)
                                        onSelectAi(ai)
                                    }
                                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VerseIcon(VerseIcons.Sparkle, null, tint = colors.accent, size = 20.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ai.translatorCredit, style = VerseType.body, color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${ai.targetLang} · ${stringResource(if (ai == cached) R.string.cached_offline_badge else R.string.cached_other_config)}",
                                        style = VerseType.caption,
                                        color = colors.secondaryLabel,
                                    )
                                }
                                if (active) {
                                    VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 18.dp)
                                }
                                CircleButton(
                                    icon = VerseIcons.Trash,
                                    description = stringResource(R.string.delete),
                                    size = 40.dp,
                                    iconSize = 16.dp,
                                    tint = colors.destructive,
                                    onClick = { onDeleteAi(ai) },
                                )
                            }
                        }
                    }
                }
                InsetGroup(rows = rows)
            }

            // Generate new BYOK / AI translation
            SectionHeader(stringResource(R.string.byok_translate_section))
            Column(
                Modifier
                    .padding(horizontal = VerseSpace.page)
                    .fillMaxWidth()
                    .clip(GroupShape)
                    .background(colors.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(providerLabelRes(translationConfig.provider)),
                        style = VerseType.headline,
                        color = colors.label,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.settings_action),
                        style = VerseType.footnote.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent,
                        modifier = Modifier
                            .clip(CapsuleShape)
                            .clickable {
                                onDismiss()
                                onOpenSettings()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                // Target language toggle
                SegmentedControl(
                    options = listOf(stringResource(R.string.lang_zh_hans), stringResource(R.string.lang_en)),
                    selected = if (targetLang.startsWith("zh")) 0 else 1,
                    onSelect = { idx -> targetLang = if (idx == 0) "zh-Hans" else "en" },
                )

                // Poetry style selector (for OpenAI-compatible LLMs)
                if (translationConfig.provider == TranslationProviderId.OPENAI) {
                    SegmentedControl(
                        options = listOf(
                            stringResource(R.string.style_literal),
                            stringResource(R.string.style_poetic),
                            stringResource(R.string.style_vernacular),
                        ),
                        selected = style.ordinal,
                        onSelect = { idx -> style = PromptStyle.entries[idx] },
                    )
                }

                if (translating) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!inkDisplay) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
                        Text(stringResource(R.string.translating_live), style = VerseType.footnote, color = colors.secondaryLabel)
                    }
                    if (streamingPreview.isNotBlank()) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                        Text(
                            streamingPreview,
                            style = VerseType.subhead.copy(lineHeight = 23.sp),
                            color = colors.label,
                        )
                    }
                } else {
                    if (!translateError.isNullOrBlank()) {
                        Text(translateError, style = VerseType.footnote, color = colors.destructive)
                    }
                    if (cached != null) {
                        PrimaryButton(
                            text = stringResource(R.string.use_cached_translation),
                            icon = VerseIcons.Check,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onSelectAi(cached)
                                onDismiss()
                            },
                        )
                    } else if (providerConfigured) {
                        PrimaryButton(
                            text = stringResource(R.string.translate_now),
                            icon = VerseIcons.Translate,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics(Haptic.Confirm)
                                onRunTranslate(targetLang, style)
                            },
                        )
                    } else {
                        Text(
                            stringResource(R.string.byok_provider_unconfigured),
                            style = VerseType.footnote,
                            color = colors.secondaryLabel,
                        )
                        SecondaryButton(
                            text = stringResource(R.string.configure_translation_engines),
                            icon = VerseIcons.Key,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onDismiss()
                                onOpenSettings()
                            },
                        )
                    }
                }
            }
            if (history.isNotEmpty()) {
                SectionHeader(stringResource(R.string.translation_history))
                SectionFooter(stringResource(R.string.translation_history_detail), Modifier.padding(horizontal = VerseSpace.page))
                history.forEach { ai ->
                    var expanded by remember(ai) { mutableStateOf(false) }
                    Column(
                        Modifier.padding(horizontal = VerseSpace.page, vertical = 4.dp)
                            .fillMaxWidth().clip(GroupShape).background(colors.surface)
                            .clickable { expanded = !expanded }.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ai.translatorCredit, style = VerseType.subhead, color = colors.label)
                                val date = remember(ai.createdAt) {
                                    java.text.DateFormat.getDateTimeInstance(
                                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT,
                                    ).format(java.util.Date(ai.createdAt))
                                }
                                Text("${ai.targetLang} · $date", style = VerseType.caption, color = colors.secondaryLabel)
                            }
                            CircleButton(
                                icon = VerseIcons.Trash, description = stringResource(R.string.delete),
                                size = 40.dp, iconSize = 16.dp, tint = colors.destructive, onClick = { onDeleteAi(ai) },
                            )
                        }
                        if (expanded) {
                            Text(
                                (listOfNotNull(ai.translatedTitle) + ai.translatedLines).joinToString("\n"),
                                style = VerseType.body, color = colors.label, modifier = Modifier.padding(end = 10.dp, top = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun providerLabelRes(provider: TranslationProviderId): Int = when (provider) {
    TranslationProviderId.OPENAI -> R.string.provider_openai
    TranslationProviderId.AZURE -> R.string.provider_azure
    TranslationProviderId.GOOGLE -> R.string.provider_google
    TranslationProviderId.DEEPL -> R.string.provider_deepl
    TranslationProviderId.YOUDAO -> R.string.provider_youdao
    TranslationProviderId.LIBRETRANSLATE -> R.string.provider_libretranslate
}

internal fun extractStanzaContext(lines: List<String>, lineIndex: Int): String {
    if (lines.isEmpty() || lineIndex !in lines.indices) return ""
    var start = lineIndex
    while (start > 0 && lines[start - 1].isNotBlank() && lineIndex - start < 4) start--
    var end = lineIndex
    while (end < lines.lastIndex && lines[end + 1].isNotBlank() && end - lineIndex < 4) end++
    return lines.subList(start, end + 1).joinToString("\n")
}
