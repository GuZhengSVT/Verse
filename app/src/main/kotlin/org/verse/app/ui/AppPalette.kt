package org.verse.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.verse.app.R

/** The parchment, ink and pigments are shared by the daily card, widgets and reading canvas. */
enum class AppPalette(val label: Int, val light: VerseColors, val night: VerseColors) {
    CINNABAR(R.string.theme_cinnabar, LightColors, DarkColors),
    PINE(
        R.string.theme_pine,
        tinted(LightColors, 0xFFE4F0E7, 0xFF132E26, 0xFF405F54, 0xFF12604B),
        tinted(DarkColors, 0xFF122620, 0xFFDDF3E7, 0xFFA3C5B6, 0xFF80DABD),
    ),
    SKY(
        R.string.theme_sky,
        tinted(LightColors, 0xFFE5EFF9, 0xFF152D46, 0xFF465E75, 0xFF245D93),
        tinted(DarkColors, 0xFF122239, 0xFFE0EDFF, 0xFFA4BDD9, 0xFF94C8FF),
    ),
    IRIS(
        R.string.theme_iris,
        tinted(LightColors, 0xFFEFE9F8, 0xFF30233F, 0xFF655573, 0xFF704594),
        tinted(DarkColors, 0xFF241C31, 0xFFF2E8FF, 0xFFC8B6DB, 0xFFD0A9FB),
    ),
    ROSE(
        R.string.theme_rose,
        tinted(LightColors, 0xFFFAE8EC, 0xFF421F2B, 0xFF79505F, 0xFF98375A),
        tinted(DarkColors, 0xFF311C24, 0xFFFFE7ED, 0xFFDAB0BD, 0xFFFFA0BB),
    ),
    AMBER(
        R.string.theme_amber,
        tinted(LightColors, 0xFFFFEED0, 0xFF3C2914, 0xFF705635, 0xFF885014),
        tinted(DarkColors, 0xFF2D2315, 0xFFFFEFCF, 0xFFD3BB95, 0xFFF6BD69),
    );

    fun colors(dark: Boolean) = if (dark) night else light
}

private fun tinted(base: VerseColors, paper: Long, ink: Long, secondary: Long, accent: Long): VerseColors {
    val page = Color(paper)
    val text = Color(ink)
    val surface = if (base.dark) lerp(page, text, 0.04f) else lerp(page, Color.White, 0.78f)
    return base.copy(
        background = if (base.dark) lerp(page, Color.Black, 0.42f) else lerp(page, Color.White, 0.25f),
        surface = surface,
        elevated = if (base.dark) lerp(page, text, 0.10f) else Color.White,
        label = text,
        secondaryLabel = Color(secondary),
        tertiaryLabel = lerp(surface, text, 0.5f),
        separator = text.copy(alpha = 0.18f),
        fill = text.copy(alpha = 0.09f),
        accent = Color(accent),
        onAccent = if (base.dark) page else Color.White,
        paper = page,
        ink = text,
        glassTint = surface.copy(alpha = base.glassTint.alpha),
        glassFallback = surface.copy(alpha = base.glassFallback.alpha),
    )
}
