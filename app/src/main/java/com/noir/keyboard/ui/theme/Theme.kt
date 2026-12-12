package com.noir.keyboard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NoirScheme = darkColorScheme(
    primary = Color(0xFFE0E0E0),
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFDADADA),
    surface = Color.Black,
    onSurface = Color(0xFFDADADA),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFB0B0B0),
)

@Composable
fun NoirTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NoirScheme, content = content)
}
