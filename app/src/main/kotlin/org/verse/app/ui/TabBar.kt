package org.verse.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.verse.app.R
import org.verse.app.Tab

private data class TabItem(val tab: Tab, val label: Int, val icon: ImageVector)

private val Tabs = listOf(
    TabItem(Tab.TODAY, R.string.tab_today, VerseIcons.Today),
    TabItem(Tab.LIBRARY, R.string.tab_library, VerseIcons.Library),
    TabItem(Tab.COLLECTIONS, R.string.tab_collections, VerseIcons.Collections),
    TabItem(Tab.PROFILE, R.string.tab_profile, VerseIcons.Profile),
)

/**
 * Floating Liquid Glass bottom navigation capsule + detached circular Search island (PLAN §2.1 & §3.2).
 * Compacts vertically while scrolling down and expands when scrolling up; dynamically clears the
 * gesture bar or 3-button navigation bar.
 */
@Composable
fun FloatingTabBar(
    current: Tab,
    onSelect: (Tab) -> Unit,
    onSearch: () -> Unit,
    glass: GlassState?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Gesture bar is ~16–24 dp; 3-button bar is ~48 dp. Keep a crisp 10–14 dp lift above it.
    val lift = if (navBottom > 32.dp) 8.dp else 14.dp
    val barHeight by animateDpAsState(
        if (compact) VerseSpace.barCompact else VerseSpace.barHeight,
        VerseMotion.spring(),
        label = "bar-height",
    )
    val searchSize by animateDpAsState(
        if (compact) VerseSpace.barCompact else 58.dp,
        VerseMotion.spring(),
        label = "search-size",
    )
    val selectedIndex = Tabs.indexOfFirst { it.tab == current }.coerceAtLeast(0)
    val pillPosition by animateFloatAsState(selectedIndex.toFloat(), VerseMotion.spring(), label = "tab-pill")
    val searchLabel = stringResource(R.string.tab_search)

    Row(
        modifier
            .fillMaxWidth()
            .then(if (inkDisplay) Modifier.background(Color.White).padding(top = 6.dp) else Modifier)
            .padding(start = 18.dp, end = 18.dp, bottom = navBottom + lift),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassSurface(
            state = glass,
            shape = CapsuleShape,
            modifier = Modifier
                .weight(1f)
                .height(barHeight)
                .shadow(
                    elevation = if (inkDisplay) 0.dp else if (colors.dark) 12.dp else 10.dp,
                    shape = CapsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (colors.dark) 0.45f else 0.14f),
                ),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
                val segment = maxWidth / Tabs.size
                val indicatorFill = if (inkDisplay) Color.Black else if (colors.dark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.065f)
                Box(
                    Modifier
                        .offset { IntOffset((segment.toPx() * pillPosition).roundToInt(), 0) }
                        .width(segment)
                        .fillMaxHeight()
                        .clip(CapsuleShape)
                        .background(indicatorFill),
                )
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    Tabs.forEach { item ->
                        val selected = item.tab == current
                        val label = stringResource(item.label)
                        val tint = if (inkDisplay && selected) Color.White else if (selected) colors.accent else colors.label.copy(alpha = 0.72f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .selectable(
                                    selected = selected,
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Tab,
                                ) {
                                    if (!selected) haptics(Haptic.Tick)
                                    onSelect(item.tab)
                                }
                                .semantics { contentDescription = label },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            VerseIcon(item.icon, null, tint = tint, size = if (compact) 21.dp else 22.dp)
                            AnimatedVisibility(
                                visible = !compact,
                                enter = fadeIn(VerseMotion.quick()) + expandVertically(VerseMotion.spring()),
                                exit = fadeOut(VerseMotion.quick()) + shrinkVertically(VerseMotion.spring()),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = label,
                                        style = VerseType.tab,
                                        color = tint,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        GlassSurface(
            state = glass,
            shape = CapsuleShape,
            modifier = Modifier
                .size(searchSize)
                .shadow(
                    elevation = if (inkDisplay) 0.dp else if (colors.dark) 12.dp else 10.dp,
                    shape = CapsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (colors.dark) 0.45f else 0.14f),
                )
                .pressScale(
                    onClick = {
                        haptics(Haptic.Tick)
                        onSearch()
                    },
                    onClickLabel = searchLabel,
                    pressedScale = 0.9f,
                )
                .semantics { contentDescription = searchLabel },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                VerseIcon(VerseIcons.Search, null, tint = colors.label, size = 22.dp)
            }
        }
    }
}
