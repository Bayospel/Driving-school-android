package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eu.drivingschool.sim.ChaseEngine
import com.eu.drivingschool.sim.ChaseState
import com.eu.drivingschool.sim.Controls
import com.eu.drivingschool.ui.theme.Gold
import com.eu.drivingschool.ui.theme.Orange
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChaseScreen() {
    var state by remember { mutableStateOf(ChaseState()) }
    var controls by remember { mutableStateOf(Controls()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                // The chase starts with the first press of GAS.
                if (state.time > 0f || controls.gas) state = ChaseEngine.step(state, controls, dt)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Canvas(Modifier.fillMaxSize()) { clipRect { drawChase(state) } }
            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Chip("SCORE ${state.score}")
                    Chip("${(state.speed * 3.6f).toInt()} km/h")
                    Chip("BLAST ${state.fireGap.toInt()} m")
                }
                Chip(
                    if (state.time == 0f) "Hold GAS to escape"
                    else "${(ChaseEngine.FINISH - state.s).toInt().coerceAtLeast(0)} m to safety",
                )
            }
            if (state.over) {
                Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (state.escaped) "YOU ESCAPED" else "CAUGHT IN THE BLAST",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text("Score ${state.score}, roadblocks ${state.smashed}, crashes ${state.crashes}")
                        Button(onClick = { state = ChaseState() }) { Text("Race again") }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0B0D14)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SteeringWheel(Modifier.size(140.dp)) { controls = controls.copy(steer = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                Pedal("BRAKE", Color(0xFFC62828), 110.dp) { controls = controls.copy(brake = it) }
                Pedal("GAS", Color(0xFF2E7D32), 134.dp) { controls = controls.copy(gas = it) }
            }
        }
    }
}

