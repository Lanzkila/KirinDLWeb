package com.kirin.desktop.ui.page.tools.subtitles

import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.SubtitleLanguages
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.data.DesktopStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubtitleDownloaderState(
    val url: String = "",
    val available: SubtitleLanguages? = null,
    val selectedLanguage: String = "",
    val includeManual: Boolean = true,
    val includeAutomatic: Boolean = false,
    val outputFormat: String = "srt",
    val isBusy: Boolean = false,
    val progress: Float? = null,
    val status: String = "",
    val errorMessage: String? = null,
    val outputDirectory: String? = null,
    val outputLog: String = "",
)

class SubtitleDownloaderController(
    private val engine: YtDlpEngine = YtDlpEngine(DesktopStore()),
) : AutoCloseable {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var operation: Job? = null
    private val mutableState = MutableStateFlow(SubtitleDownloaderState())
    val state = mutableState.asStateFlow()

    fun setUrl(value: String) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(
                url = value,
                available = null,
                selectedLanguage = "",
                status = "",
                errorMessage = null,
                outputDirectory = null,
                outputLog = "",
            )
        }
    }

    fun setSelectedLanguage(value: String) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(selectedLanguage = value, errorMessage = null)
        }
    }

    fun setSources(manual: Boolean, automatic: Boolean) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(
                includeManual = manual,
                includeAutomatic = automatic,
                errorMessage = null,
            )
        }
    }

    fun setOutputFormat(value: String) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(outputFormat = value, errorMessage = null)
        }
    }

    fun fetchLanguages() {
        val url = state.value.url.trim()
        if (url.isBlank()) {
            setError("Enter a video URL first.")
            return
        }
        launchOperation("Inspecting available subtitle tracks...") {
            val available = engine.fetchSubtitleLanguages(url)
            mutableState.update { current ->
                val preferred = current.selectedLanguage.takeIf { it in available.all }
                    ?: available.all.firstOrNull().orEmpty()
                current.copy(
                    available = available,
                    selectedLanguage = preferred,
                    status = if (available.all.isEmpty()) {
                        "No subtitle tracks were listed. You can still enter a yt-dlp language pattern manually."
                    } else {
                        "Found ${available.manual.size} manual and ${available.automatic.size} automatic language tracks."
                    },
                    errorMessage = null,
                )
            }
        }
    }

    fun download() {
        val snapshot = state.value
        if (snapshot.url.isBlank()) {
            setError("Enter a video URL first.")
            return
        }
        if (!snapshot.includeManual && !snapshot.includeAutomatic) {
            setError("Choose manual/original subtitles, automatic subtitles, or both.")
            return
        }
        if (snapshot.selectedLanguage.isBlank()) {
            setError("Choose a language or enter a yt-dlp language pattern.")
            return
        }

        launchOperation("Downloading subtitles...") {
            val outputDirectory = engine.downloadSubtitlesOnly(
                url = snapshot.url.trim(),
                language = snapshot.selectedLanguage.trim(),
                includeManual = snapshot.includeManual,
                includeAutomatic = snapshot.includeAutomatic,
                outputFormat = snapshot.outputFormat,
                onProgress = ::updateProgress,
                onOutputLine = ::appendOutput,
            )
            mutableState.update {
                it.copy(
                    outputDirectory = outputDirectory,
                    status = "Subtitle download completed.",
                    progress = 1f,
                )
            }
            appendOutput("Saved subtitle files to: $outputDirectory")
        }
    }

    fun cancel() {
        synchronized(lock) { operation }?.cancel(CancellationException("Subtitle task canceled by the user."))
    }

    fun clearLog() {
        mutableState.update { it.copy(outputLog = "") }
    }

    private fun launchOperation(label: String, block: suspend () -> Unit) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                mutableState.update { it.copy(status = "Canceled", errorMessage = null) }
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        status = "Failed",
                        errorMessage = error.message ?: error::class.java.simpleName,
                    )
                }
            } finally {
                mutableState.update { it.copy(isBusy = false, progress = null) }
            }
        }
        synchronized(lock) {
            if (mutableState.value.isBusy) {
                job.cancel()
                return
            }
            operation = job
            mutableState.update {
                it.copy(
                    isBusy = true,
                    progress = null,
                    status = label,
                    errorMessage = null,
                    outputDirectory = null,
                    outputLog = "",
                )
            }
        }
        job.invokeOnCompletion {
            synchronized(lock) {
                if (operation === job) operation = null
            }
        }
        job.start()
    }

    private fun updateProgress(progress: DownloadProgress) {
        mutableState.update { current ->
            current.copy(
                progress = progress.percent.coerceIn(0f, 100f) / 100f,
                status = "Downloading subtitle files...",
            )
        }
    }

    private fun appendOutput(line: String) {
        val safeLine = line.replace(0.toChar(), ' ').take(MAX_LOG_LINE)
        if (safeLine.isBlank()) return
        mutableState.update { current ->
            val combined = current.outputLog + safeLine + "\n"
            current.copy(outputLog = if (combined.length > MAX_LOG_CHARS) {
                combined.takeLast(MAX_LOG_CHARS)
            } else {
                combined
            })
        }
    }

    private fun setError(message: String) {
        mutableState.update { it.copy(errorMessage = message, status = "Cannot start subtitle task.") }
    }

    override fun close() {
        synchronized(lock) {
            operation?.cancel()
            operation = null
        }
        scope.cancel()
    }

    private companion object {
        const val MAX_LOG_CHARS = 256 * 1024
        const val MAX_LOG_LINE = 2_000
    }
}
