package org.verse.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Semantic colours for the app chrome (PLAN §3.2). The reader canvas has its own palettes
 * in [ReaderPalette]. Wallpaper-derived dynamic colour is deliberately not used.
 */
@Immutable
data class VerseColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val fill: Color,
    val accent: Color,
    val onAccent: Color,
    val destructive: Color,
    val paper: Color,
    val ink: Color,
    val glassTint: Color,
    val glassFallback: Color,
    val glassStroke: Color,
    val scrim: Color,
)

// HIG grouped backgrounds. Secondary text is darker than the iOS 60 % label so 13 sp metadata
// still reaches 4.5:1 on white cards (checked in ContrastTest).
val LightColors = VerseColors(
    dark = false,
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    label = Color(0xFF000000),
    secondaryLabel = Color(0xFF6C6C70),
    tertiaryLabel = Color(0xFFA1A1A6),
    separator = Color(0x4A3C3C43),
    fill = Color(0x1F767680),
    accent = Color(0xFFB0412B),
    onAccent = Color(0xFFFFFFFF),
    destructive = Color(0xFFD70015),
    paper = Color(0xFFFBF8F1),
    ink = Color(0xFF1F2A27),
    glassTint = Color(0xB8FAFAFC),
    glassFallback = Color(0xE0F7F7F9),
    glassStroke = Color(0x66FFFFFF),
    scrim = Color(0x33000000),
)

val DarkColors = VerseColors(
    dark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    elevated = Color(0xFF2C2C2E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0xFFAEAEB2),
    tertiaryLabel = Color(0xFF636366),
    separator = Color(0x99545458),
    fill = Color(0x3D767680),
    accent = Color(0xFFF08A70),
    onAccent = Color(0xFF1A0A06),
    destructive = Color(0xFFFF6961),
    paper = Color(0xFF1C1B19),
    ink = Color(0xFFEDE8DD),
    glassTint = Color(0xA81E1E20),
    glassFallback = Color(0xE01C1C1E),
    glassStroke = Color(0x1FFFFFFF),
    scrim = Color(0x66000000),
)

val LocalVerseColors = staticCompositionLocalOf { LightColors }

/** HIG type scale mapped 1:1 from pt to sp, so system font scaling still applies. */
object VerseType {
    val largeTitle = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    val title1 = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
    val title2 = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val title3 = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
    val headline = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 22.sp)
    val callout = TextStyle(fontSize = 16.sp, lineHeight = 21.sp)
    val subhead = TextStyle(fontSize = 15.sp, lineHeight = 20.sp)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val tab = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
    val sectionHeader = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.3.sp)
}

object VerseSpace {
    val page = 20.dp
    val barMargin = 21.dp
    val barHeight = 62.dp
    val barCompact = 48.dp
    val rowMin = 52.dp
    val touch = 48.dp
}

object VerseRadius {
    val card = 24.dp
    val group = 14.dp
    val sheet = 28.dp
    val swatch = 16.dp
}

/** 250–400 ms, crisp springs (PLAN §3.2). */
object VerseMotion {
    val ease = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    @Composable fun <T> spring(): FiniteAnimationSpec<T> = if (inkDisplay) snap() else spring(dampingRatio = 0.86f, stiffness = 420f)
    @Composable fun offsetSpring(): FiniteAnimationSpec<IntOffset> = if (inkDisplay) snap() else spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
    @Composable fun <T> page(): FiniteAnimationSpec<T> = if (inkDisplay) snap() else tween(340, easing = ease)
    @Composable fun <T> quick(): FiniteAnimationSpec<T> = if (inkDisplay) snap() else tween(220, easing = ease)
}
