package com.eu.drivingschool.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.launch

private val Deep = Brush.verticalGradient(listOf(Color(0xFF2458C7), Color(0xFF0A2F80)))

/** A wave of blue rises over the form, the form changes underneath, and the wave drains off the top. */
class LiquidSwap internal constructor(val progress: Animatable<Float, *>, val play: (() -> Unit) -> Unit)

@Composable
fun rememberLiquidSwap(): LiquidSwap {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return remember {
        LiquidSwap(progress) { change ->
            if (!progress.isRunning) {
                scope.launch {
                    progress.animateTo(0.5f, tween(450, easing = FastOutSlowInEasing))
                    change()
                    progress.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
                    progress.snapTo(0f)
                }
            }
        }
    }
}

fun Modifier.liquid(swap: LiquidSwap): Modifier = drawWithContent {
    drawContent()
    val p = swap.progress.value
    if (p > 0f && p < 1f) {
        val wave = size.height * 0.16f
        // First half: the surface climbs. Second half: the tail of the water follows it up.
        val rising = p < 0.5f
        val level = if (rising) size.height + wave - (size.height + wave * 2) * (p * 2)
        else size.height + wave - (size.height + wave * 2) * ((p - 0.5f) * 2)
        val far = if (rising) size.height + wave * 2 else -wave * 2
        val path = Path().apply {
            moveTo(0f, level)
            cubicTo(size.width * 0.30f, level - wave, size.width * 0.65f, level + wave, size.width, level - wave * 0.3f)
            lineTo(size.width, far)
            lineTo(0f, far)
            close()
        }
        drawPath(path, Deep)
        drawCircle(Color.White.copy(alpha = 0.08f), size.width * 0.22f, Offset(size.width * 0.72f, level + if (rising) wave * 2 else -wave * 2))
    }
}
