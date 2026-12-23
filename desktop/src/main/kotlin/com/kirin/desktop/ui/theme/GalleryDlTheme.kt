package com.kirin.desktop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import com.kirin.desktop.gallery.GalleryDlPreferencesData
import com.kirin.desktop.gallery.GalleryDlThemeStyle

@Composable
fun GalleryDlTheme(
    preferences: GalleryDlPreferencesData,
    content: @Composable () -> Unit,
) {
    val style = GalleryDlThemeStyle.fromId(preferences.themeStyleId)
    if (style == GalleryDlThemeStyle.APP_DEFAULT) {
        content()
        return
    }

    val base = MaterialTheme.colorScheme
    val accent = if (style == GalleryDlThemeStyle.CUSTOM) {
        DesktopKirinPalette.parseHexColor(
            preferences.customAccentColorHex,
            Color(0xFF18BFEA),
        )
    } else {
        DesktopKirinPalette.parseHexColor(
            style.accentHex ?: GalleryDlThemeStyle.DEFAULT_CUSTOM_ACCENT_HEX,
            base.primary,
        )
    }
    val onAccent = DesktopKirinPalette.readableOnColor(accent)
    val containerFraction = if (base.background.luminance() < 0.5f) 0.34f else 0.14f
    val accentContainer = lerp(base.surface, accent, containerFraction)
    val onAccentContainer = DesktopKirinPalette.readableOnColor(accentContainer)
    val scopedScheme = base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = accent,
        onTertiary = onAccent,
    )

    MaterialTheme(
        colorScheme = scopedScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}
