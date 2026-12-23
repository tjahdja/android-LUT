package com.example.lutcamera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkPalette = darkColorScheme(
    primary = Color(0xFFFFB74D),
    onPrimary = Color(0xFF141414),
    surface = Color(0xFF0E0E0E),
    onSurface = Color(0xFFF5F5F5),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5)
)

@Composable
fun LutCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
