package com.kirin.desktop.comments

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.video.VideoInformationUrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing
import java.util.UUID

class CommentDownloadController(
    private val store: CommentDownloadStore = CommentDownloadStore(),
    private val engine: YtDlpEngine = YtDlpEngine(DesktopStore()),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private var activeJob: Job? = null
    private var requestSerial = 0

    var urlInput by mutableStateOf("")
        private set
    var fetchLimit by mutableStateOf(CommentFetchLimit.MEDIUM)
        private set
    var sortMode by mutableStateOf(CommentSortMode.TOP)
        private set
    var showRepliesOnly by mutableStateOf(false)
        private set
    var isFetching by mutableStateOf(false)
        private set
    var currentSet by mutableStateOf<SavedCommentSet?>(null)
        private set
    var selectedSavedSet by mutableStateOf<SavedCommentSet?>(null)
        private set
    var savedSets by mutableStateOf(emptyList<SavedCommentSet>())
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    val activeSet: SavedCommentSet?
        get() = selectedSavedSet ?: currentSet

    fun loadSavedSets() {
        scope.launch {
            try {
                savedSets = withContext(Dispatchers.IO) { store.loadAll() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Could not load saved comment sets."
            }
        }
    }

    fun updateUrl(value: String) {
        urlInput = value.take(MAX_URL_LENGTH)
        errorMessage = null
        statusMessage = null
    }

    fun updateFetchLimit(value: CommentFetchLimit) {
        fetchLimit = value
    }

    fun updateSortMode(value: CommentSortMode) {
        sortMode = value
    }

    fun toggleRepliesOnly() {
        showRepliesOnly = !showRepliesOnly
    }

    fun fetchComments() {
        if (isFetching) return
        val url = urlInput.trim()
        if (!VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(url)) {
            errorMessage = "Enter a valid YouTube video URL. Playlists and channel URLs are not supported."
            statusMessage = null
            currentSet = null
            selectedSavedSet = null
            return
        }

        requestSerial += 1
        val thisRequest = requestSerial
        activeJob?.cancel()
        isFetching = true
        errorMessage = null
        statusMessage = null
        currentSet = null
        selectedSavedSet = null
        showRepliesOnly = false

        activeJob = scope.launch {
            try {
                val payload = engine.fetchCommentsJson(
                    url = url,
                    maxComments = fetchLimit.count,
                    sortByTop = sortMode == CommentSortMode.TOP,
                )
                val snapshot = withContext(Dispatchers.Default) {
                    CommentJsonParser.parse(payload, url)
                }
                if (thisRequest != requestSerial) return@launch

                val preview = snapshot.toSavedSet()
                currentSet = preview
                if (snapshot.comments.isEmpty()) {
                    statusMessage = "No comments were returned for this video."
                } else {
                    try {
                        val saved = withContext(Dispatchers.IO) {
                            store.save(snapshot)
                        }
                        if (thisRequest != requestSerial) return@launch
                        currentSet = saved
                        refreshSavedSets()
                        statusMessage = "Fetched " + saved.commentCount + " comment(s) and saved the set."
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (storageError: Exception) {
                        errorMessage = "Comments were fetched but could not be saved: " +
                            (storageError.message ?: "storage error") +
                            ". You can still export this result."
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (thisRequest == requestSerial) {
                    errorMessage = error.message ?: "Could not fetch comments."
                }
            } finally {
                if (thisRequest == requestSerial) isFetching = false
            }
        }
    }

    fun cancelFetch() {
        requestSerial += 1
        activeJob?.cancel()
        activeJob = null
        isFetching = false
        statusMessage = "Comment fetch cancelled."
    }

    fun openSaved(id: String) {
        selectedSavedSet = savedSets.firstOrNull { it.id == id }
        currentSet = null
        errorMessage = null
        statusMessage = null
        showRepliesOnly = false
    }

    fun closeDetails() {
        selectedSavedSet = null
        currentSet = null
        showRepliesOnly = false
    }

    fun deleteSaved(id: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.delete(id) }
                refreshSavedSets()
                if (selectedSavedSet?.id == id) selectedSavedSet = null
                statusMessage = "Saved comment set deleted."
                errorMessage = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Could not delete saved comment set."
            }
        }
    }

    fun clearSaved() {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.clear() }
                refreshSavedSets()
                selectedSavedSet = null
                statusMessage = "Saved comment history cleared."
                errorMessage = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Could not clear saved comment history."
            }
        }
    }

    fun reportExported(path: String) {
        statusMessage = "Exported to " + path
        errorMessage = null
    }

    fun reportError(message: String) {
        errorMessage = message
        statusMessage = null
    }

    private suspend fun refreshSavedSets() {
        savedSets = withContext(Dispatchers.IO) { store.loadAll() }
    }

    private fun CommentDownloadSnapshot.toSavedSet(): SavedCommentSet = SavedCommentSet(
        id = UUID.randomUUID().toString(),
        videoTitle = videoTitle,
        uploader = uploader,
        videoUrl = videoUrl,
        thumbnailUrl = thumbnailUrl,
        comments = comments,
        commentCount = comments.size,
        savedAtMillis = System.currentTimeMillis(),
    )

    fun close() {
        requestSerial += 1
        activeJob?.cancel()
        scope.cancel()
    }

    private companion object {
        const val MAX_URL_LENGTH = 2_048
    }
}
