package com.kirin.desktop.video

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.engine.YtDlpEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

class VideoInformationController(
    private val store: VideoInformationStore = VideoInformationStore(),
    private val engine: YtDlpEngine = YtDlpEngine(DesktopStore()),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)

    var urlInput by mutableStateOf("")
    var isFetching by mutableStateOf(false)
        private set
    var currentInfo by mutableStateOf<MediaMetadata?>(null)
        private set
    var selectedSavedInfo by mutableStateOf<SavedVideoInformation?>(null)
        private set
    var savedItems by mutableStateOf(store.loadAll())
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var actionMessage by mutableStateOf<String?>(null)
        private set

    fun updateUrl(value: String) {
        urlInput = value.take(MAX_URL_LENGTH)
        errorMessage = null
        actionMessage = null
    }

    fun fetchInfo() {
        val url = urlInput.trim()
        if (isFetching) return
        if (!VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(url)) {
            errorMessage = "Enter a supported YouTube video URL (watch, Shorts, embed, live or youtu.be)."
            currentInfo = null
            return
        }

        isFetching = true
        errorMessage = null
        actionMessage = null
        currentInfo = null
        selectedSavedInfo = null

        scope.launch {
            try {
                val metadata = engine.inspect(url)
                currentInfo = metadata
                val saved = withContext(Dispatchers.IO) { store.save(metadata) }
                refreshSavedItems()
                selectedSavedInfo = saved
                actionMessage = "Video information fetched and saved."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Failed to fetch video information."
            } finally {
                isFetching = false
            }
        }
    }

    fun openSaved(id: String) {
        selectedSavedInfo = savedItems.firstOrNull { it.id == id }
        currentInfo = selectedSavedInfo?.metadata
        errorMessage = null
        actionMessage = null
    }

    fun closeDetails() {
        selectedSavedInfo = null
        currentInfo = null
    }

    fun deleteSaved(id: String) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.delete(id) }
            }.onSuccess {
                if (selectedSavedInfo?.id == id) closeDetails()
                refreshSavedItems()
                actionMessage = "Saved information deleted."
                errorMessage = null
            }.onFailure {
                errorMessage = it.message ?: "Could not delete saved information."
            }
        }
    }

    fun clearSaved() {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.clear() }
            }.onSuccess {
                closeDetails()
                refreshSavedItems()
                actionMessage = "Saved information cleared."
                errorMessage = null
            }.onFailure {
                errorMessage = it.message ?: "Could not clear saved information."
            }
        }
    }

    fun reportExported(path: String) {
        actionMessage = "Exported to " + path
        errorMessage = null
    }

    fun reportError(message: String) {
        errorMessage = message
        actionMessage = null
    }

    private suspend fun refreshSavedItems() {
        savedItems = withContext(Dispatchers.IO) { store.loadAll() }
    }

    fun close() {
        scope.cancel()
    }

    private companion object {
        const val MAX_URL_LENGTH = 2_048
    }
}
