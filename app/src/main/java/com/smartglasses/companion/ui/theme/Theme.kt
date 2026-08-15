package com.smartglasses.companion.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF0A0A14)
val Surface = Color(0xFF12121F)
val SurfaceElevated = Color(0xFF1A1A2E)
val Accent = Color(0xFF00D4FF)
val AccentDim = Color(0xFF0098B8)
val Success = Color(0xFF00FF88)
val Error = Color(0xFFFF4466)
val Warning = Color(0xFFFFAA00)
val TextPrimary = Color(0xFFEEEEFF)
val TextSecondary = Color(0xFF8888AA)
val TextMuted = Color(0xFF555577)
val Border = Color(0xFF222244)

private val Scheme =
    darkColorScheme(
        primary = Accent,
        onPrimary = Background,
        secondary = AccentDim,
        background = Background,
        surface = Surface,
        surfaceVariant = SurfaceElevated,
        onBackground = TextPrimary,
        onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary,
        error = Error,
        outline = Border,
    )

@Composable
fun GlassesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        content = content,
    )
}
