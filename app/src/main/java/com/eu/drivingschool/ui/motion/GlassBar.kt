package com.eu.drivingschool.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.theme.ThemeState
import kotlin.math.PI
import kotlin.math.sin

/**
 * A floating glass tab bar. A glowing line, turning through the colours, swells round the chosen
 * tab and slides to the next; the icon hops and morphs as it is chosen.
 */
@Composable
fun GlassBar(items: List<Pair<String, IconShape>>, selected: Int, onSelect: (Int) -> Unit) {
    // On a page that is not a tab the swell stays where it was, but hidden.
    val last = remember { mutableStateOf(selected.coerceAtLeast(0)) }
    val place = remember { Animatable(last.value.toFloat()) }
    val hop = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected >= 0 && selected != last.value) {
            last.value = selected
            hop.snapTo(0f)
            hop.animateTo(1f, tween(380))
        }
    }
    LaunchedEffect(selected) {
        if (selected >= 0) place.animateTo(selected.toFloat(), spring(dampingRatio = 0.7f, stiffness = 350f))
    }
    val hue = rememberHueShift()
    val dark = ThemeState.dark
    val colors = MaterialTheme.colorScheme
    val glass = if (dark) listOf(Color(0x33FFFFFF), Color(0x12FFFFFF)) else listOf(Color(0xF2FFFFFF), Color(0xCCFFFFFF))
    val edge = if (dark) Color(0x40FFFFFF) else Color(0x26002660)
    val shape = RoundedCornerShape(34.dp)

    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(70.dp).clip(shape)
                .background(colors.surface.copy(alpha = 0.85f))
                .background(Brush.verticalGradient(glass))
                .border(1.dp, edge, shape),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                if (selected >= 0) {
                    val slot = size.width / items.size
                    val centre = slot * (place.value + 0.5f)
                    val base = size.height - 5.dp.toPx()
                    val top = 5.dp.toPx()
                    val half = slot * 0.62f
                    val line = Path().apply {
                        moveTo(0f, base)
                        lineTo(centre - half, base)
                        cubicTo(centre - half * 0.45f, base, centre - half * 0.55f, top, centre, top)
                        cubicTo(centre + half * 0.55f, top, centre + half * 0.45f, base, centre + half, base)
                        lineTo(size.width, base)
                    }
                    val turn = hue()
                    drawPath(line, rotatedHue(turn, 0.22f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(line, rotatedHue(turn), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    drawCircle(rotatedHue(turn, 0.14f), radius = slot * 0.42f, center = Offset(centre, size.height / 2))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, (label, icon) ->
                    val on = index == selected
                    Column(
                        Modifier.weight(1f).height(70.dp).selectable(selected = on, role = Role.Tab) { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        MorphIcon(
                            shape = icon,
                            tint = if (on) colors.onSurface else colors.onSurfaceVariant,
                            pulse = on,
                            modifier = Modifier.graphicsLayer {
                                if (on) translationY = -(sin(hop.value * PI).toFloat()) * 12.dp.toPx()
                            },
                        )
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (on) colors.onSurface else colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
