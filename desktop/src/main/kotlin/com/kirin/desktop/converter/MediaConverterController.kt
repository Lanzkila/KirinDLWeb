package com.kirin.desktop.converter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.engine.YtDlpEngine
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext

data class MediaConversionFailure(
    val sourceName: String,
    val reason: String,
)

class MediaConverterController {
    private val preferences = ConverterPreferences()
    private val engine = MediaConverterEngine()
    private val ffmpegEngine = YtDlpEngine(DesktopStore())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private var conversionJob: Job? = null
    private var loadedProfile = preferences.load()

    var inputFiles by mutableStateOf<List<Path>>(emptyList())
        private set
    var outputDirectory by mutableStateOf(
        loadedProfile.outputDirectory.ifBlank {
            MediaConverterEngine.defaultOutputDirectory().toString()
        },
    )
        private set
    var settings by mutableStateOf(loadedProfile.settings)
        private set
    var selectedPreset by mutableStateOf(loadedProfile.preset)
        private set
    var isRunning by mutableStateOf(false)
        private set
    var currentFile by mutableStateOf<String?>(null)
        private set
    var currentFileIndex by mutableStateOf(0)
        private set
    var progress by mutableStateOf<MediaConversionProgress?>(null)
        private set
    var completed by mutableStateOf<List<MediaConversionResult>>(emptyList())
        private set
    var failed by mutableStateOf<List<MediaConversionFailure>>(emptyList())
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set
    var ffmpegMessage by mutableStateOf("Checking FFmpeg...")
        private set

    init {
        refreshFfmpegStatus()
    }

    fun addFiles(paths: List<Path>) {
        if (isRunning) return
        val valid = paths.map { it.toAbsolutePath().normalize() }
            .filter { Files.isRegularFile(it) && Files.isReadable(it) }
        inputFiles = (inputFiles + valid).distinct()
        errorMessage = null
        statusMessage = if (valid.size != paths.size) {
            "Some files were skipped because they are not readable."
        } else null
    }

    fun removeFile(path: Path) {
        if (!isRunning) inputFiles = inputFiles.filterNot { it == path }
    }

    fun clearFiles() {
        if (isRunning) return
        inputFiles = emptyList()
        completed = emptyList()
        failed = emptyList()
    }

    fun updateOutputDirectory(path: String) {
        if (!isRunning) outputDirectory = path
    }

    fun setPreset(preset: MediaConverterPreset) {
        if (isRunning) return
        selectedPreset = preset
        settings = preset.applyTo(settings)
        errorMessage = null
    }

    fun updateSettings(transform: (MediaConverterSettings) -> MediaConverterSettings) {
        if (isRunning) return
        settings = transform(settings)
        errorMessage = null
    }

    fun saveSettings() {
        runCatching {
            preferences.save(
                MediaConverterProfile(
                    outputDirectory = outputDirectory,
                    settings = settings,
                    preset = selectedPreset,
                ),
            )
        }.onSuccess {
            statusMessage = "Converter settings saved."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = "Could not save converter settings: " + error.message
        }
    }

    fun refreshFfmpegStatus() {
        scope.launch {
            val status = withContext(Dispatchers.IO) { ffmpegEngine.checkFfmpeg() }
            ffmpegMessage = status.message
        }
    }

    fun startConversion() {
        if (isRunning || inputFiles.isEmpty()) return
        val files = inputFiles.toList()
        val config = settings
        val output = runCatching {
            Path.of(outputDirectory.trim()).toAbsolutePath().normalize()
        }.getOrElse {
            errorMessage = "Output folder path is invalid."
            return
        }

        isRunning = true
        currentFileIndex = 0
        completed = emptyList()
        failed = emptyList()
        progress = null
        errorMessage = null
        statusMessage = null

        conversionJob = scope.launch {
            try {
                files.forEachIndexed { index, input ->
                    currentFileIndex = index + 1
                    currentFile = input.fileName.toString()
                    progress = MediaConversionProgress("Preparing", 0f, currentFile.orEmpty())
                    try {
                        val result = engine.convert(
                            input = input,
                            settings = config,
                            outputDirectory = output,
                        ) { update ->
                            scope.launch { progress = update }
                        }
                        completed = completed + result
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failed = failed + MediaConversionFailure(
                            sourceName = input.fileName.toString(),
                            reason = error.message ?: "Conversion failed.",
                        )
                    }
                }
                statusMessage = "Finished: " + completed.size + " converted, " +
                    failed.size + " failed."
            } catch (cancelled: CancellationException) {
                statusMessage = "Conversion cancelled."
                throw cancelled
            } finally {
                currentFile = null
                progress = null
                isRunning = false
                conversionJob = null
            }
        }
    }

    fun cancel() {
        conversionJob?.cancel()
    }

    fun close() {
        conversionJob?.cancel()
        scope.cancel()
    }
}
