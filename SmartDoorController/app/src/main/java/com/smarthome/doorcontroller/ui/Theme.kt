package com.smarthome.doorcontroller.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object SmartColors {
    val Navy900 = Color(0xFF060B1C)
    val Navy800 = Color(0xFF0A1128)
    val Navy700 = Color(0xFF111B3A)
    val Navy600 = Color(0xFF182650)
    val Outline = Color(0xFF26356A)

    val Blue = Color(0xFF3B82F6)
    val Cyan = Color(0xFF22D3EE)
    val Green = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFE8EEFF)
    val TextMuted = Color(0xFF8FA3D1)
}

private val SmartScheme = darkColorScheme(
    primary = SmartColors.Blue,
    onPrimary = Color.White,
    secondary = SmartColors.Cyan,
    onSecondary = SmartColors.Navy900,
    background = SmartColors.Navy800,
    onBackground = SmartColors.TextPrimary,
    surface = SmartColors.Navy700,
    onSurface = SmartColors.TextPrimary,
    surfaceVariant = SmartColors.Navy600,
    onSurfaceVariant = SmartColors.TextMuted,
    error = SmartColors.Red,
    outline = SmartColors.Outline,
)

private val SmartShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun SmartHomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SmartScheme,
        shapes = SmartShapes,
        content = content,
    )
}
