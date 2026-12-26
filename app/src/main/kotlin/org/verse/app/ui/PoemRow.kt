package org.verse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.verse.app.R
import org.verse.library.PoemSummary
import org.verse.library.SearchMatch

/** Editorial poem row shared by Library, Search, and Collections. */
@Composable
fun PoemRow(
    poem: PoemSummary,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightQuery: String? = null,
    zhFont: FontFamily,
    enFont: FontFamily,
    showPack: Boolean = false,
) {
    val colors = Verse.colors
    val zh = VerseTypography.isChinese(poem.lang)
    val font = if (zh) zhFont else enFont
    val meta = listOfNotNull(poem.era, poem.author).joinToString(" · ")
    val match = remember(highlightQuery) { highlightQuery?.takeIf { it.isNotBlank() }?.let(::SearchMatch) }

    GroupCell(index = index, count = count, modifier = modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = highlighted(meta, match, colors.accent),
                    style = VerseType.footnote.copy(fontFamily = font, localeList = VerseTypography.localeListFor(poem.lang)),
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (poem.favorite) {
                    Spacer(Modifier.width(8.dp))
                    VerseIcon(
                        VerseIcons.HeartFilled,
                        description = stringResource(R.string.saved),
                        tint = colors.accent,
                        size = 14.dp,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = highlighted(poem.title, match, colors.accent),
                style = VerseType.title3.copy(
                    fontFamily = font,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    lineHeight = 27.sp,
                    fontFeatureSettings = if (zh) "chws" else "liga, kern",
                    localeList = VerseTypography.localeListFor(poem.lang),
                ),
                color = colors.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (poem.preview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = highlighted(poem.preview, match, colors.accent),
                    style = VerseType.subhead.copy(
                        fontFamily = font,
                        fontFeatureSettings = if (zh) "chws" else "liga, kern",
                        localeList = VerseTypography.localeListFor(poem.lang),
                    ),
                    color = colors.secondaryLabel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showPack) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = listOf(
                            poem.packName,
                            languageDisplay(poem.lang),
                            pluralStringResource(R.plurals.lines, poem.lineCount, poem.lineCount),
                        ).joinToString(" · "),
                        style = VerseType.caption,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun highlighted(text: String, match: SearchMatch?, accent: androidx.compose.ui.graphics.Color) = buildAnnotatedString {
    append(text)
    for (hit in match?.ranges(text).orEmpty()) {
        addStyle(
            SpanStyle(color = accent, fontWeight = FontWeight.SemiBold, background = accent.copy(alpha = 0.14f)),
            hit.first, hit.last + 1,
        )
    }
}
