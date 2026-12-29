package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.theme.Gold
import com.eu.drivingschool.ui.theme.Orange

// On-screen controls used by the Night Chase arcade game.

@Composable
internal fun Chip(text: String) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.background(Color(0xB3000000), MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Touch and slide across the wheel to steer. It centres when released. */
@Composable
internal fun SteeringWheel(modifier: Modifier, onSteer: (Float) -> Unit) {
    val callback by rememberUpdatedState(onSteer)
    var steer by remember { mutableStateOf(0f) }
    DisposableEffect(Unit) { onDispose { callback(0f) } }
    Canvas(
        modifier.pointerInput(Unit) {
            fun turn(x: Float) {
                steer = ((x - size.width / 2f) / (size.width * 0.38f)).coerceIn(-1f, 1f)
                callback(steer)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                turn(down.position.x)
                do {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    if (finger != null && finger.pressed) {
                        turn(finger.position.x)
                        finger.consume()
                    }
                } while (finger?.pressed == true)
                steer = 0f
                callback(0f)
            }
        },
    ) {
        val r = size.minDimension / 2
        rotate(steer * 110f, center) {
            drawCircle(Color(0xFF444B58), r * 0.88f, style = Stroke(r * 0.2f))
            drawLine(Color(0xFF444B58), Offset(center.x - r * 0.85f, center.y), Offset(center.x + r * 0.85f, center.y), r * 0.16f)
            drawLine(Color(0xFF444B58), center, Offset(center.x, center.y + r * 0.85f), r * 0.16f)
            drawCircle(Orange, r * 0.24f, center)
            drawCircle(Gold, r * 0.08f, Offset(center.x, center.y - r * 0.88f))
        }
    }
}

/** Reports true while a finger is down. Each pedal tracks its own finger. */
@Composable
internal fun Pedal(label: String, color: Color, height: Dp, onHeld: (Boolean) -> Unit) {
    val callback by rememberUpdatedState(onHeld)
    var down by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { callback(false) } }
    Box(
        Modifier.size(62.dp, height)
            .background(if (down) color else color.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    callback(true)
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                    down = false
                    callback(false)
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
    }
}
