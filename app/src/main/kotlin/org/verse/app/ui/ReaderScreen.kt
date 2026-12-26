package org.verse.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.verse.app.PromptStyle
import org.verse.app.R
import org.verse.app.ReaderPrefs
import org.verse.app.ReaderState
import org.verse.app.ShareCardDraft
import org.verse.app.TranslationConfig
import org.verse.app.TranslationEngine
import org.verse.app.TranslationLayout
import org.verse.app.translationHash
import org.verse.library.AiTranslation
import org.verse.library.Anthology

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: ReaderState?,
    savedLine: Int,
    onSaveLine: (Long, Int) -> Unit,
    favorite: Boolean,
    anthologies: List<Anthology>,
    poemAnthologyIds: Set<String>,
    aiTranslations: List<AiTranslation>,
    translationConfig: TranslationConfig,
    providerConfigured: Boolean,
    aiExplainerConfigured: Boolean,
    translating: Boolean,
    streamingTranslation: String,
    translateError: String?,
    explaining: Boolean,
    explainText: String,
    explainError: String?,
    readerPrefs: ReaderPrefs,
    darkChrome: Boolean,
    zhFont: FontFamily,
    enFont: FontFamily,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAnthology: (String, Boolean) -> Unit,
    onCreateAnthology: (String, String, String) -> Unit,
    onSaveExcerpt: (String, Int, Int, String?, String?) -> Unit,
    onShareCard: (ShareCardDraft) -> Unit,
    onChangeTranslation: (Int) -> Unit,
    onRunTranslate: (targetLang: String, style: PromptStyle) -> Unit,
    onDeleteAiTranslation: (AiTranslation) -> Unit,
    onExplainPhrase: (phrase: String, stanzaContext: String) -> Unit,
    onClearExplain: () -> Unit,
    onUpdateReaderPrefs: ((ReaderPrefs) -> ReaderPrefs) -> Unit,
    onOpenFonts: () -> Unit,
    onOpenTranslationSettings: () -> Unit,
) {
    val inkDisplay = LocalInkDisplay.current
    val palette = if (inkDisplay) readerPrefs.theme.inkPalette() else readerPrefs.theme.palette(darkChrome, Verse.colors)
    val bgColor by animateColorAsState(palette.background, VerseMotion.quick(), label = "reader-bg")
    val glass = rememberGlassState()
    val haptics = rememberHaptics()

    var chromeVisible by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    var excerptOpen by remember { mutableStateOf(false) }
    var anthologyOpen by remember { mutableStateOf(false) }
    var translateSheetOpen by remember { mutableStateOf(false) }
    var explainOpen by remember { mutableStateOf(false) }
    var explainSeedLine by remember { mutableIntStateOf(0) }
    var explainSeedPhrase by remember { mutableStateOf("") }
    val listState = key(state?.route) { rememberLazyListState(initialFirstVisibleItemIndex = savedLine) }

    val poem = state?.reading?.poem
    val presetTranslation = state?.reading?.translation
    val translationCount = state?.reading?.translationCount ?: 0
    val translationIndex = state?.reading?.translationIndex ?: 0

    val sourceHash = state?.sourceHash
    val (editions, history) = remember(sourceHash, aiTranslations) {
        aiTranslations.partition { it.sourceHash == sourceHash }
    }
    var selectedAiKey by remember(sourceHash, translationConfig) { mutableStateOf<String?>(null) }
    var requestedKey by remember(sourceHash, translationConfig) { mutableStateOf<String?>(null) }
    val uiLanguage = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    // Auto-select only the exact default recipe or the translation the reader just requested.
    LaunchedEffect(uiLanguage, sourceHash, editions, presetTranslation, translationConfig, requestedKey) {
        if (selectedAiKey != null && editions.none { it.configHash == selectedAiKey }) {
            selectedAiKey = null
        }
        if (requestedKey != null && editions.any { it.configHash == requestedKey }) {
            selectedAiKey = requestedKey
            requestedKey = null
        } else if (selectedAiKey == null && presetTranslation == null && poem != null) {
            val lang = TranslationEngine.resolveTargetLang(poem.lang, translationConfig.targetLang, uiLanguage)
            val preferred = translationConfig.translationHash(lang, translationConfig.promptStyle)
            selectedAiKey = editions.firstOrNull { it.configHash == preferred }?.configHash
        }
    }
    val selectedAi = remember(editions, selectedAiKey) {
        selectedAiKey?.let { key -> editions.firstOrNull { it.configHash == key } }
    }
    val translation: ActiveTranslation? = remember(presetTranslation, selectedAi) {
        when {
            selectedAi != null -> ActiveTranslation(
                targetLang = selectedAi.targetLang,
                credit = selectedAi.translatorCredit,
                translatedTitle = selectedAi.translatedTitle,
                translatedLines = selectedAi.translatedLines,
                isAi = true,
            )
            presetTranslation != null -> ActiveTranslation(
                targetLang = presetTranslation.targetLang,
                credit = presetTranslation.translatorCredit,
                translatedTitle = presetTranslation.translatedTitle,
                translatedLines = presetTranslation.translatedLines,
                isAi = false,
            )
            else -> null
        }
    }
    val totalRenditions = translationCount + editions.size

    val hitLines = state?.hitLines.orEmpty()

    // Track focused non-blank line for Line Guide (PLAN §3.2)
    val contentLineIndices = remember(sourceHash) {
        poem?.lines?.mapIndexedNotNull { idx, line -> idx.takeIf { line.isNotBlank() } }.orEmpty()
    }
    var focusCursor by remember(state?.route) {
        mutableIntStateOf(contentLineIndices.indexOfFirst { it >= savedLine - 1 }.coerceAtLeast(0))
    }
    val focusedLineIndex = contentLineIndices.getOrNull(focusCursor) ?: -1

    // Auto-scroll to first matched line when opened from Search
    LaunchedEffect(state?.route, hitLines) {
        if (savedLine > 0) return@LaunchedEffect
        val firstHit = hitLines.minOrNull() ?: return@LaunchedEffect
        // Header item is index 0; lines start at index 1.
        if (inkDisplay) listState.scrollToItem(firstHit + 1, -140)
        else listState.animateScrollToItem(index = firstHit + 1, scrollOffset = -140)
    }

    LaunchedEffect(state?.route, listState) {
        val id = state?.route?.id ?: return@LaunchedEffect
        snapshotFlow { if (listState.isScrollInProgress) null else listState.firstVisibleItemIndex }
            .collect { line -> if (line != null) onSaveLine(id, line) }
    }

    val titleCollapsed by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120 }
    }
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageScope = rememberCoroutineScope()
    // Keep controls outside the scroll viewport so a floating pill never cuts through a verse.
    val canvasTop = if (inkDisplay) topInset + (if (chromeVisible) 52.dp else 0.dp) else 0.dp
    val canvasBottom = if (inkDisplay) {
        bottomInset + (if (chromeVisible) 78.dp else 0.dp) +
            (if (readerPrefs.lineGuide && contentLineIndices.size > 1) 62.dp else 0.dp)
    } else 0.dp
    fun stepGuide(next: Int) {
        focusCursor = next
        if (!inkDisplay) return
        val target = contentLineIndices[next] + 1
        val layout = listState.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == target }
        if (item == null || item.offset < layout.viewportStartOffset ||
            item.offset + item.size > layout.viewportEndOffset) {
            pageScope.launch { listState.scrollToItem(target, -layout.viewportSize.height / 4) }
        }
    }
    val horizontalMargin = ReaderPrefs.MARGINS[readerPrefs.margin.coerceIn(ReaderPrefs.MARGINS.indices)].dp

    Box(
        Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        GlassSource(glass, Modifier.fillMaxSize(), backdrop = bgColor) {
            if (poem == null) {
                Box(Modifier.fillMaxSize())
            } else {
                val zh = VerseTypography.isChinese(poem.lang)
                val poemFont = if (zh) zhFont else enFont
                val centered = remember(sourceHash, readerPrefs.translation, translation != null) {
                    VerseTypography.shouldCenter(poem.lang, poem.lines) &&
                        !(translation != null && readerPrefs.translation == TranslationLayout.INTERLINEAR)
                }
                val textAlign = when (readerPrefs.alignment) {
                    org.verse.app.TextAlignment.AUTO -> if (centered) TextAlign.Center else TextAlign.Start
                    org.verse.app.TextAlignment.START -> TextAlign.Start
                    org.verse.app.TextAlignment.CENTER -> TextAlign.Center
                }
                val verseStyle = VerseTypography.verseStyle(poem.lang, readerPrefs, palette, poemFont).copy(textAlign = textAlign)
                val titleStyle = VerseTypography.titleStyle(poem.lang, readerPrefs, palette, poemFont, textAlign)

                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = canvasTop, bottom = canvasBottom)
                            .pointerInput(listState, readerPrefs.lineGuide, contentLineIndices, verseStyle.lineHeight) {
                                detectTapGestures(
                                    onTap = { tap ->
                                        val direction = when {
                                            !inkDisplay -> 0
                                            tap.x < size.width * 0.28f -> -1
                                            tap.x > size.width * 0.72f -> 1
                                            else -> 0
                                        }
                                        if (direction == 0) {
                                            chromeVisible = !chromeVisible
                                        } else {
                                            // Overlap at least one typeset line at the selected font scale.
                                            val overlap = verseStyle.lineHeight.toPx() * 1.5f + 8.dp.toPx()
                                            val distance = (size.height - overlap).coerceAtLeast(size.height / 3f)
                                            pageScope.launch { listState.scrollBy(direction * distance) }
                                        }
                                    },
                                )
                            },
                        contentPadding = PaddingValues(
                            top = if (inkDisplay) 20.dp else topInset + 72.dp,
                            bottom = if (inkDisplay) 26.dp else bottomInset + 104.dp,
                            start = horizontalMargin,
                            end = horizontalMargin,
                        ),
                    ) {
                        // Poem Title & Author Header
                        item(key = "header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)
                                    .padding(bottom = 28.dp),
                                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                            ) {
                                Text(poem.title, style = titleStyle, modifier = Modifier.fillMaxWidth())
                                poem.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        sub,
                                        style = VerseType.headline.copy(
                                            fontFamily = poemFont,
                                            fontWeight = FontWeight.Normal,
                                            textAlign = textAlign,
                                        ),
                                        color = palette.secondary,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                val byline = poemCredit(
                                    listOfNotNull(poem.era, poem.author).joinToString(" · "), poemFont, poem.form,
                                )
                                Text(
                                    byline,
                                    style = VerseType.subhead.copy(textAlign = textAlign),
                                    color = palette.secondary,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // Poem Lines (with optional interlinear translation & Line Guide focus)
                        val interlinear = translation != null && readerPrefs.translation == TranslationLayout.INTERLINEAR
                        val transStyle = if (translation != null) {
                            val tZh = VerseTypography.isChinese(translation.targetLang)
                            VerseTypography.verseStyle(
                                lang = translation.targetLang,
                                prefs = readerPrefs,
                                palette = palette,
                                fontFamily = if (tZh) zhFont else enFont,
                                baseSizeSp = 15.5f,
                            ).copy(color = palette.secondary, textAlign = textAlign)
                        } else null

                        itemsIndexed(poem.lines, key = { idx, _ -> "line-$idx" }) { index, line ->
                            if (line.isBlank()) {
                                Spacer(Modifier.height(20.dp))
                            } else {
                                val isHit = index in hitLines
                                val isFocused = !readerPrefs.lineGuide || index == focusedLineIndex
                                val lineAlpha by animateFloatAsState(
                                    if (isFocused) 1f else if (inkDisplay) 0.62f else 0.24f,
                                    VerseMotion.quick(),
                                    label = "line-alpha",
                                )
                                val band = when {
                                    readerPrefs.lineGuide && index == focusedLineIndex -> palette.highlight
                                    isHit -> palette.highlight
                                    else -> Color.Transparent
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(lineAlpha)
                                        .clip(ContinuousShape(10.dp))
                                        .background(band)
                                        .then(
                                            if (readerPrefs.lineGuide) {
                                                Modifier.clickable {
                                                    val pos = contentLineIndices.indexOf(index)
                                                    if (pos >= 0) {
                                                        focusCursor = pos
                                                        haptics(Haptic.Tick)
                                                    }
                                                }
                                            } else Modifier,
                                        )
                                        .padding(
                                            horizontal = if (band != Color.Transparent) 8.dp else 0.dp,
                                            vertical = if (interlinear) 6.dp else 3.dp,
                                        ),
                                ) {
                                    VerseLine(line, style = verseStyle, modifier = Modifier.fillMaxWidth())
                                    if (interlinear && transStyle != null) {
                                        val paired = translation.translatedLines.getOrNull(index)
                                        if (!paired.isNullOrBlank()) {
                                            Spacer(Modifier.height(3.dp))
                                            VerseLine(paired, style = transStyle, modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                            }
                        }

                        // Translator details remain available in the translation sheet.
                        if (interlinear && totalRenditions > 1) {
                            item(key = "interlinear-switch") {
                                Column(Modifier.fillMaxWidth().padding(top = 20.dp).alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)) {
                                    TranslationHeaderBar(
                                        index = translationIndex,
                                        count = totalRenditions,
                                        palette = palette,
                                        onNext = {
                                            if (selectedAi == null && translationCount > 1 && editions.isEmpty()) {
                                                onChangeTranslation((translationIndex + 1) % translationCount)
                                            } else {
                                                translateSheetOpen = true
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Below Translation section
                        if (translation != null && readerPrefs.translation == TranslationLayout.BELOW) {
                            val tZh = VerseTypography.isChinese(translation.targetLang)
                            val tFont = if (tZh) zhFont else enFont
                            val tStyle = VerseTypography.verseStyle(translation.targetLang, readerPrefs, palette, tFont, baseSizeSp = 17.5f)
                                .copy(textAlign = if (readerPrefs.alignment == org.verse.app.TextAlignment.CENTER) TextAlign.Center else TextAlign.Start)
                            item(key = "trans-header") {
                                Column(Modifier.fillMaxWidth().alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)) {
                                    Spacer(Modifier.height(36.dp))
                                    HorizontalDivider(thickness = 0.5.dp, color = palette.secondary.copy(alpha = 0.28f))
                                    Spacer(Modifier.height(22.dp))
                                    TranslationHeaderBar(
                                        index = translationIndex,
                                        count = totalRenditions,
                                        palette = palette,
                                        onNext = {
                                            if (selectedAi == null && translationCount > 1 && editions.isEmpty()) {
                                                onChangeTranslation((translationIndex + 1) % translationCount)
                                            } else {
                                                translateSheetOpen = true
                                            }
                                        },
                                    )
                                    translation.translatedTitle?.takeIf { it.isNotBlank() }?.let { tTitle ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            tTitle,
                                            style = VerseType.title2.copy(
                                                fontFamily = tFont,
                                                fontWeight = palette.titleWeight,
                                                localeList = VerseTypography.localeListFor(translation.targetLang),
                                            ),
                                            color = palette.text,
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))
                                }
                            }
                            itemsIndexed(translation.translatedLines, key = { idx, _ -> "tline-$idx" }) { _, line ->
                                if (line.isBlank()) {
                                    Spacer(Modifier.height(16.dp))
                                } else {
                                    VerseLine(
                                        line,
                                        style = tStyle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)
                                            .padding(vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        // Poem Notes
                        if (poem.notes.isNotEmpty()) {
                            item(key = "notes-header") {
                                Column(Modifier.fillMaxWidth().alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)) {
                                    Spacer(Modifier.height(36.dp))
                                    HorizontalDivider(thickness = 0.5.dp, color = palette.secondary.copy(alpha = 0.28f))
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        stringResource(R.string.notes).uppercase(),
                                        style = VerseType.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                                        color = palette.secondary,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                            itemsIndexed(poem.notes, key = { idx, _ -> "note-$idx" }) { _, note ->
                                Text(
                                    note,
                                    style = VerseType.subhead.copy(lineHeight = 23.sp),
                                    color = palette.secondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(if (!readerPrefs.lineGuide) 1f else if (inkDisplay) 0.62f else 0.35f)
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }

                    }
                }
            }
        }

        // Top floating glass chrome
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(VerseMotion.quick()) + slideInVertically(VerseMotion.spring()) { -it / 2 },
            exit = fadeOut(VerseMotion.quick()) + slideOutVertically(VerseMotion.quick()) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            GlassSurface(
                state = glass,
                shape = RectangleShape,
                tint = palette.chrome,
                fallback = palette.background.copy(alpha = 0.94f),
                stroke = Color.Transparent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(
                        icon = VerseIcons.Back,
                        description = stringResource(R.string.back),
                        tint = palette.text,
                        onClick = onBack,
                    )
                    Text(
                        text = if (titleCollapsed) poem?.title.orEmpty() else "",
                        style = VerseType.headline.copy(
                            fontFamily = if (poem != null && VerseTypography.isChinese(poem.lang)) zhFont else enFont,
                        ),
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    CircleButton(
                        icon = VerseIcons.BookmarkPlus,
                        description = stringResource(R.string.add_to_anthology),
                        tint = if (poemAnthologyIds.isNotEmpty()) palette.accent else palette.text,
                        container = if (inkDisplay && poemAnthologyIds.isNotEmpty()) palette.highlight else null,
                        onClick = {
                            haptics(Haptic.Tick)
                            anthologyOpen = true
                        },
                    )
                    CircleButton(
                        icon = if (favorite) VerseIcons.HeartFilled else VerseIcons.Heart,
                        description = stringResource(if (favorite) R.string.unfavorite else R.string.favorite),
                        tint = if (favorite) palette.accent else palette.text,
                        onClick = {
                            haptics(Haptic.Confirm)
                            onToggleFavorite()
                        },
                    )
                }
            }
        }

        // Line Guide step pill when active
        AnimatedVisibility(
            visible = readerPrefs.lineGuide && contentLineIndices.size > 1,
            enter = fadeIn(VerseMotion.quick()),
            exit = fadeOut(VerseMotion.quick()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset + if (chromeVisible) 80.dp else 18.dp),
        ) {
            GlassSurface(
                state = glass,
                shape = CapsuleShape,
                tint = palette.chrome,
                fallback = palette.background.copy(alpha = 0.94f),
                stroke = palette.secondary.copy(alpha = 0.25f),
            ) {
                Row(
                    Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CircleButton(
                        icon = VerseIcons.Back,
                        description = stringResource(R.string.previous_line),
                        tint = if (focusCursor > 0) palette.text else palette.secondary.copy(alpha = 0.4f),
                        onClick = {
                            if (focusCursor > 0) {
                                stepGuide(focusCursor - 1)
                                haptics(Haptic.Tick)
                            }
                        },
                    )
                    Text(
                        "${focusCursor + 1} / ${contentLineIndices.size}",
                        style = VerseType.footnote.copy(fontWeight = FontWeight.Medium),
                        color = palette.text,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    CircleButton(
                        icon = VerseIcons.Chevron,
                        description = stringResource(R.string.next_line),
                        tint = if (focusCursor < contentLineIndices.lastIndex) palette.text else palette.secondary.copy(alpha = 0.4f),
                        onClick = {
                            if (focusCursor < contentLineIndices.lastIndex) {
                                stepGuide(focusCursor + 1)
                                haptics(Haptic.Tick)
                            }
                        },
                    )
                }
            }
        }

        // Bottom floating Apple Books–style tool capsule
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(VerseMotion.quick()) + slideInVertically(VerseMotion.spring()) { it / 2 },
            exit = fadeOut(VerseMotion.quick()) + slideOutVertically(VerseMotion.quick()) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset + 14.dp),
        ) {
            GlassSurface(
                state = glass,
                shape = CapsuleShape,
                tint = palette.chrome,
                fallback = palette.background.copy(alpha = 0.94f),
                stroke = palette.secondary.copy(alpha = 0.22f),
                modifier = Modifier.shadow(
                    elevation = if (inkDisplay) 0.dp else 10.dp,
                    shape = CapsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (palette.dark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (palette.dark) 0.45f else 0.14f),
                ),
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val transActive = translation != null && readerPrefs.translation != TranslationLayout.HIDDEN
                    CircleButton(
                        icon = VerseIcons.Translate,
                        description = stringResource(R.string.translation_sheet_title),
                        tint = if (transActive) palette.accent else palette.text,
                        container = if (inkDisplay && transActive) palette.highlight else null,
                        onClick = {
                            haptics(Haptic.Tick)
                            translateSheetOpen = true
                        },
                    )
                    CircleButton(
                        icon = VerseIcons.Sparkle,
                        description = stringResource(R.string.context_explain_title),
                        tint = palette.text,
                        onClick = {
                            val currentPoem = poem ?: return@CircleButton
                            haptics(Haptic.Tick)
                            val lineIdx = focusedLineIndex.takeIf { it >= 0 }
                                ?: contentLineIndices.firstOrNull() ?: 0
                            explainSeedLine = lineIdx
                            explainSeedPhrase = currentPoem.lines.getOrNull(lineIdx).orEmpty().trim()
                            onClearExplain()
                            explainOpen = true
                        },
                    )
                    CircleButton(
                        icon = VerseIcons.Quote,
                        description = stringResource(R.string.excerpt_action),
                        tint = palette.text,
                        onClick = {
                            haptics(Haptic.Tick)
                            excerptOpen = true
                        },
                    )
                    CircleButton(
                        icon = VerseIcons.Share,
                        description = stringResource(R.string.share_card_title),
                        tint = palette.text,
                        onClick = {
                            val currentPoem = poem ?: return@CircleButton
                            haptics(Haptic.Tick)
                            val nonBlank = currentPoem.lines.filter { it.isNotBlank() }
                            val previewLines = if (nonBlank.size <= 14) currentPoem.lines else currentPoem.lines.take(10).dropLastWhile { it.isBlank() }
                            val transLines = translation?.translatedLines?.take(previewLines.size).orEmpty()
                            onShareCard(
                                ShareCardDraft(
                                    title = currentPoem.title,
                                    author = currentPoem.author,
                                    era = currentPoem.era,
                                    lang = currentPoem.lang,
                                    lines = previewLines,
                                    translatedLines = transLines,
                                    translatedLang = translation?.targetLang,
                                    translatorCredit = translation?.credit,
                                ),
                            )
                        },
                    )
                    CircleButton(
                        icon = VerseIcons.LineGuide,
                        description = stringResource(R.string.line_guide),
                        tint = if (readerPrefs.lineGuide) palette.accent else palette.text,
                        container = if (inkDisplay && readerPrefs.lineGuide) palette.highlight else null,
                        onClick = {
                            haptics(Haptic.Tick)
                            onUpdateReaderPrefs { it.copy(lineGuide = !it.lineGuide) }
                        },
                    )
                    CircleButton(
                        icon = VerseIcons.TextSize,
                        description = stringResource(R.string.themes_and_settings),
                        tint = palette.text,
                        onClick = {
                            haptics(Haptic.Tick)
                            settingsOpen = true
                        },
                    )
                }
            }
        }
    }

    if (settingsOpen) {
        ReaderSettingsSheet(
            zhFont = zhFont,
            enFont = enFont,
            prefs = readerPrefs,
            dark = darkChrome,
            hasTranslation = totalRenditions > 0,
            onUpdate = onUpdateReaderPrefs,
            onOpenFonts = {
                settingsOpen = false
                onOpenFonts()
            },
            onDismiss = { settingsOpen = false },
        )
    }

    if (translateSheetOpen && poem != null) {
        ReaderTranslationSheet(
            poem = poem,
            readerPrefs = readerPrefs,
            translationConfig = translationConfig,
            presetCount = translationCount,
            presetIndex = translationIndex,
            presetCredit = presetTranslation?.translatorCredit,
            aiTranslations = editions,
            history = history,
            selectedAiKey = selectedAiKey,
            providerConfigured = providerConfigured,
            translating = translating,
            streamingPreview = streamingTranslation,
            translateError = translateError,
            onSelectLayout = { layout -> onUpdateReaderPrefs { it.copy(translation = layout) } },
            onSelectPreset = { idx ->
                requestedKey = null
                selectedAiKey = null
                onChangeTranslation(idx)
                if (readerPrefs.translation == TranslationLayout.HIDDEN) {
                    onUpdateReaderPrefs { it.copy(translation = TranslationLayout.BELOW) }
                }
            },
            onSelectAi = { ai ->
                requestedKey = null
                selectedAiKey = ai.configHash
                if (readerPrefs.translation == TranslationLayout.HIDDEN) {
                    onUpdateReaderPrefs { it.copy(translation = TranslationLayout.BELOW) }
                }
            },
            onDeleteAi = onDeleteAiTranslation,
            onRunTranslate = { targetLang, style ->
                requestedKey = translationConfig.translationHash(targetLang, style)
                if (readerPrefs.translation == TranslationLayout.HIDDEN) {
                    onUpdateReaderPrefs { it.copy(translation = TranslationLayout.BELOW) }
                }
                onRunTranslate(targetLang, style)
            },
            onOpenSettings = onOpenTranslationSettings,
            onDismiss = { translateSheetOpen = false },
        )
    }

    if (explainOpen && poem != null) {
        ContextExplainSheet(
            poem = poem,
            initialLineIndex = explainSeedLine,
            initialPhrase = explainSeedPhrase,
            poemFont = if (VerseTypography.isChinese(poem.lang)) zhFont else enFont,
            aiConfigured = aiExplainerConfigured,
            explaining = explaining,
            aiText = explainText,
            aiError = explainError,
            onRequestAi = onExplainPhrase,
            onClearAi = onClearExplain,
            onSaveExcerpt = { phrase, lineIdx, explanation ->
                explainOpen = false
                onSaveExcerpt(phrase, lineIdx, lineIdx, null, explanation)
            },
            onMakeCard = { draft ->
                explainOpen = false
                onShareCard(draft)
            },
            onOpenTranslationSettings = onOpenTranslationSettings,
            onDismiss = { explainOpen = false },
        )
    }

    if (excerptOpen && poem != null) {
        ExcerptPickerSheet(
            poem = poem,
            translation = translation,
            poemFont = if (VerseTypography.isChinese(poem.lang)) zhFont else enFont,
            onSave = { selectedText, start, end, note ->
                excerptOpen = false
                onSaveExcerpt(selectedText, start, end, note, null)
            },
            onExplain = { phrase, lineIdx ->
                excerptOpen = false
                explainSeedLine = lineIdx
                explainSeedPhrase = phrase
                onClearExplain()
                explainOpen = true
            },
            onMakeCard = { draft ->
                excerptOpen = false
                onShareCard(draft)
            },
            onDismiss = { excerptOpen = false },
        )
    }

    if (anthologyOpen && poem != null) {
        AnthologyPickerSheet(
            anthologies = anthologies,
            selectedIds = poemAnthologyIds,
            onToggle = onToggleAnthology,
            onCreate = onCreateAnthology,
            onDismiss = { anthologyOpen = false },
        )
    }
}

@Composable
private fun TranslationHeaderBar(
    index: Int,
    count: Int,
    palette: ReaderPalette,
    onNext: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.translation_heading),
            style = VerseType.footnote.copy(fontWeight = FontWeight.Medium),
            color = palette.secondary,
            modifier = Modifier.weight(1f),
        )
        if (count > 1) {
            TextButton(onClick = onNext) {
                Text(
                    stringResource(R.string.next_translation, index + 1, count),
                    style = VerseType.footnote.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    zhFont: FontFamily,
    enFont: FontFamily,
    prefs: ReaderPrefs,
    dark: Boolean,
    hasTranslation: Boolean,
    onUpdate: ((ReaderPrefs) -> ReaderPrefs) -> Unit,
    onOpenFonts: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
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
                    stringResource(R.string.themes_and_settings),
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

            ReadingControls(prefs, zhFont, enFont, onUpdate)

            SectionHeader(stringResource(R.string.reading_themes))
            val themes = if (inkDisplay) inkThemes else ReaderThemeId.entries
            Column(
                Modifier.padding(horizontal = VerseSpace.page),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (row in themes.chunked(3)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (id in row) {
                            val p = if (inkDisplay) id.inkPalette() else id.palette(dark, colors)
                            val active = if (inkDisplay && prefs.theme !in inkThemes) id == ReaderThemeId.ORIGINAL else prefs.theme == id
                            val shape = ContinuousShape(VerseRadius.swatch)
                            val label = stringResource(id.label)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 76.dp)
                                    .pressScale(
                                        onClick = {
                                            haptics(Haptic.Tick)
                                            onUpdate { it.copy(theme = id) }
                                        },
                                        onClickLabel = label,
                                    )
                                    .clip(shape)
                                    .background(p.background)
                                    .border(
                                        width = if (active) 2.dp else 0.5.dp,
                                        color = if (active) colors.accent else colors.separator,
                                        shape = shape,
                                    )
                                    .padding(vertical = 12.dp, horizontal = 8.dp)
                                    .semantics { contentDescription = label; selected = active },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("Aa", fontFamily = FontFamily.Serif, fontSize = 20.sp, fontWeight = p.weight, color = p.accent)
                                Spacer(Modifier.height(4.dp))
                                Text(label, style = VerseType.caption, color = p.secondary, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Translation layout (when translations exist)
            if (hasTranslation) {
                SectionHeader(stringResource(R.string.translation_layout))
                Box(Modifier.padding(horizontal = VerseSpace.page)) {
                    SegmentedControl(
                        options = listOf(
                            stringResource(R.string.translation_below),
                            stringResource(R.string.translation_interlinear),
                            stringResource(R.string.translation_hidden),
                        ),
                        selected = prefs.translation.ordinal,
                        onSelect = { idx ->
                            haptics(Haptic.Tick)
                            onUpdate { it.copy(translation = TranslationLayout.entries[idx]) }
                        },
                    )
                }
            }

            // Line Spacing, Letter Spacing, Margins
            InsetGroup(
                header = stringResource(R.string.layout_tuning),
                rows = listOf(
                    {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.line_spacing), style = VerseType.subhead, color = colors.label)
                            SegmentedControl(
                                options = listOf(
                                    stringResource(R.string.spacing_compact),
                                    stringResource(R.string.spacing_standard),
                                    stringResource(R.string.spacing_relaxed),
                                ),
                                selected = prefs.lineSpacing,
                                onSelect = { idx -> onUpdate { it.copy(lineSpacing = idx) } },
                            )
                        }
                    },
                    {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.letter_spacing), style = VerseType.subhead, color = colors.label)
                            SegmentedControl(
                                options = listOf(
                                    stringResource(R.string.spacing_default),
                                    stringResource(R.string.spacing_subtle),
                                    stringResource(R.string.spacing_wide),
                                ),
                                selected = prefs.letterSpacing,
                                onSelect = { idx -> onUpdate { it.copy(letterSpacing = idx) } },
                            )
                        }
                    },
                    {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.page_margins), style = VerseType.subhead, color = colors.label)
                            SegmentedControl(
                                options = listOf(
                                    stringResource(R.string.margin_narrow),
                                    stringResource(R.string.margin_medium),
                                    stringResource(R.string.margin_wide),
                                ),
                                selected = prefs.margin,
                                onSelect = { idx -> onUpdate { it.copy(margin = idx) } },
                            )
                        }
                    },
                    {
                        val guideLabel = stringResource(R.string.line_guide)
                        GroupRow(
                            title = guideLabel,
                            subtitle = stringResource(R.string.line_guide_sub),
                            icon = VerseIcons.LineGuide,
                            trailing = {
                                VerseSwitch(
                                    checked = prefs.lineGuide,
                                    onCheckedChange = { on -> onUpdate { it.copy(lineGuide = on) } },
                                    description = guideLabel,
                                )
                            },
                        )
                    },
                    {
                        GroupRow(
                            title = stringResource(R.string.font_workshop),
                            icon = VerseIcons.TextSize,
                            chevron = true,
                            onClick = onOpenFonts,
                        )
                    },
                ),
            )

            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SecondaryButton(
                    text = stringResource(R.string.reset_theme),
                    onClick = {
                        haptics(Haptic.Tick)
                        onUpdate { ReaderPrefs() }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExcerptPickerSheet(
    poem: org.verse.library.pack.PackPoem,
    translation: ActiveTranslation?,
    poemFont: FontFamily,
    onSave: (String, Int, Int, String?) -> Unit,
    onExplain: (String, Int) -> Unit,
    onMakeCard: (ShareCardDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val nonBlankIndices = remember(poem.canonicalKey) {
        poem.lines.mapIndexedNotNull { idx, line -> idx.takeIf { line.isNotBlank() } }
    }
    var selectedIndices by remember(poem.canonicalKey) {
        val defaultCount = if (nonBlankIndices.size <= 4) nonBlankIndices.size else 2
        mutableStateOf(nonBlankIndices.take(defaultCount).toSet())
    }
    var note by remember(poem.canonicalKey) { mutableStateOf("") }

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
                    stringResource(R.string.excerpt_sheet_title),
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
            Text(
                stringResource(R.string.excerpt_sheet_hint),
                style = VerseType.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = VerseSpace.page, vertical = 6.dp),
            )

            // Tappable poem lines
            Column(
                Modifier
                    .padding(horizontal = VerseSpace.page, vertical = 8.dp)
                    .fillMaxWidth()
                    .clip(GroupShape)
                    .background(colors.surface)
                    .padding(vertical = 6.dp),
            ) {
                nonBlankIndices.forEachIndexed { pos, lineIdx ->
                    val lineText = poem.lines[lineIdx]
                    val picked = lineIdx in selectedIndices
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = VerseSpace.touch)
                            .background(if (picked) colors.accent.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable {
                                haptics(Haptic.Tick)
                                selectedIndices = if (picked && selectedIndices.size > 1) {
                                    selectedIndices - lineIdx
                                } else {
                                    selectedIndices + lineIdx
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            lineText,
                            style = VerseType.body.copy(fontFamily = poemFont),
                            color = colors.label,
                            modifier = Modifier.weight(1f),
                        )
                        if (picked) {
                            Spacer(Modifier.width(10.dp))
                            VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 18.dp)
                        }
                    }
                    if (pos < nonBlankIndices.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 16.dp), 0.5.dp, colors.separator)
                    }
                }
            }

            // Show offline notes in context if the pack provides annotations (PLAN §2.2 Module 6)
            if (poem.notes.isNotEmpty()) {
                SectionHeader(stringResource(R.string.notes))
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page)
                        .fillMaxWidth()
                        .clip(GroupShape)
                        .background(colors.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    poem.notes.take(4).forEach { item ->
                        Text(item, style = VerseType.footnote, color = colors.secondaryLabel)
                    }
                }
            }

            // Optional personal reflection note
            SectionHeader(stringResource(R.string.excerpt_note_label))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 500) note = it },
                placeholder = { Text(stringResource(R.string.excerpt_note_placeholder), style = VerseType.subhead) },
                minLines = 2,
                maxLines = 4,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page),
            )

            Spacer(Modifier.height(14.dp))
            val ordered = selectedIndices.sorted()
            val chosenLines = ordered.map { poem.lines[it] }
            val chosenTrans = ordered.mapNotNull { translation?.translatedLines?.getOrNull(it) }
            Box(Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page)) {
                SecondaryButton(
                    text = stringResource(R.string.context_explain_title),
                    icon = VerseIcons.Sparkle,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (ordered.isEmpty()) return@SecondaryButton
                        haptics(Haptic.Tick)
                        onExplain(chosenLines.joinToString("\n"), ordered.first())
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.excerpt_make_card),
                    icon = VerseIcons.Share,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (chosenLines.isEmpty()) return@SecondaryButton
                        haptics(Haptic.Tick)
                        onMakeCard(
                            ShareCardDraft(
                                title = poem.title,
                                author = poem.author,
                                era = poem.era,
                                lang = poem.lang,
                                lines = chosenLines,
                                translatedLines = chosenTrans,
                                translatedLang = translation?.targetLang,
                                translatorCredit = translation?.credit,
                            ),
                        )
                    },
                )
                PrimaryButton(
                    text = stringResource(R.string.excerpt_save),
                    icon = VerseIcons.Quote,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (ordered.isEmpty()) return@PrimaryButton
                        haptics(Haptic.Confirm)
                        onSave(chosenLines.joinToString("\n"), ordered.first(), ordered.last(), note)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnthologyPickerSheet(
    anthologies: List<Anthology>,
    selectedIds: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onCreate: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var creating by remember { mutableStateOf(anthologies.isEmpty()) }
    var newTitle by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf(AnthologyCover.PAPER) }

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
                    stringResource(R.string.add_to_anthology),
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

            if (anthologies.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                InsetGroup(
                    rows = anthologies.map { item ->
                        {
                            val inside = item.id in selectedIds
                            GroupRow(
                                title = item.title,
                                subtitle = pluralStringResource(R.plurals.poems, item.itemCount, item.itemCount),
                                onClick = {
                                    haptics(if (inside) Haptic.Tick else Haptic.Confirm)
                                    onToggle(item.id, inside)
                                },
                                trailing = {
                                    if (inside) VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 20.dp)
                                },
                            )
                        }
                    },
                )
            }

            Spacer(Modifier.height(14.dp))
            if (!creating) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SecondaryButton(
                        text = stringResource(R.string.new_anthology),
                        icon = VerseIcons.Plus,
                        onClick = { creating = true },
                    )
                }
            } else {
                SectionHeader(stringResource(R.string.new_anthology))
                Column(
                    Modifier.padding(horizontal = VerseSpace.page),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { if (it.length <= 48) newTitle = it },
                        label = { Text(stringResource(R.string.anthology_name_label)) },
                        singleLine = true,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { if (it.length <= 160) newDesc = it },
                        label = { Text(stringResource(R.string.anthology_desc_label)) },
                        maxLines = 2,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CoverSwatchRow(selected = cover, onSelect = { cover = it })
                    Spacer(Modifier.height(4.dp))
                    PrimaryButton(
                        text = stringResource(R.string.create_and_add),
                        icon = VerseIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (newTitle.isBlank()) return@PrimaryButton
                            haptics(Haptic.Confirm)
                            onCreate(newTitle, newDesc, cover.id)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

// Only trim drawing. Keeping the original Text and its measured height preserves selection,
// scroll offsets and line indices, including a single verse wrapping across multiple screens.
@Composable
private fun VerseLine(text: String, style: TextStyle, modifier: Modifier) {
    if (!inkDisplay) {
        Text(text, style = style, modifier = modifier)
        return
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var visibleTop by remember { mutableIntStateOf(0) }
    var visibleBottom by remember { mutableIntStateOf(Int.MAX_VALUE) }
    Text(
        text, style = style,
        onTextLayout = { layout = it },
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                val origin = coordinates.positionInRoot().y
                visibleTop = (bounds.top - origin).toInt()
                visibleBottom = (bounds.bottom - origin).toInt()
            }
            .drawWithContent {
                val lines = layout
                if (lines == null || (visibleTop <= 0 && visibleBottom >= size.height)) {
                    drawContent()
                } else {
                    var first = lines.getLineForVerticalPosition(visibleTop.toFloat())
                    var last = lines.getLineForVerticalPosition(visibleBottom.toFloat())
                    if (lines.getLineTop(first) < visibleTop) first++
                    if (lines.getLineBottom(last) > visibleBottom) last--
                    if (first <= last) {
                        clipRect(top = lines.getLineTop(first), bottom = lines.getLineBottom(last)) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            },
    )
}
