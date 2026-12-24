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
            val paused = interrupted.copy(
                id = "paused-task",
                title = "Paused",
                status = DownloadStatus.PAUSED,
                progress = 42f,
                downloadedBytes = 420L,
            )
            store.saveHistory(listOf(interrupted, paused))

            val restored = store.loadHistory().associateBy(DownloadItem::id)

            assertEquals(DownloadStatus.FAILED, restored["interrupted-task"]?.status)
            assertTrue(restored["interrupted-task"]?.error.orEmpty().contains("interrupted", ignoreCase = true))
            assertEquals(DownloadStatus.PAUSED, restored["paused-task"]?.status)
            assertEquals(42f, restored["paused-task"]?.progress)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun customProfilesAndDownloadSnapshotsSurviveRestart() {
        val directory = Files.createTempDirectory("kirindl-profile-store")
        try {
            val sourceProfile = DownloadProfiles.resolve(
                DownloadProfiles.AUDIO_HQ,
                MediaKind.AUDIO,
            )
            val customProfiles = DownloadProfiles.saveToCustomSlot(
                DownloadProfiles.CUSTOM_2,
                sourceProfile,
                emptyMap(),
            )
            val customSnapshot = customProfiles.getValue(DownloadProfiles.CUSTOM_2)
            val settings = DesktopSettings(
                outputDirectory = directory.resolve("downloads").toString(),
                selectedDownloadProfileId = DownloadProfiles.CUSTOM_2,
                selectedMediaKind = MediaKind.AUDIO,
                customDownloadProfiles = customProfiles,
                siteDownloadProfiles = mapOf("youtube" to DownloadProfiles.CUSTOM_2),
            )
            val queued = DownloadItem(
                id = "profile-snapshot",
                url = "https://example.com/audio",
                title = "Profile snapshot",
                kind = MediaKind.AUDIO,
                profileId = DownloadProfiles.CUSTOM_2,
                profilePreset = customSnapshot,
                status = DownloadStatus.PAUSED,
            )

            val store = DesktopStore(directory)
            store.saveSettings(settings)
            store.saveHistory(listOf(queued))

            val restoredStore = DesktopStore(directory)
            assertEquals(settings, restoredStore.loadSettings())
            val restoredTask = restoredStore.loadHistory().single()
            assertEquals(DownloadProfiles.CUSTOM_2, restoredTask.profileId)
            assertEquals(customSnapshot, restoredTask.profilePreset)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

}
