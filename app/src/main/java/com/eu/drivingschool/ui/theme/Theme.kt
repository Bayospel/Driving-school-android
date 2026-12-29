package com.eu.drivingschool.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** E&U brand kit, from the website's styles.css. */
val Navy = Color(0xFF00265F)
val NavyLight = Color(0xFF1A3F7F)
val Orange = Color(0xFFFF552E)
val Sky = Color(0xFF638BC8)
val Gold = Color(0xFFFFC010)
private val Ink = Color(0xFF020617)
private val Tint = Color(0xFFEDF2FA)

/** The website's hero gradient, with gold kept to the far edge so white text stays readable. */
val HeroGradient = Brush.linearGradient(0f to Navy, 0.7f to NavyLight, 1f to Gold)

/** Soft sky blue fading into warm cream: light tints of the brand sky and gold. */
val AppBackground = Brush.verticalGradient(
    0f to Color(0xFFDCE7F8), 0.55f to Color(0xFFF3F6FC), 1f to Color(0xFFFFF1CC),
)

// Light only, to match the website.
private val Colors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Tint,
    onPrimaryContainer = Navy,
    secondary = Sky,
    onSecondary = Color.White,
    secondaryContainer = Gold,
    onSecondaryContainer = Ink,
    tertiary = Orange,
    onTertiary = Color.White,
    background = Color(0xFFF3F6FC),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Tint,
    onSurfaceVariant = Color(0xFF526079),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F9FD),
    surfaceContainer = Color(0xFFF4F7FC),
    surfaceContainerHigh = Color(0xFFF0F4FB),
    surfaceContainerHighest = Color.White, // cards
    outline = Color(0xFF8593AD),
    outlineVariant = Color(0xFFD8DFEB),
)

// The website's radius is 0.875rem (14 dp).
private val Corners = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
)

@Composable
fun EUTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, shapes = Corners, content = content)
}
