package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.verse.app.AnthologyItemView
import org.verse.app.R
import org.verse.library.Anthology

/** Low-saturation rice-paper & Morandi cover tones for custom anthologies (PLAN §2.2 Module 8). */
enum class AnthologyCover(
    val id: String,
    val labelRes: Int,
    val background: Color,
    val text: Color,
    val secondary: Color,
) {
    PAPER("paper", R.string.cover_paper, Color(0xFFF3EEE3), Color(0xFF1F1B16), Color(0xFF635A4F)),
    SAGE("sage", R.string.cover_sage, Color(0xFFE2E8E2), Color(0xFF1B241E), Color(0xFF4B5B51)),
    CLAY("clay", R.string.cover_clay, Color(0xFFEDE2DA), Color(0xFF2B1D17), Color(0xFF6D5247)),
    MIST("mist", R.string.cover_mist, Color(0xFFE3E7EE), Color(0xFF1A202B), Color(0xFF4F5A6E)),
    INK("ink", R.string.cover_ink, Color(0xFF232220), Color(0xFFF3EFE8), Color(0xFFB5AEA2));

    companion object {
        fun fromId(id: String): AnthologyCover = entries.find { it.id == id } ?: PAPER
    }
}

@Composable
fun CoverSwatchRow(
    selected: AnthologyCover,
    onSelect: (AnthologyCover) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnthologyCover.entries.forEach { cover ->
            val picked = cover == selected
            val label = stringResource(cover.labelRes)
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(role = Role.RadioButton, onClickLabel = label) {
                        haptics(Haptic.Tick)
                        onSelect(cover)
                    }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CapsuleShape)
                        .background(cover.background)
                        .border(
                            width = if (picked) 2.5.dp else 0.75.dp,
                            color = if (picked) colors.accent else colors.separator,
                            shape = CapsuleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (picked) {
                        VerseIcon(VerseIcons.Check, null, tint = cover.text, size = 16.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnthologyEditorSheet(
    initial: Anthology? = null,
    onSave: (title: String, description: String, coverStyle: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var cover by remember(initial) { mutableStateOf(AnthologyCover.fromId(initial?.coverStyle ?: "paper")) }

    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VerseSpace.page)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (initial == null) R.string.new_anthology else R.string.edit_anthology),
                    style = VerseType.title3,
                    color = colors.label,
                    modifier = Modifier.weight(1f),
                )
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 48) title = it },
                label = { Text(stringResource(R.string.anthology_name_label)) },
                singleLine = true,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 160) description = it },
                label = { Text(stringResource(R.string.anthology_desc_label)) },
                maxLines = 3,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.anthology_cover_label), style = VerseType.footnote, color = colors.secondaryLabel)
            CoverSwatchRow(selected = cover, onSelect = { cover = it })
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = stringResource(if (initial == null) R.string.create else R.string.save),
                icon = VerseIcons.Check,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (title.isBlank()) return@PrimaryButton
                    haptics(Haptic.Confirm)
                    onSave(title, description, cover.id)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
