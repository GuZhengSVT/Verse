package org.verse.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import java.io.RandomAccessFile
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp
import java.io.File
import org.verse.app.R
import org.verse.app.ReaderPrefs
import org.verse.app.withPoemFallback
import org.verse.library.SearchMatch

/** Bilingual typography rules (PLAN §6.2): chws for Chinese, hanging indent & no hyphens for English. */
object VerseTypography {
    fun isChinese(lang: String): Boolean = lang.substringBefore('-') == "zh"

    // Detached personal records predate language metadata. Prefer a live poem tag when available.
    fun savedLanguage(lang: String?, title: String, author: String): String {
        if (!lang.isNullOrBlank()) return lang
        val text = title + author
        if (text.any { it in '぀'..'ヿ' }) return "ja"
        if (text.any { it in '가'..'힯' }) return "ko"
        return if (text.any { it in '㐀'..'鿿' }) "zh" else "und"
    }

    fun isTraditional(lang: String): Boolean =
        isChinese(lang) && ("Hant" in lang || ("Hans" !in lang && lang.substringAfterLast('-') in setOf("TW", "HK", "MO")))

    fun localeListFor(lang: String): LocaleList = when {
        isTraditional(lang) -> LocaleList("zh-TW")
        isChinese(lang) -> LocaleList("zh-CN")
        else -> LocaleList(lang)
    }

    /** Classical short-line Chinese poems without explicit indentation read naturally centred. */
    fun shouldCenter(lang: String, lines: List<String>): Boolean {
        if (!isChinese(lang)) return false
        val nonBlank = lines.filter { it.isNotBlank() }
        if (nonBlank.isEmpty() || nonBlank.size > 16) return false
        if (nonBlank.any { it.startsWith(' ') || it.startsWith('\u3000') }) return false
        return nonBlank.maxOf { it.length } <= 16
    }

    fun verseStyle(
        lang: String,
        prefs: ReaderPrefs,
        palette: ReaderPalette,
        fontFamily: FontFamily,
        baseSizeSp: Float = 19f,
    ): TextStyle {
        val scale = prefs.sizeSp / 19f
        val lineFactor = ReaderPrefs.LINE_HEIGHTS[prefs.lineSpacing.coerceIn(ReaderPrefs.LINE_HEIGHTS.indices)]
        val trackingFactor = ReaderPrefs.LETTER_SPACING[prefs.letterSpacing.coerceIn(ReaderPrefs.LETTER_SPACING.indices)]
        val size = baseSizeSp * scale
        val zh = isChinese(lang)
        val letter = size * (trackingFactor + if (zh) 0.02f else 0f)
        return TextStyle(
            color = palette.text,
            fontFamily = fontFamily,
            fontWeight = if (prefs.weight == 0) palette.weight else FontWeight(prefs.weight),
            fontSize = size.sp,
            lineHeight = (size * lineFactor).sp,
            letterSpacing = letter.sp,
            // Never pair "halt" with "chws" (PLAN §6.2); HarfBuzz handles contextual half-width squeezing.
            fontFeatureSettings = if (zh) "chws" else "liga, kern",
            localeList = localeListFor(lang),
            textIndent = if (zh || prefs.alignment == org.verse.app.TextAlignment.CENTER) TextIndent.None else TextIndent(firstLine = 0.sp, restLine = 20.sp),
            lineBreak = if (zh) LineBreak.Simple else LineBreak.Paragraph,
            hyphens = Hyphens.None,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.None),
        )
    }

    fun titleStyle(
        lang: String,
        prefs: ReaderPrefs,
        palette: ReaderPalette,
        fontFamily: FontFamily,
        align: TextAlign = TextAlign.Start,
    ): TextStyle {
        val scale = prefs.sizeSp / 19f
        val size = (28f * scale).coerceIn(22f, 44f)
        val zh = isChinese(lang)
        return TextStyle(
            color = palette.text,
            fontFamily = fontFamily,
            fontWeight = palette.titleWeight,
            fontSize = size.sp,
            lineHeight = (size * 1.32f).sp,
            letterSpacing = if (zh) (size * 0.03f).sp else 0.sp,
            fontFeatureSettings = if (zh) "chws" else "liga, kern",
            localeList = localeListFor(lang),
            textAlign = align,
            hyphens = Hyphens.None,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }

    fun languageLabelRes(lang: String): Int = when {
        lang.equals("zh-Hans", ignoreCase = true) -> R.string.lang_zh_hans
        lang.equals("zh-Hant", ignoreCase = true) -> R.string.lang_zh_hant
        lang == "zh" -> R.string.lang_zh
        lang == "en" -> R.string.lang_en
        else -> 0
    }

    /** Locate lines that match a search query so the reader can scroll to and softly highlight them. */
    fun findHitLines(lines: List<String>, query: String?): Set<Int> =
        if (query.isNullOrBlank()) emptySet() else SearchMatch(query).hitLines(lines)
}

@Composable
fun rememberPoemFont(key: String?, file: File?, fallback: File? = null): FontFamily =
    remember(key, file, file?.lastModified(), fallback, fallback?.lastModified()) {
        file?.takeIf { it.isFile }?.let { source ->
            runCatching {
                if (source.hasWeightAxis()) {
                    FontFamily(listOf(400, 500, 600, 700).map { weight ->
                        Font(source, weight = FontWeight(weight),
                            variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
                    })
                } else source.withPoemFallback(fallback)?.let { FontFamily(it) } ?: FontFamily(Font(source))
            }.getOrNull()
        }
            ?: FontFamily.Serif
    }

/** Shared poem list row used in Library, Search, and Collections. */
@Composable
fun languageDisplay(lang: String): String {
    val res = VerseTypography.languageLabelRes(lang)
    if (res != 0) return androidx.compose.ui.res.stringResource(res)
    val uiLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return remember(lang, uiLocale) {
        java.util.Locale.forLanguageTag(lang).getDisplayName(uiLocale).ifBlank { lang }
    }
}

// OpenType fvar: only register real weight variants. Static faces need Android bold synthesis.
internal fun File.hasWeightAxis(): Boolean = runCatching {
    RandomAccessFile(this, "r").use { input ->
        input.seek(4)
        val tables = input.readUnsignedShort().coerceAtMost(256)
        for (i in 0 until tables) {
            input.seek(12L + i * 16)
            if (input.readInt() != 0x66766172) continue // fvar
            input.skipBytes(4)
            val offset = input.readInt().toLong()
            input.seek(offset + 4)
            val axes = offset + input.readUnsignedShort()
            input.skipBytes(2)
            val count = input.readUnsignedShort().coerceAtMost(64)
            val stride = input.readUnsignedShort()
            return@use (0 until count).any { axis ->
                input.seek(axes + axis * stride)
                input.readInt() == 0x77676874 // wght
            }
        }
        false
    }
}.getOrDefault(false)

/** Keep the poem credit in the literary face and any trailing UI label in the system face. */
internal fun poemCredit(credit: String, font: FontFamily, label: String?) =
    androidx.compose.ui.text.buildAnnotatedString {
        append(credit)
        addStyle(androidx.compose.ui.text.SpanStyle(fontFamily = font), 0, length)
        if (!label.isNullOrBlank()) append(" · $label")
    }
