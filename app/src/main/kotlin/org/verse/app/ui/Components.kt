package org.verse.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class Haptic { Tick, Confirm, Reject, LongPress }

/** System haptic constants need no VIBRATE permission and honour the user's touch-feedback switch. */
@Composable
fun rememberHaptics(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { kind ->
            val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            view.performHapticFeedback(
                when (kind) {
                    Haptic.Tick -> HapticFeedbackConstants.CLOCK_TICK
                    Haptic.Confirm -> if (modern) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
                    Haptic.Reject -> if (modern) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
                    Haptic.LongPress -> HapticFeedbackConstants.LONG_PRESS
                },
            )
        }
    }
}

/** Apple-style press feedback: a slight spring shrink instead of a ripple, for cards and buttons. */
fun Modifier.pressScale(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    if (inkDisplay) return@composed clickable(source, null, enabled, onClickLabel, role, onClick)
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, VerseMotion.spring(), label = "press")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(source, null, enabled, onClickLabel, role, onClick)
}

@Composable
fun VerseIcon(icon: ImageVector, description: String?, modifier: Modifier = Modifier, tint: Color = Verse.colors.label, size: Dp = 24.dp) {
    Icon(icon, description, modifier.size(size), tint = tint)
}

/** Circular 48 dp control. Pass a glass state to float it over content. */
@Composable
fun CircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glass: GlassState? = null,
    tint: Color = Verse.colors.label,
    container: Color? = null,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
) {
    val content: @Composable () -> Unit = {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) { VerseIcon(icon, null, tint = tint, size = iconSize) }
    }
    val tap = Modifier.pressScale(onClick, onClickLabel = description, pressedScale = 0.9f).semantics { contentDescription = description }
    when {
        glass != null -> GlassSurface(glass, CapsuleShape, modifier.then(tap)) { content() }
        container != null -> Box(modifier.then(tap).clip(CapsuleShape).background(container)) { content() }
        else -> Box(modifier.then(tap)) { content() }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = Verse.colors
    Row(
        modifier
            .heightIn(min = 50.dp)
            .pressScale(onClick)
            .clip(CapsuleShape)
            .background(colors.accent)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VerseIcon(icon, null, tint = colors.onAccent, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = VerseType.headline, color = colors.onAccent)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = Verse.colors
    Row(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(onClick)
            .clip(CapsuleShape)
            .background(colors.fill)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VerseIcon(icon, null, tint = colors.accent, size = 20.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = VerseType.subhead.copy(fontWeight = FontWeight.SemiBold), color = colors.accent)
    }
}

/** Selectable capsule with a 48 dp touch target around a 34 dp visual. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Verse.colors
    Box(
        modifier
            .height(VerseSpace.touch)
            .selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(34.dp)
                .clip(CapsuleShape)
                .background(if (selected) colors.label else colors.fill)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                VerseIcon(VerseIcons.Check, null, tint = colors.background, size = 14.dp)
                Spacer(Modifier.width(5.dp))
            }
            Text(
                label, style = VerseType.subhead, maxLines = 1,
                color = if (selected) colors.background else colors.label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

/** iOS segmented control. The track is 36 dp, each segment keeps a 48 dp touch height. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = Verse.colors.fill,
    thumb: Color = if (Verse.colors.dark) Color(0xFF636366) else Color.White,
    text: Color = Verse.colors.label,
) {
    val position by animateFloatAsState(selected.coerceAtLeast(0).toFloat(), VerseMotion.spring(), label = "segment")
    BoxWithConstraints(modifier.fillMaxWidth().height(VerseSpace.touch)) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val shape = ContinuousShape(9.dp)
        Box(Modifier.fillMaxSize().padding(vertical = 6.dp).clip(shape).background(track))
        if (selected >= 0) {
            Box(
                Modifier
                    .offset { IntOffset((segment.toPx() * position).roundToInt(), 0) }
                    .width(segment)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp, horizontal = 2.dp)
                    .shadow(if (inkDisplay) 0.dp else 1.5.dp, ContinuousShape(7.dp))
                    .background(if (inkDisplay) Color.Black else thumb, ContinuousShape(7.dp)),
            )
        }
        Row(Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(index == selected, interactionSource = null, indication = null, role = Role.Tab) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, style = VerseType.footnote, color = if (inkDisplay && index == selected) Color.White else text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/** iOS-style toggle; state is carried by thumb position and fill, never colour alone. */
@Composable
fun VerseSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    val colors = Verse.colors
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, VerseMotion.spring(), label = "switch")
    val haptics = rememberHaptics()
    Box(
        modifier
            .size(width = 60.dp, height = VerseSpace.touch)
            .toggleable(checked, interactionSource = null, indication = null, role = Role.Switch) {
                haptics(Haptic.Tick)
                onCheckedChange(it)
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 51.dp, height = 31.dp)
                .clip(CapsuleShape)
                .background(if (checked) colors.accent else colors.fill.copy(alpha = if (colors.dark) 0.5f else 0.16f).compositeOn(colors.tertiaryLabel)),
        ) {
            Box(
                Modifier
                    .offset { IntOffset(x.roundToPx(), 2.dp.roundToPx()) }
                    .size(27.dp)
                    .shadow(if (inkDisplay) 0.dp else 2.dp, CapsuleShape)
                    .background(Color.White, CapsuleShape),
            )
        }
    }
}

