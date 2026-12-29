package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import com.eu.drivingschool.sim.SimulatorEngine
import com.eu.drivingschool.ui.theme.Gold
import kotlin.math.abs
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eu.drivingschool.data.ScoreStore
import com.eu.drivingschool.sim.Controls
import com.eu.drivingschool.sim.Course
import com.eu.drivingschool.sim.Gear
import com.eu.drivingschool.sim.Light
import com.eu.drivingschool.sim.ParkingResult
import com.eu.drivingschool.sim.Rect
import com.eu.drivingschool.sim.Segment
import com.eu.drivingschool.sim.SimEvent
import com.eu.drivingschool.sim.SimState
import com.eu.drivingschool.sim.SimulatorViewModel
import com.eu.drivingschool.ui.theme.Navy
import com.eu.drivingschool.ui.theme.Orange
import kotlin.math.ceil

/** Two separate modes: the road-rules test, and an arcade game that does not count towards it. */
@Composable
fun DrivingSimulatorScreen(studentId: String) {
    var chase by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(!chase, { chase = false }, label = { Text("Driving test") })
            FilterChip(chase, { chase = true }, label = { Text("Night Chase (arcade)") })
        }
        Box(Modifier.weight(1f)) { if (chase) ChaseScreen() else DrivingTest(studentId) }
    }
}

@Composable
private fun DrivingTest(studentId: String) {
    val context = LocalContext.current.applicationContext
    val model: SimulatorViewModel = viewModel(
        key = "sim-$studentId",
        factory = remember(studentId) {
            viewModelFactory { initializer { SimulatorViewModel(ScoreStore(context, studentId)) } }
        },
    )
    val state by model.state.collectAsStateWithLifecycle()
    val best by model.best.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(Controls()) }

    // ToneGenerator can fail on some devices; the game then runs silently.
    val tones = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() }
    DisposableEffect(tones) { onDispose { tones?.release() } }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                model.tick(controls, dt).forEach { event ->
                    when (event) {
                        SimEvent.FAULT -> tones?.startTone(ToneGenerator.TONE_PROP_NACK, 200)
                        SimEvent.CHECKPOINT -> tones?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
                        SimEvent.PASS -> tones?.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                        SimEvent.FAIL -> tones?.startTone(ToneGenerator.TONE_SUP_ERROR, 500)
                    }
                }
            }
        }
    }

    // Behind-the-car view on the road; overhead view for parking.
    val overhead = state.s >= Course.PARKING_ZONE.start - 8f

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            Canvas(Modifier.fillMaxSize()) {
                clipRect { if (overhead) drawCourse(state, measurer) else drawRoadView(state, measurer) }
            }
            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Chip("SCORE ${state.score}")
                    Chip("${(abs(state.speed) * 3.6f).toInt()} km/h")
                    Chip("FAULTS ${state.faults}")
                }
                val timer = if (state.segment == Segment.PARKING) "  ${ceil(state.parkingTimeLeft).toInt()}s" else ""
                Chip(state.segment.label + timer)
                Chip(state.message)
                best?.let { Chip("BEST ${it.score} (${it.faults} faults)") }
            }
            if (state.finished) {
                Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (state.parking == ParkingResult.PASSED) "PARKING PASSED" else "PARKING FAILED",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text("Score ${state.score}")
                        Text("Lane ${state.laneFaults}, red light ${state.redLightFaults}, " +
                            "stop ${state.stopSignFaults}, crashes ${state.collisions}")
                        Button(onClick = model::restart) { Text("Drive again") }
                    }
                }
            }
        }

        // Dashboard: steering wheel, gear lever, pedals.
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF15181E)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SteeringWheel(Modifier.size(140.dp)) { controls = controls.copy(steer = it) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Gear.entries.forEach { gear ->
                    Box(
                        Modifier.size(52.dp, 42.dp)
                            .background(if (state.gear == gear) Gold else Color(0xFF333944), MaterialTheme.shapes.small)
                            .clickable { model.selectGear(gear) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            gear.name.take(1),
                            color = if (state.gear == gear) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Pedal("BRAKE", Color(0xFFC62828), 110.dp) { controls = controls.copy(brake = it) }
                Pedal("GAS", Color(0xFF2E7D32), 134.dp) { controls = controls.copy(gas = it) }
            }
        }
    }
}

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

