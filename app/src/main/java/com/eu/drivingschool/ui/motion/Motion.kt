package com.eu.drivingschool.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Touch versions of the small movements that make a screen feel hand made.

private class Ring(val at: Offset) {
    val progress = Animatable(0f)
}

/** Cursor ring: a ring spreads from wherever the finger lands. It never takes the touch. */
fun Modifier.touchRing(color: Color): Modifier = composed {
    val rings = remember { mutableStateListOf<Ring>() }
    val scope = rememberCoroutineScope()
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val ring = Ring(down.position)
            rings.add(ring)
            scope.launch {
                ring.progress.animateTo(1f, tween(450))
                rings.remove(ring)
            }
        }
    }.drawWithContent {
        drawContent()
        rings.forEach {
            val p = it.progress.value
            drawCircle(
                color.copy(alpha = (1f - p) * 0.7f),
                radius = 8.dp.toPx() + 24.dp.toPx() * p,
                center = it.at,
                style = Stroke(2.dp.toPx()),
            )
        }
    }
}

/** Plays a short animation, then does the action, so the movement is seen before the screen changes. */
@Composable
fun rememberPlay(millis: Int = 260, action: () -> Unit): Pair<Animatable<Float, *>, () -> Unit> {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(action)
    val play: () -> Unit = {
        if (!progress.isRunning) {
            scope.launch {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(millis, easing = FastOutSlowInEasing))
                latest()
                progress.snapTo(0f)
            }
        }
    }
    return progress to play
}

/** Arrow relay: the arrow leaves on the right while the next one arrives from the left. */
@Composable
fun RelayArrow(progress: () -> Float, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).clipToBounds()) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = tint,
            modifier = Modifier.graphicsLayer { translationX = progress() * size.width },
        )
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = tint,
            modifier = Modifier.graphicsLayer { translationX = (progress() - 1f) * size.width },
        )
    }
}

/** The main button: a square grows from the arrow and fills it, and the arrow relays. */
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    content: Color = Color.White,
) {
    val (progress, play) = rememberPlay(300, onClick)
    val alpha = if (enabled) 1f else 0.4f
    Box(
        modifier.height(52.dp).clip(MaterialTheme.shapes.medium)
            .background(color.copy(alpha = alpha))
            .drawBehind {
                val side = progress.value * size.width * 2.2f
                if (side > 0f) {
                    drawRect(
                        Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(size.width - 30.dp.toPx() - side / 2, size.height / 2 - side / 2),
                        size = Size(side, side),
                    )
                }
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = play),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content.copy(alpha = alpha), style = MaterialTheme.typography.titleSmall)
        RelayArrow({ progress.value }, content.copy(alpha = alpha), Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(24.dp))
    }
}

/** Letter roll: each letter turns over in sequence when the title appears or is tapped. */
@Composable
fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    var turn by remember { mutableStateOf(0) }
    LaunchedEffect(text, turn) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(650))
    }
    Row(
        modifier.clickable { turn++ }.clearAndSetSemantics { contentDescription = text },
    ) {
        text.forEachIndexed { index, letter ->
            val start = 0.6f * index / text.length
            fun local() = ((progress.value - start) / 0.4f).coerceIn(0f, 1f)
            Box(Modifier.clipToBounds()) {
                Text(letter.toString(), style = style, modifier = Modifier.graphicsLayer { translationY = -local() * size.height })
                Text(letter.toString(), style = style, modifier = Modifier.graphicsLayer { translationY = (1f - local()) * size.height })
            }
        }
    }
}

