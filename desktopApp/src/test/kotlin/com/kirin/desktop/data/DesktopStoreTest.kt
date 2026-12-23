package com.kirin.desktop.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopStoreTest {
    @Test
    fun savesAndRestoresDesktopSettings() {
        val directory = Files.createTempDirectory("kirindl-store")
        try {
            val store = DesktopStore(directory)
            val settings = DesktopSettings(
                outputDirectory = directory.resolve("downloads").toString(),
                ytDlpExecutable = directory.resolve("yt-dlp.exe").toString(),
                ffmpegExecutable = "",
                audioFormat = "m4a",
                maxConcurrentDownloads = 4,
                themeMode = DesktopThemeMode.LIGHT,
                accentPreset = DesktopAccentPreset.CYAN,
                localeTag = "ms-MY",
            )
            store.saveSettings(settings)
            assertEquals(settings, store.loadSettings())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun interruptedDownloadsAreMarkedAsFailedOnRestart() {
        val directory = Files.createTempDirectory("kirindl-history")
        try {
            val store = DesktopStore(directory)
            val interrupted = DownloadItem(
                id = "interrupted-task",
                url = "https://example.com/media",
                title = "Interrupted",
                kind = MediaKind.VIDEO,
                status = DownloadStatus.DOWNLOADING,
            )
            store.saveHistory(listOf(interrupted))

            val restored = store.loadHistory().single()

            assertEquals(DownloadStatus.FAILED, restored.status)
            assertTrue(restored.error.orEmpty().contains("interrupted", ignoreCase = true))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
