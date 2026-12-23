package com.kirin.desktop.data

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AppPaths {
    fun dataDirectory(): Path {
        val localAppData = System.getenv("LOCALAPPDATA")?.takeIf(String::isNotBlank)
        val base = if (localAppData != null) Path.of(localAppData)
        else Path.of(System.getProperty("user.home"), ".local", "share")
        return base.resolve("KirinDL")
    }

    fun defaultDownloadDirectory(): Path =
        Path.of(System.getProperty("user.home"), "Downloads", "KirinDL")
}

class DesktopStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val settingsFile = dataDirectory.resolve("settings.json")
    private val historyFile = dataDirectory.resolve("history.json")

    fun loadSettings(): DesktopSettings {
        val stored = runCatching {
            if (!Files.isRegularFile(settingsFile)) return@runCatching null
            json.decodeFromString<DesktopSettings>(Files.readString(settingsFile))
        }.getOrNull()

        val settings = stored ?: DesktopSettings()
        return if (settings.outputDirectory.isBlank()) {
            settings.copy(outputDirectory = AppPaths.defaultDownloadDirectory().toString())
        } else settings
    }

    fun saveSettings(settings: DesktopSettings) {
        writeAtomically(settingsFile, json.encodeToString(settings))
    }

    fun loadHistory(): List<DownloadItem> {
        if (!Files.isRegularFile(historyFile)) return emptyList()
        val restored = runCatching {
            json.decodeFromString<List<DownloadItem>>(Files.readString(historyFile))
        }.getOrElse { emptyList() }

        return restored.map { item ->
            if (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.DOWNLOADING) {
                item.copy(
                    status = DownloadStatus.FAILED,
                    error = "Download was interrupted when KirinDL was closed.",
                )
            } else item
        }.sortedByDescending(DownloadItem::createdAt)
    }

    fun saveHistory(items: List<DownloadItem>) {
        writeAtomically(
            historyFile,
            json.encodeToString(items.sortedByDescending(DownloadItem::createdAt).take(300)),
        )
    }

    private fun writeAtomically(target: Path, content: String) {
        Files.createDirectories(dataDirectory)
        val temporary = Files.createTempFile(dataDirectory, target.fileName.toString(), ".tmp")
        try {
            Files.writeString(temporary, content)
            try {
                Files.move(
                    temporary,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "Size unknown"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) value.toLong().toString() + " " + units[unit]
    else String.format(java.util.Locale.ROOT, "%.1f %s", value, units[unit])
}
