package com.eu.drivingschool.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.eu.drivingschool.R
import androidx.compose.material3.darkColorScheme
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
private val Night = Color(0xFF07183A)
private val Panel = Color(0xFF0F2654)
private val PanelHigh = Color(0xFF173268)
private val Mist = Color(0xFFB4C3E0)

/** The brand navy, deepening towards the bottom of the screen. */
val AppBackground = Brush.verticalGradient(listOf(Color(0xFF0A2458), Night, Color(0xFF050F26)))

/** Bundled, so a phone with a decorative system font does not restyle the app. */
private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)
private val Type = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Inter), displayMedium = displayMedium.copy(fontFamily = Inter),
        displaySmall = displaySmall.copy(fontFamily = Inter), headlineLarge = headlineLarge.copy(fontFamily = Inter),
        headlineMedium = headlineMedium.copy(fontFamily = Inter), headlineSmall = headlineSmall.copy(fontFamily = Inter),
        titleLarge = titleLarge.copy(fontFamily = Inter), titleMedium = titleMedium.copy(fontFamily = Inter),
        titleSmall = titleSmall.copy(fontFamily = Inter), bodyLarge = bodyLarge.copy(fontFamily = Inter),
        bodyMedium = bodyMedium.copy(fontFamily = Inter), bodySmall = bodySmall.copy(fontFamily = Inter),
        labelLarge = labelLarge.copy(fontFamily = Inter), labelMedium = labelMedium.copy(fontFamily = Inter),
        labelSmall = labelSmall.copy(fontFamily = Inter),
    )
}

// Dark, in the school's navy, orange, sky blue and gold.
private val Colors = darkColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = NavyLight,
    onPrimaryContainer = Color.White,
    secondary = Sky,
    onSecondary = Color.White,
    secondaryContainer = NavyLight,
    onSecondaryContainer = Color.White,
    tertiary = Gold,
    onTertiary = Night,
    background = Night,
    onBackground = Color.White,
    surface = Panel,
    onSurface = Color.White,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = Night,
    surfaceContainerLow = Panel,
    surfaceContainer = Panel,
    surfaceContainerHigh = PanelHigh,
    surfaceContainerHighest = Panel, // cards
    outline = Color(0xFF6C82AE),
    outlineVariant = Color(0xFF28427A),
)

// The website's radius is 0.875rem (14 dp).
private val Corners = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
)

@Composable
fun EUTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, shapes = Corners, typography = Type, content = content)
}
