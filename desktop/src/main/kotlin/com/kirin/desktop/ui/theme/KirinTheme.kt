package com.kirin.desktop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kirin.desktop.data.DesktopAccentPreset
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopThemeMode

private data class AccentPalette(
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
)

private fun accentPalette(preset: DesktopAccentPreset): AccentPalette = when (preset) {
    DesktopAccentPreset.BLUE -> AccentPalette(Color(0xFF4059B5), Color(0xFFDDE3FF), Color(0xFF172B60), Color(0xFFB8C7FF), Color(0xFF303D62), Color(0xFFDCE2FF))
    DesktopAccentPreset.CYAN -> AccentPalette(Color(0xFF006B78), Color(0xFFB8ECF4), Color(0xFF002F36), Color(0xFF83D9E7), Color(0xFF16434A), Color(0xFFD0F5FA))
    DesktopAccentPreset.GREEN -> AccentPalette(Color(0xFF386A32), Color(0xFFD5EBCB), Color(0xFF102B0D), Color(0xFFA8D49B), Color(0xFF2B4D27), Color(0xFFD7F1CF))
    DesktopAccentPreset.VIOLET -> AccentPalette(Color(0xFF6650A4), Color(0xFFE9DDFF), Color(0xFF24114F), Color(0xFFD0BCFF), Color(0xFF49376D), Color(0xFFEADDFF))
    DesktopAccentPreset.AMBER -> AccentPalette(Color(0xFF795900), Color(0xFFFFE2A8), Color(0xFF261A00), Color(0xFFF4C56D), Color(0xFF5A4311), Color(0xFFFFE8B8))
}

@Composable
fun KirinTheme(settings: DesktopSettings = DesktopSettings(), content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        DesktopThemeMode.SYSTEM -> isSystemInDarkTheme()
        DesktopThemeMode.LIGHT -> false
        DesktopThemeMode.DARK -> true
    }
    val accent = accentPalette(settings.accentPreset)
    val scheme = if (dark) {
        darkColorScheme(
            primary = accent.darkPrimary,
            onPrimary = Color(0xFF10203B),
            primaryContainer = accent.darkContainer,
            onPrimaryContainer = accent.darkOnContainer,
            secondary = accent.darkPrimary,
            onSecondary = Color(0xFF10203B),
            secondaryContainer = accent.darkContainer,
            onSecondaryContainer = accent.darkOnContainer,
            background = Color(0xFF0B1020),
            onBackground = Color(0xFFE6E9F5),
            surface = Color(0xFF141B2C),
            onSurface = Color(0xFFE6E9F5),
            surfaceVariant = Color(0xFF252D40),
            onSurfaceVariant = Color(0xFFB8C1D8),
            surfaceDim = Color(0xFF0B1020),
            surfaceBright = Color(0xFF343C50),
            surfaceContainerLowest = Color(0xFF080D18),
            surfaceContainerLow = Color(0xFF101726),
            surfaceContainer = Color(0xFF141B2C),
            surfaceContainerHigh = Color(0xFF1F293C),
            surfaceContainerHighest = Color(0xFF293448),
            outline = Color(0xFF414B62),
        )
    } else {
        lightColorScheme(
            primary = accent.lightPrimary,
            onPrimary = Color.White,
            primaryContainer = accent.lightContainer,
            onPrimaryContainer = accent.lightOnContainer,
            secondary = accent.lightPrimary,
            onSecondary = Color.White,
            secondaryContainer = accent.lightContainer,
            onSecondaryContainer = accent.lightOnContainer,
            background = Color(0xFFF7F8FC),
            onBackground = Color(0xFF191B22),
            surface = Color.White,
            onSurface = Color(0xFF191B22),
            surfaceVariant = Color(0xFFE8EAF2),
            onSurfaceVariant = Color(0xFF444752),
            surfaceDim = Color(0xFFE3E6EE),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF7F8FC),
            surfaceContainer = Color(0xFFF1F3F9),
            surfaceContainerHigh = Color(0xFFEAEDF5),
            surfaceContainerHighest = Color(0xFFE4E8F0),
            outline = Color(0xFF777987),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
