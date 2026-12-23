package com.davi.gymapp.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemePreference(
    val label: String,
) {
    System("Sistema"),
    Light("Claro"),
    Dark("Escuro"),
}

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF315DAE),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD9E2FF),
        onPrimaryContainer = Color(0xFF102B62),
        background = Color(0xFFF8F9FC),
        surface = Color(0xFFF8F9FC),
        onSurface = Color(0xFF191D26),
        surfaceContainer = Color(0xFFEEF0F6),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFB5C7FF),
        onPrimary = Color(0xFF102B62),
        primaryContainer = Color(0xFF254A8D),
        onPrimaryContainer = Color(0xFFD9E2FF),
        background = Color(0xFF121620),
        surface = Color(0xFF121620),
        onSurface = Color(0xFFE2E5EE),
        surfaceContainer = Color(0xFF212735),
    )

@Composable
fun GymAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
