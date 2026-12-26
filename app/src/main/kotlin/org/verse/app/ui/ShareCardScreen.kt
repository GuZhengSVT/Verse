package org.verse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.verse.app.R
import org.verse.app.ShareCardDraft
import org.verse.app.ShareCardExport

/** Five minimalist editorial card templates (PLAN §2.2 Module 7). */
enum class CardTemplate(val labelRes: Int, val palette: CardPalette) {
    PAPER(
        R.string.card_template_paper,
        CardPalette(
            background = Color(0xFFF7F3EA),
            text = Color(0xFF1E1B16),
            secondary = Color(0xFF5E564C),
            accent = Color(0xFF8F2D24),
            rule = Color(0xFFCBBFA9),
            dark = false,
        ),
    ),
    EDITORIAL(
        R.string.card_template_editorial,
        CardPalette(
            background = Color(0xFFFFFFFF),
            text = Color(0xFF111111),
            secondary = Color(0xFF55555B),
            accent = Color(0xFFA62C22),
            rule = Color(0xFFE5E5EA),
            dark = false,
        ),
    ),
    VERTICAL_CJK(
        R.string.card_template_vertical,
        CardPalette(
            background = Color(0xFFF5EFE4),
            text = Color(0xFF1D1915),
            secondary = Color(0xFF5B5247),
            accent = Color(0xFFA62C22),
            rule = Color(0xFFC8BCA7),
            dark = false,
        ),
    ),
    BILINGUAL(
        R.string.card_template_bilingual,
        CardPalette(
            background = Color(0xFFFAF8F4),
            text = Color(0xFF1B1917),
            secondary = Color(0xFF57534E),
            accent = Color(0xFF7C3A21),
            rule = Color(0xFFDCD5C9),
            dark = false,
        ),
    ),
    OBSIDIAN(
        R.string.card_template_obsidian,
        CardPalette(
            background = Color(0xFF141416),
            text = Color(0xFFF0EDE7),
            secondary = Color(0xFFA6A199),
            accent = Color(0xFFD69A72),
            rule = Color(0xFF2D2B28),
            dark = true,
        ),
    ),
}

data class CardPalette(
    val background: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val rule: Color,
    val dark: Boolean,
)

enum class CardRatio(val labelRes: Int, val ratio: Float?) {
    PORTRAIT_3_4(R.string.card_ratio_3_4, 3f / 4f),
    SQUARE_1_1(R.string.card_ratio_1_1, 1f),
    PORTRAIT_4_5(R.string.card_ratio_4_5, 4f / 5f),
    LANDSCAPE_16_9(R.string.card_ratio_16_9, 16f / 9f),
    AUTO(R.string.card_ratio_auto, null),
}

/** Pure vertical CJK typesetting helpers (PLAN §6.2 — no Modifier.rotate). */
object VerticalCjkLayout {
    private val verticalForms = mapOf(
        '「' to '﹁', '」' to '﹂', '『' to '﹃', '』' to '﹄',
        '（' to '︵', '）' to '︶', '(' to '︵', ')' to '︶',
        '《' to '︽', '》' to '︾', '〈' to '︿', '〉' to '﹀',
        '—' to '︱', '–' to '︱', '…' to '︙',
    )

    private val cornerMarks = setOf('，', '。', '、', '；', '：', '．', ',', '.')

    fun mapPunctuation(ch: Char): Char = verticalForms[ch] ?: ch

    fun isCornerMark(ch: Char): Boolean = ch in cornerMarks

    fun splitColumns(lines: List<String>, maxCharsPerCol: Int): List<String> {
        val cap = maxCharsPerCol.coerceAtLeast(4)
        val result = mutableListOf<String>()
        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            var i = 0
            while (i < trimmed.length) {
                val end = minOf(i + cap, trimmed.length)
                result += trimmed.substring(i, end)
                i = end
            }
        }
        return result
    }
}

