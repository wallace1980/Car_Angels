package com.carangels.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// British racing green, album paper and brass.
private val Light = lightColorScheme(
    primary = Color(0xFF1F4D3A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE3D6),
    onPrimaryContainer = Color(0xFF0B2A1D),
    secondary = Color(0xFF7A5A12),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBDDB8),
    onSecondaryContainer = Color(0xFF2E2104),
    background = Color(0xFFF4EEDF),
    onBackground = Color(0xFF1D211E),
    surface = Color(0xFFF4EEDF),
    onSurface = Color(0xFF1D211E),
    surfaceVariant = Color(0xFFE6DFCC),
    onSurfaceVariant = Color(0xFF4C5149),
    surfaceContainerLowest = Color(0xFFFFFDF7),
    surfaceContainerLow = Color(0xFFFBF7EC),
    surfaceContainer = Color(0xFFEEE7D5),
    surfaceContainerHigh = Color(0xFFE9E1CD),
    surfaceContainerHighest = Color(0xFFE3DAC4),
    outline = Color(0xFF7C8077),
    outlineVariant = Color(0xFFC9C3B1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9BCFB2),
    onPrimary = Color(0xFF06291A),
    primaryContainer = Color(0xFF1F4D3A),
    onPrimaryContainer = Color(0xFFD3EBDC),
    secondary = Color(0xFFDDBB69),
    onSecondary = Color(0xFF3A2B05),
    secondaryContainer = Color(0xFF52400F),
    onSecondaryContainer = Color(0xFFF6E3B4),
    background = Color(0xFF121A16),
    onBackground = Color(0xFFE6E4D9),
    surface = Color(0xFF121A16),
    onSurface = Color(0xFFE6E4D9),
    surfaceVariant = Color(0xFF2B352F),
    onSurfaceVariant = Color(0xFFBCC3BA),
    surfaceContainerLowest = Color(0xFF243029),
    surfaceContainerLow = Color(0xFF1A2420),
    surfaceContainer = Color(0xFF1E2823),
    surfaceContainerHigh = Color(0xFF26312B),
    surfaceContainerHighest = Color(0xFF303C35),
    outline = Color(0xFF8A938A),
    outlineVariant = Color(0xFF3E4942),
)

private val Type = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.Serif),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Serif),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.Serif),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.Serif),
    )
}

@Composable
fun CarAngelsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        content = content,
    )
}
