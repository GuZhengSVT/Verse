package org.verse.app.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Continuous-curvature rounded rectangle ("squircle"), using the corner-smoothing construction
 * popularised by Figma. A smoothing of 0.6 approximates Apple's system shapes; 0 is a plain arc.
 * Written in-house so the base APK needs no extra shape library.
 */
@Immutable
class ContinuousShape(
    private val top: Dp,
    private val bottom: Dp = top,
    private val smoothing: Float = 0.6f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val budget = min(size.width, size.height) / 2f
        val rt = with(density) { top.toPx() }.coerceIn(0f, budget)
        val rb = with(density) { bottom.toPx() }.coerceIn(0f, budget)
        if (rt == 0f && rb == 0f) return Outline.Rectangle(Rect(Offset.Zero, size))
        val path = Path()
        val w = size.width
        val h = size.height
        // Clockwise from the top edge: top-right, bottom-right, bottom-left, top-left.
        corner(path, rt, budget, quarter = 0, vertex = Offset(w, 0f), first = true)
        corner(path, rb, budget, quarter = 1, vertex = Offset(w, h))
        corner(path, rb, budget, quarter = 2, vertex = Offset(0f, h))
        corner(path, rt, budget, quarter = 3, vertex = Offset(0f, 0f))
        path.close()
        return Outline.Generic(path)
    }

    private fun corner(path: Path, radius: Float, budget: Float, quarter: Int, vertex: Offset, first: Boolean = false) {
        // Points are built for the top-right corner relative to its vertex, then rotated.
        fun map(x: Float, y: Float): Offset = when (quarter) {
            0 -> Offset(vertex.x + x, vertex.y + y)
            1 -> Offset(vertex.x - y, vertex.y + x)
            2 -> Offset(vertex.x - x, vertex.y - y)
            else -> Offset(vertex.x + y, vertex.y - x)
        }
        if (radius <= 0f) {
            val p = map(0f, 0f)
            if (first) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            return
        }
        var s = smoothing.coerceIn(0f, 1f)
        var p = (1 + s) * radius
        val maxSmoothing = budget / radius - 1f
        s = min(s, maxSmoothing).coerceAtLeast(0f)
        p = min(p, budget)
        val arcMeasure = 90f * (1f - s)
        val arcLength = sin(rad(arcMeasure / 2f)) * radius * sqrt(2f)
        val alpha = (90f - arcMeasure) / 2f
        val p3p4 = radius * tan(rad(alpha / 2f))
        val beta = 45f * s
        val c = p3p4 * cos(rad(beta))
        val d = c * tan(rad(beta))
        val b = (p - arcLength - c - d) / 3f
        val a = 2f * b

        val start = map(-p, 0f)
        if (first) path.moveTo(start.x, start.y) else path.lineTo(start.x, start.y)
        if (s > 0f) {
            val c1 = map(-p + a, 0f)
            val c2 = map(-p + a + b, 0f)
            val e = map(-p + a + b + c, d)
            path.cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
        }
        val center = map(-radius, radius)
        path.arcTo(
            Rect(center, radius),
            startAngleDegrees = -45f - arcMeasure / 2f + 90f * quarter,
            sweepAngleDegrees = arcMeasure,
            forceMoveTo = false,
        )
        if (s > 0f) {
            val c1 = map(0f, p - a - b)
            val c2 = map(0f, p - a)
            val e = map(0f, p)
            path.cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
        } else {
            val e = map(0f, p)
            path.lineTo(e.x, e.y)
        }
    }

    private fun rad(deg: Float) = deg * PI.toFloat() / 180f

    override fun equals(other: Any?) =
        other is ContinuousShape && other.top == top && other.bottom == bottom && other.smoothing == smoothing

    override fun hashCode() = (top.hashCode() * 31 + bottom.hashCode()) * 31 + smoothing.hashCode()
}

val CapsuleShape = ContinuousShape(999.dp, smoothing = 0f)
val CardShape = ContinuousShape(VerseRadius.card)
val GroupShape = ContinuousShape(VerseRadius.group)
val SheetShape = ContinuousShape(VerseRadius.sheet, 0.dp)
