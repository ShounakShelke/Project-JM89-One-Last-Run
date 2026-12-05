package com.stridepulse.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Project JM89 "One-Last-Run" — Jorge Martín #89 & Aprilia Racing RS-GP Palette
val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF0A0A0E)
val SurfaceCard = Color(0xFF14121C)
val Jm89Purple = Color(0xFFB347FF)
val ApriliaRed = Color(0xFFE10600)
val ElectricLime = Jm89Purple // Primary JM89 accent alias
val ElectricCyan = Color(0xFF00E5FF)
val WarmAmber = Color(0xFFFFAB00)
val AlertCoral = Color(0xFFFF3B30)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF9CA3AF)

private val AmoledColorScheme = darkColorScheme(
    primary = Jm89Purple,
    onPrimary = AmoledBlack,
    secondary = ApriliaRed,
    onSecondary = TextPrimary,
    tertiary = ElectricCyan,
    onTertiary = AmoledBlack,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = AlertCoral
)

@Composable
fun StridePulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AmoledColorScheme,
        content = content
    )
}