fun AnthologyDetailScreen(
    zhFont: FontFamily,
    enFont: FontFamily,
    anthology: Anthology?,
    items: List<AnthologyItemView>,
    onOpenPoem: (Long) -> Unit,
    onMoveItem: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onEditAnthology: (String, String, String) -> Unit,
    onDeleteAnthology: () -> Unit,
    onExportMarkdown: () -> Unit,
    onExportPack: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var editOpen by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf(false) }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Top header bar
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(
                icon = VerseIcons.Back,
                description = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                anthology?.title.orEmpty(),
                style = VerseType.headline,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            CircleButton(
                icon = VerseIcons.Share,
                description = stringResource(R.string.export_markdown),
                onClick = {
                    haptics(Haptic.Tick)
                    onExportMarkdown()
                },
            )
            CircleButton(
                icon = VerseIcons.Edit,
                description = stringResource(R.string.edit_anthology),
                onClick = { editOpen = true },
            )
        }

        if (anthology == null) return@Column
        val cover = AnthologyCover.fromId(anthology.coverStyle)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottom + 32.dp),
        ) {
            // Cover banner card
            item(key = "cover-banner") {
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page)
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(cover.background)
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                ) {
                    Text(
                        anthology.title,
                        style = VerseType.title2,
                        color = cover.text,
                    )
                    if (anthology.description.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(anthology.description, style = VerseType.subhead, color = cover.secondary)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        pluralStringResource(R.plurals.poems, items.size, items.size),
                        style = VerseType.footnote.copy(fontWeight = FontWeight.Medium),
                        color = cover.secondary,
                    )
                }
            }

            if (items.isEmpty()) {
                item(key = "empty-anthology") {
                    EmptyState(
                        icon = VerseIcons.Collections,
                        title = stringResource(R.string.anthology_empty_title),
                        body = stringResource(R.string.anthology_empty_body),
                    )
                }
            } else {
                item(key = "items-header") {
                    SectionHeader(stringResource(R.string.anthology_poems_header))
                }
                itemsIndexed(items, key = { _, view -> view.item.canonicalKey }) { index, view ->
                    val liveId = view.poemId
                    val lang = VerseTypography.savedLanguage(view.lang, view.item.title, view.item.author)
                    val font = if (VerseTypography.isChinese(lang)) zhFont else enFont
                    GroupCell(
                        index = index,
                        count = items.size,
                        onClick = liveId?.let { id -> { onOpenPoem(id) } },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    view.item.title,
                                    style = VerseType.headline.copy(fontFamily = font),
                                    color = if (liveId != null) colors.label else colors.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    poemCredit(
                                        view.item.author, font,
                                        if (liveId == null) stringResource(R.string.detached_favorites) else null,
                                    ),
                                    style = VerseType.footnote,
                                    color = colors.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (index > 0) {
                                CircleButton(
                                    icon = VerseIcons.ArrowUp,
                                    description = stringResource(R.string.move_up),
                                    size = 40.dp,
                                    iconSize = 18.dp,
                                    tint = colors.secondaryLabel,
                                    onClick = {
                                        haptics(Haptic.Tick)
                                        onMoveItem(view.item.canonicalKey, -1)
                                    },
                                )
                            }
                            if (index < items.lastIndex) {
                                CircleButton(
                                    icon = VerseIcons.ArrowDown,
                                    description = stringResource(R.string.move_down),
                                    size = 40.dp,
                                    iconSize = 18.dp,
                                    tint = colors.secondaryLabel,
                                    onClick = {
                                        haptics(Haptic.Tick)
                                        onMoveItem(view.item.canonicalKey, +1)
                                    },
                                )
                            }
                            CircleButton(
                                icon = VerseIcons.Trash,
                                description = stringResource(R.string.remove_from_anthology),
                                size = 40.dp,
                                iconSize = 18.dp,
                                tint = colors.destructive,
                                onClick = {
                                    haptics(Haptic.Reject)
                                    onRemoveItem(view.item.canonicalKey)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "actions-footer") {
                Spacer(Modifier.height(20.dp))
                InsetGroup(
                    rows = listOf(
                        {
                            GroupRow(
                                title = stringResource(R.string.export_markdown),
                                icon = VerseIcons.Share,
                                onClick = onExportMarkdown,
                            )
                        },
                        {
                            GroupRow(
                                title = stringResource(R.string.export_poepack),
                                icon = VerseIcons.Pack,
                                onClick = onExportPack,
                            )
                        },
                        {
                            GroupRow(
                                title = stringResource(R.string.delete_anthology),
                                icon = VerseIcons.Trash,
                                iconTint = colors.destructive,
                                titleColor = colors.destructive,
                                onClick = { deleteConfirm = true },
                            )
                        },
                    ),
                )
            }
        }
    }

    if (editOpen && anthology != null) {
        AnthologyEditorSheet(
            initial = anthology,
            onSave = onEditAnthology,
            onDismiss = { editOpen = false },
        )
    }

    if (deleteConfirm && anthology != null) {
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { deleteConfirm = false },
            title = { Text(stringResource(R.string.delete_anthology_title, anthology.title)) },
            text = { Text(stringResource(R.string.delete_anthology_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirm = false
                        haptics(Haptic.Reject)
                        onDeleteAnthology()
                    },
                ) { Text(stringResource(R.string.delete), color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
