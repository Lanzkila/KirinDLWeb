package com.kirin.desktop.download

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.engine.DesktopMediaEngine
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.EngineDownloadResult
import com.kirin.desktop.engine.EngineStatus
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DownloadManagerTest {
    @Test
    fun enqueueRunsTaskAndStoresCompletedHistory() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-queue")
        val manager = DownloadManager(
            store = DesktopStore(directory),
            engine = FakeDesktopEngine(),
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
        } finally {
            manager.close()
            directory.toFile().deleteRecursively()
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
}
