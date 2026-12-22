package com.kirin.desktop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KirinDarkColorScheme = darkColorScheme(
    primary = Color(0xFFB8C7FF),
    onPrimary = Color(0xFF172B60),
    secondary = Color(0xFFBFC7E6),
    onSecondary = Color(0xFF293047),
    secondaryContainer = Color(0xFF303D62),
    onSecondaryContainer = Color(0xFFDCE2FF),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFE6E9F5),
    surface = Color(0xFF141B2C),
    onSurface = Color(0xFFE6E9F5),
    surfaceVariant = Color(0xFF252D40),
    onSurfaceVariant = Color(0xFFB8C1D8),
    outline = Color(0xFF414B62),
)

@Composable
fun KirinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KirinDarkColorScheme,
        content = content,
    )
}