/** Perspective view from a camera behind and above the car. */
private fun DrawScope.drawRoadView(state: SimState, measurer: TextMeasurer) {
    val horizon = size.height * 0.36f
    val focal = minOf(size.width * 0.95f, size.height * 0.88f)
    val camS = state.s - 7f
    val camX = state.x * 0.7f + 0.5f
    val camH = 3.2f
    val near = 1.5f

    fun at(x: Float, s: Float, h: Float = 0f): Offset {
        val z = (s - camS).coerceAtLeast(near)
        return Offset(size.width / 2 + (x - camX) * focal / z, horizon + (camH - h) * focal / z)
    }
    fun shape(color: Color, a: Offset, b: Offset, c: Offset, d: Offset) { val points = listOf(a, b, c, d)
        val path = Path()
        path.moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { path.lineTo(it.x, it.y) }
        path.close()
        drawPath(path, color)
    }
    fun ground(color: Color, x0: Float, x1: Float, s0: Float, s1: Float) {
        val from = maxOf(s0, camS + near)
        if (s1 > from) shape(color, at(x0, from), at(x1, from), at(x1, s1), at(x0, s1))
    }
    /** A box from four ground corners: far left, far right, near left, near right. */
    fun box(color: Color, c: List<Pair<Float, Float>>, h0: Float, h1: Float) {
        if (c.any { it.second - camS < near }) return
        val (fl, fr, nl, nr) = c
        fun p(q: Pair<Float, Float>, h: Float) = at(q.first, q.second, h)
        fun shade(k: Float) = Color(color.red * k, color.green * k, color.blue * k)
        shape(shade(0.55f), p(fl, h0), p(fr, h0), p(fr, h1), p(fl, h1))
        shape(shade(0.7f), p(fl, h0), p(nl, h0), p(nl, h1), p(fl, h1))
        shape(shade(0.7f), p(fr, h0), p(nr, h0), p(nr, h1), p(fr, h1))
        shape(color, p(fl, h1), p(fr, h1), p(nr, h1), p(nl, h1))
        shape(shade(0.85f), p(nl, h0), p(nr, h0), p(nr, h1), p(nl, h1))
    }
    fun corners(r: Rect) = listOf(r.xMin to r.sMax, r.xMax to r.sMax, r.xMin to r.sMin, r.xMax to r.sMin)
    fun vehicle(color: Color, r: Rect) {
        box(color, corners(r), 0.3f, 1.0f)
        box(Color(0xFFB3E5FC), corners(Rect(r.xMin + 0.2f, r.xMax - 0.2f, r.sMin + 1f, r.sMax - 1.2f)), 1.0f, 1.55f)
    }

    val w = Course.LANE_WIDTH
    drawRect(Brush.verticalGradient(listOf(Color(0xFF5E9BE0), Color(0xFFFFE9B0)), 0f, horizon), size = Size(size.width, horizon))
    drawRect(Color(0xFF4C8C43), Offset(0f, horizon), Size(size.width, size.height - horizon))

    val far = camS + 130f
    ground(Color(0xFFB9B4A8), -w - 1.6f, w + 1.6f, camS, far)
    ground(Color(0xFF3A3A3F), -w, w, camS, far)
    ground(Color(0xFF3A3A3F), -30f, 30f, Course.SIGNAL_LINE + 1f, Course.SIGNAL_LINE + 8f)
    ground(Color.White, -w + 0.1f, -w + 0.25f, camS, far)
    ground(Color.White, w - 0.25f, w - 0.1f, camS, far)
    var dash = (camS / 6f).toInt() * 6f
    while (dash < camS + 90f) {
        ground(Color(0xFFFFD54F), -0.1f, 0.1f, dash, dash + 3f)
        dash += 6f
    }
    ground(Color.White, 0f, w, Course.STOP_LINE, Course.STOP_LINE + 0.5f)
    ground(Color.White, 0f, w, Course.SIGNAL_LINE, Course.SIGNAL_LINE + 0.5f)

    // Everything standing up is drawn from the farthest to the nearest.
    val things = mutableListOf<Pair<Float, () -> Unit>>()
    var i = (camS / 12f).toInt()
    while (i * 12f < camS + 120f) {
        val s = i * 12f
        val index = i
        for (side in listOf(-1f, 1f)) {
            things += s to {
                if (s - camS > near + 4f) {
                    if ((index + if (side > 0) 1 else 0) % 3 == 0) {
                        val x0 = if (side > 0) 8f else -14f
                        val colors = listOf(Color(0xFFE0A458), Color(0xFF8FA8C8), Color(0xFFC97B63))
                        box(colors[index.mod(3)], corners(Rect(x0, x0 + 6f, s, s + 6f)), 0f, 4f + index.mod(4))
                    } else {
                        val x = side * 7f
                        drawLine(Color(0xFF6D4C41), at(x, s), at(x, s, 1.6f), 0.35f * focal / (s - camS))
                        drawCircle(Color(0xFF2E7D32), 1.3f * focal / (s - camS), at(x, s, 2.6f))
                    }
                }
            }
        }
        i++
    }
    things += Course.STOP_LINE to {
        val z = Course.STOP_LINE - camS
        if (z > near + 2f) {
            val x = w + 1.2f
            drawLine(Color.LightGray, at(x, Course.STOP_LINE), at(x, Course.STOP_LINE, 2f), 0.12f * focal / z)
            val sign = at(x, Course.STOP_LINE, 2.6f)
            drawCircle(Color(0xFFD32F2F), 0.8f * focal / z, sign)
            if (z < 40f) {
                val text = measurer.measure("STOP", TextStyle(Color.White, 10.sp, FontWeight.Bold))
                drawText(text, topLeft = Offset(sign.x - text.size.width / 2f, sign.y - text.size.height / 2f))
            }
        }
    }
    things += Course.SIGNAL_LINE to {
        val s = Course.SIGNAL_LINE
        val z = s - camS
        if (z > near + 2f) {
            val x = w + 1.2f
            drawLine(Color.DarkGray, at(x, s), at(x, s, 3f), 0.18f * focal / z)
            box(Color(0xFF111111), corners(Rect(x - 0.4f, x + 0.4f, s, s + 0.4f)), 3f, 5.4f)
            listOf(Light.RED to Color.Red, Light.YELLOW to Color.Yellow, Light.GREEN to Color.Green)
                .forEachIndexed { n, (lamp, color) ->
                    drawCircle(
                        if (state.light == lamp) color else color.copy(alpha = 0.2f),
                        0.3f * focal / z,
                        at(x, s, 5f - n * 0.75f),
                    )
                }
        }
    }
    Course.oncoming(state.elapsed).forEachIndexed { n, car ->
        val colors = listOf(Color(0xFFF2F2F2), Color(0xFF1976D2), Color(0xFFFFC010))
        if (car.sMin < camS + 120f) things += car.sMin to { vehicle(colors[n % 3], car) }
    }
    things += state.s to {
        val c = SimulatorEngine.corners(state.x, state.s, state.heading)
        // corners() order is front right, front left, rear right, rear left.
        val body = listOf(c[1], c[0], c[3], c[2])
        box(Color(0xFF15181E), body, 0f, 0.3f)
        box(Orange, body, 0.3f, 1.0f)
        fun inset(a: Pair<Float, Float>, b: Pair<Float, Float>, t: Float) =
            (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
        val cabin = listOf(
            inset(body[0], body[2], 0.3f), inset(body[1], body[3], 0.3f),
            inset(body[0], body[2], 0.78f), inset(body[1], body[3], 0.78f),
        )
        box(Color(0xFF90CAF9), cabin, 1.0f, 1.55f)
        val lamp = if (state.gear == Gear.REVERSE) Color.White else Color.Red
        listOf(0.05f to 0.25f, 0.75f to 0.95f).forEach { (from, to) ->
            val l = inset(body[2], body[3], from)
            val r = inset(body[2], body[3], to)
            shape(lamp, at(l.first, l.second, 0.65f), at(r.first, r.second, 0.65f),
                at(r.first, r.second, 0.85f), at(l.first, l.second, 0.85f))
        }
    }
    things.sortedByDescending { it.first }.forEach { it.second() }
}

private fun DrawScope.drawCourse(state: SimState, measurer: TextMeasurer) {
    // 13 m visible across, but keep at least 18 m of road visible ahead and behind.
    val ppm = minOf(size.width / 13f, size.height / 18f)
    val originX = size.width / 2 - 1.5f * ppm
    val carY = size.height * 0.65f
    fun px(x: Float) = originX + x * ppm
    fun py(s: Float) = carY - (s - state.s) * ppm
    fun area(r: Rect, color: Color, style: androidx.compose.ui.graphics.drawscope.DrawStyle? = null) {
        val topLeft = Offset(px(r.xMin), py(r.sMax))
        val boxSize = Size((r.xMax - r.xMin) * ppm, (r.sMax - r.sMin) * ppm)
        if (style == null) drawRect(color, topLeft, boxSize) else drawRect(color, topLeft, boxSize, style = style)
    }
    fun vertical(x: Float, color: Color, width: Float) =
        drawLine(color, Offset(px(x), 0f), Offset(px(x), size.height), width * ppm)
    fun across(s: Float, fromX: Float, toX: Float) =
        drawLine(Color.White, Offset(px(fromX), py(s)), Offset(px(toX), py(s)), 0.35f * ppm)

    val w = Course.LANE_WIDTH
    drawRect(Color(0xFF3E6B3A))
    drawRect(Color(0xFF3A3A3D), Offset(px(-w), 0f), Size(2 * w * ppm, size.height))

    // Parking apron, kerb, bay and the parked cars either side of it.
    area(Rect(w, Course.KERB_X, Course.PARKING_ZONE.start, Course.PARKING_ZONE.endInclusive), Color(0xFF4A4A4E))
    drawLine(
        Color(0xFFBDBDBD),
        Offset(px(Course.KERB_X), py(Course.PARKING_ZONE.endInclusive)),
        Offset(px(Course.KERB_X), py(Course.PARKING_ZONE.start)),
        0.2f * ppm,
    )
    val bayColor = if (state.parking == ParkingResult.PASSED) Color(0xFF4CAF50) else Color(0xFFFFC400)
    area(Course.BAY, bayColor, Stroke(width = 0.15f * ppm))
    Course.PARKED_CARS.forEach { area(it, Color(0xFF8E9BA8)) }
    Course.oncoming(state.elapsed).forEach { area(it, Color(0xFF1976D2)) }

    // Road markings. The dashes are tied to distance, so they move as the car does.
    vertical(-w, Color.White, 0.12f)
    vertical(w, Color.White.copy(alpha = 0.6f), 0.08f)
    val period = 6f
    var dash = (state.s / period).toInt() * period - 4 * period
    while (py(dash) > -period * ppm) {
        drawLine(Color(0xFFFFD54F), Offset(px(0f), py(dash)), Offset(px(0f), py(dash + 3f)), 0.15f * ppm)
        dash += period
    }

    // Stop sign junction.
    across(Course.STOP_LINE, 0f, w)
    val sign = Offset(px(w + 1.3f), py(Course.STOP_LINE))
    drawCircle(Color(0xFFD32F2F), 1f * ppm, sign)
    val label = measurer.measure("STOP", TextStyle(Color.White, 10.sp, FontWeight.Bold))
    drawText(label, topLeft = Offset(sign.x - label.size.width / 2f, sign.y - label.size.height / 2f))

    // Signal junction: cross road, stop line and a three-lamp head.
    area(Rect(-w - 4f, w + 4f, Course.SIGNAL_LINE + 1f, Course.SIGNAL_LINE + 8f), Color(0xFF3A3A3D))
    across(Course.SIGNAL_LINE, 0f, w)
    val headTop = py(Course.SIGNAL_LINE + 3.6f)
    drawRect(Color.Black, Offset(px(w + 0.7f), headTop), Size(1.2f * ppm, 3.4f * ppm))
    listOf(Light.RED to Color.Red, Light.YELLOW to Color.Yellow, Light.GREEN to Color.Green)
        .forEachIndexed { i, (lamp, color) ->
            drawCircle(
                if (state.light == lamp) color else color.copy(alpha = 0.2f),
                0.45f * ppm,
                Offset(px(w + 1.3f), headTop + (0.6f + i * 1.1f) * ppm),
            )
        }

    // Player car, with the windscreen marking the front.
    val centre = Offset(px(state.x), carY)
    val carSize = Size(Course.CAR_WIDTH * ppm, Course.CAR_LENGTH * ppm)
    rotate(Math.toDegrees(state.heading.toDouble()).toFloat(), centre) {
        val topLeft = Offset(centre.x - carSize.width / 2, centre.y - carSize.height / 2)
        drawRect(Orange, topLeft, carSize)
        drawRect(
            Color(0xFFB3E5FC),
            Offset(topLeft.x + 0.2f * ppm, topLeft.y + 0.9f * ppm),
            Size(carSize.width - 0.4f * ppm, 0.8f * ppm),
        )
        val tail = if (state.gear == Gear.REVERSE) Color.White else Navy
        drawRect(tail, Offset(topLeft.x, topLeft.y + carSize.height - 0.25f * ppm), Size(carSize.width, 0.25f * ppm))
    }
}
