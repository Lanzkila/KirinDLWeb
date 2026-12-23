package com.kirin.desktop.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kirin.desktop.data.DesktopAccentPreset
import com.kirin.desktop.data.DesktopSettings

data class DesktopKirinColorTokens(
    val bodyLight: Color,
    val bodyDark: Color,
    val accentLight: Color,
    val accentDark: Color,
)

object DesktopKirinPalette {
    val presetOrder = listOf(
        DesktopAccentPreset.FOLLOW_THEME,
        DesktopAccentPreset.VIOLET,
        DesktopAccentPreset.BLUE,
        DesktopAccentPreset.CYAN,
        DesktopAccentPreset.GREEN,
        DesktopAccentPreset.FOREST,
        DesktopAccentPreset.AMBER,
        DesktopAccentPreset.ORANGE,
        DesktopAccentPreset.ROSE,
        DesktopAccentPreset.MAGENTA,
        DesktopAccentPreset.RED,
        DesktopAccentPreset.SLATE,
        DesktopAccentPreset.MONOCHROME,
        DesktopAccentPreset.SKY,
        DesktopAccentPreset.TEAL,
        DesktopAccentPreset.MINT,
        DesktopAccentPreset.LIME,
        DesktopAccentPreset.GOLD,
        DesktopAccentPreset.CORAL,
        DesktopAccentPreset.PINK,
        DesktopAccentPreset.INDIGO,
        DesktopAccentPreset.MIDNIGHT,
        DesktopAccentPreset.CUSTOM,
    )

    private val followTheme = DesktopKirinColorTokens(
        bodyLight = Color(0xFFF7F8FC),
        bodyDark = Color(0xFF0B1020),
        accentLight = Color(0xFF4059B5),
        accentDark = Color(0xFFB8C7FF),
    )

    private val presets = mapOf(
        DesktopAccentPreset.VIOLET to DesktopKirinColorTokens(Color(0xFFF7F3FF), Color(0xFF15111F), Color(0xFF7457E8), Color(0xFF9C83FF)),
        DesktopAccentPreset.BLUE to DesktopKirinColorTokens(Color(0xFFF2F7FF), Color(0xFF0C1726), Color(0xFF2868D8), Color(0xFF6A9DFF)),
        DesktopAccentPreset.CYAN to DesktopKirinColorTokens(Color(0xFFF0FBFC), Color(0xFF071B1E), Color(0xFF008C9E), Color(0xFF51D4E3)),
        DesktopAccentPreset.GREEN to DesktopKirinColorTokens(Color(0xFFF1FAF5), Color(0xFF0A1B12), Color(0xFF16865B), Color(0xFF4FD39B)),
        DesktopAccentPreset.FOREST to DesktopKirinColorTokens(Color(0xFFF4F8F1), Color(0xFF101A0C), Color(0xFF4D7C32), Color(0xFF8FC96E)),
        DesktopAccentPreset.AMBER to DesktopKirinColorTokens(Color(0xFFFFF8E8), Color(0xFF211806), Color(0xFFB36B00), Color(0xFFFFB84D)),
        DesktopAccentPreset.ORANGE to DesktopKirinColorTokens(Color(0xFFFFF5EF), Color(0xFF241108), Color(0xFFC55720), Color(0xFFFF8C58)),
        DesktopAccentPreset.ROSE to DesktopKirinColorTokens(Color(0xFFFFF2F6), Color(0xFF231018), Color(0xFFC43E6C), Color(0xFFFF79A2)),
        DesktopAccentPreset.MAGENTA to DesktopKirinColorTokens(Color(0xFFFFF1FC), Color(0xFF241021), Color(0xFFB73EA6), Color(0xFFF078DB)),
        DesktopAccentPreset.RED to DesktopKirinColorTokens(Color(0xFFFFF3F2), Color(0xFF24100F), Color(0xFFC73D37), Color(0xFFFF7770)),
        DesktopAccentPreset.SLATE to DesktopKirinColorTokens(Color(0xFFF5F7FA), Color(0xFF11151A), Color(0xFF526273), Color(0xFF9CAFC1)),
        DesktopAccentPreset.MONOCHROME to DesktopKirinColorTokens(Color(0xFFF5F5F5), Color(0xFF111111), Color(0xFF3E3E3E), Color(0xFFD0D0D0)),
        DesktopAccentPreset.SKY to DesktopKirinColorTokens(Color(0xFFF1F9FF), Color(0xFF081923), Color(0xFF1976B8), Color(0xFF67C5FF)),
        DesktopAccentPreset.TEAL to DesktopKirinColorTokens(Color(0xFFEFFAF8), Color(0xFF071B18), Color(0xFF087F73), Color(0xFF52D4C4)),
        DesktopAccentPreset.MINT to DesktopKirinColorTokens(Color(0xFFF0FBF7), Color(0xFF081B14), Color(0xFF299B70), Color(0xFF6EE0B0)),
        DesktopAccentPreset.LIME to DesktopKirinColorTokens(Color(0xFFF8FBEF), Color(0xFF171B08), Color(0xFF718D22), Color(0xFFB5D96B)),
        DesktopAccentPreset.GOLD to DesktopKirinColorTokens(Color(0xFFFFFAEB), Color(0xFF201A08), Color(0xFF9B7610), Color(0xFFE2BD55)),
        DesktopAccentPreset.CORAL to DesktopKirinColorTokens(Color(0xFFFFF3F0), Color(0xFF24110D), Color(0xFFC95645), Color(0xFFFF8B78)),
        DesktopAccentPreset.PINK to DesktopKirinColorTokens(Color(0xFFFFF1F8), Color(0xFF241019), Color(0xFFC54382), Color(0xFFFF7DB4)),
        DesktopAccentPreset.INDIGO to DesktopKirinColorTokens(Color(0xFFF4F4FF), Color(0xFF111326), Color(0xFF4D58C7), Color(0xFF8993FF)),
        DesktopAccentPreset.MIDNIGHT to DesktopKirinColorTokens(Color(0xFFF3F5FA), Color(0xFF080D18), Color(0xFF334D78), Color(0xFF7F9FCE)),
    )

