package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.verse.app.ExcerptItem
import org.verse.app.FavoriteItem
import org.verse.app.R
import org.verse.app.ShareCardDraft
import org.verse.library.Anthology
import org.verse.library.Excerpt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(
    favorites: List<FavoriteItem>,
    excerpts: List<ExcerptItem>,
    anthologies: List<Anthology>,
    zhFont: FontFamily,
    enFont: FontFamily,
    listState: LazyListState,
    onOpenPoem: (Long) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onUpdateExcerptNote: (String, String?) -> Unit,
    onDeleteExcerpt: (String) -> Unit,
    onShareExcerptCard: (ShareCardDraft) -> Unit,
    onExportExcerptsMarkdown: () -> Unit,
    onCreateAnthology: (String, String, String) -> Unit,
    onOpenAnthology: (String) -> Unit,
    onBrowseLibrary: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var section by rememberSaveable { mutableIntStateOf(0) } // 0 = Favorites, 1 = Excerpts, 2 = Anthologies
    var creatingAnthology by remember { mutableStateOf(false) }
    var editingExcerpt by remember { mutableStateOf<Excerpt?>(null) }

    val available = remember(favorites) { favorites.filter { it.poem != null } }
    val detached = remember(favorites) { favorites.filter { it.poem == null } }

    LargeTitleList(
        title = stringResource(R.string.tab_collections),
        state = listState,
        actions = {
            if (section == 1 && excerpts.isNotEmpty()) {
                CircleButton(
                    icon = VerseIcons.Share,
                    description = stringResource(R.string.export_markdown),
                    onClick = {
                        haptics(Haptic.Tick)
                        onExportExcerptsMarkdown()
                    },
                )
            } else if (section == 2) {
                CircleButton(
                    icon = VerseIcons.Plus,
                    description = stringResource(R.string.new_anthology),
                    onClick = {
                        haptics(Haptic.Tick)
                        creatingAnthology = true
                    },
                )
            }
        },
    ) {
        item(key = "collections-segment") {
            Box(Modifier.padding(horizontal = VerseSpace.page, vertical = 6.dp)) {
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.segment_favorites),
                        stringResource(R.string.segment_excerpts),
                        stringResource(R.string.segment_anthologies),
                    ),
                    selected = section,
                    onSelect = { idx ->
                        haptics(Haptic.Tick)
                        section = idx
                    },
                )
            }
        }

        when (section) {
            0 -> {
                if (favorites.isEmpty()) {
                    item(key = "empty-collections") {
                        EmptyState(
                            icon = VerseIcons.Collections,
                            title = stringResource(R.string.empty_favorites_title),
                            body = stringResource(R.string.empty_favorites),
                            action = stringResource(R.string.browse_library),
                            onAction = onBrowseLibrary,
                        )
                    }
                } else {
                    if (available.isNotEmpty()) {
                        item(key = "saved-header") {
                            SectionHeader(
                                stringResource(
                                    R.string.saved_count,
                                    pluralStringResource(R.plurals.poems, available.size, available.size),
                                ),
                            )
                        }
                        itemsIndexed(available, key = { _, item -> item.favorite.canonicalKey }) { index, item ->
                            val poem = item.poem ?: return@itemsIndexed
                            PoemRow(
                                poem = poem,
                                index = index,
                                count = available.size,
                                onClick = { onOpenPoem(poem.id) },
                                zhFont = zhFont,
                                enFont = enFont,
                                showPack = true,
                            )
                        }
                    }

                    if (detached.isNotEmpty()) {
                        item(key = "detached-header") {
                            SectionHeader(stringResource(R.string.detached_favorites))
                        }
                        itemsIndexed(detached, key = { _, item -> "detached-${item.favorite.canonicalKey}" }) { index, item ->
                            val fav = item.favorite
                            val lang = VerseTypography.savedLanguage(null, fav.title, fav.author)
                            val font = if (VerseTypography.isChinese(lang)) zhFont else enFont
                            GroupCell(index = index, count = detached.size) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            fav.title,
                                            style = VerseType.headline.copy(fontFamily = font),
                                            color = colors.secondaryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            fav.author,
                                            style = VerseType.footnote.copy(fontFamily = font),
                                            color = colors.secondaryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    CircleButton(
                                        icon = VerseIcons.Trash,
                                        description = stringResource(R.string.unfavorite),
                                        tint = colors.destructive,
                                        onClick = {
                                            haptics(Haptic.Reject)
                                            onRemoveFavorite(fav.canonicalKey)
                                        },
                                    )
                                }
                            }
                        }
                        item(key = "detached-footer") {
                            SectionFooter(stringResource(R.string.detached_favorites_footer))
                        }
                    }

                    item(key = "local-note") {
                        SectionFooter(stringResource(R.string.collections_local_footer), Modifier.padding(top = 14.dp))
                    }
                }
            }

            1 -> {
                if (excerpts.isEmpty()) {
                    item(key = "empty-excerpts") {
                        EmptyState(
                            icon = VerseIcons.Quote,
                            title = stringResource(R.string.empty_excerpts_title),
                            body = stringResource(R.string.empty_excerpts_body),
                            action = stringResource(R.string.browse_library),
                            onAction = onBrowseLibrary,
                        )
                    }
                } else {
                    item(key = "excerpts-header") {
                        SectionHeader(
                            stringResource(
                                R.string.excerpts_count,
                                pluralStringResource(R.plurals.excerpts, excerpts.size, excerpts.size),
                            ),
                        )
                    }
                    items(excerpts, key = { it.excerpt.id }) { item ->
                        ExcerptCard(
                            item = item,
                            poemFont = if (VerseTypography.isChinese(item.excerpt.lang)) zhFont else enFont,
                            onOpenPoem = item.poemId?.let { id -> { onOpenPoem(id) } },
                            onEditNote = { editingExcerpt = item.excerpt },
                            onMakeCard = {
                                onShareExcerptCard(
                                    ShareCardDraft(
                                        title = item.excerpt.title,
                                        author = item.excerpt.author,
                                        era = null,
                                        lang = item.excerpt.lang,
                                        lines = item.excerpt.selectedText.lines(),
                                    ),
                                )
                            },
                            onDelete = {
                                haptics(Haptic.Reject)
                                onDeleteExcerpt(item.excerpt.id)
                            },
                        )
                    }
                    item(key = "excerpts-footer") {
                        SectionFooter(stringResource(R.string.excerpts_footer))
                    }
                }
            }

            else -> {
                if (anthologies.isEmpty()) {
                    item(key = "empty-anthologies") {
                        EmptyState(
                            icon = VerseIcons.Collections,
                            title = stringResource(R.string.empty_anthologies_title),
                            body = stringResource(R.string.empty_anthologies_body),
                            action = stringResource(R.string.new_anthology),
                            onAction = { creatingAnthology = true },
                        )
                    }
                } else {
                    item(key = "anthologies-header") {
                        SectionHeader(
                            stringResource(
                                R.string.anthologies_count,
                                pluralStringResource(R.plurals.anthologies, anthologies.size, anthologies.size),
                            ),
                        )
                    }
                    items(anthologies, key = { it.id }) { anthology ->
                        AnthologyCoverCard(
                            anthology = anthology,
                            onClick = { onOpenAnthology(anthology.id) },
                        )
                    }
                    item(key = "anthologies-create-btn") {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            SecondaryButton(
                                text = stringResource(R.string.new_anthology),
                                icon = VerseIcons.Plus,
                                onClick = { creatingAnthology = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (creatingAnthology) {
        AnthologyEditorSheet(
            onSave = onCreateAnthology,
            onDismiss = { creatingAnthology = false },
        )
    }

    editingExcerpt?.let { target ->
        var noteText by remember(target.id) { mutableStateOf(target.userNote.orEmpty()) }
        ModalBottomSheet(
            modifier = Modifier.inkOutline(SheetShape),
            onDismissRequest = { editingExcerpt = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = SheetShape,
            containerColor = colors.background,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = VerseSpace.page)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.edit_note), style = VerseType.title3, color = colors.label)
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { if (it.length <= 500) noteText = it },
                    placeholder = { Text(stringResource(R.string.excerpt_note_placeholder)) },
                    minLines = 3,
                    maxLines = 5,
                    shape = GroupShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                PrimaryButton(
                    text = stringResource(R.string.save),
                    icon = VerseIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics(Haptic.Confirm)
                        onUpdateExcerptNote(target.id, noteText)
                        editingExcerpt = null
                    },
                )
            }
        }
    }
}

