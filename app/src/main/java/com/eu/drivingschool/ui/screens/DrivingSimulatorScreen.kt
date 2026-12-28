package com.eu.drivingschool.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrivingSimulatorScreen(studentId: String) {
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

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val timer = if (state.segment == Segment.PARKING) {
            "  •  ${ceil(state.parkingTimeLeft).toInt()}s"
        } else {
            ""
        }
        Text("${state.segment.label}$timer", style = MaterialTheme.typography.titleMedium)
        Text("Score ${state.score}  •  Lane ${state.laneFaults}  •  Red light ${state.redLightFaults}  •  " +
            "Stop ${state.stopSignFaults}  •  Hits ${state.collisions}", style = MaterialTheme.typography.bodySmall)
        Text(
            best?.let { "Best ${it.score} with ${it.faults} faults" } ?: "No best score yet",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(state.message, color = MaterialTheme.colorScheme.primary)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            Road(state, Modifier.fillMaxSize())
            if (state.finished) {
                Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (state.parking == ParkingResult.PASSED) "PARKING PASSED" else "PARKING FAILED",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text("Score ${state.score}  •  ${state.faults} faults")
                        Button(onClick = model::restart) { Text("Drive again") }
                    }
                }
            }
        }

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Gear.entries.forEachIndexed { index, gear ->
                SegmentedButton(
                    selected = state.gear == gear,
                    onClick = { model.selectGear(gear) },
                    shape = SegmentedButtonDefaults.itemShape(index, Gear.entries.size),
                ) { Text(gear.name.lowercase().replaceFirstChar { it.uppercase() }) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton("Left", Modifier.weight(1f)) { controls = controls.copy(left = it) }
            HoldButton("Right", Modifier.weight(1f)) { controls = controls.copy(right = it) }
            HoldButton("Brake", Modifier.weight(1f)) { controls = controls.copy(brake = it) }
            HoldButton("Gas", Modifier.weight(1f)) { controls = controls.copy(gas = it) }
        }
    }
}

/** Reports true while a finger is down. Each button tracks its own pointer. */
@Composable
private fun HoldButton(label: String, modifier: Modifier, onHeld: (Boolean) -> Unit) {
    val callback by rememberUpdatedState(onHeld)
    DisposableEffect(Unit) { onDispose { callback(false) } }
    Surface(
        modifier = modifier.height(64.dp).pointerInput(Unit) {
            detectTapGestures(onPress = {
                callback(true)
                try {
                    tryAwaitRelease()
                } finally {
                    callback(false)
                }
            })
        },
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Box(contentAlignment = Alignment.Center) { Text(label) }
    }
}

@Composable
private fun Road(state: SimState, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) { clipRect { drawCourse(state, measurer) } }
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
