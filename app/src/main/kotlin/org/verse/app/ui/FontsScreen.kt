package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import org.verse.app.LocalFont
import org.verse.app.R

@Composable
fun FontsScreen(
    fonts: List<LocalFont>,
    selectedZh: String?,
    selectedEn: String?,
    zhFont: FontFamily,
    enFont: FontFamily,
    onSelectZh: (String?) -> Unit,
    onSelectEn: (String?) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<LocalFont?>(null) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Navigation bar
        Column(Modifier.fillMaxWidth().background(colors.surface).statusBarsPadding()) {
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
                    stringResource(R.string.font_workshop),
                    style = VerseType.headline,
                    color = colors.label,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                CircleButton(
                    icon = VerseIcons.Plus,
                    description = stringResource(R.string.import_font),
                    tint = colors.accent,
                    onClick = onImportFont,
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        }

        SegmentedControl(
            options = listOf(
                stringResource(R.string.font_chinese_section),
                stringResource(R.string.font_english_section),
                stringResource(R.string.font_manage),
            ),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = VerseSpace.page, vertical = 4.dp),
        )
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(tab) { listState.scrollToItem(0) }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = navBottom + 28.dp),
        ) {
            // Live bilingual preview card
            if (tab != 2) item(key = "preview") {
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page)
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(colors.paper)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        stringResource(R.string.font_preview_label),
                        style = VerseType.caption,
                        color = colors.secondaryLabel,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "岸灯一盏，松开缆绳。明月先随空桨行。",
                        style = VerseType.body.copy(
                            fontFamily = zhFont,
                            fontSize = 20.sp,
                            lineHeight = 34.sp,
                            fontFeatureSettings = "chws",
                            localeList = VerseTypography.localeListFor("zh-Hans"),
                        ),
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "A moth wandered through the paper timetable, walking down a column of quiet towns.",
                        style = VerseType.body.copy(
                            fontFamily = enFont,
                            fontSize = 18.sp,
                            lineHeight = 30.sp,
                            fontFeatureSettings = "liga, kern",
                            textIndent = TextIndent(0.sp, 18.sp),
                            hyphens = Hyphens.None,
                        ),
                        color = colors.ink,
                    )
                }
            }

            if (tab != 2) {
                // Put the matching script first, while allowing mixed-script and custom names.
                val choices = fonts.sortedByDescending { font ->
                    font.name.any { it in '一'..'鿿' } == (tab == 0)
                }
                item(key = "system") {
                    val selected = if (tab == 0) selectedZh else selectedEn
                    GroupRow(
                        title = stringResource(R.string.font_system_default),
                        onClick = { if (tab == 0) onSelectZh(null) else onSelectEn(null) },
                        trailing = {
                            if (selected == null) VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 18.dp)
                        },
                    )
                }
                items(choices.size, key = { "font-" + choices[it].name }) { index ->
                    val font = choices[index]
                    val active = (if (tab == 0) selectedZh else selectedEn) == font.name
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(active, role = Role.RadioButton) {
                                if (tab == 0) onSelectZh(font.name) else onSelectEn(font.name)
                            }
                            .heightIn(min = VerseSpace.rowMin)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(font.name.substringBeforeLast('.'), style = VerseType.footnote, color = colors.secondaryLabel)
                            Text(
                                if (tab == 0) "明月松间照，清泉石上流。" else "A thing of beauty is a joy for ever.",
                                fontFamily = remember(font) {
                                    runCatching { FontFamily(androidx.compose.ui.text.font.Font(font.file)) }
                                        .getOrDefault(FontFamily.Serif)
                                },
                                fontSize = 18.sp, lineHeight = 26.sp, color = colors.label,
                            )
                        }
                        if (active) VerseIcon(VerseIcons.Check, null, tint = colors.accent, size = 18.dp)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                }
                item(key = "import") {
                    GroupRow(
                        title = stringResource(R.string.import_font),
                        subtitle = stringResource(R.string.font_import_hint),
                        icon = VerseIcons.Import,
                        onClick = onImportFont,
                    )
                }
            } else item(key = "manage-fonts") {
                val rows = buildList<@Composable () -> Unit> {
                    fonts.forEach { font ->
                        add {
                            GroupRow(
                                title = font.name.substringBeforeLast('.'),
                                subtitle = formatSize(font.bytes),
                                icon = VerseIcons.TextSize,
                                trailing = {
                                    CircleButton(
                                        icon = VerseIcons.Trash,
                                        description = stringResource(R.string.delete_font),
                                        tint = colors.destructive,
                                        onClick = { deleteTarget = font },
                                    )
                                },
                            )
                        }
                    }
                    add {
                        GroupRow(
                            title = stringResource(R.string.import_font),
                            subtitle = stringResource(R.string.font_import_hint),
                            icon = VerseIcons.Import,
                            iconTint = colors.accent,
                            titleColor = colors.accent,
                            onClick = onImportFont,
                        )
                    }
                }
                InsetGroup(
                    header = stringResource(R.string.font_files_section),
                    footer = stringResource(R.string.font_workshop_footer),
                    rows = rows,
                )
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_font_title, target.name)) },
            text = { Text(stringResource(R.string.delete_font_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFont(target.name)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.destructive),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
