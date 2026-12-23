package com.kirin.desktop.download

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.engine.DesktopMediaEngine
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.EngineDownloadResult
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.diagnostics.ProcessLogEntry
import com.kirin.desktop.diagnostics.ProcessLogStore
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DownloadManager(
    private val store: DesktopStore = DesktopStore(),
    private val engine: DesktopMediaEngine = YtDlpEngine(store),
    private val processLogs: ProcessLogStore = ProcessLogStore(),
) {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = AdjustableSemaphore(store.loadSettings().maxConcurrentDownloads.coerceIn(1, MAX_CONCURRENT_DOWNLOADS))
    private val jobs = ConcurrentHashMap<String, Job>()
    private val mutableItems = MutableStateFlow(store.loadHistory())

    val items: StateFlow<List<DownloadItem>> = mutableItems

    init {
        mutableItems.value
            .filter { it.error == INTERRUPTED_DOWNLOAD_ERROR }
            .forEach { item ->
                recordProcessEvent(
                    item = item,
                    event = "recovered",
                    status = DownloadStatus.FAILED.name.lowercase(),
                    detail = "Interrupted task marked as failed; retry is available.",
                )
            }
        store.saveHistory(mutableItems.value)
    }

    fun enqueue(url: String, info: MediaMetadata, kind: MediaKind, formatId: String?): String {
        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            url = url.trim(),
            title = info.title,
            uploader = info.uploader,
            kind = kind,
            formatId = formatId,
        )
        synchronized(lock) {
            val next = listOf(item) + mutableItems.value
            mutableItems.value = next
            store.saveHistory(next)
        }
        recordProcessEvent(item, "queued", DownloadStatus.QUEUED.name.lowercase())

        val job = scope.launch {
            var startedAtNanos = 0L
            try {
                slots.withPermit {
                    startedAtNanos = System.nanoTime()
                    recordProcessEvent(item, "started", DownloadStatus.DOWNLOADING.name.lowercase(), startedAtNanos)
                    updateItem(item.id, true) { it.copy(status = DownloadStatus.DOWNLOADING) }
                    val result = engine.download(item) { progress ->
                        applyProgress(item.id, progress)
                    }
                    recordProcessEvent(item, "completed", DownloadStatus.COMPLETED.name.lowercase(), startedAtNanos)
                    updateItem(item.id, true) {
                        it.copy(
                            status = DownloadStatus.COMPLETED,
                            progress = 100f,
                            outputFile = result.outputFile,
                            speed = null,
                            eta = null,
                            error = null,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                recordProcessEvent(item, "cancelled", DownloadStatus.CANCELED.name.lowercase(), startedAtNanos)
                updateItem(item.id, true) {
                    it.copy(
                        status = DownloadStatus.CANCELED,
                        speed = null,
                        eta = null,
                        error = "Download cancelled.",
                    )
                }
                throw cancelled
            } catch (error: Exception) {
                recordProcessEvent(
                    item,
                    "failed",
                    DownloadStatus.FAILED.name.lowercase(),
                    startedAtNanos,
                    error::class.simpleName ?: "Exception",
                )
                updateItem(item.id, true) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speed = null,
                        eta = null,
                        error = error.message?.take(1800) ?: "Unknown download error.",
                    )
                }
            }
        }
        jobs[item.id] = job
        job.invokeOnCompletion { jobs.remove(item.id, job) }
        return item.id
    }

    fun updateConcurrency(limit: Int) {
        if (limit !in 1..MAX_CONCURRENT_DOWNLOADS) return
        scope.launch { slots.updateLimit(limit) }
    }

    fun cancel(id: String) {
        val job = jobs[id]
        if (job != null) job.cancel()
        else updateItem(id, true) {
            it.copy(status = DownloadStatus.CANCELED, error = "Download cancelled.")
        }
    }

    fun retry(id: String): String? {
        val old = mutableItems.value.firstOrNull { it.id == id } ?: return null
        if (old.status != DownloadStatus.FAILED && old.status != DownloadStatus.CANCELED) return null
        val info = MediaMetadata(title = old.title, uploader = old.uploader, originalUrl = old.url)
        return enqueue(old.url, info, old.kind, old.formatId)
    }

    fun remove(id: String) {
        if (jobs.containsKey(id)) return
        synchronized(lock) {
            val next = mutableItems.value.filterNot { it.id == id }
            mutableItems.value = next
            store.saveHistory(next)
        }
    }

    fun clearFinished() {
        synchronized(lock) {
            val next = mutableItems.value.filter {
                it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
            }
            mutableItems.value = next
            store.saveHistory(next)
        }
    }

    fun close() {
        jobs.values.forEach { it.cancel() }
        scope.cancel()
    }

    private fun recordProcessEvent(
        item: DownloadItem,
        event: String,
        status: String,
        startedAtNanos: Long = 0L,
        detail: String? = null,
    ) {
        val durationMillis = if (startedAtNanos > 0L) {
            ((System.nanoTime() - startedAtNanos) / 1_000_000L).coerceAtLeast(0L)
        } else null
        processLogs.append(
            ProcessLogEntry(
                timestamp = System.currentTimeMillis(),
                component = "yt-dlp-download",
                taskId = item.id,
                event = event,
                status = status,
                durationMillis = durationMillis,
                detail = detail,
            ),
        )
    }

    private fun applyProgress(id: String, progress: DownloadProgress) {
        updateItem(id, false) {
            it.copy(
                progress = progress.percent,
                downloadedBytes = progress.downloadedBytes,
                totalBytes = progress.totalBytes,
                speed = progress.speed,
                eta = progress.eta,
            )
        }
    }

    private companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 8
        const val INTERRUPTED_DOWNLOAD_ERROR = "Download was interrupted when KirinDL was closed."
    }

    private inline fun updateItem(
        id: String,
        persist: Boolean,
        transform: (DownloadItem) -> DownloadItem,
    ) {
        synchronized(lock) {
            val previous = mutableItems.value
            val next = previous.map { if (it.id == id) transform(it) else it }
            if (next != previous) {
                mutableItems.value = next
                if (persist) store.saveHistory(next)
            }
        }
    }
}
