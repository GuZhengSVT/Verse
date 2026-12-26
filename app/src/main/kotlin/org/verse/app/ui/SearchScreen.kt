package org.verse.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.verse.app.Paged
import org.verse.app.R
import org.verse.library.FacetOptions
import org.verse.library.LibraryFilter

@Composable
fun SearchScreen(
    query: String,
    filter: LibraryFilter,
    facets: FacetOptions,
    results: Paged,
    history: List<String>,
    zhFont: FontFamily,
    enFont: FontFamily,
    onQueryChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onLoadMore: () -> Unit,
    onOpenPoem: (Long, String) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(Unit) {
        if (query.isEmpty()) runCatching { focusRequester.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
    ) {
        // Top search bar
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .statusBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(
                    icon = VerseIcons.Back,
                    description = stringResource(R.string.back),
                    onClick = {
                        keyboard?.hide()
                        onBack()
                    },
                )
                Spacer(Modifier.width(4.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(ContinuousShape(14.dp))
                        .background(colors.fill)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerseIcon(VerseIcons.Search, null, tint = colors.secondaryLabel, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                stringResource(R.string.search),
                                style = VerseType.body,
                                color = colors.secondaryLabel,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = VerseType.body.copy(color = colors.label),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        CircleButton(
                            icon = VerseIcons.Close,
                            description = stringResource(R.string.clear),
                            tint = colors.secondaryLabel,
                            size = 40.dp,
                            iconSize = 16.dp,
                            onClick = { onQueryChange("") },
                        )
                    }
                }
            }

            // Quick filter capsules
            LazyRow(
                contentPadding = PaddingValues(horizontal = VerseSpace.page, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val languages = (facets.languages.map { it.value } + listOfNotNull(filter.lang)).distinct()
                if (languages.size > 1 || filter.lang != null) {
                    items(languages, key = { "lang:$it" }) { lang ->
                        val selected = filter.lang == lang
                        Chip(
                            label = languageDisplay(lang),
                            selected = selected,
                            onClick = { onFilterChange(filter.copy(lang = if (selected) null else lang)) },
                        )
                    }
                }
                item("fav") {
                    Chip(
                        label = stringResource(R.string.favorites),
                        selected = filter.favoritesOnly,
                        onClick = { onFilterChange(filter.copy(favoritesOnly = !filter.favoritesOnly)) },
                    )
                }
                item("short") {
                    val shortOnly = filter.maxLines == 14
                    Chip(
                        label = pluralStringResource(R.plurals.facet_max_lines_value, 14, 14),
                        selected = shortOnly,
                        onClick = { onFilterChange(filter.copy(maxLines = if (shortOnly) null else 14)) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        }

        // Body: history or live results
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 8.dp, bottom = navBottom + 24.dp),
        ) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                if (history.isNotEmpty()) {
                    item(key = "history-header") {
                        SectionHeader(
                            text = stringResource(R.string.recent_searches),
                            trailing = {
                                TextButton(onClick = onClearHistory) {
                                    Text(stringResource(R.string.clear), color = colors.accent, style = VerseType.footnote)
                                }
                            },
                        )
                    }
                    itemsIndexed(history, key = { _, term -> "hist-$term" }) { index, term ->
                        GroupCell(index = index, count = history.size, onClick = { onQueryChange(term) }) {
                            GroupRow(
                                title = term,
                                icon = VerseIcons.Search,
                                iconTint = colors.secondaryLabel,
                                chevron = true,
                            )
                        }
                    }
                }
                item(key = "search-tip") {
                    SectionFooter(
                        stringResource(R.string.search_tip),
                        Modifier.padding(top = 18.dp),
                    )
                }
            } else if (results.items.isEmpty() && !results.loading) {
                item(key = "no-results") {
                    EmptyState(
                        icon = VerseIcons.Search,
                        title = stringResource(R.string.none),
                        body = stringResource(R.string.search_empty_body),
                    )
                }
            } else {
                if (results.items.isNotEmpty()) {
                    item(key = "count-header") {
                        SectionHeader(
                            stringResource(
                                R.string.search_matches,
                                pluralStringResource(R.plurals.poems, results.items.size, results.items.size),
                            ),
                        )
                    }
                    itemsIndexed(results.items, key = { _, p -> p.id }) { index, poem ->
                        PoemRow(
                            poem = poem,
                            index = index,
                            count = results.items.size,
                            highlightQuery = trimmed,
                            zhFont = zhFont,
                            enFont = enFont,
                            showPack = true,
                            onClick = {
                                keyboard?.hide()
                                onOpenPoem(poem.id, trimmed)
                            },
                        )
                    }
                    if (results.hasMore) {
                        item(key = "search-more") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                                SecondaryButton(stringResource(R.string.load_more), onClick = onLoadMore)
                            }
                        }
                    }
                }
            }
        }
    }
}
