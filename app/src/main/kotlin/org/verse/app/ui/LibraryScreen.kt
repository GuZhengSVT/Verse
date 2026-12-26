package org.verse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.verse.app.Paged
import org.verse.app.R
import org.verse.library.FacetOption
import org.verse.library.FacetOptions
import org.verse.library.InstalledPack
import org.verse.library.LibraryFilter

private enum class FacetPicker { ERA, FORM, THEME, ANTHOLOGY, LINES, PACK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    packs: List<InstalledPack>,
    facets: FacetOptions,
    filter: LibraryFilter,
    paged: Paged,
    zhFont: FontFamily,
    enFont: FontFamily,
    listState: LazyListState,
    onFilter: (LibraryFilter) -> Unit,
    onLoadMore: () -> Unit,
    onOpenPoem: (Long) -> Unit,
    onAddPack: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val enabledPacks = remember(packs) { packs.filter { it.enabled } }
    val packCounts = remember(facets.packs) { facets.packs.associate { it.value to it.count } }
    val matchingPacks = remember(enabledPacks, packCounts) {
        enabledPacks.filter { it.manifest.packId in packCounts }
    }
    var picker by remember { mutableStateOf<FacetPicker?>(null) }
    val hasActiveFilter = filter != LibraryFilter()

    LaunchedEffect(filter) {
        if (listState.firstVisibleItemIndex > 1) listState.scrollToItem(0)
    }

