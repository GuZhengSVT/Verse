package org.verse.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.verse.library.ReadingTarget
import org.verse.app.PoemCard
import org.verse.app.R
import org.verse.library.InstalledPack

@Composable
fun TodayScreen(
    packs: List<InstalledPack>,
    daily: PoemCard?,
    favoriteKeys: Set<String>,
    lastRead: ReadingTarget?,
    zhFont: FontFamily,
    enFont: FontFamily,
    listState: LazyListState,
    onOpenPoem: (Long) -> Unit,
    onContinueReading: (Long) -> Unit,
    onToggleFavorite: (Long, String) -> Unit,
    onOpenDeck: () -> Unit,
    onAddPack: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val dateLabel = remember(locale) { formatToday(locale) }
    val enabledPacks = packs.filter { it.enabled }

    LargeTitleList(
        title = stringResource(R.string.tab_today),
        eyebrow = dateLabel,
        state = listState,
    ) {
        when {
            packs.isEmpty() -> item(key = "empty-packs") {
                EmptyState(
                    icon = VerseIcons.Pack,
                    title = stringResource(R.string.empty_title),
                    body = stringResource(R.string.empty_body),
                    action = stringResource(R.string.add_pack),
                    onAction = onAddPack,
                )
            }
            enabledPacks.isEmpty() -> item(key = "disabled-packs") {
                EmptyState(
                    icon = VerseIcons.Pack,
                    title = stringResource(R.string.disabled_title),
                    body = stringResource(R.string.disabled),
                    action = stringResource(R.string.manage),
                    onAction = onOpenProfile,
                )
            }
            else -> {
                if (daily != null) {
                    item(key = "daily-hero") {
                        DailyPoemCard(
                            card = daily,
                            favorite = daily.summary.canonicalKey in favoriteKeys,
                            zhFont = zhFont,
                            enFont = enFont,
                            onOpen = { onOpenPoem(daily.summary.id) },
                            onToggleFavorite = { onToggleFavorite(daily.summary.id, daily.summary.canonicalKey) },
                            modifier = Modifier.padding(horizontal = VerseSpace.page, vertical = 10.dp),
                        )
                    }
                }
                item(key = "deck-entry") {
                    Spacer(Modifier.height(6.dp))
                    SerendipityBanner(
                        poemTotal = enabledPacks.sumOf { it.poemCount },
                        onClick = onOpenDeck,
                        modifier = Modifier.padding(horizontal = VerseSpace.page),
                    )
                }
                if (lastRead != null) {
                    item(key = "continue-reading") {
                        InsetGroup(
                            header = stringResource(R.string.continue_reading),
                            rows = listOf {
                                GroupRow(
                                    title = lastRead.title,
                                    subtitle = lastRead.author,
                                    contentFont = if (VerseTypography.isChinese(lastRead.lang)) zhFont else enFont,
                                    icon = VerseIcons.Library,
                                    chevron = true,
                                    onClick = { onContinueReading(lastRead.id) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyPoemCard(
    card: PoemCard,
    favorite: Boolean,
    zhFont: FontFamily,
    enFont: FontFamily,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val poem = card.summary
    val zh = VerseTypography.isChinese(poem.lang)
    val font = if (zh) zhFont else enFont
    val borderColor = if (inkDisplay) colors.separator else if (colors.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)

    Column(
        modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (inkDisplay) 0.dp else if (colors.dark) 8.dp else 14.dp,
                shape = CardShape,
                ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.4f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (colors.dark) 0.4f else 0.08f),
            )
            .pressScale(onClick = onOpen, pressedScale = 0.985f)
            .clip(CardShape)
            .background(colors.paper)
            .border(0.5.dp, borderColor, CardShape)
            .padding(24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.daily_poem).uppercase(),
                    style = VerseType.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
                    color = colors.accent,
                )
                val tag = listOfNotNull(card.form, languageDisplay(poem.lang)).joinToString(" · ")
                if (tag.isNotEmpty()) {
                    Text(tag, style = VerseType.caption, color = colors.secondaryLabel)
                }
            }
            CircleButton(
                icon = if (favorite) VerseIcons.HeartFilled else VerseIcons.Heart,
                description = stringResource(if (favorite) R.string.unfavorite else R.string.favorite),
                tint = if (favorite) colors.accent else colors.secondaryLabel,
                onClick = {
                    haptics(Haptic.Confirm)
                    onToggleFavorite()
                },
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = poem.title,
            style = VerseType.title1.copy(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 26.sp,
                lineHeight = 35.sp,
                fontFeatureSettings = if (zh) "chws" else "liga, kern",
                localeList = VerseTypography.localeListFor(poem.lang),
            ),
            color = colors.ink,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = listOfNotNull(poem.era, poem.author).joinToString(" · "),
            style = VerseType.subhead.copy(fontFamily = font, localeList = VerseTypography.localeListFor(poem.lang)),
            color = colors.secondaryLabel,
        )

        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(if (zh) 6.dp else 4.dp)) {
            card.lines.forEach { line ->
                if (line.isBlank()) {
                    Spacer(Modifier.height(10.dp))
                } else {
                    Text(
                        text = line,
                        style = VerseType.body.copy(
                            fontFamily = font,
                            fontSize = 18.sp,
                            lineHeight = 32.sp,
                            letterSpacing = if (zh) 0.4.sp else 0.sp,
                            fontFeatureSettings = if (zh) "chws" else "liga, kern",
                            localeList = VerseTypography.localeListFor(poem.lang),
                            textIndent = if (zh) TextIndent.None else TextIndent(0.sp, 18.sp),
                            lineBreak = if (zh) LineBreak.Simple else LineBreak.Paragraph,
                            hyphens = Hyphens.None,
                        ),
                        color = colors.ink,
                    )
                }
            }
            if (card.totalLines > card.lines.count { it.isNotBlank() }) {
                Text("…", style = VerseType.body, color = colors.secondaryLabel)
            }
        }

        Spacer(Modifier.height(22.dp))
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = poem.packName,
                style = VerseType.footnote,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.read_full),
                style = VerseType.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent,
            )
            VerseIcon(VerseIcons.Chevron, null, tint = colors.accent, size = 16.dp)
        }
    }
}

@Composable
private fun SerendipityBanner(poemTotal: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Verse.colors
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(onClick = onClick)
            .clip(GroupShape)
            .background(colors.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(ContinuousShape(12.dp))
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            VerseIcon(VerseIcons.Shuffle, null, tint = colors.accent, size = 22.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.deck_title), style = VerseType.headline, color = colors.label)
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.deck_subtitle, pluralStringResource(R.plurals.poems, poemTotal, poemTotal)),
                style = VerseType.footnote,
                color = colors.secondaryLabel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        VerseIcon(VerseIcons.Chevron, null, tint = colors.tertiaryLabel, size = 18.dp)
    }
}

private fun formatToday(locale: Locale): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd")
    return SimpleDateFormat(pattern, locale).format(Date())
}
