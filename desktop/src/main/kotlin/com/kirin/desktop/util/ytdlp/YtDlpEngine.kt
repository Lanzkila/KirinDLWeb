package com.kirin.desktop.engine

import com.kirin.desktop.data.AppPaths
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.cookies.CookieProfilesStore
import com.kirin.desktop.cookies.CookieCommandLine
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.MediaFormat
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.data.DownloadProfiles
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class EngineStatus(
    val available: Boolean,
    val executable: String? = null,
    val version: String? = null,
    val message: String,
)

data class DownloadProgress(
    val percent: Float,
    val downloadedBytes: Long,
    val totalBytes: Long?,
    val speed: String?,
    val eta: String?,
)

data class EngineDownloadResult(val outputFile: String?)

data class SubtitleLanguages(
    val manual: List<String>,
    val automatic: List<String>,
) {
    val all: List<String>
        get() = (manual + automatic).distinct().sorted()
}

interface DesktopMediaEngine {
    fun checkYtDlp(): EngineStatus
    fun checkFfmpeg(): EngineStatus
    suspend fun inspect(url: String): MediaMetadata
    suspend fun download(
        item: DownloadItem,
        onProgress: (DownloadProgress) -> Unit,
    ): EngineDownloadResult
}

class YtDlpEngine(private val store: DesktopStore) : DesktopMediaEngine {
    private val json = Json { ignoreUnknownKeys = true }
    private val extractorHealth = ExtractorHealthStore()

    override fun checkYtDlp(): EngineStatus = checkExecutable(
        store.loadSettings().ytDlpExecutable,
        listOf("yt-dlp.exe", "yt-dlp"),
        "yt-dlp",
    )

    override fun checkFfmpeg(): EngineStatus = checkExecutable(
        store.loadSettings().ffmpegExecutable,
        listOf("ffmpeg.exe", "ffmpeg"),
        "FFmpeg",
    )

    fun checkAria2(): EngineStatus = checkExecutable(
        store.loadSettings().aria2Executable,
        listOf("aria2c.exe", "aria2c"),
        "aria2c",
    )

