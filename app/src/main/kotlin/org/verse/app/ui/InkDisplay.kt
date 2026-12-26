package org.verse.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

internal val LocalInkDisplay = staticCompositionLocalOf { false }
internal val inkDisplay: Boolean
    @Composable get() = LocalInkDisplay.current

internal val InkColors = LightColors.copy(
    background = Color.White, paper = Color.White, ink = Color.Black,
    secondaryLabel = Color(0xFF222222), tertiaryLabel = Color(0xFF444444),
    separator = Color(0xFF777777), fill = Color(0xFFDDDDDD),
    accent = Color.Black, destructive = Color.Black,
    glassTint = Color.White, glassFallback = Color.White, glassStroke = Color.Black,
)

internal val inkThemes = listOf(ReaderThemeId.ORIGINAL, ReaderThemeId.BOLD)

internal fun ReaderThemeId.inkPalette() = ReaderPalette(
    dark = false, background = Color.White, text = Color.Black, secondary = InkColors.secondaryLabel,
    accent = Color.Black, highlight = Color(0xFFCCCCCC), chrome = Color.White,
    weight = if (this == ReaderThemeId.BOLD) FontWeight.SemiBold else FontWeight.Normal,
    titleWeight = FontWeight.Bold,
)

// Some reader firmware omits window dimming behind dialogs.
@Composable
internal fun Modifier.inkOutline(shape: Shape): Modifier =
    if (inkDisplay) border(1.dp, Color.Black, shape) else this