    LargeTitleList(
        title = stringResource(R.string.tab_library),
        state = listState,
        actions = {
            if (packs.isNotEmpty()) {
                CircleButton(
                    icon = VerseIcons.Plus,
                    description = stringResource(R.string.add_pack),
                    tint = Verse.colors.accent,
                    onClick = onAddPack,
                )
            }
        },
    ) {
        when {
            packs.isEmpty() -> item(key = "empty") {
                EmptyState(
                    icon = VerseIcons.Library,
                    title = stringResource(R.string.empty_title),
                    body = stringResource(R.string.empty_body),
                    action = stringResource(R.string.add_pack),
                    onAction = onAddPack,
                )
            }
            enabledPacks.isEmpty() -> item(key = "disabled") {
                EmptyState(
                    icon = VerseIcons.Pack,
                    title = stringResource(R.string.disabled_title),
                    body = stringResource(R.string.disabled),
                    action = stringResource(R.string.manage),
                    onAction = onOpenProfile,
                )
            }
            else -> {
                if (facets.languages.size > 1 || filter.lang != null) {
                    item(key = "lang-segment") {
                        val values = (facets.languages.map { it.value } + listOfNotNull(filter.lang)).distinct()
                        val langs = listOf<String?>(null) + values
                        val labels = listOf(stringResource(R.string.all_short)) + values.map { languageDisplay(it) }
                        val selected = langs.indexOf(filter.lang).coerceAtLeast(0)
                        if (labels.size > 3) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = VerseSpace.page, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(labels) { idx, label ->
                                    Chip(label, idx == selected, { onFilter(filter.copy(lang = langs[idx])) })
                                }
                            }
                        } else SegmentedControl(
                            options = labels,
                            selected = selected,
                            onSelect = { idx -> onFilter(filter.copy(lang = langs[idx])) },
                            modifier = Modifier.padding(horizontal = VerseSpace.page, vertical = 4.dp),
                        )
                    }
                }

                item(key = "facet-chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = VerseSpace.page, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (facets.eras.isNotEmpty() || filter.era != null) {
                            item("era") {
                                Chip(
                                    label = filter.era ?: stringResource(R.string.facet_era),
                                    selected = filter.era != null,
                                    onClick = { picker = FacetPicker.ERA },
                                )
                            }
                        }
                        if (facets.forms.isNotEmpty() || filter.form != null) {
                            item("form") {
                                Chip(
                                    label = filter.form ?: stringResource(R.string.facet_form),
                                    selected = filter.form != null,
                                    onClick = { picker = FacetPicker.FORM },
                                )
                            }
                        }
                        if (facets.themes.isNotEmpty() || filter.theme != null) {
                            item("theme") {
                                Chip(
                                    label = filter.theme ?: stringResource(R.string.facet_theme),
                                    selected = filter.theme != null,
                                    onClick = { picker = FacetPicker.THEME },
                                )
                            }
                        }
                        if (facets.anthologies.isNotEmpty() || filter.anthology != null) {
                            item("anthology") {
                                Chip(
                                    label = filter.anthology ?: stringResource(R.string.facet_anthology),
                                    selected = filter.anthology != null,
                                    onClick = { picker = FacetPicker.ANTHOLOGY },
                                )
                            }
                        }
                        if (facets.lineLimits.isNotEmpty() || filter.maxLines != null) item("lines") {
                            Chip(
                                label = filter.maxLines?.let { pluralStringResource(R.plurals.facet_max_lines_value, it, it) }
                                    ?: stringResource(R.string.facet_length),
                                selected = filter.maxLines != null,
                                onClick = { picker = FacetPicker.LINES },
                            )
                        }
                        if (matchingPacks.size > 1 || filter.packId != null) {
                            item("pack") {
                                val packName = enabledPacks.firstOrNull { it.manifest.packId == filter.packId }?.manifest?.name
                                Chip(
                                    label = packName ?: stringResource(R.string.facet_pack),
                                    selected = filter.packId != null,
                                    onClick = { picker = FacetPicker.PACK },
                                )
                            }
                        }
                        if (hasActiveFilter) {
                            item("clear") {
                                Chip(
                                    label = stringResource(R.string.clear_filters),
                                    selected = false,
                                    onClick = { onFilter(LibraryFilter()) },
                                )
                            }
                        }
                    }
                }

                if (paged.items.isEmpty() && !paged.loading) {
                    item(key = "no-matches") {
                        EmptyState(
                            icon = VerseIcons.Search,
                            title = stringResource(R.string.none),
                            body = stringResource(R.string.none_filter_body),
                            action = if (hasActiveFilter) stringResource(R.string.clear_filters) else null,
                            onAction = { onFilter(LibraryFilter()) },
                        )
                    }
                } else {
                    item(key = "list-header") {
                        val header = if (hasActiveFilter) stringResource(R.string.filtered_poems) else stringResource(R.string.all)
                        SectionHeader(header)
                    }
                    itemsIndexed(paged.items, key = { _, p -> p.id }) { index, poem ->
                        PoemRow(
                            poem = poem,
                            index = index,
                            count = paged.items.size,
                            onClick = { onOpenPoem(poem.id) },
                            zhFont = zhFont,
                            enFont = enFont,
                            showPack = enabledPacks.size > 1,
                        )
                    }
                    if (paged.hasMore) {
                        item(key = "load-more") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                                SecondaryButton(stringResource(R.string.load_more), onClick = onLoadMore)
                            }
                        }
                    }
                }
            }
        }
    }

    picker?.let { activePicker ->
        FacetSheet(
            picker = activePicker,
            facets = facets,
            packs = matchingPacks,
            packCounts = packCounts,
            filter = filter,
            onSelect = { next ->
                onFilter(next)
                picker = null
            },
            onDismiss = { picker = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FacetSheet(
    picker: FacetPicker,
    facets: FacetOptions,
    packs: List<InstalledPack>,
    packCounts: Map<String, Int>,
    filter: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val title = when (picker) {
        FacetPicker.ERA -> stringResource(R.string.facet_era)
        FacetPicker.FORM -> stringResource(R.string.facet_form)
        FacetPicker.THEME -> stringResource(R.string.facet_theme)
        FacetPicker.ANTHOLOGY -> stringResource(R.string.facet_anthology)
        FacetPicker.LINES -> stringResource(R.string.facet_length)
        FacetPicker.PACK -> stringResource(R.string.facet_pack)
    }

    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = Verse.colors.background,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = VerseType.title3, color = Verse.colors.label, modifier = Modifier.weight(1f))
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = Verse.colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth()) {
                when (picker) {
                    FacetPicker.ERA -> facetItems(facets.eras, filter.era) { onSelect(filter.copy(era = it)) }
                    FacetPicker.FORM -> facetItems(facets.forms, filter.form) { onSelect(filter.copy(form = it)) }
                    FacetPicker.THEME -> facetItems(facets.themes, filter.theme) { onSelect(filter.copy(theme = it)) }
                    FacetPicker.ANTHOLOGY -> facetItems(facets.anthologies, filter.anthology) { onSelect(filter.copy(anthology = it)) }
                    FacetPicker.LINES -> {
                        val options = listOf<FacetOption?>(null) + facets.lineLimits
                        itemsIndexed(options) { index, option ->
                            val value = option?.value?.toInt()
                            val label = value?.let { pluralStringResource(R.plurals.facet_max_lines_value, it, it) }
                                ?: stringResource(R.string.any_option)
                            SelectableCell(label, option?.count?.toString(), filter.maxLines == value, index, options.size) {
                                onSelect(filter.copy(maxLines = value))
                            }
                        }
                    }
                    FacetPicker.PACK -> {
                        val total = packs.size + 1
                        item("any-pack") {
                            SelectableCell(stringResource(R.string.any_option), null, filter.packId == null, 0, total) {
                                onSelect(filter.copy(packId = null))
                            }
                        }
                        itemsIndexed(packs, key = { _, p -> p.manifest.packId }) { idx, pack ->
                            val count = packCounts.getValue(pack.manifest.packId)
                            SelectableCell(
                                label = pack.manifest.name,
                                count = pluralStringResource(R.plurals.poems, count, count),
                                selected = filter.packId == pack.manifest.packId,
                                index = idx + 1,
                                total = total,
                            ) {
                                onSelect(filter.copy(packId = pack.manifest.packId))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.facetItems(
    options: List<FacetOption>,
    selected: String?,
    onPick: (String?) -> Unit,
) {
    val total = options.size + 1
    item("any") {
        SelectableCell(stringResource(R.string.any_option), null, selected == null, 0, total) { onPick(null) }
    }
    itemsIndexed(options, key = { _, o -> "option:" + o.value }) { idx, option ->
        SelectableCell(
            label = option.value,
            count = option.count.toString(),
            selected = selected == option.value,
            index = idx + 1,
            total = total,
        ) { onPick(option.value) }
    }
}

@Composable
private fun SelectableCell(
    label: String,
    count: String?,
    selected: Boolean,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    GroupCell(index = index, count = total, onClick = onClick) {
        GroupRow(
            title = label,
            value = count,
            trailing = {
                if (selected) {
                    VerseIcon(VerseIcons.Check, null, tint = Verse.colors.accent, size = 18.dp, modifier = Modifier.padding(start = 8.dp))
                }
            },
        )
    }
}