@Composable
private fun ExcerptCard(
    item: ExcerptItem,
    poemFont: FontFamily,
    onOpenPoem: (() -> Unit)?,
    onEditNote: () -> Unit,
    onMakeCard: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = Verse.colors
    val exc = item.excerpt
    val isZh = VerseTypography.isChinese(exc.lang)
    Column(
        Modifier
            .padding(horizontal = VerseSpace.page, vertical = 6.dp)
            .fillMaxWidth()
            .then(if (onOpenPoem != null) Modifier.pressScale(onOpenPoem) else Modifier)
            .clip(CardShape)
            .background(colors.paper)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(
            exc.selectedText,
            style = VerseType.body.copy(
                fontFamily = poemFont,
                fontSize = if (isZh) 18.sp else 16.5.sp,
                lineHeight = if (isZh) 31.sp else 25.sp,
                localeList = VerseTypography.localeListFor(exc.lang),
            ),
            color = colors.ink,
        )
        val note = exc.userNote
        if (!note.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.width(2.5.dp).height(18.dp).background(colors.accent.copy(alpha = 0.65f)))
                Spacer(Modifier.width(10.dp))
                Text(note, style = VerseType.subhead, color = colors.secondaryLabel)
            }
        }
        val explanation = exc.aiExplanation
        if (!explanation.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(ContinuousShape(12.dp))
                    .background(colors.fill)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(R.string.context_explain_title),
                    style = VerseType.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                )
                Text(
                    explanation,
                    style = VerseType.footnote.copy(lineHeight = 19.sp),
                    color = colors.secondaryLabel,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    exc.title,
                    style = VerseType.footnote.copy(fontFamily = poemFont, fontWeight = FontWeight.SemiBold),
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    poemCredit(
                        exc.author, poemFont,
                        if (onOpenPoem == null) stringResource(R.string.detached_favorites) else null,
                    ),
                    style = VerseType.caption,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CircleButton(
                icon = VerseIcons.Share,
                description = stringResource(R.string.excerpt_make_card),
                size = 40.dp,
                iconSize = 18.dp,
                tint = colors.secondaryLabel,
                onClick = onMakeCard,
            )
            CircleButton(
                icon = VerseIcons.Edit,
                description = stringResource(R.string.edit_note),
                size = 40.dp,
                iconSize = 18.dp,
                tint = colors.secondaryLabel,
                onClick = onEditNote,
            )
            CircleButton(
                icon = VerseIcons.Trash,
                description = stringResource(R.string.delete),
                size = 40.dp,
                iconSize = 18.dp,
                tint = colors.destructive,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun AnthologyCoverCard(
    anthology: Anthology,
    onClick: () -> Unit,
) {
    val cover = AnthologyCover.fromId(anthology.coverStyle)
    Row(
        Modifier
            .padding(horizontal = VerseSpace.page, vertical = 6.dp)
            .fillMaxWidth()
            .pressScale(onClick)
            .clip(CardShape)
            .background(cover.background)
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                anthology.title,
                style = VerseType.title3,
                color = cover.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (anthology.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    anthology.description,
                    style = VerseType.footnote,
                    color = cover.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                pluralStringResource(R.plurals.poems, anthology.itemCount, anthology.itemCount),
                style = VerseType.caption.copy(fontWeight = FontWeight.Medium),
                color = cover.secondary,
            )
        }
        Spacer(Modifier.width(12.dp))
        VerseIcon(VerseIcons.Chevron, null, tint = cover.secondary, size = 18.dp)
    }
}