    fun colors(preset: DesktopAccentPreset, settings: DesktopSettings): DesktopKirinColorTokens =
        when (preset) {
            DesktopAccentPreset.FOLLOW_THEME -> followTheme
            DesktopAccentPreset.CUSTOM -> DesktopKirinColorTokens(
                bodyLight = parseHexColor(settings.customLightBodyColorHex, Color(0xFFF8F9FC)),
                bodyDark = parseHexColor(settings.customDarkBodyColorHex, Color(0xFF111318)),
                accentLight = parseHexColor(settings.customLightAccentColorHex, Color(0xFF6750A4)),
                accentDark = parseHexColor(settings.customDarkAccentColorHex, Color(0xFFD0BCFF)),
            )
            else -> presets[preset] ?: followTheme
        }

    fun bodyColor(preset: DesktopAccentPreset, settings: DesktopSettings, dark: Boolean): Color {
        val tokens = colors(preset, settings)
        return if (dark) tokens.bodyDark else tokens.bodyLight
    }

    fun accentColor(preset: DesktopAccentPreset, settings: DesktopSettings, dark: Boolean): Color {
        val tokens = colors(preset, settings)
        return if (dark) tokens.accentDark else tokens.accentLight
    }

    fun previewColor(
        preset: DesktopAccentPreset,
        settings: DesktopSettings,
        dark: Boolean,
        bodyMode: Boolean,
    ): Color = if (bodyMode) bodyColor(preset, settings, dark)
    else accentColor(preset, settings, dark)

    fun label(preset: DesktopAccentPreset): String = when (preset) {
        DesktopAccentPreset.FOLLOW_THEME -> "Follow theme"
        DesktopAccentPreset.VIOLET -> "Kirin Violet"
        DesktopAccentPreset.BLUE -> "Ocean Blue"
        DesktopAccentPreset.CYAN -> "Cyan"
        DesktopAccentPreset.GREEN -> "Emerald"
        DesktopAccentPreset.FOREST -> "Forest"
        DesktopAccentPreset.AMBER -> "Amber"
        DesktopAccentPreset.ORANGE -> "Orange"
        DesktopAccentPreset.ROSE -> "Rose"
        DesktopAccentPreset.MAGENTA -> "Magenta"
        DesktopAccentPreset.RED -> "Red"
        DesktopAccentPreset.SLATE -> "Slate"
        DesktopAccentPreset.MONOCHROME -> "Monochrome"
        DesktopAccentPreset.SKY -> "Sky"
        DesktopAccentPreset.TEAL -> "Teal"
        DesktopAccentPreset.MINT -> "Mint"
        DesktopAccentPreset.LIME -> "Lime"
        DesktopAccentPreset.GOLD -> "Gold"
        DesktopAccentPreset.CORAL -> "Coral"
        DesktopAccentPreset.PINK -> "Pink"
        DesktopAccentPreset.INDIGO -> "Indigo"
        DesktopAccentPreset.MIDNIGHT -> "Midnight"
        DesktopAccentPreset.CUSTOM -> "Custom Light / Dark"
    }

    fun parseHexColor(value: String, fallback: Color): Color {
        val clean = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        if (clean.length != 6 && clean.length != 8) return fallback
        val parsed = clean.toLongOrNull(16) ?: return fallback
        return if (clean.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
    }

    fun isValidHexColor(value: String): Boolean {
        val clean = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        return (clean.length == 6 || clean.length == 8) &&
            clean.all { it.digitToIntOrNull(16) != null }
    }

    fun readableOnColor(color: Color): Color =
        if (color.luminance() > 0.45f) Color(0xFF101114) else Color.White
}
