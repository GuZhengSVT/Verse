package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.verse.app.R

@Composable
fun PalettePicker(current: AppPalette, onSelect: (AppPalette) -> Unit) {
    val dark = Verse.colors.dark
    val config = LocalConfiguration.current
    val columns = if (config.screenWidthDp / config.fontScale < 360) 2 else 3
    Column(Modifier.padding(horizontal = VerseSpace.page).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppPalette.entries.chunked(columns).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { palette ->
                    val colors = palette.colors(dark)
                    val selected = palette == current
                    Row(
                        Modifier.weight(1f).heightIn(min = 56.dp)
                            .clip(GroupShape).background(colors.paper)
                            .border(if (selected) 2.dp else 0.5.dp, if (selected) colors.accent else colors.separator, GroupShape)
                            .selectable(selected, role = Role.RadioButton) { onSelect(palette) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(22.dp).background(colors.accent, CircleShape), contentAlignment = Alignment.Center) {
                            if (selected) VerseIcon(VerseIcons.Check, null, tint = colors.onAccent, size = 14.dp)
                        }
                        Text(stringResource(palette.label), style = VerseType.subhead, color = colors.ink)
                    }
                }
            }
        }
    }
    SectionFooter(stringResource(R.string.palette_hint))
}