/** Pen underline: a hand drawn stroke runs under a section heading. */
@Composable
fun PenHeading(text: String, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(text) {
        delay(200)
        progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    val ink = MaterialTheme.colorScheme.primary
    Column(modifier.width(IntrinsicSize.Max)) {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Canvas(Modifier.fillMaxWidth().height(9.dp)) {
            val line = Path().apply {
                moveTo(2f, size.height * 0.55f)
                cubicTo(size.width * 0.3f, size.height * 0.15f, size.width * 0.6f, size.height * 0.95f, size.width - 2f, size.height * 0.3f)
            }
            val measure = PathMeasure().apply { setPath(line, false) }
            val drawn = Path()
            measure.getSegment(0f, measure.length * progress.value, drawn, true)
            drawPath(drawn, ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** Tracing line: the outline draws itself round a panel when it appears. */
fun Modifier.tracingLine(color: Color): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    drawWithContent {
        drawContent()
        val inset = 1.dp.toPx()
        val outline = Path().apply {
            addRoundRect(RoundRect(inset, inset, size.width - inset, size.height - inset, CornerRadius(14.dp.toPx())))
        }
        val measure = PathMeasure().apply { setPath(outline, false) }
        val drawn = Path()
        measure.getSegment(0f, measure.length * progress.value, drawn, true)
        drawPath(drawn, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Lift and tilt: a card rises and leans towards the finger. */
fun Modifier.liftAndTilt(onTap: () -> Unit): Modifier = composed {
    val lift = remember { Animatable(0f) }
    var touch by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onTap)
    graphicsLayer {
        rotationY = (touch.x - 0.5f) * 16f * lift.value
        rotationX = (0.5f - touch.y) * 16f * lift.value
        translationY = -5.dp.toPx() * lift.value
        scaleX = 1f + 0.03f * lift.value
        scaleY = 1f + 0.03f * lift.value
        cameraDistance = 12f * density
    }.pointerInput(Unit) {
        detectTapGestures(
            onPress = { at ->
                touch = Offset(at.x / size.width, at.y / size.height)
                scope.launch { lift.animateTo(1f, tween(120)) }
                tryAwaitRelease()
                scope.launch {
                    delay(120)
                    lift.animateTo(0f, spring(dampingRatio = 0.5f))
                }
            },
            onTap = {
                scope.launch {
                    delay(180)
                    latest()
                }
            },
        )
    }.semantics {
        role = Role.Button
        onClick {
            latest()
            true
        }
    }
}

/** Brackets: four corners snap in around the chosen item. */
fun Modifier.brackets(selected: Boolean, color: Color): Modifier = composed {
    val p by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "brackets")
    drawWithContent {
        drawContent()
        if (p > 0.01f) {
            val inset = 3.dp.toPx() + (1f - p) * 9.dp.toPx()
            val arm = 9.dp.toPx()
            val width = 2.dp.toPx()
            val ink = color.copy(alpha = p.coerceIn(0f, 1f))
            for (right in listOf(false, true)) {
                for (bottom in listOf(false, true)) {
                    val x = if (right) size.width - inset else inset
                    val y = if (bottom) size.height - inset else inset
                    drawLine(ink, Offset(x, y), Offset(x + if (right) -arm else arm, y), width, StrokeCap.Round)
                    drawLine(ink, Offset(x, y), Offset(x, y + if (bottom) -arm else arm), width, StrokeCap.Round)
                }
            }
        }
    }
}

enum class Sending { READY, SENDING, SENT }

/** "To Sent": the button shrinks while sending and comes back as a tick. */
@Composable
fun SendButton(text: String, state: Sending, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val width by animateFloatAsState(if (state == Sending.READY) 1f else 0.5f, tween(300), label = "send")
    val colors = MaterialTheme.colorScheme
    val alpha = if (enabled || state != Sending.READY) 1f else 0.4f
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth(width).height(52.dp).clip(MaterialTheme.shapes.extraLarge)
                .background(colors.tertiary.copy(alpha = alpha))
                .clickable(enabled = enabled && state == Sending.READY, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                label = "sendLabel",
            ) { shown ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (shown) {
                        Sending.READY -> Text(text, color = colors.onTertiary.copy(alpha = alpha), style = MaterialTheme.typography.titleSmall)
                        Sending.SENDING -> {
                            CircularProgressIndicator(Modifier.size(18.dp), color = colors.onTertiary, strokeWidth = 2.dp)
                            Text("Sending", color = colors.onTertiary)
                        }
                        Sending.SENT -> {
                            var shape by remember { mutableStateOf(IconShape.PLAY) }
                            LaunchedEffect(Unit) { shape = IconShape.CHECK }
                            MorphIcon(shape, colors.onTertiary, pulse = shape == IconShape.CHECK)
                            Text("Sent", color = colors.onTertiary, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

/** A row with a plus that turns into a cross as it opens. */
@Composable
fun ExpandRow(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 45f else 0f, spring(dampingRatio = 0.5f), label = "plus")
    Column(modifier.fillMaxWidth().clickable { open = !open }) {
        Row(
            Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (detail.isNotBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            trailing()
            Icon(
                Icons.Filled.Add,
                contentDescription = if (open) "Close" else "Open",
                modifier = Modifier.graphicsLayer { rotationZ = turn },
            )
        }
        AnimatedVisibility(open) {
            Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) { content() }
        }
    }
}
