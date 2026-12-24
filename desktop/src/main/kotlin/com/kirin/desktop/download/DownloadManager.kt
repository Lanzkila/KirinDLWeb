package com.kirin.desktop.download

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.data.DownloadProfilePreset
import com.kirin.desktop.engine.BilibiliRecoveryException
import com.kirin.desktop.engine.DesktopMediaEngine
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.EngineDownloadResult
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.diagnostics.ProcessLogEntry
import com.kirin.desktop.diagnostics.ProcessLogStore
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DownloadManager(
    private val store: DesktopStore = DesktopStore(),
    private val engine: DesktopMediaEngine = YtDlpEngine(store),
    private val processLogs: ProcessLogStore = ProcessLogStore(),
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val maxAutoRetries: Int = MAX_AUTO_RETRIES,
) {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = AdjustableSemaphore(
        store.loadSettings().maxConcurrentDownloads.coerceIn(1, MAX_CONCURRENT_DOWNLOADS),
    )
    private val jobs = ConcurrentHashMap<String, Job>()
    private val pauseRequests = ConcurrentHashMap.newKeySet<String>()
    private val mutableItems = MutableStateFlow(store.loadHistory())

    val items: StateFlow<List<DownloadItem>> = mutableItems

    init {
        require(retryDelayMillis in 0L..MAX_RETRY_DELAY_MILLIS) {
            "Retry delay must be between 0 and $MAX_RETRY_DELAY_MILLIS milliseconds."
        }
        require(maxAutoRetries in 0..MAX_AUTO_RETRIES) {
            "Automatic retry count must be between 0 and $MAX_AUTO_RETRIES."
        }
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

    fun enqueue(
        url: String,
        info: MediaMetadata,
        kind: MediaKind,
        formatId: String?,
        profileId: String? = null,
        profilePresetOverride: DownloadProfilePreset? = null,
        sectionStartSeconds: Double? = null,
        sectionEndSeconds: Double? = null,
        subtitleLanguagesOverride: String? = null,
        manualSubtitlesOverride: Boolean? = null,
        automaticSubtitlesOverride: Boolean? = null,
        includeAudioOverride: Boolean? = null,
        splitByChapterOverride: Boolean? = null,
        customVideoTitleOverride: String? = null,
    ): String {
        require((sectionStartSeconds == null) == (sectionEndSeconds == null)) {
            "Both clip start and end times must be provided."
        }
        if (sectionStartSeconds != null && sectionEndSeconds != null) {
            require(kind == MediaKind.VIDEO) { "Only video downloads can be clipped." }
            require(
                sectionStartSeconds.isFinite() &&
                    sectionEndSeconds.isFinite() &&
                    sectionStartSeconds >= 0.0 &&
                    sectionEndSeconds > sectionStartSeconds,
            ) {
                "Clip end time must be greater than a valid clip start time."
            }
            info.durationSeconds?.takeIf { it.isFinite() && it > 0.0 }?.let { duration ->
                require(sectionEndSeconds <= duration) {
                    "Clip end time cannot exceed the video duration."
                }
            }
        }
        subtitleLanguagesOverride?.let { pattern ->
            require(pattern.isNotBlank() && pattern.length <= 200) {
                "Subtitle language selection must contain 1–200 characters."
            }
            require(pattern.none { it.isISOControl() }) {
                "Subtitle language selection contains unsupported control characters."
            }
        }
        customVideoTitleOverride?.let { title ->
            require(title.length <= 180 && title.none { it.isISOControl() }) {
                "Custom output title must be 180 characters or fewer and contain no control characters."
            }
        }
        if (kind != MediaKind.VIDEO) {
            require(includeAudioOverride == null) { "Include Audio is only available for video downloads." }
            require(splitByChapterOverride != true) { "Chapter splitting is only available for video downloads." }
            require(customVideoTitleOverride.isNullOrBlank()) { "Custom video titles are only available for video downloads." }
        }
        if (includeAudioOverride == false) {
            require(formatId?.contains('+') != true) {
                "A video-only download cannot use a multi-stream format selector."
            }
        }
        val settings = store.loadSettings()
        val selectedProfile = profilePresetOverride?.takeIf {
            it.kind == kind && it.id == profileId
        } ?: DownloadProfiles.resolve(
            profileId ?: settings.selectedDownloadProfileId,
            kind,
            settings.customDownloadProfiles,
        )
        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            url = url.trim(),
            title = info.title,
            uploader = info.uploader,
            kind = kind,
            formatId = formatId,
            sectionStartSeconds = sectionStartSeconds,
            sectionEndSeconds = sectionEndSeconds,
            subtitleLanguagesOverride = subtitleLanguagesOverride,
            manualSubtitlesOverride = manualSubtitlesOverride,
            automaticSubtitlesOverride = automaticSubtitlesOverride,
            includeAudioOverride = includeAudioOverride,
            splitByChapterOverride = splitByChapterOverride,
            customVideoTitleOverride = customVideoTitleOverride,
            profileId = selectedProfile.id,
            profilePreset = selectedProfile,
        )
        synchronized(lock) {
            val next = listOf(item) + mutableItems.value
            mutableItems.value = next
            store.saveHistory(next)
        }
        recordProcessEvent(item, "queued", DownloadStatus.QUEUED.name.lowercase())
        launchTask(item)
        return item.id
    }

    fun updateConcurrency(limit: Int) {
        if (limit !in 1..MAX_CONCURRENT_DOWNLOADS) return
        scope.launch { slots.updateLimit(limit) }
    }

    fun pause(id: String) {
        var jobToPause: Job? = null
        synchronized(lock) {
            val current = mutableItems.value.firstOrNull { it.id == id } ?: return
            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.DOWNLOADING) return
            if (!pauseRequests.add(id)) return

            jobToPause = jobs[id]
            if (jobToPause == null) {
                pauseRequests.remove(id)
                finishTaskStoppedLocked(current, 0L, paused = true)
            }
        }
        jobToPause?.cancel()
    }

    fun resume(id: String): Boolean {
        synchronized(lock) {
            val current = mutableItems.value.firstOrNull { it.id == id } ?: return false
            if (current.status != DownloadStatus.PAUSED) return false

            val resumed = current.copy(
                status = DownloadStatus.QUEUED,
                speed = null,
                eta = null,
                error = null,
            )
            recordProcessEvent(
                current,
                "resumed",
                DownloadStatus.QUEUED.name.lowercase(),
            )
            updateItem(id, true) { resumed }
            launchTask(resumed)
        }
        return true
    }

    fun cancel(id: String) {
        var jobToCancel: Job? = null
        synchronized(lock) {
            val current = mutableItems.value.firstOrNull { it.id == id } ?: return
            if (current.status !in setOf(
                    DownloadStatus.QUEUED,
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.PAUSED,
                )
            ) return

            pauseRequests.remove(id)
            val activeJob = jobs[id]
            if (current.status == DownloadStatus.PAUSED || activeJob == null) {
                recordProcessEvent(
                    current,
                    "cancelled",
                    DownloadStatus.CANCELED.name.lowercase(),
                )
                updateItem(id, true) {
                    it.copy(
                        status = DownloadStatus.CANCELED,
                        speed = null,
                        eta = null,
                        error = "Download cancelled.",
                    )
                }
            } else {
                jobToCancel = activeJob
            }
        }
        jobToCancel?.cancel()
    }

    fun retry(id: String): String? {
        val old = mutableItems.value.firstOrNull { it.id == id } ?: return null
        if (old.status != DownloadStatus.FAILED && old.status != DownloadStatus.CANCELED) return null
        val info = MediaMetadata(title = old.title, uploader = old.uploader, originalUrl = old.url)
        return enqueue(
            url = old.url,
            info = info,
            kind = old.kind,
            formatId = old.formatId,
            profileId = old.profileId,
            profilePresetOverride = old.profilePreset,
            sectionStartSeconds = old.sectionStartSeconds,
            sectionEndSeconds = old.sectionEndSeconds,
            subtitleLanguagesOverride = old.subtitleLanguagesOverride,
            manualSubtitlesOverride = old.manualSubtitlesOverride,
            automaticSubtitlesOverride = old.automaticSubtitlesOverride,
            includeAudioOverride = old.includeAudioOverride,
            splitByChapterOverride = old.splitByChapterOverride,
            customVideoTitleOverride = old.customVideoTitleOverride,
        )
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
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PAUSED
            }
            mutableItems.value = next
            store.saveHistory(next)
        }
    }

    fun clearCompleted() {
        synchronized(lock) {
            val previous = mutableItems.value
            val next = previous.filterNot { it.status == DownloadStatus.COMPLETED }
            if (next != previous) {
                mutableItems.value = next
                store.saveHistory(next)
            }
        }
    }

    fun close() {
        jobs.values.forEach { it.cancel() }
        scope.cancel()
    }

    private fun launchTask(item: DownloadItem) {
        var startedAtNanos = 0L
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                slots.withPermit {
                    synchronized(lock) {
                        if (pauseRequests.contains(item.id)) {
                            throw CancellationException("Download pause requested.")
                        }
                        startedAtNanos = System.nanoTime()
                        recordProcessEvent(
                            item,
                            "started",
                            DownloadStatus.DOWNLOADING.name.lowercase(),
                            startedAtNanos,
                        )
                        updateItem(item.id, true) {
                            it.copy(
                                status = DownloadStatus.DOWNLOADING,
                                error = null,
                            )
                        }
                    }

                    val result = downloadWithNetworkRetry(item, startedAtNanos)

                    synchronized(lock) {
                        if (pauseRequests.contains(item.id)) {
                            throw CancellationException("Download pause requested.")
                        }
                        recordProcessEvent(
                            item,
                            "completed",
                            DownloadStatus.COMPLETED.name.lowercase(),
                            startedAtNanos,
                        )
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
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                synchronized(lock) {
                    if (pauseRequests.remove(item.id)) {
                        finishTaskStoppedLocked(item, startedAtNanos, paused = true)
                    } else {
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
            }
        }

        synchronized(lock) {
            jobs[item.id] = job
        }
        job.invokeOnCompletion { cause ->
            synchronized(lock) {
                jobs.remove(item.id, job)
                if (cause is CancellationException) {
                    val wasPauseRequested = pauseRequests.remove(item.id)
                    val current = mutableItems.value.firstOrNull { it.id == item.id }
                    if (current != null) {
                        finishTaskStoppedLocked(current, startedAtNanos, paused = wasPauseRequested)
                    }
                }
            }
        }
        job.start()
    }

    private suspend fun downloadWithNetworkRetry(
        item: DownloadItem,
        startedAtNanos: Long,
    ): EngineDownloadResult {
        for (attempt in 0..maxAutoRetries) {
            try {
                return engine.download(item) { progress ->
                    applyProgress(item.id, progress)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (attempt >= maxAutoRetries || !isRetryableNetworkFailure(error)) {
                    throw error
                }
                val nextAttempt = attempt + 1
                recordProcessEvent(
                    item = item,
                    event = "retrying",
                    status = DownloadStatus.DOWNLOADING.name.lowercase(),
                    startedAtNanos = startedAtNanos,
                    detail = "Transient network failure. Retry $nextAttempt/$maxAutoRetries: " +
                        (error.message ?: error::class.simpleName.orEmpty()).take(300),
                )
                delay(retryDelayMillis)
            }
        }
        throw IllegalStateException("Download retry loop ended without a result.")
    }

    private fun isRetryableNetworkFailure(error: Exception): Boolean {
        if (error is BilibiliRecoveryException || error is CancellationException || error is InterruptedException) return false
        val message = error.message.orEmpty().lowercase(Locale.ROOT)
        if (NON_RETRYABLE_ERROR_KEYWORDS.any(message::contains)) return false
        return NETWORK_ERROR_KEYWORDS.any(message::contains)
    }

    private fun finishTaskStoppedLocked(
        item: DownloadItem,
        startedAtNanos: Long,
        paused: Boolean,
    ) {
        val current = mutableItems.value.firstOrNull { it.id == item.id } ?: return
        if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.DOWNLOADING) return

        val status = if (paused) DownloadStatus.PAUSED else DownloadStatus.CANCELED
        val event = if (paused) "paused" else "cancelled"
        recordProcessEvent(
            current,
            event,
            status.name.lowercase(),
            startedAtNanos,
        )
        updateItem(item.id, true) {
            it.copy(
                status = status,
                speed = null,
                eta = null,
                error = if (paused) null else "Download cancelled.",
            )
        }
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
        const val DEFAULT_RETRY_DELAY_MILLIS = 5_000L
        const val MAX_RETRY_DELAY_MILLIS = 60_000L
        const val MAX_AUTO_RETRIES = 3
        const val INTERRUPTED_DOWNLOAD_ERROR = "Download was interrupted when KirinDL was closed."
        val NETWORK_ERROR_KEYWORDS = listOf(
            "unable to connect", "connection reset", "timed out", "connect timed out",
            "http error 5", "network is unreachable", "nodename nor servname",
            "failed to establish", "remotedisconnected", "sslerror",
            "remote end closed connection", "got eof from the server",
            "incompleteread", "more expected",
        )
        val NON_RETRYABLE_ERROR_KEYWORDS = listOf(
            "no space left", "permission denied", "http error 429", "http error 451",
            "requested format is not available", "postprocessing:",
        )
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
