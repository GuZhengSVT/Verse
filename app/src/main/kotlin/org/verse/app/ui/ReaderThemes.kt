package org.verse.app.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.verse.app.R

/** Reading themes (PLAN §3.2), each with a light and dark variant. */
enum class ReaderThemeId(val label: Int) {
    ORIGINAL(R.string.theme_original),
    QUIET(R.string.theme_quiet),
    PAPER(R.string.theme_paper),
    BOLD(R.string.theme_bold),
    CALM(R.string.theme_calm),
    FOCUS(R.string.theme_focus),
    FOLLOW(R.string.theme_follow),
    PINE(R.string.theme_pine),
    SKY(R.string.theme_sky),
    IRIS(R.string.theme_iris),
    ROSE(R.string.theme_rose),
    AMBER(R.string.theme_amber),
}

@Immutable
data class ReaderPalette(
    val dark: Boolean,
    val background: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val highlight: Color,
    val chrome: Color,
    val weight: FontWeight = FontWeight.Normal,
    val titleWeight: FontWeight = FontWeight.Medium,
)

private fun VerseColors.reader() = ReaderPalette(
    dark, paper, ink, secondaryLabel, accent,
    highlight = accent.copy(alpha = if (dark) 0.2f else 0.15f),
    chrome = glassTint,
)

fun ReaderThemeId.palette(dark: Boolean, app: VerseColors = AppPalette.CINNABAR.colors(dark)): ReaderPalette = when (this) {
    ReaderThemeId.FOLLOW -> app.reader()
    ReaderThemeId.PINE -> AppPalette.PINE.colors(dark).reader()
    ReaderThemeId.SKY -> AppPalette.SKY.colors(dark).reader()
    ReaderThemeId.IRIS -> AppPalette.IRIS.colors(dark).reader()
    ReaderThemeId.ROSE -> AppPalette.ROSE.colors(dark).reader()
    ReaderThemeId.AMBER -> AppPalette.AMBER.colors(dark).reader()
    ReaderThemeId.ORIGINAL -> if (dark) {
        ReaderPalette(true, Color(0xFF121212), Color(0xFFE6E6E6), Color(0xFFA0A0A4), Color(0xFFF08A70), Color(0x33F08A70), Color(0xB0262628))
    } else {
        ReaderPalette(false, Color(0xFFFFFFFF), Color(0xFF1C1C1E), Color(0xFF6C6C70), Color(0xFFB0412B), Color(0x26B0412B), Color(0xB8F7F7F9))
    }
    ReaderThemeId.QUIET -> if (dark) {
        ReaderPalette(true, Color(0xFF262629), Color(0xFFD6D6DC), Color(0xFFA2A2AA), Color(0xFFE6A48E), Color(0x33E6A48E), Color(0xB036363A))
    } else {
        ReaderPalette(false, Color(0xFFEAEAEF), Color(0xFF222226), Color(0xFF56565C), Color(0xFFA23A24), Color(0x26A23A24), Color(0xB8E0E0E6))
    }
    ReaderThemeId.PAPER -> if (dark) {
        ReaderPalette(true, Color(0xFF1E1B16), Color(0xFFDCD3C2), Color(0xFFA89F8F), Color(0xFFE39A7E), Color(0x33E39A7E), Color(0xB02C2821))
    } else {
        ReaderPalette(false, Color(0xFFF5EFE0), Color(0xFF3A3125), Color(0xFF6E6352), Color(0xFFA43E28), Color(0x26A43E28), Color(0xB8EFE7D4))
    }
    ReaderThemeId.BOLD -> if (dark) {
        ReaderPalette(true, Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFFB8B8BD), Color(0xFFFF9A80), Color(0x40FF9A80), Color(0xB01C1C1E), FontWeight.SemiBold, FontWeight.Bold)
    } else {
        ReaderPalette(false, Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF55555A), Color(0xFF9E3420), Color(0x269E3420), Color(0xB8F7F7F9), FontWeight.SemiBold, FontWeight.Bold)
    }
    ReaderThemeId.CALM -> if (dark) {
        ReaderPalette(true, Color(0xFF2B241C), Color(0xFFE6D6BC), Color(0xFFB3A38A), Color(0xFFE8A27F), Color(0x33E8A27F), Color(0xB03A3127))
    } else {
        ReaderPalette(false, Color(0xFFEFE0C6), Color(0xFF45372A), Color(0xFF6E5C48), Color(0xFF9C3C22), Color(0x269C3C22), Color(0xB8E8D8BC))
    }
    ReaderThemeId.FOCUS -> if (dark) {
        ReaderPalette(true, Color(0xFF0C0C0C), Color(0xFFF7F6F0), Color(0xFFBDBCB6), Color(0xFFFFA184), Color(0x40FFA184), Color(0xB0181818), FontWeight.Medium, FontWeight.SemiBold)
    } else {
        ReaderPalette(false, Color(0xFFFCFCF8), Color(0xFF000000), Color(0xFF4A4A48), Color(0xFF962F1B), Color(0x26962F1B), Color(0xB8F3F3EE), FontWeight.Medium, FontWeight.SemiBold)
    }
}
