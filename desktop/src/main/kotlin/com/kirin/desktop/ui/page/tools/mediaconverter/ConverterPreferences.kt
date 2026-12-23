package com.kirin.desktop.converter

import com.kirin.desktop.data.AppPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MediaConverterProfile(
    val outputDirectory: String = "",
    val settings: MediaConverterSettings = MediaConverterPreset.BALANCED.applyTo(
        MediaConverterSettings(),
    ),
    val preset: MediaConverterPreset = MediaConverterPreset.BALANCED,
)

class ConverterPreferences(
    private val settingsFile: Path = AppPaths.dataDirectory().resolve("converter-settings.json"),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): MediaConverterProfile {
        if (!Files.isRegularFile(settingsFile)) return MediaConverterProfile()
        return runCatching {
            json.decodeFromString<MediaConverterProfile>(Files.readString(settingsFile))
        }.getOrElse { MediaConverterProfile() }
    }

    fun save(profile: MediaConverterProfile) {
        Files.createDirectories(settingsFile.parent)
        val temporary = Files.createTempFile(settingsFile.parent, "converter-settings-", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(profile))
            try {
                Files.move(
                    temporary,
                    settingsFile,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, settingsFile, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
