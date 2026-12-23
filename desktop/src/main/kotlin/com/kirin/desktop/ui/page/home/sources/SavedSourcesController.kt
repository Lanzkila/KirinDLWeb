package com.kirin.desktop.sources

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

class SavedSourcesController(
    private val store: SavedSourcesStore = SavedSourcesStore(),
    private val engine: SavedSourcesEngine = SavedSourcesEngine(store = store),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private var browseJob: Job? = null
    private var requestSerial = 0

    var sources by mutableStateOf(emptyList<SavedSource>())
        private set
    var selectedSourceId by mutableStateOf<String?>(null)
        private set
    var browseResult by mutableStateOf<SavedSourceBrowseResult?>(null)
        private set
    var addUrl by mutableStateOf("")
        private set
    var nickname by mutableStateOf("")
        private set
    var selectedEngine by mutableStateOf(SavedSourceEngine.AUTO)
        private set
    var filterText by mutableStateOf("")
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    val selectedSource: SavedSource?
        get() = sources.firstOrNull { it.id == selectedSourceId }
    val lastOpenedSource: SavedSource?
        get() = store.loadLastOpenedSource()
    val filteredSources: List<SavedSource>
        get() {
            val q = filterText.trim()
            return if (q.isBlank()) sources else sources.filter {
                it.displayTitle.contains(q, true) ||
                    it.url.contains(q, true) ||
                    it.kind.label.contains(q, true)
            }
        }

    init {
        scope.launch {
            try {
                sources = withContext(Dispatchers.IO) {
                    store.cleanupCache()
                    store.loadSources()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not load Global Feed sources.")
            }
        }
    }

    fun updateAddUrl(value: String) { addUrl = value.take(2048); clearMessages() }
    fun updateNickname(value: String) { nickname = value.take(300) }
    fun updateEngine(value: SavedSourceEngine) { selectedEngine = value }
    fun updateFilter(value: String) { filterText = value.take(300) }

    fun addSource() {
        val url = addUrl.trim()
        val kind = engine.classifySourceUrl(url)
        if (kind == null) {
            reportError(engine.validationMessage(url))
            return
        }
        val preferredEngine = if (SavedSourcesEngine.isHentaiMangaCollectionKind(kind)) {
            SavedSourceEngine.GALLERY_DL
        } else selectedEngine
        scope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    val duplicate = store.findDuplicate(url)
                    if (duplicate != null) {
                        if (nickname.isNotBlank()) store.renameSource(duplicate.id, nickname)
                        store.loadSources().first { it.id == duplicate.id }
                    } else {
                        store.addSource(url, kind, nickname, preferredEngine)
                    }
                }
                sources = withContext(Dispatchers.IO) { store.loadSources() }
                addUrl = ""
                nickname = ""
                selectedEngine = SavedSourceEngine.AUTO
                reportStatus("Source added to Global Feed.")
                openSource(added)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not add this source.")
            }
        }
    }

    fun openSource(source: SavedSource) {
        requestSerial += 1
        val request = requestSerial
        browseJob?.cancel()
        selectedSourceId = source.id
        browseResult = null
        isLoading = true
        clearMessages()
        browseJob = scope.launch {
            try {
                val current = withContext(Dispatchers.IO) {
                    store.setLastOpenedSource(source.id)
                    store.loadSources().firstOrNull { it.id == source.id }
                } ?: throw IllegalStateException("Saved source no longer exists.")
                val result = engine.browse(current)
                if (request != requestSerial) return@launch
                browseResult = result
                sources = withContext(Dispatchers.IO) { store.loadSources() }
                reportStatus(
                    when {
                        result.cacheStale -> "Refresh failed; showing the last cached preview."
                        result.fromCache -> "Loaded cached preview."
                        else -> "Source preview updated."
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == requestSerial) reportError(error.message ?: "Could not browse this source.")
            } finally {
                if (request == requestSerial) isLoading = false
            }
        }
    }

    fun refreshSource() {
        val source = selectedSource ?: return
        requestSerial += 1
        val request = requestSerial
        browseJob?.cancel()
        isLoading = true
        clearMessages()
        browseJob = scope.launch {
            try {
                val result = engine.browse(source, forceRefresh = true)
                if (request != requestSerial) return@launch
                browseResult = result
                sources = withContext(Dispatchers.IO) { store.loadSources() }
                reportStatus(if (result.cacheStale) "Showing stale cached preview." else "Source refreshed.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == requestSerial) reportError(error.message ?: "Could not refresh this source.")
            } finally {
                if (request == requestSerial) isLoading = false
            }
        }
    }

    fun closeBrowser() {
        requestSerial++
        browseJob?.cancel()
        browseJob = null
        selectedSourceId = null
        browseResult = null
        isLoading = false
        scope.launch { sources = withContext(Dispatchers.IO) { store.loadSources() } }
    }

    fun renameSource(source: SavedSource, name: String) = mutate {
        store.renameSource(source.id, name)
        reportStatus("Source renamed.")
    }

    fun togglePinned(source: SavedSource) = mutate { store.togglePinned(source.id) }
    fun moveSource(source: SavedSource, direction: Int) = mutate { store.moveSource(source.id, direction) }

    fun deleteSource(source: SavedSource) {
        if (selectedSourceId == source.id) closeBrowser()
        mutate {
            store.deleteSource(source.id)
            reportStatus("Source deleted.")
        }
    }

    private fun mutate(action: () -> Unit) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                sources = withContext(Dispatchers.IO) { store.loadSources() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not update this source.")
            }
        }
    }

    fun clearMessages() { errorMessage = null; statusMessage = null }
    fun reportError(message: String) { errorMessage = message; statusMessage = null }
    fun reportStatus(message: String) { statusMessage = message; errorMessage = null }

    fun close() {
        requestSerial++
        browseJob?.cancel()
        scope.cancel()
    }
}
