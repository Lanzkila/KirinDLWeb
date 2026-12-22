package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class GalleryDlPreferencesData(
    val pythonExecutable: String = "",
    val outputDirectory: String = "",
    val exportFilter: Int = EXPORT_ALL,
    val expertConfigEnabled: Boolean = false,
    val confirmBeforeDownload: Boolean = true,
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
        }.getOrElse { GalleryDlPreferencesData() }.let {
            it.copy(
                exportFilter = it.exportFilter.takeIf { value -> value in 0..3 }
                    ?: GalleryDlPreferencesData.EXPORT_ALL,
            )
        }
    }

    fun save(data: GalleryDlPreferencesData) {
        Files.createDirectories(file.parent)
        val normalized = data.copy(exportFilter = data.exportFilter.coerceIn(0, 3))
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
