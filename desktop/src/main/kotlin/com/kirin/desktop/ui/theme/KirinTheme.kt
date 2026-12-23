package com.kirin.desktop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopThemeMode

private fun blend(base: Color, overlay: Color, amount: Float): Color {
    val fraction = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red + (overlay.red - base.red) * fraction,
        green = base.green + (overlay.green - base.green) * fraction,
        blue = base.blue + (overlay.blue - base.blue) * fraction,
        alpha = 1f,
    )
}

@Composable
fun KirinTheme(settings: DesktopSettings = DesktopSettings(), content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        DesktopThemeMode.SYSTEM -> isSystemInDarkTheme()
        DesktopThemeMode.LIGHT -> false
        DesktopThemeMode.DARK -> true
    }
    val body = DesktopKirinPalette.bodyColor(settings.bodyColorPreset, settings, dark)
    val accent = DesktopKirinPalette.accentColor(settings.accentPreset, settings, dark)
    val onAccent = DesktopKirinPalette.readableOnColor(accent)
    val surface = if (dark) blend(body, Color.White, 0.055f) else blend(body, Color.White, 0.40f)
    val surfaceVariant = if (dark) blend(body, Color.White, 0.12f) else blend(body, Color.Black, 0.035f)
    val accentContainer = if (dark) blend(body, accent, 0.34f) else blend(body, accent, 0.15f)
    val onAccentContainer = DesktopKirinPalette.readableOnColor(accentContainer)
    val highContrast = settings.highContrastEnabled
    val scheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = onAccentContainer,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = accentContainer,
            onSecondaryContainer = onAccentContainer,
            background = body,
            onBackground = if (highContrast) Color.White else Color(0xFFE6E9F5),
            surface = surface,
            onSurface = if (highContrast) Color.White else Color(0xFFE6E9F5),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = if (highContrast) Color(0xFFF4F5FA) else Color(0xFFB8C1D8),
            outline = if (highContrast) Color(0xFFE8EAF2) else blend(surfaceVariant, Color.White, 0.22f),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = onAccentContainer,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = accentContainer,
            onSecondaryContainer = onAccentContainer,
            background = body,
            onBackground = if (highContrast) Color.Black else Color(0xFF191B22),
            surface = surface,
            onSurface = if (highContrast) Color.Black else Color(0xFF191B22),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = if (highContrast) Color(0xFF17191F) else Color(0xFF444752),
            outline = if (highContrast) Color(0xFF373A43) else blend(surfaceVariant, Color.Black, 0.26f),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
