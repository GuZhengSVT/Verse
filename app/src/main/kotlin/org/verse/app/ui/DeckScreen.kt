package org.verse.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.verse.app.PoemCard
import org.verse.app.R
import org.verse.library.FacetOption

/**
 * Fullscreen Serendipity Deck (PLAN §2.2 Module 4).
 * Supports omni-directional swipe (left, right, or up) with spring snap-back, 50-card undo stack,
 * tap-to-read, and accessible bottom dock controls.
 */
@Composable
fun DeckScreen(
    card: PoemCard?,
    empty: Boolean,
    depth: Int,
    selectedLang: String?,
    languages: List<FacetOption>,
    favorite: Boolean,
    zhFont: FontFamily,
    enFont: FontFamily,
    onSelectLanguage: (String?) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenPoem: (Long) -> Unit,
    onToggleFavorite: (Long, String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val inkDisplay = LocalInkDisplay.current
    val exitSpec = VerseMotion.quick<Offset>()
    val returnSpec = VerseMotion.spring<Offset>()
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val flingDistancePx = with(density) { 460.dp.toPx() }

    LaunchedEffect(card?.summary?.id) {
        offset.snapTo(Offset.Zero)
    }

    fun dismissCard(direction: Offset) {
        scope.launch {
            val mag = hypot(direction.x, direction.y).coerceAtLeast(1f)
            val target = Offset(direction.x / mag * flingDistancePx, direction.y / mag * flingDistancePx)
            if (!inkDisplay) offset.animateTo(target, exitSpec)
            haptics(Haptic.Tick)
            onNext()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(
                icon = VerseIcons.Back,
                description = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                stringResource(R.string.deck_title),
                style = VerseType.headline,
                color = colors.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Spacer(Modifier.size(48.dp))
        }

        // Language quick filter strip
        if (languages.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = VerseSpace.page),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("all") {
                    Chip(
                        label = stringResource(R.string.all_short),
                        selected = selectedLang == null,
                        onClick = { onSelectLanguage(null) },
                    )
                }
                items(languages, key = { it.value }) { lang ->
                    Chip(
                        label = languageDisplay(lang.value),
                        selected = selectedLang == lang.value,
                        onClick = { onSelectLanguage(lang.value) },
                    )
                }
            }
        }

        // Stacked physical deck area
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = VerseSpace.page, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (empty) {
                EmptyState(
                    icon = VerseIcons.Shuffle,
                    title = stringResource(R.string.none),
                    body = stringResource(R.string.deck_empty_body),
                )
            } else if (card != null) {
                val dragProgress = if (inkDisplay) 0f else (hypot(offset.value.x, offset.value.y) / dismissThresholdPx).coerceIn(0f, 1f)
                val borderColor = if (inkDisplay) colors.separator else if (colors.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)

                // Back stack card #2
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .graphicsLayer {
                            val s = 0.90f + 0.04f * dragProgress
                            scaleX = s
                            scaleY = s
                            translationY = (26.dp.toPx()) * (1f - 0.35f * dragProgress)
                        }
                        .clip(CardShape)
                        .background(colors.paper.copy(alpha = 0.65f))
                        .border(0.5.dp, borderColor, CardShape),
                )

                // Back stack card #1
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .graphicsLayer {
                            val s = 0.95f + 0.05f * dragProgress
                            scaleX = s
                            scaleY = s
                            translationY = (14.dp.toPx()) * (1f - dragProgress)
                        }
                        .clip(CardShape)
                        .background(colors.paper.copy(alpha = 0.85f))
                        .border(0.5.dp, borderColor, CardShape),
                )

                // Active interactive top card
                val poem = card.summary
                val zh = VerseTypography.isChinese(poem.lang)
                val font = if (zh) zhFont else enFont

                Column(
                    Modifier
                        .fillMaxSize()
                        .offset { if (inkDisplay) IntOffset.Zero else IntOffset(offset.value.x.roundToInt(), offset.value.y.roundToInt()) }
                        .graphicsLayer {
                            rotationZ = if (inkDisplay) 0f else (offset.value.x / 26f).coerceIn(-12f, 12f)
                        }
                        .pointerInput(poem.id) {
                            detectDragGestures(
                                onDragEnd = {
                                    val cur = offset.value
                                    val movedEnough = abs(cur.x) > dismissThresholdPx || cur.y < -dismissThresholdPx
                                    if (movedEnough) {
                                        dismissCard(cur)
                                    } else {
                                        scope.launch { offset.animateTo(Offset.Zero, returnSpec) }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { offset.animateTo(Offset.Zero, returnSpec) }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch { offset.snapTo(offset.value + dragAmount) }
                                },
                            )
                        }
                        .shadow(
                            elevation = if (inkDisplay) 0.dp else if (colors.dark) 12.dp else 18.dp,
                            shape = CardShape,
                            ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.48f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (colors.dark) 0.48f else 0.12f),
                        )
                        .pressScale(onClick = { onOpenPoem(poem.id) }, pressedScale = 0.985f)
                        .clip(CardShape)
                        .background(colors.paper)
                        .border(0.5.dp, borderColor, CardShape)
                        .padding(26.dp),
                ) {
                    val tag = listOfNotNull(card.form, languageDisplay(poem.lang)).joinToString(" · ")
                    if (tag.isNotEmpty()) {
                        Text(
                            tag.uppercase(),
                            style = VerseType.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                            color = colors.accent,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        poem.title,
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
                        listOfNotNull(poem.era, poem.author).joinToString(" · "),
                        style = VerseType.subhead.copy(fontFamily = font, localeList = VerseTypography.localeListFor(poem.lang)),
                        color = colors.secondaryLabel,
                    )
                    Spacer(Modifier.height(22.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(if (zh) 6.dp else 4.dp),
                    ) {
                        card.lines.forEach { line ->
                            if (line.isBlank()) {
                                Spacer(Modifier.height(10.dp))
                            } else {
                                Text(
                                    line,
                                    style = VerseType.body.copy(
                                        fontFamily = font,
                                        fontSize = 18.sp,
                                        lineHeight = 31.sp,
                                        letterSpacing = if (zh) 0.4.sp else 0.sp,
                                        fontFeatureSettings = if (zh) "chws" else "liga, kern",
                                        localeList = VerseTypography.localeListFor(poem.lang),
                                        textIndent = if (zh) TextIndent.None else TextIndent(0.sp, 18.sp),
                                        lineBreak = if (zh) LineBreak.Simple else LineBreak.Paragraph,
                                        hyphens = Hyphens.None,
                                    ),
                                    color = colors.ink,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.deck_hint),
                            style = VerseType.caption,
                            color = colors.secondaryLabel,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.read_full),
                            style = VerseType.footnote.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent,
                        )
                        VerseIcon(VerseIcons.Chevron, null, tint = colors.accent, size = 16.dp)
                    }
                }
            }
        }

        // Accessible bottom action bar
        if (card != null && !empty) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VerseSpace.page, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(
                    icon = VerseIcons.Undo,
                    description = stringResource(R.string.previous_card),
                    container = colors.surface,
                    tint = if (depth > 0) colors.label else colors.tertiaryLabel,
                    size = 54.dp,
                    onClick = {
                        if (depth > 0) {
                            haptics(Haptic.Tick)
                            onPrevious()
                        }
                    },
                )
                CircleButton(
                    icon = if (favorite) VerseIcons.HeartFilled else VerseIcons.Heart,
                    description = stringResource(if (favorite) R.string.unfavorite else R.string.favorite),
                    container = colors.surface,
                    tint = if (favorite) colors.accent else colors.label,
                    size = 54.dp,
                    onClick = {
                        haptics(Haptic.Confirm)
                        onToggleFavorite(card.summary.id, card.summary.canonicalKey)
                    },
                )
                PrimaryButton(
                    text = stringResource(R.string.next_card),
                    icon = VerseIcons.Shuffle,
                    onClick = { dismissCard(Offset(-1f, -0.25f)) },
                )
            }
        }
    }
}
