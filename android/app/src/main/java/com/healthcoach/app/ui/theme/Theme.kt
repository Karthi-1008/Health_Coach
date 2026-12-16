package com.healthcoach.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F0E3),
    onPrimaryContainer = Color(0xFF0B3D2A),
    secondary = Color(0xFFF4893B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6D0),
    onSecondaryContainer = Color(0xFF4A2300),
    background = Color(0xFFFBF7F2),
    onBackground = Color(0xFF1E1B16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E1B16),
    surfaceVariant = Color(0xFFF1ECE4),
    onSurfaceVariant = Color(0xFF5E584E),
    outline = Color(0xFFCFC8BC),
    error = Color(0xFFC0392B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FD3A6),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF14513A),
    onPrimaryContainer = Color(0xFFD7F0E3),
    secondary = Color(0xFFFFB27A),
    onSecondary = Color(0xFF4A2300),
    secondaryContainer = Color(0xFF6B3A12),
    onSecondaryContainer = Color(0xFFFFE6D0),
    background = Color(0xFF14130F),
    onBackground = Color(0xFFEAE4D9),
    surface = Color(0xFF1C1B17),
    onSurface = Color(0xFFEAE4D9),
    surfaceVariant = Color(0xFF2A2822),
    onSurfaceVariant = Color(0xFFB9B2A5),
    outline = Color(0xFF4A463D),
    error = Color(0xFFFF8A7A),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun HealthTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/** Colours for category cards and factor status. Keys come from the Rust core (nutrients.rs / dashboard.rs). */
object Palette {
    fun category(key: String): Color = when (key) {
        "orange" -> Color(0xFFF4893B)
        "green" -> Color(0xFF3FAE6A)
        "purple" -> Color(0xFF8B6FD6)
        "blue" -> Color(0xFF3B9AE1)
        "indigo" -> Color(0xFF5B6BD6)
        "teal" -> Color(0xFF2BB0A6)
        "pink" -> Color(0xFFE0689A)
        else -> Color(0xFF2E7D5B)
    }

    fun status(status: String): Color = when (status) {
        "ok" -> Color(0xFF2E9E5B)
        "on_track" -> Color(0xFF2BB0A6)
        "building", "near" -> Color(0xFFE8A33D)
        "low", "over" -> Color(0xFFE05252)
        else -> Color(0xFF9A948A)
    }

    fun statusLabel(status: String): String = when (status) {
        "ok" -> "Target met"
        "on_track" -> "On track"
        "building" -> "Building up"
        "near" -> "Near the limit"
        "low" -> "Running low"
        "over" -> "Over the limit"
        else -> "No data yet"
    }
}