private fun Color.compositeOn(base: Color): Color = Color(
    red = red * alpha + base.red * (1 - alpha),
    green = green * alpha + base.green * (1 - alpha),
    blue = blue * alpha + base.blue * (1 - alpha),
    alpha = 1f,
)

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = VerseSpace.page + 16.dp, end = VerseSpace.page + 4.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = VerseType.sectionHeader, color = Verse.colors.secondaryLabel, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}

@Composable
fun SectionFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = VerseType.footnote, color = Verse.colors.secondaryLabel,
        modifier = modifier.padding(start = VerseSpace.page + 16.dp, end = VerseSpace.page + 16.dp, top = 8.dp),
    )
}

/** Inset grouped list section (HIG). Rows are separated by hairlines inset past the leading icon. */
@Composable
fun InsetGroup(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    rows: List<@Composable () -> Unit>,
) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(header)
        Column(
            Modifier
                .padding(horizontal = VerseSpace.page)
                .fillMaxWidth()
                .clip(GroupShape)
                .background(Verse.colors.surface),
        ) {
            rows.forEachIndexed { index, row ->
                row()
                if (index < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp), 0.5.dp, Verse.colors.separator)
            }
        }
        if (footer != null) SectionFooter(footer)
    }
}

@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Verse.colors.accent,
    titleColor: Color = Verse.colors.label,
    contentFont: androidx.compose.ui.text.font.FontFamily? = null,
    chevron: Boolean = false,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = Verse.colors
    val click = if (onClick != null) Modifier.clickable(indication = ripple(color = colors.label), interactionSource = null, onClick = onClick) else Modifier
    Row(
        modifier.fillMaxWidth().heightIn(min = VerseSpace.rowMin).then(click).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VerseIcon(icon, null, tint = iconTint, size = 24.dp)
            Spacer(Modifier.width(16.dp))
        } else {
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = VerseType.body.copy(fontFamily = contentFont), color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = VerseType.footnote.copy(fontFamily = contentFont), color = colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null) {
            Text(value, style = VerseType.body, color = colors.secondaryLabel, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
        trailing()
        if (chevron) VerseIcon(VerseIcons.Chevron, null, tint = colors.tertiaryLabel, size = 18.dp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** One row of a lazily rendered inset group: rounds the outer corners and draws inner separators. */
@Composable
fun GroupCell(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    separatorStart: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Verse.colors
    val first = index == 0
    val last = index == count - 1
    val shape = remember(first, last) {
        ContinuousShape(if (first) VerseRadius.group else 0.dp, if (last) VerseRadius.group else 0.dp)
    }
    val click = if (onClick != null) Modifier.clickable(indication = ripple(color = colors.label), interactionSource = null, onClick = onClick) else Modifier
    Column(
        modifier
            .padding(horizontal = VerseSpace.page)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .then(click),
    ) {
        content()
        if (!last) HorizontalDivider(Modifier.padding(start = separatorStart), 0.5.dp, colors.separator)
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = Verse.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(CapsuleShape).background(colors.fill), contentAlignment = Alignment.Center) {
            VerseIcon(icon, null, tint = colors.accent, size = 34.dp)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = VerseType.title3, color = colors.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = VerseType.subhead, color = colors.secondaryLabel, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(action, onAction, icon = VerseIcons.Import)
        }
    }
}

/**
 * Scrolling large title that collapses into a centred 17 sp inline title on a glass bar (HIG).
 * [bottomPadding] reserves room for the floating tab bar.
 */
@Composable
fun LargeTitleList(
    title: String,
    state: LazyListState,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    bottomPadding: Dp = VerseSpace.barHeight + VerseSpace.barMargin + 16.dp,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 44.dp.roundToPx() }
    val collapsed by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > threshold } }
    val glass = rememberGlassState()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier.fillMaxSize()) {
        GlassSource(glass, Modifier.fillMaxSize()) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = top + 8.dp, bottom = bottom + bottomPadding),
            ) {
                item(key = "large-title", contentType = "title") {
                    Column(Modifier.fillMaxWidth().padding(start = VerseSpace.page, end = 8.dp, top = 36.dp, bottom = 4.dp)) {
                        if (eyebrow != null) {
                            Text(eyebrow, style = VerseType.footnote.copy(fontWeight = FontWeight.SemiBold), color = Verse.colors.accent)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                title, style = VerseType.largeTitle, color = Verse.colors.label,
                                modifier = Modifier.weight(1f).semantics { heading() },
                            )
                            actions()
                        }
                    }
                }
                content()
            }
        }
        AnimatedVisibility(collapsed, enter = fadeIn(VerseMotion.quick()), exit = fadeOut(VerseMotion.quick())) {
            GlassSurface(glass, RectangleShape, Modifier.fillMaxWidth(), stroke = Color.Transparent) {
                Box(Modifier.fillMaxWidth().statusBarsPadding().height(48.dp)) {
                    Text(
                        title, style = VerseType.headline, color = Verse.colors.label,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Row(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
                }
                HorizontalDivider(Modifier.align(Alignment.BottomCenter), 0.5.dp, Verse.colors.separator)
            }
        }
    }
}