private fun DrawScope.drawChase(state: ChaseState) {
    val w = size.width
    val h = size.height
    val fast = state.speed / ChaseEngine.TOP_SPEED
    val horizon = h * 0.38f
    val focal = minOf(w * 0.95f, h * 0.85f)
    val camS = state.s - 7f
    val camX = state.x * 0.7f
    val camH = 3f
    val near = 2f
    val shake = if (state.fireGap < 20f) sin(state.time * 60f) * 6f else 0f
    val flashRed = (state.time * 5f).toInt() % 2 == 0
    val police = if (flashRed) Color(0xFFFF1744) else Color(0xFF2979FF)

    fun at(x: Float, s: Float, up: Float = 0f): Offset {
        val z = (s - camS).coerceAtLeast(near)
        return Offset(w / 2 + (x - camX) * focal / z + shake, horizon + (camH - up) * focal / z)
    }
    fun shape(color: Color, a: Offset, b: Offset, c: Offset, d: Offset) { val p = listOf(a, b, c, d)
        val path = Path()
        path.moveTo(p[0].x, p[0].y)
        p.drop(1).forEach { path.lineTo(it.x, it.y) }
        path.close()
        drawPath(path, color)
    }
    fun ground(color: Color, x0: Float, x1: Float, s0: Float, s1: Float) {
        val from = maxOf(s0, camS + near)
        if (s1 > from) shape(color, at(x0, from), at(x1, from), at(x1, s1), at(x0, s1))
    }
    fun wall(color: Color, x: Float, s0: Float, s1: Float, top: Float) {
        val from = maxOf(s0, camS + near)
        if (s1 > from) shape(color, at(x, from), at(x, s1), at(x, s1, top), at(x, from, top))
    }

    // Night sky, road and pavements.
    val edge = ChaseEngine.ROAD_HALF
    drawRect(Brush.verticalGradient(listOf(Color(0xFF05061A), Color(0xFF3B1F5C)), 0f, horizon), size = Size(w, horizon))
    drawRect(Color(0xFF12131C), Offset(0f, horizon), Size(w, h - horizon))
    ground(Color(0xFF232636), -edge - 3f, edge + 3f, camS, camS + 200f)
    ground(Color(0xFF181B27), -edge, edge, camS, camS + 200f)

    // Procedural city: every block comes from its index, so it never needs storing.
    val neon = listOf(Color(0xFFFF2D95), Color(0xFF00E5FF), Gold, Color(0xFF7CFF4F))
    val block = 16f
    val first = (camS / block).toInt()
    for (i in first + 11 downTo first) {
        val s = i * block
        for (side in listOf(-1f, 1f)) {
            val seed = i * 31 + if (side > 0) 7 else 3
            val top = 7f + seed.mod(9)
            val x = side * (edge + 3f)
            wall(Color(0xFF1B1E33 + 0x00040404L * seed.mod(4)), x, s, s + block - 2f, top)
            var floor = 1.5f
            while (floor < top - 1f) {
                for (n in 0..3) {
                    if ((seed + n * 5 + floor.toInt() * 3).mod(4) == 0) {
                        val ws = s + 1f + n * 3f
                        val from = maxOf(ws, camS + near)
                        if (ws + 1.5f > from) {
                            shape(Color(0xFFFFE082), at(x, from, floor), at(x, ws + 1.5f, floor),
                                at(x, ws + 1.5f, floor + 0.8f), at(x, from, floor + 0.8f))
                        }
                    }
                }
                floor += 2f
            }
            // Neon sign and its reflection on the wet road.
            val color = neon[seed.mod(neon.size)]
            val z = s + 4f - camS
            if (z > near + 1f && seed.mod(3) != 0) {
                val signX = side * (edge + 2.8f)
                drawLine(color, at(signX, s + 4f, 3f), at(signX, s + 4f, 5.5f), 0.5f * focal / z)
                val reflectX = side * (edge - 1.2f)
                drawLine(color.copy(alpha = 0.22f), at(reflectX, s + 4f), at(reflectX, s - 3f), 0.7f * focal / z)
            }
        }
    }

    // Lane dashes stretch with speed (motion blur).
    var dash = (camS / 9f).toInt() * 9f
    while (dash < camS + 120f) {
        val length = 3f + fast * 4.5f
        ground(Color.White.copy(alpha = 0.8f - fast * 0.3f), -1.9f, -1.7f, dash, dash + length)
        ground(Color.White.copy(alpha = 0.8f - fast * 0.3f), 1.7f, 1.9f, dash, dash + length)
        dash += 9f
    }
    ground(Gold, -edge, -edge + 0.2f, camS, camS + 200f)
    ground(Gold, edge - 0.2f, edge, camS, camS + 200f)

    // Police light washing over the road.
    ground(police.copy(alpha = 0.12f), -edge, edge, camS, state.s + 25f)

    fun car(x: Float, s: Float, body: Color, hero: Boolean) {
        val z = s - camS
        if (z < near + 2.2f || z > 180f) return
        val rear = s - 2.1f
        val front = s + 2.1f
        // Reflection, wheels, wedge body, cabin, spoiler and tail lights.
        ground(body.copy(alpha = 0.25f), x - 0.8f, x + 0.8f, rear - 2.5f, rear)
        for (side in listOf(-1f, 1f)) {
            val wx = x + side * 0.95f
            drawLine(Color.Black, at(wx, rear + 0.5f), at(wx, rear + 0.5f, 0.6f), 0.35f * focal / (rear + 0.5f - camS))
        }
        shape(body, at(x - 1f, rear, 0.25f), at(x + 1f, rear, 0.25f), at(x + 0.95f, rear, 0.85f), at(x - 0.95f, rear, 0.85f))
        shape(body.copy(alpha = 0.85f), at(x - 0.95f, rear, 0.85f), at(x + 0.95f, rear, 0.85f),
            at(x + 0.75f, front, 0.55f), at(x - 0.75f, front, 0.55f))
        shape(Color(0xFF0D1B2A), at(x - 0.7f, rear + 1f, 0.85f), at(x + 0.7f, rear + 1f, 0.85f),
            at(x + 0.45f, rear + 1.9f, 1.25f), at(x - 0.45f, rear + 1.9f, 1.25f))
        shape(body, at(x - 0.45f, rear + 1.9f, 1.25f), at(x + 0.45f, rear + 1.9f, 1.25f),
            at(x + 0.55f, rear + 3f, 0.75f), at(x - 0.55f, rear + 3f, 0.75f))
        if (hero) {
            drawLine(Color(0xFF111111), at(x - 1.05f, rear, 1.1f), at(x + 1.05f, rear, 1.1f), 0.12f * focal / (rear - camS))
        }
        drawLine(Color(0xFFFF1744), at(x - 0.85f, rear, 0.65f), at(x + 0.85f, rear, 0.65f), 0.09f * focal / (rear - camS))
    }

    // Draw from far to near.
    val things = mutableListOf<Pair<Float, () -> Unit>>()
    state.traffic.forEach { t ->
        val colors = listOf(Color(0xFF00BCD4), Color(0xFFECEFF1), Color(0xFF8E24AA))
        things += t.s to { car(t.x, t.s, colors[t.id % 3], false) }
    }
    state.roadblocks.forEach { block0 ->
        things += block0.s to {
            val z = block0.s - camS
            val broken = block0.brokenAt
            if (broken == null) {
                if (z > near && z < 180f) {
                    for (n in -5..4) {
                        val x = n * 1.1f
                        shape(if (n % 2 == 0) Orange else Color.White, at(x, block0.s, 0.3f), at(x + 1.1f, block0.s, 0.3f),
                            at(x + 1.1f, block0.s, 1.3f), at(x, block0.s, 1.3f))
                    }
                    drawCircle(police, 0.5f * focal / z, at(-3f, block0.s, 1.6f))
                    drawCircle(police, 0.5f * focal / z, at(3f, block0.s, 1.6f))
                }
            } else {
                // Fragments fly apart and fall under gravity.
                val t = state.time - broken
                if (t < 1.4f) {
                    for (n in 0 until 28) {
                        val x = (n % 10 - 4.5f) * 1.1f + cos(n * 2.4f) * 7f * t
                        val s = block0.s + (20f + n % 5 * 6f) * t
                        val up = 0.8f + (5f + n % 4 * 2f) * t - 9.8f * t * t
                        val dz = s - camS
                        if (dz > near && up > 0f) {
                            drawCircle(if (n % 2 == 0) Orange else Color.White, 0.18f * focal / dz, at(x, s, up))
                        }
                    }
                }
                if (t < 0.6f && z > near) {
                    val centre = at(0f, block0.s + 6f, 1f)
                    val radius = (1f + t * 8f) * focal / (z + 6f)
                    drawCircle(Orange.copy(alpha = 0.8f - t), radius, centre)
                    drawCircle(Gold.copy(alpha = 0.9f - t), radius * 0.55f, centre)
                }
            }
        }
    }
    things += state.s to {
        car(state.x, state.s, Orange, true)
        drawCircle(police.copy(alpha = 0.35f), 0.6f * focal / 7f, at(state.x, state.s - 0.4f, 1.5f))
    }
    things.sortedByDescending { it.first }.forEach { it.second() }

    // Rain.
    for (n in 0 until 90) {
        val x = (n * 137.5f) % w
        val y = (n * 71f + state.time * (900f + n % 7 * 90f)) % h
        drawLine(Color.White.copy(alpha = 0.22f), Offset(x, y), Offset(x - 8f, y + 26f + fast * 30f), 2f)
    }
    // Speed streaks from the vanishing point.
    if (fast > 0.55f) {
        val centre = Offset(w / 2, horizon)
        for (n in 0 until 36) {
            val angle = n * 0.175f + (n % 3) * 0.04f
            val r = w * (0.35f + ((state.time * 2.5f + n * 0.13f) % 0.7f))
            val dir = Offset(cos(angle), sin(angle))
            drawLine(Color.White.copy(alpha = (fast - 0.55f) * 0.8f), centre + dir * r, centre + dir * (r + w * 0.14f * fast), 3f)
        }
    }
    // Police glow at the edges, and fire catching up from behind.
    drawRect(Brush.horizontalGradient(0f to police.copy(alpha = 0.35f), 0.2f to Color.Transparent,
        0.8f to Color.Transparent, 1f to police.copy(alpha = 0.35f)))
    val heat = (1f - state.fireGap / 45f).coerceIn(0f, 1f)
    if (heat > 0f) {
        for (n in 0 until 26) {
            val x = w * n / 25f
            val flicker = (sin(state.time * 17f + n * 1.7f) + 1f) / 2f
            val radius = (30f + 130f * heat) * (0.6f + flicker * 0.6f)
            drawCircle(Color(0xFFFF3D00).copy(alpha = 0.55f), radius, Offset(x, h))
            drawCircle(Gold.copy(alpha = 0.6f), radius * 0.5f, Offset(x, h))
        }
    }
}
