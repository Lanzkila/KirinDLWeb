package com.kirin.desktop.gallery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

class GalleryDlController {
    private val preferencesStore = GalleryDlPreferences()
    private val configStore = GalleryDlConfigStore()
    private val engine = GalleryDlEngine()
    private val pythonRuntime = GalleryDlPythonRuntime(preferencesStore)
    private val runner = GalleryDlRunner(
        engine = engine,
        configStore = configStore,
        preferences = preferencesStore,
        pythonRuntime = pythonRuntime,
    )
    private val historyStore = GalleryDlHistoryStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private var actionJob: Job? = null

    var preferences by mutableStateOf(preferencesStore.load())
        private set
    var configText by mutableStateOf(runCatching { configStore.snapshot().configText }.getOrDefault(""))
        private set
    var history by mutableStateOf(historyStore.load())
        private set
    var urlInput by mutableStateOf("")
    var outputDirectory by mutableStateOf(
        preferences.outputDirectory.ifBlank { runner.defaultOutputDirectory().toString() },
    )
        private set
    var extractorInfo by mutableStateOf<GalleryExtractorInfo?>(null)
        private set
    var diagnostics by mutableStateOf<GalleryRuntimeDiagnostics?>(null)
        private set
    var engineVersion by mutableStateOf(engine.installedVersion().orEmpty())
        private set
    var engineSource by mutableStateOf(engine.installedSource().orEmpty())
        private set
    var pythonStatus by mutableStateOf<GalleryPythonRuntimeStatus?>(null)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var isDownloading by mutableStateOf(false)
        private set
    var showDownloadConfirmation by mutableStateOf(false)
        private set
    var progress by mutableStateOf<GalleryDownloadProgress?>(null)
        private set
    var lastResult by mutableStateOf<GalleryDlDownloadResult?>(null)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    init {
        refreshStatus()
    }

    fun updateUrl(value: String) {
        urlInput = value
        extractorInfo = null
        lastResult = null
        errorMessage = null
    }

    fun updateConfigText(value: String) {
        configText = value
    }

    fun updatePythonExecutable(value: String) {
        updatePreferences { it.copy(pythonExecutable = value) }
        pythonStatus = null
        diagnostics = null
    }

    fun updateOutputDirectory(value: String) {
        outputDirectory = value
        updatePreferences { it.copy(outputDirectory = value) }
    }

    fun updatePreferences(transform: (GalleryDlPreferencesData) -> GalleryDlPreferencesData) {
        preferences = transform(preferences)
    }

    fun setGalleryThemeStyle(style: GalleryDlThemeStyle) {
        updatePreferences { it.copy(themeStyleId = style.id) }
        savePreferences()
    }

    fun setGalleryCustomAccentColor(value: String) {
        if (!GalleryDlThemeStyle.isValidHexColor(value)) {
            errorMessage = "Use a valid #RRGGBB or #AARRGGBB color value."
            return
        }
        updatePreferences {
            it.copy(
                themeStyleId = GalleryDlThemeStyle.CUSTOM.id,
                customAccentColorHex = GalleryDlThemeStyle.normalizeCustomAccent(value),
            )
        }
        savePreferences()
    }

    fun setExportFilter(value: GalleryExportFilter) {
        updatePreferences { it.copy(exportFilter = value.id) }
    }

    fun savePreferences() {
        runCatching {
            val updated = preferences.copy(outputDirectory = outputDirectory)
            preferencesStore.save(updated)
            preferences = updated.copy(exportFilter = updated.exportFilter.coerceIn(0, 3))
        }.onSuccess {
            statusMessage = "Gallery-DL preferences saved."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = "Could not save Gallery-DL preferences: " + error.message
        }
    }

    fun refreshStatus() {
        if (isBusy) return
        isBusy = true
        scope.launch {
            try {
                engineVersion = engine.installedVersion().orEmpty()
                engineSource = engine.installedSource().orEmpty()
                pythonStatus = withContext(Dispatchers.IO) { pythonRuntime.check() }
            } catch (error: Exception) {
                errorMessage = error.message ?: "Could not read Gallery-DL status."
            } finally {
                isBusy = false
            }
        }
    }

    fun setupPython() {
        runSingleAction("Setting up private Python runtime") {
            pythonStatus = withContext(Dispatchers.IO) { pythonRuntime.setup() }
            statusMessage = pythonStatus?.message
        }
    }

    fun installOrUpdateEngine() {
        runSingleAction("Updating Gallery-DL engine") {
            val runtimeStatus = withContext(Dispatchers.IO) { pythonRuntime.check() }
            if (!runtimeStatus.ready) throw IllegalStateException(runtimeStatus.message)
            val installed = runner.installOrUpdateEngine { stage ->
                scope.launch { statusMessage = stage }
            }
            engineVersion = installed.version
            engineSource = "codeberg:" + installed.commit
            statusMessage = "Gallery-DL " + installed.version + " installed."
            diagnostics = runner.runtimeDiagnostics()
        }
    }

