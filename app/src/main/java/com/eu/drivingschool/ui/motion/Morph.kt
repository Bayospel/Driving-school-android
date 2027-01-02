package com.eu.drivingschool.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Hue rotation: the accent colour slowly turns right round the colour wheel.

@Composable
fun rememberHueShift(seconds: Int = 9): () -> Float {
    val loop = rememberInfiniteTransition(label = "hue")
    val degrees = loop.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(seconds * 1000, easing = LinearEasing), RepeatMode.Restart),
        label = "degrees",
    )
    return { degrees.value }
}

/** A bright colour this many degrees round from orange. */
fun rotatedHue(degrees: Float, alpha: Float = 1f): Color = Color.hsv((12f + degrees) % 360f, 0.72f, 1f, alpha)

// Morphing icons: every shape is one closed outline on a 24 by 24 grid, so any can flow into any other.

private fun shape(vararg xy: Int): List<Offset> = List(xy.size / 2) { Offset(xy[it * 2].toFloat(), xy[it * 2 + 1].toFloat()) }

/** The same number of points spread evenly along the outline, starting nearest the top. */
private fun evenly(outline: List<Offset>, count: Int = 64): List<Offset> {
    val lengths = outline.indices.map { i ->
        val a = outline[i]
        val b = outline[(i + 1) % outline.size]
        hypot(b.x - a.x, b.y - a.y)
    }
    val total = lengths.sum()
    var edge = 0
    var before = 0f
    return List(count) { k ->
        val at = total * k / count
        while (edge < lengths.lastIndex && before + lengths[edge] < at) {
            before += lengths[edge]
            edge++
        }
        val t = if (lengths[edge] == 0f) 0f else (at - before) / lengths[edge]
        val a = outline[edge]
        val b = outline[(edge + 1) % outline.size]
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }
}

enum class IconShape(outline: List<Offset>) {
    CIRCLE(List(32) {
        val a = -PI / 2 + it * 2 * PI / 32
        Offset(12f + 8.5f * cos(a).toFloat(), 12f + 8.5f * sin(a).toFloat())
    }),
    HOME(shape(12, 3, 21, 11, 18, 11, 18, 20, 14, 20, 14, 14, 10, 14, 10, 20, 6, 20, 6, 11, 3, 11)),
    CALENDAR(shape(12, 5, 15, 5, 15, 3, 17, 3, 17, 5, 20, 5, 20, 21, 4, 21, 4, 5, 7, 5, 7, 3, 9, 3, 9, 5)),
    WHEEL(shape(12, 3, 18, 5, 21, 10, 21, 14, 18, 19, 14, 21, 12, 16, 10, 21, 6, 19, 3, 14, 3, 10, 6, 5)),
    PERSON(shape(12, 3, 15, 4, 16, 7, 15, 10, 13, 11, 18, 14, 20, 20, 4, 20, 6, 14, 11, 11, 9, 10, 8, 7, 9, 4)),
    PLAY(shape(8, 4, 20, 12, 8, 20)),
    CHECK(shape(19, 5, 22, 8, 10, 20, 2, 13, 5, 10, 10, 14));

    val points: List<Offset> = evenly(outline)
}

/**
 * Draws [shape]. Whenever [pulse] turns on, the outline melts into a circle and springs back;
 * whenever the shape changes, the old outline flows into the new one.
 */
@Composable
fun MorphIcon(shape: IconShape, tint: Color, modifier: Modifier = Modifier, pulse: Boolean = false) {
    val melt = remember { Animatable(0f) }
    LaunchedEffect(shape, pulse) {
        if (pulse) {
            melt.animateTo(1f, tween(150))
            melt.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f))
        } else {
            melt.animateTo(0f)
        }
    }
    Canvas(modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        val from = shape.points
        val to = IconShape.CIRCLE.points
        val t = melt.value
        val path = Path()
        from.indices.forEach { i ->
            val x = (from[i].x + (to[i].x - from[i].x) * t) * unit
            val y = (from[i].y + (to[i].y - from[i].y) * t) * unit
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, tint, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
