package com.kirin.desktop.cookies

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

class CookieProfilesController(
    private val store: CookieProfilesStore = CookieProfilesStore(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)

    var profiles by mutableStateOf(emptyList<CookieProfile>())
        private set
    var activeProfileId by mutableStateOf<String?>(null)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    init { refresh() }

    fun refresh() {
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    store.loadProfiles() to store.getActiveProfile()?.id
                }
                profiles = data.first
                activeProfileId = data.second
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not load cookie profiles.")
            }
        }
    }

    fun importFile(path: Path, name: String) {
        if (isBusy) return
        isBusy = true
        clearMessages()
        scope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    require(Files.isRegularFile(path)) { "Selected cookie file does not exist." }
                    require(Files.size(path) <= NetscapeCookieParser.MAX_FILE_BYTES) {
                        "Cookie file exceeds the 10 MiB size limit."
                    }
                    store.importProfile(name, Files.readString(path))
                }
                refreshState()
                reportStatus("Imported ${profile.cookieCount} cookie(s) across ${profile.domainCount} domain(s).")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not import cookie file.")
            } finally {
                isBusy = false
            }
        }
    }

    fun activate(id: String?) = mutate(
        action = { store.setActiveProfile(id) },
        success = if (id == null) "No cookie profile is active." else "Cookie profile activated for yt-dlp.",
    )

    fun rename(id: String, name: String) = mutate(
        action = { store.renameProfile(id, name) },
        success = "Cookie profile renamed.",
    )

    fun delete(id: String) = mutate(
        action = { store.deleteProfile(id) },
        success = "Cookie profile deleted.",
    )

    fun export(id: String, target: Path) {
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { store.exportProfile(id, target) }
                reportStatus("Cookie profile exported to $result")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not export cookie profile.")
            }
        }
    }

    private fun mutate(action: () -> Unit, success: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                refreshState()
                reportStatus(success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportError(error.message ?: "Could not update cookie profile.")
            }
        }
    }

    private suspend fun refreshState() {
        val data = withContext(Dispatchers.IO) {
            store.loadProfiles() to store.getActiveProfile()?.id
        }
        profiles = data.first
        activeProfileId = data.second
    }

    fun clearMessages() { errorMessage = null; statusMessage = null }
    private fun reportError(message: String) { errorMessage = message; statusMessage = null }
    private fun reportStatus(message: String) { statusMessage = message; errorMessage = null }
    fun close() { scope.cancel() }
}
