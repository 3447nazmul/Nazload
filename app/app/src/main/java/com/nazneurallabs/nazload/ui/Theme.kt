package com.nazneurallabs.nazload.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NazOrange = Color(0xFFF4511E)
val NazOrangeSoft = Color(0xFFFFE9E1)

private val LightColors = lightColorScheme(
    primary = NazOrange,
    onPrimary = Color.White,
    primaryContainer = NazOrangeSoft,
    onPrimaryContainer = Color(0xFF7A2405),
    background = Color.White,
    onBackground = Color(0xFF16181D),
    surface = Color.White,
    onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF5B6068),
    outline = Color(0xFFE5E7EB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7043),
    onPrimary = Color(0xFF2A0E02),
    primaryContainer = Color(0xFF4A1E08),
    onPrimaryContainer = Color(0xFFFFD9CC),
    background = Color(0xFF121317),
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF1A1C21),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF23262D),
    onSurfaceVariant = Color(0xFFB7BBC4),
    outline = Color(0xFF33373F)
)

@Composable
fun NazLoadTheme(
    nightMode: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (nightMode) DarkColors else LightColors,
        content = content
    )
}
