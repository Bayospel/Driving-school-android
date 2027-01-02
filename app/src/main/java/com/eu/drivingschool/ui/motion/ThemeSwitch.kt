package com.eu.drivingschool.ui.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.theme.ThemeState

private val Stars = listOf(0.52f to 0.28f, 0.62f to 0.70f, 0.70f to 0.40f, 0.80f to 0.76f, 0.88f to 0.26f, 0.93f to 0.58f)

/** Moon knob beside a glowing sun by day; an eclipse against a starry sky by night. */
@Composable
fun ThemeSwitch(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = ThemeState.dark
    val t by animateFloatAsState(if (dark) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 180f), label = "night")
    Canvas(
        modifier.size(width = 68.dp, height = 34.dp)
            .toggleable(value = dark, role = Role.Switch) { ThemeState.set(context, it) }
            .semantics { contentDescription = "Dark mode" },
    ) {
        val night = t.coerceIn(0f, 1f)
        val r = size.height / 2
        drawRoundRect(lerp(Color(0xFFF1EEE8), Color(0xFF0B1026), night), cornerRadius = CornerRadius(r, r))
        Stars.forEach { (x, y) ->
            drawCircle(Color.White.copy(alpha = night), 1.dp.toPx(), Offset(size.width * x, size.height * y))
        }
        val knob = r * 0.80f
        val sun = Offset(size.width - r, r)
        // The sun glows by day and leaves only its corona at night.
        drawCircle(Color(0xFFFFD75E).copy(alpha = 0.35f * (1f - night)), knob * 1.25f, sun)
        drawCircle(Color(0xFFFFE27A).copy(alpha = 1f - night), knob, sun)
        val moon = Offset(r + (size.width - 2 * r) * t, r)
        drawCircle(Color(0xFFBFD3FF).copy(alpha = 0.45f * night), knob * 1.18f, moon)
        drawCircle(lerp(Color(0xFFC4C6CA), Color(0xFF05070F), night), knob, moon)
        listOf(Triple(-0.35f, -0.30f, 0.20f), Triple(0.28f, 0.10f, 0.26f), Triple(-0.10f, 0.45f, 0.15f)).forEach { (x, y, s) ->
            drawCircle(Color(0xFF9A9DA3).copy(alpha = 1f - night), knob * s, moon + Offset(knob * x, knob * y))
        }
    }
}
