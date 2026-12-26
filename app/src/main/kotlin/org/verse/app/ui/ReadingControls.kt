package org.verse.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import org.verse.app.R
import org.verse.app.ReaderPrefs
import org.verse.app.TextAlignment

@Composable
internal fun ReadingControls(
    prefs: ReaderPrefs,
    zhFont: FontFamily,
    enFont: FontFamily,
    onUpdate: ((ReaderPrefs) -> ReaderPrefs) -> Unit,
) {
    InsetGroup(
        header = stringResource(R.string.reading_type),
        rows = listOf(
            {
                val colors = Verse.colors
                val palette = if (inkDisplay) prefs.theme.inkPalette() else prefs.theme.palette(colors.dark, colors)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("明月松间照", Modifier.fillMaxWidth(),
                        style = VerseTypography.verseStyle("zh-Hans", prefs, palette, zhFont),
                        color = colors.label,
                        textAlign = if (prefs.alignment == TextAlignment.START) TextAlign.Start else TextAlign.Center)
                    Text("Moonlight", Modifier.fillMaxWidth(),
                        style = VerseTypography.verseStyle("en", prefs, palette, enFont),
                        color = colors.label,
                        textAlign = if (prefs.alignment == TextAlignment.CENTER) TextAlign.Center else TextAlign.Start)
                }
            },
            {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.text_size), style = VerseType.subhead,
                        color = Verse.colors.label, modifier = Modifier.weight(1f))
                    SizeButton(-1, prefs, onUpdate)
                    Text("${prefs.sizeSp} sp", style = VerseType.body, color = Verse.colors.label)
                    SizeButton(1, prefs, onUpdate)
                }
            },
            {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.text_weight), style = VerseType.subhead, color = Verse.colors.label)
                    SegmentedControl(
                        listOf(stringResource(R.string.weight_theme), stringResource(R.string.weight_regular),
                            stringResource(R.string.weight_medium), stringResource(R.string.weight_bold)),
                        selected = ReaderPrefs.WEIGHTS.indexOf(prefs.weight),
                        onSelect = { idx -> onUpdate { it.copy(weight = ReaderPrefs.WEIGHTS[idx]) } },
                    )
                }
            },
            {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.text_alignment), style = VerseType.subhead, color = Verse.colors.label)
                    SegmentedControl(
                        listOf(stringResource(R.string.align_auto), stringResource(R.string.align_start),
                            stringResource(R.string.align_center)),
                        selected = prefs.alignment.ordinal,
                        onSelect = { idx -> onUpdate { it.copy(alignment = TextAlignment.entries[idx]) } },
                    )
                }
            },
        ),
    )
}

@Composable
private fun SizeButton(step: Int, prefs: ReaderPrefs, onUpdate: ((ReaderPrefs) -> ReaderPrefs) -> Unit) {
    val enabled = prefs.sizeSp + step in ReaderPrefs.SIZES
    Box(
        Modifier.size(48.dp).clickable(
            enabled = enabled, role = Role.Button,
            onClickLabel = stringResource(if (step < 0) R.string.font_smaller else R.string.font_larger),
        ) {
            onUpdate { it.copy(sizeSp = (it.sizeSp + step).coerceIn(ReaderPrefs.SIZES)) }
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (step < 0) "−" else "+", fontSize = 24.sp,
            color = if (enabled) Verse.colors.accent else Verse.colors.tertiaryLabel)
    }
}