    fun runDiagnostics() {
        runSingleAction("Checking Gallery-DL runtime") {
            diagnostics = runner.runtimeDiagnostics()
            statusMessage = "Gallery-DL runtime diagnostics completed."
        }
    }

    fun inspectUrl() {
        val value = urlInput.trim()
        if (value.isBlank()) {
            errorMessage = "Enter a Gallery-DL URL first."
            return
        }
        runSingleAction("Inspecting URL") {
            val info = runner.inspectUrl(value)
            extractorInfo = info
            if (info.supported) {
                statusMessage = if (info.preflightError.isBlank()) {
                    "Extractor found: " + info.label
                } else info.preflightError
            } else {
                errorMessage = info.preflightError.ifBlank {
                    "No Gallery-DL extractor matched this URL."
                }
            }
        }
    }

    fun requestDownload() {
        if (isBusy) return
        if (urlInput.isBlank()) {
            errorMessage = "Enter a Gallery-DL URL first."
            return
        }
        if (preferences.confirmBeforeDownload) {
            showDownloadConfirmation = true
        } else {
            startDownload()
        }
    }

    fun dismissDownloadConfirmation() {
        showDownloadConfirmation = false
    }

    fun confirmDownload() {
        showDownloadConfirmation = false
        startDownload()
    }

    fun cancelCurrentAction() {
        actionJob?.cancel()
    }

    fun saveConfig() {
        runCatching { configStore.saveConfig(configText) }
            .onSuccess {
                statusMessage = "Gallery-DL config saved."
                errorMessage = null
            }.onFailure { error ->
                errorMessage = error.message ?: "Could not save Gallery-DL config."
            }
    }

    fun resetConfig() {
        runCatching {
            configStore.resetConfig()
            configText = configStore.snapshot().configText
            statusMessage = "Gallery-DL config reset."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not reset Gallery-DL config."
        }
    }

    fun importConfig(source: Path) {
        runCatching {
            configStore.saveConfig(Files.readString(source))
            configText = configStore.snapshot().configText
            statusMessage = "Gallery-DL config imported."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not import Gallery-DL config."
        }
    }

    fun exportConfig(destination: Path) {
        runCatching {
            configStore.saveConfig(configText)
            Files.writeString(destination, configStore.snapshot().configText)
            statusMessage = "Gallery-DL config exported."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not export Gallery-DL config."
        }
    }

    fun importCookies(source: Path) {
        runCatching {
            val size = configStore.importCookies(source)
            statusMessage = "Cookies imported (" + size + " bytes)."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not import cookies."
        }
    }

    fun clearCookies() {
        runCatching {
            configStore.clearCookies()
            statusMessage = "Imported cookies cleared."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not clear cookies."
        }
    }

    fun clearCache() {
        runCatching {
            configStore.clearCache()
            statusMessage = "Gallery-DL cache cleared."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not clear Gallery-DL cache."
        }
    }

    fun clearHistory() {
        runCatching {
            historyStore.clear()
            history = emptyList()
            statusMessage = "Gallery-DL history cleared."
        }.onFailure { error ->
            errorMessage = error.message ?: "Could not clear Gallery-DL history."
        }
    }

    fun close() {
        actionJob?.cancel()
        scope.cancel()
    }

    private fun startDownload() {
        val url = urlInput.trim()
        if (isBusy || url.isBlank()) return
        isDownloading = true
        progress = GalleryDownloadProgress(0, extractorInfo?.estimatedItemCount, "Preparing")
        lastResult = null
        errorMessage = null
        statusMessage = null
        runSingleAction("Downloading gallery") {
            try {
                val result = runner.download(
                    url = url,
                    estimatedTotal = extractorInfo?.estimatedItemCount,
                ) { update ->
                    scope.launch { progress = update }
                }
                lastResult = result
                historyStore.add(
                    GalleryDlHistoryRecord(
                        id = UUID.randomUUID().toString(),
                        url = url,
                        extractorLabel = result.extractorLabel,
                        destinationDirectory = result.destinationDirectory.toString(),
                        savedFiles = result.savedFiles.map(Path::toString),
                        completedAt = System.currentTimeMillis(),
                        success = true,
                    ),
                )
                history = historyStore.load()
                statusMessage = "Saved " + result.savedCount + " file(s) to " +
                    result.destinationDirectory
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                historyStore.add(
                    GalleryDlHistoryRecord(
                        id = UUID.randomUUID().toString(),
                        url = url,
                        extractorLabel = extractorInfo?.label.orEmpty(),
                        destinationDirectory = "",
                        savedFiles = emptyList(),
                        completedAt = System.currentTimeMillis(),
                        success = false,
                        error = error.message ?: "Gallery-DL download failed.",
                    ),
                )
                history = historyStore.load()
                throw error
            } finally {
                isDownloading = false
                progress = null
            }
        }
    }

    private fun runSingleAction(label: String, action: suspend () -> Unit) {
        if (isBusy) return
        isBusy = true
        statusMessage = label
        errorMessage = null
        actionJob = scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                statusMessage = "Action cancelled."
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Gallery-DL action failed."
            } finally {
                isBusy = false
                isDownloading = false
                actionJob = null
            }
        }
    }
}
