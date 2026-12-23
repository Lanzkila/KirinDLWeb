package com.kirin.desktop.download

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.engine.DesktopMediaEngine
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.EngineDownloadResult
import com.kirin.desktop.engine.EngineStatus
import com.kirin.desktop.diagnostics.ProcessLogStore
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import java.util.concurrent.atomic.AtomicInteger

class DownloadManagerTest {
    @Test
    fun enqueueRunsTaskAndStoresCompletedHistory() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-queue")
        val processLogs = ProcessLogStore(directory.resolve("logs"))
        val manager = DownloadManager(
            store = DesktopStore(directory),
            engine = FakeDesktopEngine(),
            processLogs = processLogs,
        )

        try {
            val taskId = manager.enqueue(
                url = "https://example.com/video",
                info = MediaMetadata(
                    title = "Queue test",
                    originalUrl = "https://example.com/video",
                ),
                kind = MediaKind.VIDEO,
                formatId = null,
            )

            val completed = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.COMPLETED }
                }.first { it.id == taskId }
            }

            assertEquals(100f, completed.progress)
            assertEquals("C:/Downloads/queue-test.mp4", completed.outputFile)
            assertTrue(DesktopStore(directory).loadHistory().any { it.id == taskId })
            assertEquals(
                listOf("queued", "started", "completed"),
                processLogs.readRecent().filter { it.taskId == taskId }.map { it.event },
            )
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }


    @Test
    fun pauseAndResumeKeepsTaskIdentityAndSavedProgress() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-pause-resume")
        val processLogs = ProcessLogStore(directory.resolve("logs"))
        val engine = PauseResumeFakeDesktopEngine()
        val manager = DownloadManager(
            store = DesktopStore(directory),
            engine = engine,
            processLogs = processLogs,
        )

        try {
            val taskId = manager.enqueue(
                url = "https://example.com/video",
                info = MediaMetadata(title = "Pause test", originalUrl = "https://example.com/video"),
                kind = MediaKind.VIDEO,
                formatId = "best",
            )
            assertEquals(taskId, withTimeout(5000) { engine.firstProcessStarted.await() })

            manager.pause(taskId)
            val paused = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.PAUSED }
                }.first { it.id == taskId }
            }
            assertEquals(41f, paused.progress)
            assertEquals(420L, paused.downloadedBytes)

            assertTrue(manager.resume(taskId))
            val completed = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.COMPLETED }
                }.first { it.id == taskId }
            }

            assertEquals(taskId, completed.id)
            assertEquals("C:/Downloads/resumed.mp4", completed.outputFile)
            assertEquals(2, engine.callCount.get())
            assertEquals(
                listOf("queued", "started", "paused", "resumed", "started", "completed"),
                processLogs.readRecent()
                    .filter { it.taskId == taskId }
                    .map { it.event },
            )
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }

    private class PauseResumeFakeDesktopEngine : DesktopMediaEngine {
        val firstProcessStarted = CompletableDeferred<String>()
        val callCount = AtomicInteger()

        override fun checkYtDlp() = EngineStatus(true, version = "test", message = "ready")
        override fun checkFfmpeg() = EngineStatus(true, version = "test", message = "ready")

        override suspend fun inspect(url: String) = MediaMetadata(
            title = "Pause test",
            originalUrl = url,
        )

        override suspend fun download(
            item: com.kirin.desktop.data.DownloadItem,
            onProgress: (DownloadProgress) -> Unit,
        ): EngineDownloadResult {
            val call = callCount.incrementAndGet()
            if (call == 1) {
                onProgress(
                    DownloadProgress(
                        percent = 41f,
                        downloadedBytes = 420L,
                        totalBytes = 1000L,
                        speed = "1 MB/s",
                        eta = "2s",
                    ),
                )
                firstProcessStarted.complete(item.id)
                awaitCancellation()
            }
            onProgress(
                DownloadProgress(
                    percent = 88f,
                    downloadedBytes = 880L,
                    totalBytes = 1000L,
                    speed = "2 MB/s",
                    eta = "1s",
                ),
            )
            return EngineDownloadResult("C:/Downloads/resumed.mp4")
        }
    }

    private class FakeDesktopEngine : DesktopMediaEngine {
        override fun checkYtDlp() = EngineStatus(true, version = "test", message = "ready")
        override fun checkFfmpeg() = EngineStatus(true, version = "test", message = "ready")

        override suspend fun inspect(url: String) = MediaMetadata(
            title = "Queue test",
            originalUrl = url,
        )

        override suspend fun download(
            item: com.kirin.desktop.data.DownloadItem,
            onProgress: (DownloadProgress) -> Unit,
        ): EngineDownloadResult {
            onProgress(
                DownloadProgress(
                    percent = 53f,
                    downloadedBytes = 530L,
                    totalBytes = 1000L,
                    speed = "1 MB/s",
                    eta = "1s",
                ),
            )
            return EngineDownloadResult("C:/Downloads/queue-test.mp4")
        }
    }

    @Test
    fun selectedProfileIsStoredOnTaskAndPreservedWhenRetried() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-profile-retry")
        val store = DesktopStore(directory)
        val originalPreset = DownloadProfiles.resolve(DownloadProfiles.AUDIO_HQ, MediaKind.AUDIO)
        val originalCustomProfiles = DownloadProfiles.saveToCustomSlot(
            DownloadProfiles.CUSTOM_1,
            originalPreset,
            emptyMap(),
        )
        val originalSnapshot = originalCustomProfiles.getValue(DownloadProfiles.CUSTOM_1)
        store.saveSettings(
            DesktopSettings(
                selectedDownloadProfileId = DownloadProfiles.CUSTOM_1,
                customDownloadProfiles = originalCustomProfiles,
            ),
        )
        val engine = FailOnceDesktopEngine()
        val manager = DownloadManager(store = store, engine = engine)

        try {
            val taskId = manager.enqueue(
                url = "https://example.com/audio",
                info = MediaMetadata(title = "Profile retry", originalUrl = "https://example.com/audio"),
                kind = MediaKind.AUDIO,
                formatId = null,
            )
            val failed = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.FAILED }
                }.first { it.id == taskId }
            }
            assertEquals(DownloadProfiles.CUSTOM_1, failed.profileId)
            assertEquals(originalSnapshot, failed.profilePreset)

            val replacementPreset = DownloadProfiles.resolve(DownloadProfiles.AUDIO_DATA_SAVER, MediaKind.AUDIO)
            val replacementProfiles = DownloadProfiles.saveToCustomSlot(
                DownloadProfiles.CUSTOM_1,
                replacementPreset,
                originalCustomProfiles,
            )
            store.saveSettings(store.loadSettings().copy(customDownloadProfiles = replacementProfiles))

            val retryId = manager.retry(taskId)
            assertNotNull(retryId)
            val completed = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == retryId && it.status == DownloadStatus.COMPLETED }
                }.first { it.id == retryId }
            }
            assertEquals(DownloadProfiles.CUSTOM_1, completed.profileId)
            assertEquals(originalSnapshot, completed.profilePreset)
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }

    private class FailOnceDesktopEngine : DesktopMediaEngine {
        private val calls = AtomicInteger()

        override fun checkYtDlp() = EngineStatus(true, version = "test", message = "ready")
        override fun checkFfmpeg() = EngineStatus(true, version = "test", message = "ready")
        override suspend fun inspect(url: String) = MediaMetadata(title = "test", originalUrl = url)

        override suspend fun download(
            item: com.kirin.desktop.data.DownloadItem,
            onProgress: (DownloadProgress) -> Unit,
        ): EngineDownloadResult {
            if (calls.incrementAndGet() == 1) throw IllegalStateException("expected test failure")
            return EngineDownloadResult("C:/Downloads/profile-retry.m4a")
        }
    }

}
