package com.kirin.desktop.data

import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind { VIDEO, AUDIO }

@Serializable
enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELED }

@Serializable
data class MediaFormat(
    val formatId: String,
    val ext: String? = null,
    val formatNote: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val fps: Double? = null,
    val fileSize: Long? = null,
    val fileSizeApprox: Long? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val description: String? = null,
) {
    val hasVideo: Boolean get() = !videoCodec.isNullOrBlank() && videoCodec != "none"
    val hasAudio: Boolean get() = !audioCodec.isNullOrBlank() && audioCodec != "none"

    val resolutionLabel: String
        get() {
            val pixels = height?.toInt()
            return when {
                pixels == null -> formatNote ?: description ?: formatId
                pixels >= 2160 -> "4K"
                pixels >= 1440 -> "1440p"
                pixels >= 1080 -> "1080p"
                pixels >= 720 -> "720p"
                pixels >= 480 -> "480p"
                pixels >= 360 -> "360p"
                else -> pixels.toString() + "p"
            }
        }

    val label: String
        get() = buildList {
            add(resolutionLabel)
            if (!ext.isNullOrBlank()) add(ext.uppercase())
            if (fps != null && fps >= 50) add(fps.toInt().toString() + " FPS")
            if (fileSize != null || fileSizeApprox != null) {
                add(formatByteSize(fileSize ?: fileSizeApprox ?: 0L))
            }
        }.joinToString(" · ")
}

@Serializable
data class MediaMetadata(
    val id: String = "",
    val title: String,
    val uploader: String? = null,
    val extractor: String? = null,
    val thumbnail: String? = null,
    val originalUrl: String,
    val durationSeconds: Double? = null,
    val formats: List<MediaFormat> = emptyList(),
    val description: String = "",
    val tags: List<String> = emptyList(),
    val viewCount: Long? = null,
    val likeCount: Long? = null,
    val uploadDate: String? = null,
    val durationString: String? = null,
    val manualSubtitleLanguages: List<String> = emptyList(),
    val automaticSubtitleLanguages: List<String> = emptyList(),
    val chapters: List<String> = emptyList(),
)

@Serializable
data class DownloadItem(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String? = null,
    val kind: MediaKind,
    val formatId: String? = null,
    val sectionStartSeconds: Double? = null,
    val sectionEndSeconds: Double? = null,
    val subtitleLanguagesOverride: String? = null,
    val manualSubtitlesOverride: Boolean? = null,
    val automaticSubtitlesOverride: Boolean? = null,
    val includeAudioOverride: Boolean? = null,
    val splitByChapterOverride: Boolean? = null,
    val customVideoTitleOverride: String? = null,
    val profileId: String? = null,
    val profilePreset: DownloadProfilePreset? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val speed: String? = null,
    val eta: String? = null,
    val outputFile: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
enum class DesktopThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class DesktopAccentPreset {
    BLUE,
    CYAN,
    GREEN,
    VIOLET,
    AMBER,
    FOREST,
    ORANGE,
    ROSE,
    MAGENTA,
    RED,
    SLATE,
    MONOCHROME,
    SKY,
    TEAL,
    MINT,
    LIME,
    GOLD,
    CORAL,
    PINK,
    INDIGO,
    MIDNIGHT,
    FOLLOW_THEME,
    CUSTOM,
}

@Serializable
data class DesktopSettings(
    val outputDirectory: String = "",
    val ytDlpExecutable: String = "",
    val ffmpegExecutable: String = "",
    val aria2Executable: String = "",
    val audioFormat: String = "mp3",
    val rateLimitEnabled: Boolean = false,
    val maxDownloadRateKbps: Int = 1_000,
    val concurrentFragments: Int = 8,
    val maxConcurrentDownloads: Int = 2,
    val aria2Enabled: Boolean = false,
    val aria2Connections: Int = 16,
    val forceIpv4: Boolean = false,
    val disableCertificateCheck: Boolean = false,
    val useCookieProfiles: Boolean = true,
    val selectedDownloadProfileId: String = DownloadProfiles.VIDEO_BEST,
    val selectedMediaKind: MediaKind = MediaKind.VIDEO,
    val customDownloadProfiles: Map<String, DownloadProfilePreset> = emptyMap(),
    val siteDownloadProfiles: Map<String, String> = emptyMap(),
    val downloadSubtitles: Boolean = false,
    val manualSubtitles: Boolean = true,
    val automaticSubtitles: Boolean = false,
    val autoTranslatedSubtitles: Boolean = false,
    val subtitleLanguages: String = "all,-live_chat",
    val embedSubtitles: Boolean = false,
    val keepSubtitleFiles: Boolean = false,
    val subtitleOutputFormat: String = "original",
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: String = "sponsor,selfpromo,interaction,intro,outro,preview,filler",
    val saveThumbnails: Boolean = false,
    val embedMetadataOverride: Boolean? = null,
    val embedThumbnailOverride: Boolean? = null,
    val embedChaptersOverride: Boolean? = null,
    val mergeAudioStreams: Boolean = false,
    val mergeToMkv: Boolean = false,
    val splitByChapter: Boolean = false,
    val downloadArchiveEnabled: Boolean = false,
    val restrictFilenames: Boolean = false,
    val customVideoTitle: String = "",
    val themeMode: DesktopThemeMode = DesktopThemeMode.DARK,
    val accentPreset: DesktopAccentPreset = DesktopAccentPreset.BLUE,
    val bodyColorPreset: DesktopAccentPreset = DesktopAccentPreset.FOLLOW_THEME,
    val customLightBodyColorHex: String = "#FFF8F9FC",
    val customLightAccentColorHex: String = "#FF6750A4",
    val customDarkBodyColorHex: String = "#FF111318",
    val customDarkAccentColorHex: String = "#FFD0BCFF",
    val favoriteBodyColorPreset: DesktopAccentPreset = DesktopAccentPreset.FOLLOW_THEME,
    val favoriteAccentPreset: DesktopAccentPreset = DesktopAccentPreset.FOLLOW_THEME,
    val localeTag: String = "",
    val rememberPreviousMediaKind: Boolean = true,
    val highContrastEnabled: Boolean = false,
)
