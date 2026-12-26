package org.verse.app.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

object Verse {
    val colors: VerseColors
        @Composable @ReadOnlyComposable get() = LocalVerseColors.current
}

/** App chrome theme. Material components used for dialogs and sheets are mapped onto the same tokens. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VerseTheme(dark: Boolean, palette: AppPalette, content: @Composable () -> Unit) {
    val colors = if (inkDisplay) InkColors else palette.colors(dark)
    val scheme = remember(colors) {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = colors.accent, onPrimary = colors.onAccent,
            surfaceTint = colors.accent,
            primaryContainer = colors.paper, onPrimaryContainer = colors.ink,
            secondaryContainer = colors.paper, onSecondaryContainer = colors.ink,
            secondary = colors.accent, onSecondary = colors.onAccent,
            background = colors.background, onBackground = colors.label,
            surface = colors.surface, onSurface = colors.label,
            surfaceVariant = colors.elevated, onSurfaceVariant = colors.secondaryLabel,
            surfaceContainer = colors.surface, surfaceContainerLow = colors.surface,
            surfaceContainerHigh = colors.elevated, surfaceContainerHighest = colors.elevated,
            surfaceContainerLowest = colors.background,
            outline = colors.separator, outlineVariant = colors.separator,
            error = colors.destructive, scrim = colors.scrim,
            inverseSurface = colors.label, inverseOnSurface = colors.background,
        )
    }
    val selection = remember(colors) { TextSelectionColors(colors.accent, colors.accent.copy(alpha = 0.28f)) }
    CompositionLocalProvider(LocalVerseColors provides colors, LocalTextSelectionColors provides selection) {
        MaterialTheme(colorScheme = scheme) {
            if (inkDisplay) {
                CompositionLocalProvider(
                    androidx.compose.foundation.LocalOverscrollFactory provides null,
                    androidx.compose.material3.LocalRippleConfiguration provides null,
                    content = content,
                )
            } else content()
        }
    }
}
