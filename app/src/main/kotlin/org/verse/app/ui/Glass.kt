package org.verse.app.ui

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Backdrop blur for floating chrome only (PLAN §3.2 "Liquid Glass"). Content drawn inside a
 * [GlassSource] is recorded once into a GraphicsLayer; each [GlassSurface] re-draws that layer
 * through a GPU blur. API 31+ uses RenderEffect; older systems and "reduce transparency" fall back
 * to an 88 % opaque tint, so no glass ever sits on top of illegible text.
 */
@Stable
class GlassState(blurAllowed: Boolean) {
    internal var layer: GraphicsLayer? = null
    internal var origin = Offset.Zero
    internal var backdrop = Color.Transparent
    var blurAllowed by mutableStateOf(blurAllowed)
    val blurring: Boolean get() = blurAllowed && BLUR_SUPPORTED
}

val BLUR_SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** User preference "reduce transparency"; also forced on when blur is unsupported. */
val LocalReduceTransparency = staticCompositionLocalOf { false }

@Composable
fun rememberGlassState(reduceTransparency: Boolean = LocalReduceTransparency.current): GlassState {
    val state = remember { GlassState(!reduceTransparency) }
    SideEffect { state.blurAllowed = !reduceTransparency }
    return state
}

@Composable
fun GlassSource(
    state: GlassState,
    modifier: Modifier = Modifier,
    backdrop: Color = Verse.colors.background,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!state.blurring) {
        state.layer = null
        Box(modifier, content = content)
        return
    }
    val layer = rememberGraphicsLayer()
    SideEffect {
        state.layer = layer
        state.backdrop = backdrop
    }
    Box(
        modifier
            .onGloballyPositioned { state.origin = it.positionInRoot() }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
        content = content,
    )
}

private class Position {
    var value = Offset.Zero
}

@Composable
fun GlassSurface(
    state: GlassState?,
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Verse.colors.glassTint,
    fallback: Color = Verse.colors.glassFallback,
    stroke: Color = Verse.colors.glassStroke,
    blurRadius: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val inkDisplay = LocalInkDisplay.current
    val blurring = state?.blurring == true
    val blurLayer = if (blurring) rememberGraphicsLayer() else null
    val position = remember { Position() }
    Box(
        modifier
            .onGloballyPositioned { position.value = it.positionInRoot() }
            .clip(shape)
            .drawBehind {
                val source = state?.layer
                if (blurLayer != null && source != null) {
                    val r = blurRadius.toPx()
                    val pad = (r * 2).toInt()
                    blurLayer.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    blurLayer.colorFilter = Saturate
                    blurLayer.topLeft = IntOffset(-pad, -pad)
                    blurLayer.record(IntSize(size.width.toInt() + pad * 2, size.height.toInt() + pad * 2)) {
                        if (state.backdrop.alpha > 0f) drawRect(state.backdrop)
                        val dx = state.origin.x - position.value.x + pad
                        val dy = state.origin.y - position.value.y + pad
                        translate(dx, dy) { drawLayer(source) }
                    }
                    drawLayer(blurLayer)
                    drawRect(tint)
                } else {
                    drawRect(if (inkDisplay) Color.White else fallback)
                }
            }
            .border(0.5.dp, if (inkDisplay && stroke != Color.Transparent) Color.Black else stroke, shape),
        content = content,
    )
}

private val Saturate = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.5f) })
