package com.kirin.desktop.download

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.engine.BilibiliRecoveryException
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
import kotlin.test.assertFailsWith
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
    fun clearCompletedRemovesOnlyCompletedRecordsAndKeepsActiveAndFailedTasks() {
        val directory = Files.createTempDirectory("kirindl-clear-completed")
        val store = DesktopStore(directory)
        val records = listOf(
            DownloadItem("queued", "https://example.com/q", "Queued", kind = MediaKind.VIDEO, status = DownloadStatus.QUEUED),
            DownloadItem("downloading", "https://example.com/d", "Downloading", kind = MediaKind.VIDEO, status = DownloadStatus.DOWNLOADING),
            DownloadItem("paused", "https://example.com/p", "Paused", kind = MediaKind.VIDEO, status = DownloadStatus.PAUSED),
            DownloadItem("failed", "https://example.com/f", "Failed", kind = MediaKind.VIDEO, status = DownloadStatus.FAILED),
            DownloadItem("canceled", "https://example.com/c", "Canceled", kind = MediaKind.VIDEO, status = DownloadStatus.CANCELED),
            DownloadItem("completed", "https://example.com/done", "Completed", kind = MediaKind.VIDEO, status = DownloadStatus.COMPLETED),
        )
        store.saveHistory(records)
        val manager = DownloadManager(store = store, engine = FakeDesktopEngine())

        try {
            manager.clearCompleted()

            val remainingIds = manager.items.value.map { it.id }.toSet()
            assertEquals(setOf("queued", "downloading", "paused", "failed", "canceled"), remainingIds)
            assertTrue(manager.items.value.none { it.status == DownloadStatus.COMPLETED })
            assertEquals(remainingIds, DesktopStore(directory).loadHistory().map { it.id }.toSet())
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun enqueueRejectsInvalidClipMetadataWithoutCreatingAQueueRecord() {
        val directory = Files.createTempDirectory("kirindl-invalid-clip")
        val manager = DownloadManager(
            store = DesktopStore(directory),
            engine = FakeDesktopEngine(),
        )
        try {
            assertFailsWith<IllegalArgumentException> {
                manager.enqueue(
                    url = "https://example.com/video",
                    info = MediaMetadata(
                        title = "Invalid clip",
                        originalUrl = "https://example.com/video",
                        durationSeconds = 60.0,
                    ),
                    kind = MediaKind.VIDEO,
                    formatId = null,
                    sectionStartSeconds = 40.0,
                    sectionEndSeconds = 30.0,
                )
            }
            assertFailsWith<IllegalArgumentException> {
                manager.enqueue(
                    url = "https://example.com/video",
                    info = MediaMetadata(
                        title = "Out of range clip",
                        originalUrl = "https://example.com/video",
                        durationSeconds = 60.0,
                    ),
                    kind = MediaKind.VIDEO,
                    formatId = null,
                    sectionStartSeconds = 10.0,
                    sectionEndSeconds = 70.0,
                )
            }
            assertTrue(manager.items.value.isEmpty())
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
                subtitleLanguagesOverride = "ja,fr",
                manualSubtitlesOverride = true,
                automaticSubtitlesOverride = false,
            )
            val failed = withTimeout(5000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.FAILED }
                }.first { it.id == taskId }
            }
            assertEquals(DownloadProfiles.CUSTOM_1, failed.profileId)
            assertEquals(originalSnapshot, failed.profilePreset)
            assertEquals("ja,fr", failed.subtitleLanguagesOverride)
            assertEquals(true, failed.manualSubtitlesOverride)
            assertEquals(false, failed.automaticSubtitlesOverride)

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
            assertEquals("ja,fr", completed.subtitleLanguagesOverride)
            assertEquals(true, completed.manualSubtitlesOverride)
            assertEquals(false, completed.automaticSubtitlesOverride)
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun perDownloadVideoOptionsRemainAttachedWhenTaskIsRetried() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-video-options-retry")
        val calls = AtomicInteger()
        val engine = object : DesktopMediaEngine {
            override fun checkYtDlp() = EngineStatus(true, version = "test", message = "ready")
            override fun checkFfmpeg() = EngineStatus(true, version = "test", message = "ready")
            override suspend fun inspect(url: String) = MediaMetadata(title = "Video options", originalUrl = url)
            override suspend fun download(
                item: com.kirin.desktop.data.DownloadItem,
                onProgress: (DownloadProgress) -> Unit,
            ): EngineDownloadResult {
                if (calls.incrementAndGet() == 1) throw IllegalStateException("expected first-attempt failure")
                return EngineDownloadResult("C:/Downloads/video-options.mp4")
            }
        }
        val manager = DownloadManager(store = DesktopStore(directory), engine = engine)

        try {
            val taskId = manager.enqueue(
                url = "https://example.com/video",
                info = MediaMetadata(title = "Video options", originalUrl = "https://example.com/video"),
                kind = MediaKind.VIDEO,
                formatId = "137",
                includeAudioOverride = false,
                splitByChapterOverride = true,
                customVideoTitleOverride = "Kirin title",
            )
            val failed = withTimeout(5_000) {
                manager.items.first { items ->
                    items.any { it.id == taskId && it.status == DownloadStatus.FAILED }
                }.first { it.id == taskId }
            }
            assertEquals(false, failed.includeAudioOverride)
            assertEquals(true, failed.splitByChapterOverride)
            assertEquals("Kirin title", failed.customVideoTitleOverride)

            val retryId = manager.retry(taskId)
            assertNotNull(retryId)
            val completed = withTimeout(5_000) {
                manager.items.first { items ->
                    items.any { it.id == retryId && it.status == DownloadStatus.COMPLETED }
                }.first { it.id == retryId }
            }
            assertEquals(false, completed.includeAudioOverride)
            assertEquals(true, completed.splitByChapterOverride)
            assertEquals("Kirin title", completed.customVideoTitleOverride)
            assertEquals(2, calls.get())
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


    @Test
    fun retriesTransientNetworkFailuresThenCompletesAndLogsEachRetry() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-network-retry")
        val calls = AtomicInteger()
        val logs = ProcessLogStore(directory.resolve("logs"))
        val manager = DownloadManager(
            store = DesktopStore(directory),
            engine = ScriptedRetryEngine(calls) { attempt ->
                if (attempt < 3) throw IllegalStateException("HTTP Error 503: Service Unavailable")
                EngineDownloadResult("C:/Downloads/retried.mp4")
            },
            processLogs = logs,
            retryDelayMillis = 1L,
            maxAutoRetries = 3,
        )

        try {
            val id = manager.enqueue(
                "https://example.com/retry",
                MediaMetadata(title = "retry", originalUrl = "https://example.com/retry"),
                MediaKind.VIDEO,
                null,
            )
            val completed = withTimeout(5_000) {
                manager.items.first { items ->
                    items.any { it.id == id && it.status == DownloadStatus.COMPLETED }
                }.first { it.id == id }
            }
            assertEquals(3, calls.get())
            assertEquals(2, logs.readRecent().count { it.taskId == id && it.event == "retrying" })
            assertEquals("C:/Downloads/retried.mp4", completed.outputFile)
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun capsAutomaticRetriesAndDoesNotRetryBilibiliRecoveryException() = runBlocking {
        val networkDirectory = Files.createTempDirectory("kirindl-network-retry-bound")
        val networkCalls = AtomicInteger()
        val networkManager = DownloadManager(
            store = DesktopStore(networkDirectory),
            engine = ScriptedRetryEngine(networkCalls) {
                throw IllegalStateException("Remote end closed connection without response")
            },
            processLogs = ProcessLogStore(networkDirectory.resolve("logs")),
            retryDelayMillis = 1L,
            maxAutoRetries = 2,
        )
        try {
            val id = networkManager.enqueue(
                "https://example.com/retry-bound",
                MediaMetadata(title = "retry-bound", originalUrl = "https://example.com/retry-bound"),
                MediaKind.VIDEO,
                null,
            )
            withTimeout(5_000) {
                networkManager.items.first { items ->
                    items.any { it.id == id && it.status == DownloadStatus.FAILED }
                }
            }
            assertEquals(3, networkCalls.get())
        } finally {
            networkManager.close()
            networkDirectory.toFile().deleteRecursively()
        }

        val bilibiliDirectory = Files.createTempDirectory("kirindl-bilibili-no-retry")
        val bilibiliCalls = AtomicInteger()
        val bilibiliManager = DownloadManager(
            store = DesktopStore(bilibiliDirectory),
            engine = ScriptedRetryEngine(bilibiliCalls) {
                throw BilibiliRecoveryException(3, IllegalStateException("Got EOF from the server."))
            },
            processLogs = ProcessLogStore(bilibiliDirectory.resolve("logs")),
            retryDelayMillis = 1L,
            maxAutoRetries = 3,
        )
        try {
            val url = "https://www.bilibili.com/video/BV1Eepu6nEog"
            val id = bilibiliManager.enqueue(
                url,
                MediaMetadata(title = "Bilibili", originalUrl = url),
                MediaKind.VIDEO,
                null,
            )
            withTimeout(5_000) {
                bilibiliManager.items.first { items ->
                    items.any { it.id == id && it.status == DownloadStatus.FAILED }
                }
            }
            assertEquals(1, bilibiliCalls.get())
        } finally {
            bilibiliManager.close()
            bilibiliDirectory.toFile().deleteRecursively()
        }
    }

    private class ScriptedRetryEngine(
        private val calls: AtomicInteger,
        private val action: (Int) -> EngineDownloadResult,
    ) : DesktopMediaEngine {
        override fun checkYtDlp() = EngineStatus(true, version = "test", message = "ready")
        override fun checkFfmpeg() = EngineStatus(true, version = "test", message = "ready")
        override suspend fun inspect(url: String) = MediaMetadata(title = "test", originalUrl = url)

        override suspend fun download(
            item: com.kirin.desktop.data.DownloadItem,
            onProgress: (DownloadProgress) -> Unit,
        ): EngineDownloadResult = action(calls.incrementAndGet())
    }

}
