package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class GalleryDlThemeStyle(
    val id: String,
    val title: String,
    val description: String,
    val shortInfo: String,
    val accentHex: String? = null,
) {
    APP_DEFAULT(
        "app_default",
        "Follow app",
        "Use the active KirinDL theme and accent.",
        "App accent",
    ),
    KIRIN_CYAN(
        "kirin_cyan",
        "Kirin Cyan",
        "Kirin cyan accent while keeping the active app surfaces.",
        "Bright cyan",
        "#FF18BFEA",
    ),
    OCEAN(
        "ocean",
        "Ocean Blue",
        "Cool blue accent with the current app light/dark surfaces.",
        "Cool blue",
        "#FF4B8DFF",
    ),
    EMERALD(
        "emerald",
        "Emerald",
        "Green accent with the current app light/dark surfaces.",
        "Green",
        "#FF2DBF85",
    ),
    VIOLET(
        "violet",
        "Violet",
        "Violet accent with the current app light/dark surfaces.",
        "Purple",
        "#FF8B7CFF",
    ),
    SAKURA(
        "sakura",
        "Sakura Pink",
        "Soft pink accent while keeping the active app surfaces.",
        "Soft pink",
        "#FFFF78A8",
    ),
    CRIMSON(
        "crimson",
        "Crimson",
        "Deep red accent with the current app light/dark surfaces.",
        "Deep red",
        "#FFE5485D",
    ),
    AMBER(
        "amber",
        "Amber Gold",
        "Warm gold accent with the current app light/dark surfaces.",
        "Warm gold",
        "#FFFFB52E",
    ),
    TEAL(
        "teal",
        "Teal",
        "Balanced teal accent with the current app light/dark surfaces.",
        "Teal",
        "#FF20B7A6",
    ),
    INDIGO(
        "indigo",
        "Indigo",
        "Deep indigo accent with the current app light/dark surfaces.",
        "Indigo",
        "#FF6674E8",
    ),
    LIME(
        "lime",
        "Lime",
        "Bright lime accent with the current app light/dark surfaces.",
        "Bright lime",
        "#FF91C94B",
    ),
    CUSTOM(
        "custom",
        "Custom",
        "Use your own Gallery-DL accent color.",
        "Custom accent",
    );

    companion object {
        const val DEFAULT_CUSTOM_ACCENT_HEX = "#FF18BFEA"

        fun fromId(value: String?): GalleryDlThemeStyle =
            entries.firstOrNull { it.id == value } ?: APP_DEFAULT

        fun isValidHexColor(value: String): Boolean {
            val clean = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
            return (clean.length == 6 || clean.length == 8) &&
                clean.all { it.digitToIntOrNull(16) != null }
        }

        fun normalizeCustomAccent(value: String): String {
            val clean = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
            if (!isValidHexColor(clean)) return DEFAULT_CUSTOM_ACCENT_HEX
            return if (clean.length == 6) "#FF$clean" else "#$clean"
        }
    }
}

@Serializable
data class GalleryDlPreferencesData(
    val pythonExecutable: String = "",
    val outputDirectory: String = "",
    val exportFilter: Int = EXPORT_ALL,
    val expertConfigEnabled: Boolean = false,
    val confirmBeforeDownload: Boolean = true,
    val themeStyleId: String = GalleryDlThemeStyle.APP_DEFAULT.id,
    val customAccentColorHex: String = GalleryDlThemeStyle.DEFAULT_CUSTOM_ACCENT_HEX,
) {
    companion object {
        const val EXPORT_ALL = 0
        const val EXPORT_IMAGES = 1
        const val EXPORT_VIDEOS = 2
        const val EXPORT_MEDIA = 3
    }
}

class GalleryDlPreferences(
    private val file: Path = AppPaths.dataDirectory().resolve("gallery-dl-preferences.json"),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): GalleryDlPreferencesData {
        if (!Files.isRegularFile(file)) return GalleryDlPreferencesData()
        return runCatching {
            json.decodeFromString<GalleryDlPreferencesData>(Files.readString(file))
        }.getOrElse { GalleryDlPreferencesData() }.let { data ->
            data.copy(
                exportFilter = data.exportFilter.takeIf { it in 0..3 }
                    ?: GalleryDlPreferencesData.EXPORT_ALL,
                themeStyleId = GalleryDlThemeStyle.fromId(data.themeStyleId).id,
                customAccentColorHex = GalleryDlThemeStyle.normalizeCustomAccent(
                    data.customAccentColorHex,
                ),
            )
        }
    }

    fun save(data: GalleryDlPreferencesData) {
        Files.createDirectories(file.parent)
        val normalized = data.copy(
            exportFilter = data.exportFilter.coerceIn(0, 3),
            themeStyleId = GalleryDlThemeStyle.fromId(data.themeStyleId).id,
            customAccentColorHex = GalleryDlThemeStyle.normalizeCustomAccent(
                data.customAccentColorHex,
            ),
        )
        val temporary = Files.createTempFile(file.parent, "gallery-dl-prefs-", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(normalized))
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