    override suspend fun inspect(url: String): MediaMetadata {
        val validUrl = validateMediaUrl(url)
        if (InstagramMediaRouting.routeFor(validUrl) == InstagramMediaRouting.Route.DEFERRED_GALLERY_ROUTE) {
            throw IllegalArgumentException(
                "This Instagram link is a photo, profile or story route. Gallery-DL fallback is deferred; " +
                    "only Reel and Live video links are currently supported.",
            )
        }
        val executable = resolveExecutable(
            store.loadSettings().ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )

        val output = runCapture(
            listOf(
                executable,
                "--ignore-config",
                "--no-warnings",
                "--no-progress",
                "--skip-download",
                "--dump-single-json",
                "--no-playlist",
                validUrl,
            ),
            timeoutSeconds = 120,
            recoveryUrl = validUrl,
        )
        if (output.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    validUrl,
                    output.stderr.ifBlank { output.stdout },
                    "yt-dlp could not read information from this URL.",
                    store.loadSettings().useCookieProfiles,
                ),
            )
        }
        val metadata = parseMetadata(output.stdout, validUrl)
        runCatching { extractorHealth.remember(validUrl, metadata.extractor.orEmpty()) }
        InstagramMediaRouting.validateVideoRoute(validUrl, metadata)
        return metadata
    }

    suspend fun fetchCollectionJson(
        url: String,
        limit: Int,
    ): String {
        require(limit in 1..50) { "Collection preview limit must be between 1 and 50." }
        val validUrl = validateMediaUrl(url)
        val executable = resolveExecutable(
            store.loadSettings().ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )
        val output = runCapture(
            buildCollectionArguments(executable, validUrl, limit),
            timeoutSeconds = COLLECTION_BROWSE_TIMEOUT_SECONDS,
            maxStdoutBytes = MAX_COLLECTION_JSON_BYTES,
            recoveryUrl = validUrl,
        )
        if (output.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    validUrl,
                    output.stderr.ifBlank { output.stdout },
                    "yt-dlp could not browse this collection.",
                    store.loadSettings().useCookieProfiles,
                ),
            )
        }
        return output.stdout
    }

    internal fun buildCollectionArguments(
        executable: String,
        url: String,
        limit: Int,
    ): List<String> {
        require(limit in 1..50) { "Collection preview limit must be between 1 and 50." }
        val validUrl = validateMediaUrl(url)
        return listOf(
            executable,
            "--ignore-config",
            "--no-warnings",
            "--no-progress",
            "--flat-playlist",
            "--dump-single-json",
            "--playlist-end",
            limit.toString(),
            "--ignore-errors",
            "--socket-timeout",
            "10",
            "--retries",
            "1",
            "--extractor-retries",
            "1",
            validUrl,
        )
    }

    suspend fun fetchCommentsJson(
        url: String,
        maxComments: Int,
        sortByTop: Boolean,
    ): String {
        require(maxComments > 0) { "The comment fetch limit must be greater than zero." }
        val validUrl = validateMediaUrl(url)
        val executable = resolveExecutable(
            store.loadSettings().ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )
        val output = runCapture(
            buildCommentArguments(executable, validUrl, maxComments, sortByTop),
            timeoutSeconds = COMMENT_FETCH_TIMEOUT_SECONDS,
            maxStdoutBytes = MAX_COMMENT_JSON_BYTES,
            recoveryUrl = validUrl,
        )
        if (output.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    validUrl,
                    output.stderr.ifBlank { output.stdout },
                    "yt-dlp could not retrieve comments for this video.",
                    store.loadSettings().useCookieProfiles,
                ),
            )
        }
        return output.stdout
    }

    internal fun buildCommentArguments(
        executable: String,
        url: String,
        maxComments: Int,
        sortByTop: Boolean,
    ): List<String> {
        require(maxComments > 0) { "The comment fetch limit must be greater than zero." }
        val validUrl = validateMediaUrl(url)
        val extractorArguments = "youtube:max_comments=$maxComments,all,all,all" +
            if (sortByTop) ";comment_sort=top" else ""
        return listOf(
            executable,
            "--ignore-config",
            "--no-warnings",
            "--no-progress",
            "--skip-download",
            "--write-comments",
            "--dump-single-json",
            "--no-playlist",
            "--extractor-args",
            extractorArguments,
            "--retries",
            "3",
            "--socket-timeout",
            "20",
            validUrl,
        )
    }

    override suspend fun download(
        item: DownloadItem,
        onProgress: (DownloadProgress) -> Unit,
    ): EngineDownloadResult {
        val settings = store.loadSettings()
        val executable = resolveExecutable(
            settings.ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException("yt-dlp.exe is missing. Check Settings.")
        val ffmpeg = resolveExecutable(
            settings.ffmpegExecutable,
            listOf("ffmpeg.exe", "ffmpeg"),
        )
        val aria2 = if (settings.aria2Enabled) {
            resolveExecutable(settings.aria2Executable, listOf("aria2c.exe", "aria2c"))
                ?: throw IllegalStateException(
                    "Aria2 is enabled, but aria2c.exe was not found. Place it in runtime/tools or configure its path in Settings.",
                )
        } else null
        val outputDirectory = Path.of(settings.outputDirectory).toAbsolutePath().normalize()
        Files.createDirectories(outputDirectory)
        val processResult = runStreaming(
            command = buildDownloadArguments(
                executable,
                item,
                settings,
                outputDirectory.toString(),
                ffmpeg,
                aria2Executable = aria2,
            ),
            recoveryUrl = item.url,
            onProgress = onProgress,
            enableBilibiliRecovery = true,
        )
        if (processResult.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    item.url,
                    processResult.output,
                    "yt-dlp download failed.",
                    settings.useCookieProfiles,
                ),
            )
        }
        return EngineDownloadResult(processResult.outputFile)
    }


    suspend fun fetchSubtitleLanguages(url: String): SubtitleLanguages {
        val validUrl = validateMediaUrl(url)
        val executable = resolveExecutable(
            store.loadSettings().ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )
        val result = runCapture(
            listOf(
                executable,
                "--ignore-config",
                "--no-warnings",
                "--no-progress",
                "--skip-download",
                "--dump-single-json",
                "--no-playlist",
                validUrl,
            ),
            timeoutSeconds = 120,
            recoveryUrl = validUrl,
        )
        if (result.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    validUrl,
                    result.stderr.ifBlank { result.stdout },
                    "yt-dlp could not inspect subtitle tracks for this URL.",
                    store.loadSettings().useCookieProfiles,
                ),
            )
        }
        return parseSubtitleLanguages(result.stdout)
    }

    internal fun parseSubtitleLanguages(output: String): SubtitleLanguages {
        val root = json.parseToJsonElement(output).jsonObject
        fun languageKeys(key: String): List<String> =
            runCatching { root[key]?.jsonObject?.keys?.toList().orEmpty() }
                .getOrDefault(emptyList())
                .filter(String::isNotBlank)
                .sorted()

        return SubtitleLanguages(
            manual = languageKeys("subtitles"),
            automatic = languageKeys("automatic_captions"),
        )
    }

    suspend fun downloadSubtitlesOnly(
        url: String,
        language: String,
        includeManual: Boolean,
        includeAutomatic: Boolean,
        outputFormat: String,
        onProgress: (DownloadProgress) -> Unit = {},
        onOutputLine: (String) -> Unit = {},
    ): String {
        val validUrl = validateMediaUrl(url)
        require(includeManual || includeAutomatic) {
            "Choose manual/original subtitles, automatic subtitles, or both."
        }
        require(language.isNotBlank() && language.length <= MAX_SUBTITLE_LANGUAGE_PATTERN_LENGTH) {
            "Enter a valid subtitle language or yt-dlp language pattern."
        }
        val settings = store.loadSettings()
        val executable = resolveExecutable(
            settings.ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )
        require(outputFormat.lowercase(Locale.ROOT) in SUPPORTED_SUBTITLE_FORMATS) {
            "Choose Original, SRT, VTT, ASS or LRC subtitle output."
        }
        val rootDirectory = Path.of(
            settings.outputDirectory.ifBlank { AppPaths.defaultDownloadDirectory().toString() },
        ).toAbsolutePath().normalize()
        val outputDirectory = rootDirectory.resolve("Subtitles")
        Files.createDirectories(outputDirectory)
        if (!Files.isDirectory(outputDirectory) || !Files.isWritable(outputDirectory)) {
            throw IllegalStateException("The subtitle output folder is not writable: $outputDirectory")
        }

        val result = runStreaming(
            command = buildSubtitleArguments(
                executable = executable,
                url = validUrl,
                outputDirectory = outputDirectory.toString(),
                language = language.trim(),
                includeManual = includeManual,
                includeAutomatic = includeAutomatic,
                outputFormat = outputFormat,
            ),
            recoveryUrl = validUrl,
            onProgress = onProgress,
            onOutputLine = onOutputLine,
        )
        if (result.exitCode != 0) {
            throw IllegalStateException(
                formatFailure(
                    validUrl,
                    result.output,
                    "yt-dlp could not download the selected subtitles.",
                    settings.useCookieProfiles,
                ),
            )
        }
        return outputDirectory.toString()
    }

    internal fun buildSubtitleArguments(
        executable: String,
        url: String,
        outputDirectory: String,
        language: String,
        includeManual: Boolean,
        includeAutomatic: Boolean,
        outputFormat: String,
    ): List<String> {
        val validUrl = validateMediaUrl(url)
        require(includeManual || includeAutomatic) {
            "Choose manual/original subtitles, automatic subtitles, or both."
        }
        require(language.isNotBlank() && language.length <= MAX_SUBTITLE_LANGUAGE_PATTERN_LENGTH) {
            "Enter a valid subtitle language or yt-dlp language pattern."
        }
        val normalizedFormat = outputFormat.lowercase(Locale.ROOT)
        require(normalizedFormat in SUPPORTED_SUBTITLE_FORMATS) {
            "Unsupported subtitle output format."
        }
        require(outputDirectory.isNotBlank()) { "Subtitle output folder is required." }

        return buildList {
            addAll(
                listOf(
                    executable,
                    "--ignore-config",
                    "--newline",
                    "--progress",
                    "--progress-template",
                    "download:KIRIN_PROGRESS:%(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s",
                    "--skip-download",
                ),
            )
            if (includeManual) add("--write-subs")
            if (includeAutomatic) add("--write-auto-subs")
            addAll(listOf("--sub-langs", language))
            if (normalizedFormat != "original") {
                addAll(listOf("--convert-subs", normalizedFormat))
            }
            addAll(
                listOf(
                    "--windows-filenames",
                    "--paths",
                    outputDirectory,
                    "--output",
                    "%(title).180B [%(id)s].%(ext)s",
                    "--no-playlist",
                    "--retries",
                    "3",
                    "--socket-timeout",
                    "20",
                    validUrl,
                ),
            )
        }
    }

    suspend fun executeCustomCommand(
        urls: List<String>,
        templateText: String,
        onProgress: (DownloadProgress) -> Unit = {},
        onOutputLine: (String) -> Unit = {},
    ): String {
        require(templateText.isNotBlank()) { "The selected command template is empty." }
        require(templateText.length <= MAX_CUSTOM_TEMPLATE_CHARS) {
            "The command template exceeds the safe 32 KiB limit."
        }
        val settings = store.loadSettings()
        val executable = resolveExecutable(
            settings.ytDlpExecutable,
            listOf("yt-dlp.exe", "yt-dlp"),
        ) ?: throw IllegalStateException(
            "yt-dlp was not found. Add yt-dlp.exe to runtime/tools or set its path in Settings.",
        )
        val validUrls = urls.map(::validateMediaUrl).distinct()
        require(validUrls.isNotEmpty()) { "Enter at least one valid http or https URL." }
        require(validUrls.size <= MAX_CUSTOM_COMMAND_URLS) {
            "A custom command can process up to $MAX_CUSTOM_COMMAND_URLS URLs at a time."
        }

        val outputDirectory = Path.of(
            settings.outputDirectory.ifBlank { AppPaths.defaultDownloadDirectory().toString() },
        ).toAbsolutePath().normalize()
        Files.createDirectories(outputDirectory)
        if (!Files.isDirectory(outputDirectory) || !Files.isWritable(outputDirectory)) {
            throw IllegalStateException("The custom command output folder is not writable: $outputDirectory")
        }

        val configDirectory = AppPaths.dataDirectory().resolve("commands")
        Files.createDirectories(configDirectory)
        val configFile = Files.createTempFile(configDirectory, "command-", ".conf")
        try {
            Files.writeString(configFile, templateText, StandardCharsets.UTF_8)
            val ffmpeg = resolveExecutable(settings.ffmpegExecutable, listOf("ffmpeg.exe", "ffmpeg"))
            val aria2 = if (settings.aria2Enabled) {
                resolveExecutable(settings.aria2Executable, listOf("aria2c.exe", "aria2c"))
                    ?: throw IllegalStateException(
                        "Aria2 is enabled, but aria2c.exe was not found. Check Settings.",
                    )
            } else null
            val command = buildCustomCommandArguments(
                executable = executable,
                urls = validUrls,
                templateFile = configFile.toString(),
                outputDirectory = outputDirectory.toString(),
                settings = settings,
                ffmpegExecutable = ffmpeg,
                aria2Executable = aria2,
            )
            val result = runStreaming(
                command = command,
                recoveryUrl = validUrls.first(),
                onProgress = onProgress,
                onOutputLine = onOutputLine,
            )
            if (result.exitCode != 0) {
                throw IllegalStateException(
                    formatFailure(
                        validUrls.first(),
                        result.output,
                        "The custom yt-dlp command failed.",
                        settings.useCookieProfiles,
                    ),
                )
            }
            return result.output
        } finally {
            Files.deleteIfExists(configFile)
        }
    }

    internal fun buildCustomCommandArguments(
        executable: String,
        urls: List<String>,
        templateFile: String,
        outputDirectory: String,
        settings: DesktopSettings,
        ffmpegExecutable: String? = null,
        aria2Executable: String? = null,
    ): List<String> {
        require(urls.isNotEmpty()) { "At least one URL is required." }
        require(templateFile.isNotBlank()) { "A command configuration file is required." }
        require(outputDirectory.isNotBlank()) { "A command output folder is required." }
        val base = buildList {
            addAll(
                listOf(
                    executable,
                    "--newline",
                    "--progress",
                    "--progress-template",
                    "download:KIRIN_PROGRESS:%(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s",
                    "--windows-filenames",
                    "--paths",
                    outputDirectory,
                    "--config-locations",
                    templateFile,
                ),
            )
            if (!ffmpegExecutable.isNullOrBlank()) {
                addAll(listOf("--ffmpeg-location", ffmpegExecutable))
            }
        }
        val configured = YtDlpNetworkArguments.applyDownload(base, settings, aria2Executable)
        return configured + urls.map(::validateMediaUrl)
    }

    internal fun parseMetadata(output: String, sourceUrl: String): MediaMetadata {
        val root = json.parseToJsonElement(output).jsonObject
        val formats = root["formats"]?.jsonArrayOrEmpty()?.mapNotNull { value ->
            val format = value as? JsonObject ?: return@mapNotNull null
            val id = format.stringValue("format_id") ?: return@mapNotNull null
            MediaFormat(
                formatId = id,
                ext = format.stringValue("ext"),
                formatNote = format.stringValue("format_note"),
                width = format.doubleValue("width"),
                height = format.doubleValue("height"),
                fps = format.doubleValue("fps"),
                fileSize = format.longValue("filesize"),
                fileSizeApprox = format.longValue("filesize_approx"),
                videoCodec = format.stringValue("vcodec"),
                audioCodec = format.stringValue("acodec"),
                description = format.stringValue("format"),
            )
        }.orEmpty()

        return MediaMetadata(
            id = root.stringValue("id").orEmpty(),
            title = root.stringValue("title")?.takeIf(String::isNotBlank) ?: "Untitled media",
            uploader = root.stringValue("uploader") ?: root.stringValue("channel"),
            extractor = root.stringValue("extractor_key") ?: root.stringValue("extractor"),
            thumbnail = root.stringValue("thumbnail"),
            originalUrl = root.stringValue("webpage_url")
                ?: root.stringValue("original_url")
                ?: sourceUrl,
            durationSeconds = root.doubleValue("duration"),
            formats = formats,
            description = root.stringValue("description").orEmpty().take(MAX_DESCRIPTION_LENGTH),
            tags = root["tags"]?.let { element ->
                runCatching { element.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }
                    .getOrDefault(emptyList())
            }.orEmpty().take(MAX_TAG_COUNT).map { it.take(MAX_TAG_LENGTH) },
            viewCount = root.longValue("view_count"),
            likeCount = root.longValue("like_count"),
            uploadDate = root.stringValue("upload_date")?.takeIf(String::isNotBlank),
            durationString = root.stringValue("duration_string")?.takeIf(String::isNotBlank),
            manualSubtitleLanguages = (root["subtitles"] as? JsonObject)
                ?.keys
                ?.filter(String::isNotBlank)
                ?.sorted()
                .orEmpty(),
            automaticSubtitleLanguages = (root["automatic_captions"] as? JsonObject)
                ?.keys
                ?.filter(String::isNotBlank)
                ?.sorted()
                .orEmpty(),
            chapters = root["chapters"]?.jsonArrayOrEmpty()?.mapNotNull { value ->
                val chapter = value as? JsonObject ?: return@mapNotNull null
                chapter.stringValue("title")?.takeIf(String::isNotBlank)?.take(180)
            }.orEmpty(),
        )
    }

    internal fun buildDownloadArguments(
        executable: String,
        item: DownloadItem,
        settings: DesktopSettings,
        outputDirectory: String,
        ffmpegExecutable: String?,
        aria2Executable: String? = null,
    ): List<String> {
        require((item.sectionStartSeconds == null) == (item.sectionEndSeconds == null)) {
            "Both clip start and end times must be provided."
        }
        val clipStart = item.sectionStartSeconds
        val clipEnd = item.sectionEndSeconds
        if (clipStart != null && clipEnd != null) {
            require(item.kind == MediaKind.VIDEO) { "Only video downloads can be clipped." }
            require(
                clipStart.isFinite() &&
                    clipEnd.isFinite() &&
                    clipStart >= 0.0 &&
                    clipEnd > clipStart,
            ) {
                "Clip end time must be greater than a valid clip start time."
            }
        }
        val hasVideoClip = clipStart != null && clipEnd != null
        val includeAudio = item.includeAudioOverride ?: true
        val splitByChapter = item.splitByChapterOverride ?: settings.splitByChapter
        val customVideoTitle = item.customVideoTitleOverride ?: settings.customVideoTitle
        val profile = item.profilePreset?.takeIf {
            it.id == item.profileId && it.kind == item.kind
        } ?: DownloadProfiles.resolve(
            item.profileId ?: settings.selectedDownloadProfileId,
            item.kind,
            settings.customDownloadProfiles,
        )
        val manualSubtitles = item.manualSubtitlesOverride ?: settings.manualSubtitles
        val automaticSubtitles = item.automaticSubtitlesOverride ?: settings.automaticSubtitles
        val subtitleLanguages = item.subtitleLanguagesOverride
            ?.takeIf(String::isNotBlank)
            ?: settings.subtitleLanguages.trim()
        val hasSubtitles = settings.downloadSubtitles && (manualSubtitles || automaticSubtitles)
        val subtitleFormat = settings.subtitleOutputFormat.trim().lowercase(Locale.ROOT)
        val embedSubtitles = hasSubtitles && settings.embedSubtitles && item.kind == MediaKind.VIDEO
        val requiresStreamMerge = item.kind == MediaKind.VIDEO && includeAudio && item.formatId?.contains('+') == true
        val embedMetadata = settings.embedMetadataOverride ?: profile.embedMetadata
        val embedThumbnail = settings.embedThumbnailOverride ?: profile.embedThumbnail
        val embedChapters = settings.embedChaptersOverride ?: profile.embedChapters
        val requiresFfmpeg = profile.audioFormat != null ||
            (settings.embedSubtitles && hasSubtitles && item.kind == MediaKind.VIDEO) ||
            settings.mergeToMkv ||
            splitByChapter ||
            settings.sponsorBlockEnabled ||
            settings.saveThumbnails ||
            (settings.mergeAudioStreams && includeAudio) ||
            settings.embedMetadataOverride == true ||
            settings.embedThumbnailOverride == true ||
            settings.embedChaptersOverride == true ||
            (hasSubtitles && subtitleFormat != "original") ||
            hasVideoClip ||
            requiresStreamMerge

        if (requiresFfmpeg && ffmpegExecutable.isNullOrBlank()) {
            throw IllegalStateException(
                "This download profile or post-processing option requires FFmpeg. Configure ffmpeg.exe in Settings.",
            )
        }
        require(!settings.embedSubtitles || settings.downloadSubtitles) {
            "Enable Download subtitles before embedding subtitle tracks."
        }
        require(!hasSubtitles || subtitleLanguages.isNotBlank()) {
            "Enter a subtitle language or yt-dlp language pattern."
        }
        require(subtitleFormat in setOf("original", "srt", "vtt", "ass", "lrc")) {
            "Subtitle output must be original, srt, vtt, ass or lrc."
        }

        val selectedFormat = item.formatId?.takeIf(String::isNotBlank)
        val maximumVideoHeight = Regex("height<=([0-9]+)")
            .find(profile.formatSelector)
            ?.groupValues
            ?.getOrNull(1)
        val progressiveFallback = maximumVideoHeight?.let { height ->
            "best[height<=$height][ext=mp4]/best[height<=$height]"
        } ?: "best[ext=mp4]/best"
        val selector = selectedFormat ?: if (
            item.kind == MediaKind.VIDEO &&
            ffmpegExecutable.isNullOrBlank() &&
            profile.formatSelector.contains('+')
        ) {
            progressiveFallback
        } else {
            profile.formatSelector
        }
        val outputTemplate = if (splitByChapter) {
            "%(title).160B [%(id)s] - %(section_number)03d - %(section_title).100B.%(ext)s"
        } else {
            "%(title).180B [%(id)s].%(ext)s"
        }

        val args = mutableListOf(
            executable,
            "--ignore-config",
            "--no-warnings",
            "--newline",
            "--progress",
            "--progress-template",
            "download:KIRIN_PROGRESS:%(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s",
            "--no-mtime",
            "--no-overwrites",
            "--part",
            "--continue",
            "--no-playlist",
            "--windows-filenames",
            "--paths",
            outputDirectory,
            "--output",
            outputTemplate,
            "--print",
            "after_move:KIRIN_FILE:%(filepath)s",
        )
        if (ffmpegExecutable != null) {
            args += listOf("--ffmpeg-location", ffmpegExecutable)
        }
        if (settings.restrictFilenames) args += "--restrict-filenames"
        if (settings.downloadArchiveEnabled) {
            args += listOf(
                "--download-archive",
                AppPaths.dataDirectory().resolve("download-archive.txt").toString(),
            )
        }
        if (settings.mergeAudioStreams && includeAudio) args += "--audio-multistreams"
        if (splitByChapter) args += "--split-chapters"
        if (settings.sponsorBlockEnabled) {
            val categories = settings.sponsorBlockCategories.split(',')
                .map(String::trim)
                .filter(String::isNotBlank)
                .distinct()
            val allowedCategories = setOf(
                "sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "filler",
                "music_offtopic", "poi_highlight", "exclusive_access", "chapter",
            )
            require(categories.isNotEmpty() && categories.all { it in allowedCategories }) {
                "SponsorBlock categories contain an unsupported value."
            }
            args += listOf("--sponsorblock-remove", categories.joinToString(","))
        }
        if (customVideoTitle.isNotBlank()) {
            args += listOf("--replace-in-metadata", "title", ".+", customVideoTitle)
        }

        args += listOf("--format", selector)
        if (hasVideoClip) {
            args += listOf(
                "--download-sections",
                "*${formatSectionTime(clipStart!!)}-${formatSectionTime(clipEnd!!)}",
                "--force-keyframes-at-cuts",
            )
        }
        if (selectedFormat == null && !profile.formatSort.isNullOrBlank()) {
            args += listOf("-S", profile.formatSort)
        }

        if (hasSubtitles) {
            if (automaticSubtitles && !settings.autoTranslatedSubtitles &&
                YouTubeRequestRecovery.isYouTubeUrl(item.url)
            ) {
                args += listOf("--extractor-args", "youtube:skip=translated_subs")
            }
            args += listOf("--sub-langs", subtitleLanguages)
            if (manualSubtitles && (!embedSubtitles || settings.keepSubtitleFiles)) {
                args += "--write-subs"
            }
            if (automaticSubtitles) args += "--write-auto-subs"
            if (subtitleFormat != "original") args += listOf("--convert-subs", subtitleFormat)
            if (embedSubtitles) args += "--embed-subs"
        }

        when (item.kind) {
            MediaKind.VIDEO -> {
                if (embedMetadata && ffmpegExecutable != null) {
                    args += listOf("--embed-metadata", "--no-embed-info-json")
                }
                if (embedThumbnail && ffmpegExecutable != null) args += "--embed-thumbnail"
                if (embedChapters && !splitByChapter && ffmpegExecutable != null) {
                    args += "--embed-chapters"
                }
                val outputContainer = when {
                    embedSubtitles -> "mkv"
                    settings.mergeToMkv -> "mkv"
                    else -> profile.outputContainer
                }
                if (outputContainer != null && ffmpegExecutable != null) {
                    args += listOf("--merge-output-format", outputContainer)
                    if (settings.mergeToMkv) args += listOf("--remux-video", "mkv")
                }
            }
            MediaKind.AUDIO -> {
                val audioFormat = profile.audioFormat ?: settings.audioFormat.takeIf {
                    profile.id == DownloadProfiles.MANUAL && ffmpegExecutable != null
                }
                if (audioFormat != null && ffmpegExecutable != null) {
                    val quality = profile.audioQualityKbps ?: 0
                    args += listOf(
                        "--extract-audio",
                        "--audio-format",
                        audioFormat,
                        "--audio-quality",
                        if (quality == 0) "0" else quality.toString() + "K",
                    )
                }
                if (embedMetadata && ffmpegExecutable != null) {
                    args += listOf("--embed-metadata", "--no-embed-info-json")
                    args += listOf("--parse-metadata", "%(release_year,upload_date)s:%(meta_date)s")
                    args += listOf("--parse-metadata", "%(album,title)s:%(meta_album)s")
                }
                if (embedThumbnail && ffmpegExecutable != null) args += "--embed-thumbnail"
            }
        }

        if (settings.saveThumbnails) args += "--write-thumbnail"
        if (embedThumbnail && ffmpegExecutable != null) {
            args += listOf("--convert-thumbnails", "jpg")
        } else if (settings.saveThumbnails) {
            args += listOf("--convert-thumbnails", "png")
        }
        args += validateMediaUrl(item.url)
        return YtDlpNetworkArguments.applyDownload(args, settings, aria2Executable)
    }
    internal fun formatSectionTime(seconds: Double): String {
        require(seconds.isFinite() && seconds >= 0.0) { "Section time must be a finite non-negative value." }
        val totalSeconds = seconds.toLong()
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val remaining = totalSeconds % 60
        return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, remaining)
    }

    private fun checkExecutable(
        configuredPath: String,
        names: List<String>,
        label: String,
    ): EngineStatus {
        val executable = resolveExecutable(configuredPath, names)
            ?: return EngineStatus(
                false,
                message = label + " was not found. Place it in runtime/tools or configure its path.",
            )

        return runCatching {
            val process = ProcessBuilder(executable, "--version").redirectErrorStream(true).start()
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                destroyProcessTree(process)
                return@runCatching EngineStatus(
                    false,
                    executable = executable,
                    message = label + " did not respond to its version check.",
                )
            }
            val version = process.inputStream.bufferedReader().use { it.readText() }
                .trim().lineSequence().firstOrNull().orEmpty()
            if (process.exitValue() == 0) {
                EngineStatus(true, executable, version, label + " is ready.")
            } else {
                EngineStatus(false, executable, message = label + " could not start: " + version)
            }
        }.getOrElse { error ->
            EngineStatus(
                false,
                executable = executable,
                message = label + " check failed: " + (error.message ?: "unknown error"),
            )
        }
    }

    private fun resolveExecutable(configuredPath: String, names: List<String>): String? {
        if (configuredPath.isNotBlank()) {
            val configured = runCatching {
                Path.of(configuredPath).toAbsolutePath().normalize()
            }.getOrNull()
            return configured?.takeIf { Files.isRegularFile(it) }?.toString()
        }

        val projectDirectory = Path.of("").toAbsolutePath().normalize()
        val dataDirectory = AppPaths.dataDirectory()
        val candidates = buildList {
            names.forEach { name ->
                add(projectDirectory.resolve("runtime").resolve("tools").resolve(name))
                add(dataDirectory.resolve("runtime").resolve("tools").resolve(name))
                add(projectDirectory.resolve("runtime").resolve(name))
            }
        }
        candidates.firstOrNull { Files.isRegularFile(it) }?.let { return it.toString() }

        for (directory in System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator)) {
            if (directory.isBlank()) continue
            for (name in names) {
                val candidate = runCatching { Path.of(directory).resolve(name) }.getOrNull()
                if (candidate != null && Files.isRegularFile(candidate)) return candidate.toString()
            }
        }
        return null
    }

    private fun applyActiveCookieProfile(command: List<String>, settings: DesktopSettings): List<String> {
        if (!settings.useCookieProfiles) return command
        return CookieCommandLine.withCookieFile(command, CookieProfilesStore().getActiveCookieFile())
    }

    private fun formatFailure(url: String, error: String, fallback: String, cookieProfilesEnabled: Boolean): String {
        val detail = error.takeLast(1_800).ifBlank { fallback }
        val guidance = YouTubeRequestRecovery.verificationGuidance(url, detail, cookieProfilesEnabled)
        val withGuidance = if (guidance == null) detail else {
            guidance + "\n\nOriginal yt-dlp error: " + detail
        }
        return extractorHealth.decorateFailure(url, IllegalStateException(withGuidance))
            .message
            ?: withGuidance
    }

    private suspend fun runCapture(
        command: List<String>,
        timeoutSeconds: Long,
        maxStdoutBytes: Int = MAX_METADATA_JSON_BYTES,
        recoveryUrl: String? = null,
    ): ProcessOutput {
        val settings = store.loadSettings()
        val prepared = applyActiveCookieProfile(YtDlpNetworkArguments.applyGeneral(command, settings), settings)
        return YouTubeRequestRecovery.execute(
            url = recoveryUrl,
            command = prepared,
            succeeded = { it.exitCode == 0 },
            diagnostic = {
                listOf(it.stderr, it.stdout).filter(String::isNotBlank)
                    .joinToString("\n").takeLast(MAX_RECOVERY_DIAGNOSTIC_CHARS)
            },
        ) { retry -> runCaptureOnce(retry, timeoutSeconds, maxStdoutBytes) }
    }

    private suspend fun runCaptureOnce(
        command: List<String>,
        timeoutSeconds: Long,
        maxStdoutBytes: Int = MAX_METADATA_JSON_BYTES,
    ): ProcessOutput = suspendCancellableCoroutine { continuation ->
        val process = try {
            ProcessBuilder(command).start()
        } catch (error: Exception) {
            continuation.resumeWithException(
                IllegalStateException("Unable to start yt-dlp: " + error.message, error),
            )
            return@suspendCancellableCoroutine
        }
        continuation.invokeOnCancellation { destroyProcessTree(process) }

        thread(isDaemon = true, name = "kirindl-process-capture") {
            val stdout = AtomicReference<ByteArray?>()
            val stderr = AtomicReference<ByteArray?>()
            val readerFailure = AtomicReference<Exception?>()
            val stdoutReader = thread(isDaemon = true, name = "kirindl-stdout") {
                try {
                    stdout.set(readBounded(process.inputStream, maxStdoutBytes))
                } catch (error: Exception) {
                    readerFailure.compareAndSet(null, error)
                    destroyProcessTree(process)
                }
            }
            val stderrReader = thread(isDaemon = true, name = "kirindl-stderr") {
                try {
                    stderr.set(readBounded(process.errorStream, MAX_STDERR_BYTES))
                } catch (error: Exception) {
                    readerFailure.compareAndSet(null, error)
                    destroyProcessTree(process)
                }
            }

            try {
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    destroyProcessTree(process)
                    throw IllegalStateException("yt-dlp timed out while reading media information.")
                }
                stdoutReader.join(READER_JOIN_MILLIS)
                stderrReader.join(READER_JOIN_MILLIS)
                if (stdoutReader.isAlive || stderrReader.isAlive) {
                    destroyProcessTree(process)
                    throw IOException("yt-dlp output streams did not close cleanly.")
                }
                readerFailure.get()?.let { failure ->
                    throw IOException(failure.message ?: "Could not read yt-dlp output.", failure)
                }
                val result = ProcessOutput(
                    process.exitValue(),
                    String(stdout.get() ?: ByteArray(0), StandardCharsets.UTF_8),
                    String(stderr.get() ?: ByteArray(0), StandardCharsets.UTF_8).trim(),
                )
                if (continuation.isActive) continuation.resume(result)
            } catch (error: Exception) {
                if (process.isAlive) destroyProcessTree(process)
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun readBounded(input: InputStream, maximumBytes: Int): ByteArray {
        val output = ByteArrayOutputStream(minOf(maximumBytes, 64 * 1024))
        input.use { stream ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > maximumBytes.toLong()) {
                    throw IOException("yt-dlp JSON output exceeded the safe size limit.")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private suspend fun runStreaming(
        command: List<String>,
        recoveryUrl: String,
        onProgress: (DownloadProgress) -> Unit,
        onOutputLine: (String) -> Unit = {},
        enableBilibiliRecovery: Boolean = false,
    ): StreamingOutput {
        val settings = store.loadSettings()
        val prepared = applyActiveCookieProfile(YtDlpNetworkArguments.applyGeneral(command, settings), settings)

        if (enableBilibiliRecovery && BilibiliRequestRecovery.handles(recoveryUrl)) {
            val pluginDirectory = BilibiliPlugin().install()
            return BilibiliRequestRecovery.execute(
                url = recoveryUrl,
                command = prepared,
                pluginDirectory = pluginDirectory,
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
                onRetry = onOutputLine,
            ) { retry, observeLine ->
                runStreamingOnce(retry, onProgress, onOutputLine, observeLine)
            }
        }

        return YouTubeRequestRecovery.execute(
            url = recoveryUrl,
            command = prepared,
            succeeded = { it.exitCode == 0 },
            diagnostic = { it.output },
        ) { retry -> runStreamingOnce(retry, onProgress, onOutputLine) }
    }

    private suspend fun runStreamingOnce(
        command: List<String>,
        onProgress: (DownloadProgress) -> Unit,
        onOutputLine: (String) -> Unit,
        observeLine: (String) -> Unit = {},
    ): StreamingOutput = suspendCancellableCoroutine { continuation ->
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (error: Exception) {
            continuation.resumeWithException(
                IllegalStateException("Unable to start yt-dlp: " + error.message, error),
            )
            return@suspendCancellableCoroutine
        }
        continuation.invokeOnCancellation { destroyProcessTree(process) }

        thread(isDaemon = true, name = "kirindl-download-process") {
            try {
                val outputLines = ArrayDeque<String>()
                var outputFile: String? = null
                process.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        runCatching { observeLine(line) }
                        when {
                            line.startsWith("KIRIN_PROGRESS:") -> parseProgress(line)?.let(onProgress)
                            line.startsWith("KIRIN_FILE:") -> {
                                outputFile = line.removePrefix("KIRIN_FILE:").trim()
                                outputFile?.let { path ->
                                    runCatching { onOutputLine("Saved to: " + path.take(MAX_CUSTOM_COMMAND_LINE_CHARS)) }
                                }
                            }
                            line.isNotBlank() -> {
                                val safeLine = line.take(MAX_CUSTOM_COMMAND_LINE_CHARS)
                                runCatching { onOutputLine(safeLine) }
                                outputLines.addLast(safeLine.take(500))
                                while (outputLines.size > 16) outputLines.removeFirst()
                            }
                        }
                    }
                }
                val result = StreamingOutput(
                    process.waitFor(),
                    outputLines.joinToString("\n"),
                    outputFile,
                )
                if (continuation.isActive) continuation.resume(result)
            } catch (error: Exception) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { descendants ->
                descendants.forEach { child -> child.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private fun parseProgress(line: String): DownloadProgress? {
        val parts = line.removePrefix("KIRIN_PROGRESS:").split('|')
        if (parts.size < 5) return null
        return DownloadProgress(
            percent = (parts[0].replace("%", "").trim().toFloatOrNull() ?: 0f).coerceIn(0f, 100f),
            downloadedBytes = parts[1].trim().toLongOrNull() ?: 0L,
            totalBytes = parts[2].trim().toLongOrNull(),
            speed = parts[3].trim().takeUnless { it.isBlank() || it == "NA" },
            eta = parts[4].trim().takeUnless { it.isBlank() || it == "NA" },
        )
    }

    private fun JsonObject.stringValue(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.doubleValue(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.longValue(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull

    private fun kotlinx.serialization.json.JsonElement.jsonArrayOrEmpty(): JsonArray =
        runCatching { jsonArray }.getOrDefault(JsonArray(emptyList()))

    private companion object {
        const val MAX_DESCRIPTION_LENGTH = 100_000
        const val MAX_TAG_COUNT = 200
        const val MAX_TAG_LENGTH = 300
        const val MAX_METADATA_JSON_BYTES = 16 * 1024 * 1024
        const val MAX_COMMENT_JSON_BYTES = 64 * 1024 * 1024
        const val MAX_STDERR_BYTES = 1024 * 1024
        const val COMMENT_FETCH_TIMEOUT_SECONDS = 240L
        const val MAX_COLLECTION_JSON_BYTES = 16 * 1024 * 1024
        const val COLLECTION_BROWSE_TIMEOUT_SECONDS = 60L
        const val READER_JOIN_MILLIS = 5_000L
        const val MAX_RECOVERY_DIAGNOSTIC_CHARS = 64 * 1024
        const val MAX_CUSTOM_TEMPLATE_CHARS = 32 * 1024
        const val MAX_SUBTITLE_LANGUAGE_PATTERN_LENGTH = 200
        val SUPPORTED_SUBTITLE_FORMATS = setOf("original", "srt", "vtt", "ass", "lrc")
        const val MAX_CUSTOM_COMMAND_URLS = 100
        const val MAX_CUSTOM_COMMAND_LINE_CHARS = 2_000
    }

    private data class ProcessOutput(val exitCode: Int, val stdout: String, val stderr: String)
    private data class StreamingOutput(val exitCode: Int, val output: String, val outputFile: String?)
}

internal fun validateMediaUrl(value: String): String {
    val candidate = value.trim()
    val uri = runCatching { URI(candidate) }.getOrElse {
        throw IllegalArgumentException("Enter a valid http or https URL.")
    }
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) {
        throw IllegalArgumentException("Only public http and https media URLs are supported.")
    }
    return candidate
}