@Composable
fun ShareCardScreen(
    draft: ShareCardDraft,
    zhFont: FontFamily,
    enFont: FontFamily,
    onNotice: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val graphicsLayer = rememberGraphicsLayer()

    val isZh = VerseTypography.isChinese(draft.lang)
    val availableTemplates = remember(isZh, draft.translatedLines.isNotEmpty()) {
        CardTemplate.entries.filter { tpl ->
            when (tpl) {
                CardTemplate.VERTICAL_CJK -> isZh
                CardTemplate.BILINGUAL -> draft.translatedLines.isNotEmpty()
                else -> true
            }
        }
    }

    var template by remember(draft) { mutableStateOf(availableTemplates.first()) }
    var ratio by remember { mutableStateOf(CardRatio.PORTRAIT_3_4) }
    var showTitle by remember { mutableStateOf(true) }
    var showAuthor by remember { mutableStateOf(true) }
    var showCredit by remember(draft) { mutableStateOf(draft.translatorCredit != null) }
    var showDate by remember { mutableStateOf(false) }
    var showWatermark by remember { mutableStateOf(false) } // Off by default (PLAN §2.2 Module 7)
    var exporting by remember { mutableStateOf(false) }

    val dateLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header bar
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(
                icon = VerseIcons.Back,
                description = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                stringResource(R.string.share_card_title),
                style = VerseType.headline,
                color = colors.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(48.dp))
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            // Live Card Canvas Preview (recorded by GraphicsLayer for lossless PNG capture)
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                val previewShape = ContinuousShape(18.dp)
                val ratioModifier = ratio.ratio?.let { Modifier.aspectRatio(it) } ?: Modifier.heightIn(min = 300.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .shadow(if (inkDisplay) 0.dp else if (colors.dark) 18.dp else 10.dp, previewShape, ambientColor = colors.scrim, spotColor = colors.scrim)
                        .clip(previewShape)
                        .drawWithContent {
                            graphicsLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(graphicsLayer)
                        }
                        .then(ratioModifier),
                ) {
                    PoemCardCanvas(
                        draft = draft,
                        template = template,
                        zhFont = zhFont,
                        enFont = enFont,
                        showTitle = showTitle,
                        showAuthor = showAuthor,
                        showCredit = showCredit && !draft.translatorCredit.isNullOrBlank(),
                        dateLabel = dateLabel.takeIf { showDate },
                        showWatermark = showWatermark,
                    )
                }
            }

            // Template Picker
            SectionHeader(stringResource(R.string.card_layout))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                availableTemplates.forEach { tpl ->
                    Chip(
                        label = stringResource(tpl.labelRes),
                        selected = template == tpl,
                        onClick = {
                            haptics(Haptic.Tick)
                            template = tpl
                        },
                    )
                }
            }

            // Aspect Ratio Picker
            SectionHeader(stringResource(R.string.card_ratio))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CardRatio.entries.forEach { r ->
                    Chip(
                        label = stringResource(r.labelRes),
                        selected = ratio == r,
                        onClick = {
                            haptics(Haptic.Tick)
                            ratio = r
                        },
                    )
                }
            }

            // Metadata Toggle Chips
            SectionHeader(stringResource(R.string.card_metadata))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Chip(stringResource(R.string.card_meta_title), showTitle, { haptics(Haptic.Tick); showTitle = !showTitle })
                Chip(stringResource(R.string.card_meta_author), showAuthor, { haptics(Haptic.Tick); showAuthor = !showAuthor })
                if (!draft.translatorCredit.isNullOrBlank() && template == CardTemplate.BILINGUAL) {
                    Chip(stringResource(R.string.card_meta_translator), showCredit, { haptics(Haptic.Tick); showCredit = !showCredit })
                }
                Chip(stringResource(R.string.card_meta_date), showDate, { haptics(Haptic.Tick); showDate = !showDate })
                Chip(stringResource(R.string.card_meta_watermark), showWatermark, { haptics(Haptic.Tick); showWatermark = !showWatermark })
            }
        }

        // Bottom Export Action Bar
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = VerseSpace.page, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SecondaryButton(
                text = stringResource(R.string.card_save_png),
                icon = VerseIcons.Download,
                modifier = Modifier.weight(1f),
                onClick = {
                    if (exporting) return@SecondaryButton
                    exporting = true
                    scope.launch {
                        val saved = runCatching {
                            val bmp = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            withContext(Dispatchers.IO) { ShareCardExport.saveCardPng(context, bmp, draft.title) }
                        }.getOrDefault(false)
                        exporting = false
                        haptics(if (saved) Haptic.Confirm else Haptic.Reject)
                        onNotice(if (saved) R.string.card_saved else R.string.card_export_failed)
                    }
                },
            )
            PrimaryButton(
                text = stringResource(R.string.card_share),
                icon = VerseIcons.Share,
                modifier = Modifier.weight(1f),
                onClick = {
                    if (exporting) return@PrimaryButton
                    exporting = true
                    scope.launch {
                        val ok = runCatching {
                            val bmp = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            withContext(Dispatchers.IO) { ShareCardExport.shareCardPng(context, bmp, draft.title) }
                        }.getOrDefault(false)
                        exporting = false
                        if (!ok) {
                            haptics(Haptic.Reject)
                            onNotice(R.string.card_export_failed)
                        } else {
                            haptics(Haptic.Confirm)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun PoemCardCanvas(
    draft: ShareCardDraft,
    template: CardTemplate,
    zhFont: FontFamily,
    enFont: FontFamily,
    showTitle: Boolean,
    showAuthor: Boolean,
    showCredit: Boolean,
    dateLabel: String?,
    showWatermark: Boolean,
) {
    val palette = template.palette
    val isZh = VerseTypography.isChinese(draft.lang)
    val poemFont = if (isZh) zhFont else enFont
    val byline = remember(draft.era, draft.author) {
        listOfNotNull(draft.era?.takeIf { it.isNotBlank() }, draft.author.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    if (template == CardTemplate.VERTICAL_CJK && isZh) {
        VerticalCjkCard(
            draft = draft,
            palette = palette,
            fontFamily = zhFont,
            showTitle = showTitle,
            showAuthor = showAuthor,
            dateLabel = dateLabel,
            showWatermark = showWatermark,
        )
        return
    }

    val centered = template == CardTemplate.PAPER && VerseTypography.shouldCenter(draft.lang, draft.lines)
    val align = if (centered) TextAlign.Center else TextAlign.Start
    val nonBlankCount = draft.lines.count { it.isNotBlank() }
    val verseSize = when {
        nonBlankCount <= 4 -> if (isZh) 21.sp else 18.sp
        nonBlankCount <= 8 -> if (isZh) 18.sp else 16.sp
        else -> if (isZh) 15.5.sp else 14.sp
    }

    val verseStyle = TextStyle(
        color = palette.text,
        fontFamily = poemFont,
        fontSize = verseSize,
        lineHeight = verseSize * if (isZh) 1.85f else 1.55f,
        letterSpacing = if (isZh) (verseSize.value * 0.04f).sp else 0.sp,
        fontFeatureSettings = if (isZh) "chws" else "liga, kern",
        localeList = VerseTypography.localeListFor(draft.lang),
        textAlign = align,
        textIndent = if (isZh) TextIndent.None else TextIndent(firstLine = 0.sp, restLine = 16.sp),
        lineBreak = if (isZh) LineBreak.Simple else LineBreak.Paragraph,
        hyphens = Hyphens.None,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

    val outerPadding = if (template == CardTemplate.PAPER) 14.dp else 0.dp
    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(outerPadding)
            .then(
                if (template == CardTemplate.PAPER) {
                    Modifier.border(0.75.dp, palette.rule, ContinuousShape(8.dp))
                } else Modifier,
            )
            .padding(horizontal = 24.dp, vertical = 26.dp),
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top editorial accent bar
            if (template == CardTemplate.EDITORIAL) {
                Box(Modifier.width(28.dp).height(2.5.dp).background(palette.accent))
            } else {
                Spacer(Modifier.height(2.dp))
            }

            // Main poem body
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (showTitle) {
                    Text(
                        draft.title,
                        style = TextStyle(
                            color = palette.text,
                            fontFamily = poemFont,
                            fontWeight = if (template == CardTemplate.EDITORIAL) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = if (isZh) 21.sp else 20.sp,
                            lineHeight = 28.sp,
                            textAlign = align,
                            localeList = VerseTypography.localeListFor(draft.lang),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(if (template == CardTemplate.EDITORIAL) 16.dp else 14.dp))
                }

                if (template == CardTemplate.BILINGUAL && draft.translatedLines.isNotEmpty()) {
                    val tLang = draft.translatedLang ?: "en"
                    val tZh = VerseTypography.isChinese(tLang)
                    val tStyle = TextStyle(
                        color = palette.secondary,
                        fontFamily = if (tZh) zhFont else enFont,
                        fontSize = (verseSize.value - 2.5f).coerceAtLeast(12.5f).sp,
                        lineHeight = (verseSize.value * 1.45f).sp,
                        localeList = VerseTypography.localeListFor(tLang),
                        hyphens = Hyphens.None,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Box(Modifier.width(2.dp).height(24.dp).background(palette.accent.copy(alpha = 0.65f)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            draft.lines.forEachIndexed { idx, line ->
                                if (line.isBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                } else {
                                    Column {
                                        Text(line, style = verseStyle)
                                        draft.translatedLines.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let { trans ->
                                            Spacer(Modifier.height(2.dp))
                                            Text(trans, style = tStyle)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    draft.lines.forEach { line ->
                        if (line.isBlank()) {
                            Spacer(Modifier.height(10.dp))
                        } else {
                            Text(line, style = verseStyle, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            // Colophon footer
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.5.dp, color = palette.rule)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        if (showAuthor && byline.isNotBlank()) {
                            Text(
                                byline,
                                style = VerseType.footnote.copy(fontFamily = poemFont, fontWeight = FontWeight.Medium),
                                color = palette.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (showCredit && !draft.translatorCredit.isNullOrBlank()) {
                            Text(
                                draft.translatorCredit,
                                style = VerseType.caption,
                                color = palette.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val rightLabel = listOfNotNull(
                        dateLabel,
                        stringResource(R.string.app_name).takeIf { showWatermark },
                    ).joinToString(" · ")
                    if (rightLabel.isNotBlank()) {
                        Text(
                            rightLabel,
                            style = VerseType.caption,
                            color = palette.secondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Traditional right-to-left vertical CJK layout drawn directly on Canvas via TextMeasurer
 * (PLAN §6.2: never uses Modifier.rotate()).
 */
@Composable
private fun VerticalCjkCard(
    draft: ShareCardDraft,
    palette: CardPalette,
    fontFamily: FontFamily,
    showTitle: Boolean,
    showAuthor: Boolean,
    dateLabel: String?,
    showWatermark: Boolean,
) {
    val measurer = rememberTextMeasurer()
    val appName = stringResource(R.string.app_name)
    val localeList = remember(draft.lang) { VerseTypography.localeListFor(draft.lang) }
    val sealText = remember(draft.era, draft.author) {
        (draft.era?.trim()?.take(2)?.takeIf { it.isNotEmpty() } ?: draft.author.trim().take(1)).ifEmpty { "诗" }
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        val pad = minOf(size.width, size.height) * 0.085f
        val innerLeft = pad
        val innerTop = pad
        val innerW = size.width - pad * 2f
        val innerH = size.height - pad * 2f

        // Double hairline classical border
        drawRect(
            color = palette.rule,
            topLeft = Offset(innerLeft * 0.65f, innerTop * 0.65f),
            size = Size(size.width - innerLeft * 1.3f, size.height - innerTop * 1.3f),
            style = Stroke(width = 1.2f),
        )

        val maxChars = when {
            innerH / innerW < 0.8f -> 8
            innerH / innerW < 1.15f -> 11
            else -> 14
        }
        val poemCols = VerticalCjkLayout.splitColumns(draft.lines, maxChars).ifEmpty { listOf(draft.title) }
        val hasMetaCol = showTitle || showAuthor
        val totalCols = poemCols.size + if (hasMetaCol) 1 else 0
        val longestCol = poemCols.maxOf { it.length }.coerceAtLeast(1)

        val colPitch = (innerW / (totalCols + 0.6f)).coerceIn(24f, innerW * 0.19f)
        val cellByHeight = (innerH * 0.84f) / longestCol.coerceAtLeast(5)
        val cellSize = minOf(colPitch * 0.72f, cellByHeight).coerceIn(18f, 54f)
        val fontSp = (cellSize * 0.76f / density).sp
        val charStep = cellSize * 1.08f

        val bodyStyle = TextStyle(
            color = palette.text,
            fontFamily = fontFamily,
            fontSize = fontSp,
            localeList = localeList,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
        val metaStyle = TextStyle(
            color = palette.secondary,
            fontFamily = fontFamily,
            fontSize = (fontSp.value * 0.86f).sp,
            fontWeight = FontWeight.Medium,
            localeList = localeList,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )

        val startX = size.width - innerLeft - colPitch * 0.7f
        val startY = innerTop + innerH * 0.06f

        // Draw verse columns right-to-left
        poemCols.forEachIndexed { colIndex, text ->
            val colX = startX - colIndex * colPitch
            text.forEachIndexed { rowIndex, rawChar ->
                val ch = VerticalCjkLayout.mapPunctuation(rawChar)
                val layout = measurer.measure(ch.toString(), bodyStyle)
                val cx = colX - layout.size.width / 2f + if (VerticalCjkLayout.isCornerMark(rawChar)) cellSize * 0.28f else 0f
                val cy = startY + rowIndex * charStep + if (VerticalCjkLayout.isCornerMark(rawChar)) -cellSize * 0.22f else 0f
                drawText(layout, topLeft = Offset(cx, cy))
            }
        }

        // Leftward attribution column (title, author, vermilion seal)
        if (hasMetaCol) {
            val metaX = (startX - poemCols.size * colPitch - colPitch * 0.25f).coerceAtLeast(innerLeft + colPitch * 0.45f)
            var cursorY = startY + charStep * 0.4f
            val metaStep = charStep * 0.9f

            if (showTitle) {
                for (ch in draft.title.take(10)) {
                    val layout = measurer.measure(VerticalCjkLayout.mapPunctuation(ch).toString(), metaStyle.copy(color = palette.text, fontWeight = FontWeight.SemiBold))
                    drawText(layout, topLeft = Offset(metaX - layout.size.width / 2f, cursorY))
                    cursorY += metaStep
                }
                cursorY += metaStep * 0.5f
            }
            if (showAuthor) {
                for (ch in draft.author.take(8)) {
                    val layout = measurer.measure(ch.toString(), metaStyle)
                    drawText(layout, topLeft = Offset(metaX - layout.size.width / 2f, cursorY))
                    cursorY += metaStep
                }
                cursorY += metaStep * 0.45f
            }

            // Vermilion seal stamp (朱印)
            val sealSize = (cellSize * 0.95f).coerceIn(22f, 44f)
            val sealTop = minOf(cursorY, size.height - innerTop - sealSize - 16f)
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(metaX - sealSize / 2f, sealTop),
                size = Size(sealSize, sealSize),
                cornerRadius = CornerRadius(4f, 4f),
            )
            val sealLayout = measurer.measure(
                sealText,
                TextStyle(
                    color = Color(0xFFFAF6EE),
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = ((sealSize * (if (sealText.length > 1) 0.38f else 0.52f)) / density).sp,
                    localeList = localeList,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
            drawText(
                sealLayout,
                topLeft = Offset(
                    metaX - sealLayout.size.width / 2f,
                    sealTop + (sealSize - sealLayout.size.height) / 2f,
                ),
            )
        }

        // Subtle bottom-left date / watermark if opted in
        val footerText = listOfNotNull(dateLabel, appName.takeIf { showWatermark }).joinToString(" · ")
        if (footerText.isNotBlank()) {
            val footLayout = measurer.measure(
                footerText,
                TextStyle(color = palette.secondary, fontSize = 10.sp, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            drawText(footLayout, topLeft = Offset(innerLeft, size.height - innerTop - footLayout.size.height))
        }
    }
}
