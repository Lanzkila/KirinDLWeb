package com.kirin.desktop.ui.page.tools.playlist

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.download.DownloadManager
import com.kirin.desktop.engine.YtDlpEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlaylistExtractorState(
    val url: String = "",
    val limit: Int = 50,
    val mediaKind: MediaKind = MediaKind.VIDEO,
    val isBusy: Boolean = false,
    val collection: PlaylistExtractorResult? = null,
    val selectedIds: Set<String> = emptySet(),
    val status: String = "",
    val errorMessage: String? = null,
)

class PlaylistExtractorController(
    private val downloads: DownloadManager,
    private val engine: YtDlpEngine = YtDlpEngine(DesktopStore()),
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(PlaylistExtractorState())
    val state = mutableState.asStateFlow()
    private var activeJob: Job? = null
    private var requestSerial = 0L

    fun setUrl(value: String) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(
                url = value,
                collection = null,
                selectedIds = emptySet(),
                status = "",
                errorMessage = null,
            )
        }
    }

    fun setLimit(value: Int) {
        if (value !in ALLOWED_LIMITS) return
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(limit = value)
        }
    }

    fun setMediaKind(value: MediaKind) {
        mutableState.update { current ->
            if (current.isBusy) current else current.copy(mediaKind = value)
        }
    }

    fun extract() {
        val snapshot = state.value
        if (snapshot.isBusy) return
        if (snapshot.url.isBlank()) {
            mutableState.update { it.copy(errorMessage = "Enter a playlist or channel URL.") }
            return
        }

        requestSerial++
        val request = requestSerial
        activeJob?.cancel()
        mutableState.update {
            it.copy(
                isBusy = true,
                collection = null,
                selectedIds = emptySet(),
                status = "Extracting up to ${snapshot.limit} entries...",
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            try {
                val payload = engine.fetchCollectionJson(snapshot.url.trim(), snapshot.limit)
                val collection = withContext(Dispatchers.Default) {
                    parsePlaylistCollection(payload, snapshot.url.trim())
                }
                if (request != requestSerial) return@launch
                mutableState.update {
                    it.copy(
                        collection = collection,
                        selectedIds = collection.entries.map(PlaylistExtractorItem::id).toSet(),
                        status = if (collection.entries.isEmpty()) {
                            "The collection returned no usable HTTP(S) entries."
                        } else {
                            "Found ${collection.entries.size} entries."
                        },
                        errorMessage = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (request == requestSerial) {
                    mutableState.update {
                        it.copy(
                            status = "Extraction failed.",
                            errorMessage = error.message ?: error::class.java.simpleName,
                        )
                    }
                }
            } finally {
                if (request == requestSerial) {
                    mutableState.update { it.copy(isBusy = false) }
                }
            }
        }
    }

    fun selectAll() {
        mutableState.update { current ->
            current.copy(selectedIds = current.collection?.entries?.map { it.id }?.toSet().orEmpty())
        }
    }

    fun clearSelection() {
        mutableState.update { it.copy(selectedIds = emptySet()) }
    }

    fun toggleSelection(id: String) {
        mutableState.update { current ->
            val selected = current.selectedIds.toMutableSet()
            if (!selected.add(id)) selected.remove(id)
            current.copy(selectedIds = selected)
        }
    }

    fun queueSelected(): Int {
        val snapshot = state.value
        val collection = snapshot.collection ?: return 0
        val selected = collection.entries.filter { it.id in snapshot.selectedIds }
        selected.forEach { item ->
            downloads.enqueue(
                url = item.url,
                info = MediaMetadata(
                    id = item.id,
                    title = item.title,
                    uploader = item.creator.takeIf(String::isNotBlank),
                    extractor = item.extractor.takeIf(String::isNotBlank),
                    thumbnail = item.thumbnail,
                    originalUrl = item.url,
                    durationSeconds = item.durationSeconds?.toDouble(),
                ),
                kind = snapshot.mediaKind,
                formatId = null,
            )
        }
        mutableState.update { it.copy(status = "Queued ${selected.size} items.") }
        return selected.size
    }

    fun selectedEntries(): List<PlaylistExtractorItem> {
        val snapshot = state.value
        return snapshot.collection?.entries?.filter { it.id in snapshot.selectedIds }.orEmpty()
    }

    fun cancel() {
        requestSerial++
        activeJob?.cancel(CancellationException("Playlist extraction canceled."))
        activeJob = null
        mutableState.update { it.copy(isBusy = false, status = "Extraction canceled.") }
    }

    override fun close() {
        activeJob?.cancel()
        activeJob = null
        scope.cancel()
    }

    private companion object {
        val ALLOWED_LIMITS = setOf(10, 25, 50)
    }
}
