package com.kirin.desktop.ui.page.tools.mangaconverter

import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MangaConverterController(
    private val engine: MangaConverterEngine = MangaConverterEngine(),
) : AutoCloseable {
    data class UiState(
        val inputs: List<MangaInput> = emptyList(),
        val settings: MangaConverterSettings = MangaConverterSettings(),
        val outputDirectory: Path = MangaConverterEngine.defaultOutputDirectory(),
        val isRunning: Boolean = false,
        val progress: Float? = null,
        val stage: String = "Idle",
        val currentItem: String = "",
        val completed: List<MangaConversionResult> = emptyList(),
        val failures: List<MangaConversionFailure> = emptyList(),
        val errorMessage: String? = null,
    )

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(UiState())
    val state = mutableState.asStateFlow()
    private var conversionJob: Job? = null

    fun addFiles(paths: List<Path>) {
        if (state.value.isRunning || paths.isEmpty()) return
        val supported = paths
            .map { it.toAbsolutePath().normalize() }
            .filter { path ->
                Files.isRegularFile(path) &&
                    Files.isReadable(path) &&
                    path.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in setOf("zip", "cbz")
            }
            .distinct()
        mutableState.update { current ->
            if (current.isRunning) return@update current
            val merged = (current.inputs + supported.map { path ->
                MangaInput(path, runCatching { Files.size(path) }.getOrNull())
            }).distinctBy { it.path.toString().lowercase(Locale.ROOT) }
            current.copy(
                inputs = merged,
                errorMessage = if (supported.isEmpty()) "Select readable .zip or .cbz files." else null,
            )
        }
    }

    fun removeInput(path: Path) {
        mutableState.update { current ->
            if (current.isRunning) current else current.copy(inputs = current.inputs.filterNot { it.path == path })
        }
    }

    fun clearInputs() {
        mutableState.update { current ->
            if (current.isRunning) current
            else current.copy(inputs = emptyList(), completed = emptyList(), failures = emptyList(), errorMessage = null)
        }
    }

    fun updateSettings(transform: (MangaConverterSettings) -> MangaConverterSettings) {
        mutableState.update { current ->
            if (current.isRunning) current else current.copy(settings = transform(current.settings), errorMessage = null)
        }
    }

    fun setOutputDirectory(directory: Path) {
        mutableState.update { current ->
            if (current.isRunning) current else current.copy(outputDirectory = directory.toAbsolutePath().normalize())
        }
    }

    fun convertAll() {
        synchronized(lock) {
            val snapshot = mutableState.value
            if (snapshot.isRunning || snapshot.inputs.isEmpty()) return
            mutableState.update {
                it.copy(
                    isRunning = true,
                    progress = 0f,
                    stage = "Preparing",
                    currentItem = "",
                    completed = emptyList(),
                    failures = emptyList(),
                    errorMessage = null,
                )
            }
            conversionJob = scope.launch { runConversions(snapshot) }
        }
    }

    private suspend fun runConversions(snapshot: UiState) {
        val completed = mutableListOf<MangaConversionResult>()
        val failures = mutableListOf<MangaConversionFailure>()
        snapshot.inputs.forEachIndexed { index, input ->
            try {
                val result = engine.convert(
                    input = input.path,
                    settings = snapshot.settings,
                    outputDirectory = snapshot.outputDirectory,
                ) { progress ->
                    val overall = (index.toFloat() + progress.fraction) / snapshot.inputs.size.toFloat()
                    mutableState.update {
                        it.copy(
                            progress = overall.coerceIn(0f, 1f),
                            stage = progress.stage,
                            currentItem = progress.current.ifBlank { input.name },
                            completed = completed.toList(),
                            failures = failures.toList(),
                        )
                    }
                }
                completed += result
                mutableState.update {
                    it.copy(
                        completed = completed.toList(),
                        progress = (index + 1).toFloat() / snapshot.inputs.size.toFloat(),
                        currentItem = result.outputPath,
                    )
                }
            } catch (cancelled: CancellationException) {
                mutableState.update {
                    it.copy(isRunning = false, progress = null, stage = "Cancelled", completed = completed.toList(), failures = failures.toList())
                }
                return
            } catch (error: Exception) {
                failures += MangaConversionFailure(input.name, error.message ?: error::class.java.simpleName)
                mutableState.update { it.copy(failures = failures.toList()) }
            }
        }

        mutableState.update {
            it.copy(
                isRunning = false,
                progress = 1f,
                stage = if (failures.isEmpty()) "Done" else "Completed with errors",
                currentItem = "${completed.size} converted · ${failures.size} failed",
                completed = completed.toList(),
                failures = failures.toList(),
            )
        }
        synchronized(lock) { conversionJob = null }
    }

    fun cancel() {
        val running = synchronized(lock) {
            conversionJob.also { conversionJob = null }
        }
        running?.cancel()
        mutableState.update {
            if (it.isRunning) it.copy(isRunning = false, progress = null, stage = "Cancelled") else it
        }
    }

    override fun close() {
        synchronized(lock) {
            conversionJob?.cancel()
            conversionJob = null
        }
        scope.cancel()
    }
}
