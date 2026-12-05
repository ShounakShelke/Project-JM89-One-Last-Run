package com.stridepulse.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF0D1117)
val SurfaceCard = Color(0xFF161B22)
val ElectricLime = Color(0xFFC6FF00)
val ElectricCyan = Color(0xFF00E5FF)
val WarmAmber = Color(0xFFFFAB00)
val AlertCoral = Color(0xFFFF5252)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricLime,
    onPrimary = AmoledBlack,
    secondary = ElectricCyan,
    onSecondary = AmoledBlack,
    tertiary = WarmAmber,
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
