package com.kojo.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KojoColors = darkColorScheme(
    primary = Color(0xFFB7A6FF),
    onPrimary = Color(0xFF21134F),
    secondary = Color(0xFF9CCBFF),
    background = Color(0xFF0B0B10),
    surface = Color(0xFF15151D),
    surfaceVariant = Color(0xFF242430),
    onBackground = Color(0xFFF2F0FA),
    onSurface = Color(0xFFF2F0FA),
    onSurfaceVariant = Color(0xFFB9B6C8),
)

@Composable
fun KojoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KojoColors,
        content = content,
    )
}
