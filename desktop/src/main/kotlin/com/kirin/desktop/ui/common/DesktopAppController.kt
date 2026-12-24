package com.kirin.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.download.DownloadManager
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.engine.EngineStatus
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.util.DesktopSiteProfile
import com.kirin.desktop.util.SiteProfileMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

class DesktopAppController {
    private val store = DesktopStore()
    private val engine = YtDlpEngine(store)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)

    val downloads = DownloadManager(store)

    var settings by mutableStateOf(store.loadSettings())
        private set
    var urlInput by mutableStateOf("")
    var activeSite by mutableStateOf<DesktopSiteProfile?>(null)
        private set
    val rememberedSiteProfileId: String?
        get() = activeSite?.let { settings.siteDownloadProfiles[it.key] }
    var selectedKind by mutableStateOf(settings.selectedMediaKind)
    var isMediaKindSelected by mutableStateOf(settings.rememberPreviousMediaKind)
        private set
    var previewInfo by mutableStateOf<MediaMetadata?>(null)
        private set
    var selectedFormatId by mutableStateOf<String?>(null)
    var isInspecting by mutableStateOf(false)
        private set
    var isCheckingEngines by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var actionMessage by mutableStateOf<String?>(null)
        private set
    var ytDlpStatus by mutableStateOf(EngineStatus(false, message = "Checking yt-dlp..."))
        private set
    var ffmpegStatus by mutableStateOf(EngineStatus(false, message = "Checking FFmpeg..."))
        private set
    var aria2Status by mutableStateOf(EngineStatus(false, message = "Checking aria2c..."))
        private set

    init {
        refreshEngineStatus()
    }

    fun updateUrlInput(value: String) {
        urlInput = value
        val resolvedUrl = SiteProfileMemory.firstHttpUrl(value) ?: value.trim()
        val nextSite = SiteProfileMemory.detect(resolvedUrl)
        val previousKey = activeSite?.key
        activeSite = nextSite

        if (nextSite != null && nextSite.key != previousKey) {
            val rememberedId = settings.siteDownloadProfiles[nextSite.key] ?: return
            val rememberedProfile = sequenceOf(MediaKind.VIDEO, MediaKind.AUDIO)
                .flatMap { kind ->
                    DownloadProfiles.forKind(kind, settings.customDownloadProfiles).asSequence()
                }
                .firstOrNull { it.id == rememberedId }
            if (rememberedProfile != null) {
                selectQuickProfile(rememberedProfile.kind, rememberedProfile.id, showMessage = false)
            }
        }
    }

    fun rememberCurrentSiteProfile() {
        val site = activeSite ?: return
        val updated = settings.copy(
            siteDownloadProfiles = settings.siteDownloadProfiles + (
                site.key to settings.selectedDownloadProfileId
            ),
        )
        persistSiteProfiles(updated, "${settings.selectedDownloadProfileId} remembered for ${site.label}.")
    }

    fun clearCurrentSiteProfile() {
        val site = activeSite ?: return
        val updated = settings.copy(
            siteDownloadProfiles = settings.siteDownloadProfiles - site.key,
        )
        persistSiteProfiles(updated, "The saved profile for ${site.label} was cleared.")
    }

    private fun persistSiteProfiles(updated: DesktopSettings, successMessage: String) {
        runCatching { store.saveSettings(updated) }
            .onSuccess {
                settings = updated
                actionMessage = successMessage
                errorMessage = null
            }
            .onFailure { error ->
                errorMessage = "Could not save site profile: " + (error.message ?: "unknown error")
            }
    }

    fun inspectUrl() {
        if (!isMediaKindSelected) {
            errorMessage = "Choose Video or Audio before inspecting this URL."
            return
        }
        val value = SiteProfileMemory.firstHttpUrl(urlInput) ?: urlInput.trim()
        if (value.isBlank()) {
            errorMessage = "Enter a media URL first."
            return
        }
        if (isInspecting) return

        isInspecting = true
        errorMessage = null
        actionMessage = null
        previewInfo = null
        selectedFormatId = null

        scope.launch {
            try {
                previewInfo = engine.inspect(value)
                updateUrlInput(previewInfo?.originalUrl ?: value)
            } catch (error: Exception) {
                errorMessage = error.message ?: "Unable to inspect this URL."
            } finally {
                isInspecting = false
            }
        }
    }

    fun clearPreview() {
        previewInfo = null
        selectedFormatId = null
    }

    fun enqueueDownload(
        sectionStartSeconds: Double? = null,
        sectionEndSeconds: Double? = null,
        formatSelectorOverride: String? = null,
        subtitleLanguagesOverride: String? = null,
        manualSubtitlesOverride: Boolean? = null,
        automaticSubtitlesOverride: Boolean? = null,
        includeAudioOverride: Boolean? = null,
        splitByChapterOverride: Boolean? = null,
        customVideoTitleOverride: String? = null,
    ) {
        if (!isMediaKindSelected) {
            errorMessage = "Choose Video or Audio before adding this download."
            return
        }
        val info = previewInfo ?: return
        val selectedFormat = info.formats.firstOrNull { it.formatId == selectedFormatId }
        val selector = formatSelectorOverride?.takeIf(String::isNotBlank) ?: when {
            selectedFormatId.isNullOrBlank() -> null
            selectedFormat == null -> selectedFormatId
            selectedKind == MediaKind.VIDEO &&
                selectedFormat.hasVideo &&
                !selectedFormat.hasAudio &&
                ffmpegStatus.available -> selectedFormat.formatId + "+bestaudio/best"
            else -> selectedFormat.formatId
        }

        runCatching {
            downloads.enqueue(
                url = info.originalUrl,
                info = info,
                kind = selectedKind,
                formatId = selector,
                profileId = settings.selectedDownloadProfileId,
                sectionStartSeconds = sectionStartSeconds,
                sectionEndSeconds = sectionEndSeconds,
                subtitleLanguagesOverride = subtitleLanguagesOverride,
                manualSubtitlesOverride = manualSubtitlesOverride,
                automaticSubtitlesOverride = automaticSubtitlesOverride,
                includeAudioOverride = includeAudioOverride,
                splitByChapterOverride = splitByChapterOverride,
                customVideoTitleOverride = customVideoTitleOverride,
            )
        }.onSuccess {
            previewInfo = null
            selectedFormatId = null
            actionMessage = "Added to the download queue."
            errorMessage = null
        }.onFailure { error ->
            errorMessage = error.message ?: "Unable to add this download."
        }
    }

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings) {
        settings = transform(settings)
    }

    fun changeSelectedKind(kind: MediaKind) {
        if (selectedKind == kind && isMediaKindSelected) return
        val profile = DownloadProfiles.resolve(settings.selectedDownloadProfileId, kind, settings.customDownloadProfiles)
        val updated = settings.copy(
            selectedMediaKind = kind,
            selectedDownloadProfileId = profile.id,
        )
        runCatching { store.saveSettings(updated) }
            .onSuccess {
                settings = updated
                selectedKind = kind
                isMediaKindSelected = true
                selectedFormatId = null
                actionMessage = if (kind == MediaKind.VIDEO) "Video mode selected." else "Audio mode selected."
                errorMessage = null
            }
            .onFailure { error ->
                errorMessage = "Could not save media mode: " + (error.message ?: "unknown error")
            }
    }

    fun setRememberPreviousMediaKind(enabled: Boolean) {
        val updated = settings.copy(rememberPreviousMediaKind = enabled)
        runCatching { store.saveSettings(updated) }
            .onSuccess {
                settings = updated
                isMediaKindSelected = enabled
                actionMessage = if (enabled) {
                    "The previous Video/Audio choice will be remembered."
                } else {
                    "Choose Video or Audio for each new app session."
                }
                errorMessage = null
            }
            .onFailure { error ->
                errorMessage = "Could not update the default download type: " +
                    (error.message ?: "unknown error")
            }
    }

    fun selectDownloadProfile(profileId: String) {
        selectQuickProfile(selectedKind, profileId)
    }

    fun selectQuickProfile(kind: MediaKind, profileId: String, showMessage: Boolean = true) {
        val profile = DownloadProfiles.resolve(profileId, kind, settings.customDownloadProfiles)
        val updated = settings.copy(
            selectedMediaKind = kind,
            selectedDownloadProfileId = profile.id,
        )
        runCatching { store.saveSettings(updated) }
            .onSuccess {
                settings = updated
                selectedKind = kind
                isMediaKindSelected = true
                selectedFormatId = null
                if (showMessage) {
                    actionMessage = profile.name + " profile selected."
                }
                errorMessage = null
            }
            .onFailure { error ->
                errorMessage = "Could not save download profile: " + (error.message ?: "unknown error")
            }
    }

    fun saveCurrentProfileToCustom(slotId: String) {
        val current = DownloadProfiles.resolve(
            settings.selectedDownloadProfileId,
            selectedKind,
            settings.customDownloadProfiles,
        )
        val customProfiles = DownloadProfiles.saveToCustomSlot(
            slotId,
            current,
            settings.customDownloadProfiles,
        )
        val updated = settings.copy(
            selectedDownloadProfileId = slotId,
            customDownloadProfiles = customProfiles,
        )
        runCatching { store.saveSettings(updated) }
            .onSuccess {
                settings = updated
                actionMessage = current.name + " saved to " + DownloadProfiles.customSlotLabel(slotId) + "."
                errorMessage = null
            }
            .onFailure { error ->
                errorMessage = "Could not save custom profile: " + (error.message ?: "unknown error")
            }
    }

    fun saveSettings() {
        val supportedAudioFormats = setOf("mp3", "m4a", "aac", "flac", "opus", "wav", "vorbis")
        val audioFormat = settings.audioFormat.trim().lowercase()
        if (audioFormat !in supportedAudioFormats) {
            errorMessage = "Unsupported audio format. Use mp3, m4a, aac, flac, opus, wav or vorbis."
            return
        }
        if (settings.maxConcurrentDownloads !in 1..8) {
            errorMessage = "Concurrent downloads must be between 1 and 8."
            return
        }
        if (settings.concurrentFragments !in 1..32) {
            errorMessage = "Concurrent fragments must be between 1 and 32."
            return
        }
        if (settings.rateLimitEnabled && settings.maxDownloadRateKbps !in 1..1_000_000) {
            errorMessage = "Download rate must be between 1 and 1,000,000 KB/s."
            return
        }
        if (settings.aria2Connections !in setOf(2, 4, 8, 16, 32)) {
            errorMessage = "Aria2 connections must be 2, 4, 8, 16 or 32."
            return
        }
        if (settings.downloadSubtitles &&
            (!settings.manualSubtitles && !settings.automaticSubtitles)
        ) {
            errorMessage = "Choose manual/original subtitles, automatic subtitles, or both."
            return
        }
        if (settings.downloadSubtitles &&
            (settings.subtitleLanguages.isBlank() || settings.subtitleLanguages.length > 200)
        ) {
            errorMessage = "Subtitle language pattern must contain 1–200 characters."
            return
        }
        if (settings.subtitleOutputFormat.lowercase() !in setOf("original", "srt", "vtt", "ass", "lrc")) {
            errorMessage = "Subtitle output must be original, srt, vtt, ass or lrc."
            return
        }
        if (settings.sponsorBlockEnabled) {
            val allowedCategories = setOf(
                "sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "filler",
                "music_offtopic", "poi_highlight", "exclusive_access", "chapter",
            )
            val categories = settings.sponsorBlockCategories.split(',')
                .map(String::trim)
                .filter(String::isNotBlank)
            if (categories.isEmpty() || categories.any { it !in allowedCategories }) {
                errorMessage = "SponsorBlock categories contain an unsupported value."
                return
            }
        }
        if (settings.customVideoTitle.length > 256 ||
            settings.customVideoTitle.any(Char::isISOControl)
        ) {
            errorMessage = "Replacement title must be at most 256 printable characters."
            return
        }

        settings = settings.copy(audioFormat = audioFormat)
        runCatching { store.saveSettings(settings) }
            .onSuccess {
                downloads.updateConcurrency(settings.maxConcurrentDownloads)
                actionMessage = "Settings saved. Active download limit updated."
                errorMessage = null
                refreshEngineStatus()
            }
            .onFailure { error ->
                errorMessage = "Could not save settings: " + error.message
            }
    }

    fun refreshEngineStatus() {
        if (isCheckingEngines) return
        isCheckingEngines = true
        scope.launch {
            try {
                val ytStatus = withContext(Dispatchers.IO) { engine.checkYtDlp() }
                val ffmpeg = withContext(Dispatchers.IO) { engine.checkFfmpeg() }
                val aria2 = withContext(Dispatchers.IO) { engine.checkAria2() }
                ytDlpStatus = ytStatus
                ffmpegStatus = ffmpeg
                aria2Status = aria2
            } finally {
                isCheckingEngines = false
            }
        }
    }

    suspend fun executeCustomCommand(
        urls: List<String>,
        templateText: String,
        onProgress: (DownloadProgress) -> Unit,
        onOutputLine: (String) -> Unit,
    ): String = engine.executeCustomCommand(urls, templateText, onProgress, onOutputLine)

    fun close() {
        downloads.close()
        scope.cancel()
    }
}
