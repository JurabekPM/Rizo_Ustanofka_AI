package com.example.rizoustanofkaai.presentation.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFD8BFFF),
    onPrimary = Color(0xFF2D1A48),
    primaryContainer = Color(0xFF432D5E),
    onPrimaryContainer = Color(0xFFF0DFFF),
    background = Color(0xFF151222),
    onBackground = Color(0xFFF2ECFA),
    surface = Color(0xFF211C30),
    onSurface = Color(0xFFF2ECFA),
    onSurfaceVariant = Color(0xFFCFC5DD),
    outline = Color(0xFF9384A5),
    outlineVariant = Color(0xFF4A3F58),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF634594),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEFE4FB),
    onPrimaryContainer = Color(0xFF3E2C54),
    background = Color(0xFFF7F4FA),
    onBackground = Color(0xFF241C31),
    surface = Color(0xFFFEFCFF),
    onSurface = Color(0xFF241C31),
    onSurfaceVariant = Color(0xFF665973),
    surfaceContainerHigh = Color(0xFFEDE5F4),
    outline = Color(0xFF82768C),
    outlineVariant = Color(0xFFDAD0E3),
)

@Composable
fun RizoUstanofkaAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
