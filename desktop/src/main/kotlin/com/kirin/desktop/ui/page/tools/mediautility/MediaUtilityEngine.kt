package com.kirin.desktop.ui.page.tools.mediautility

import com.kirin.desktop.data.AppPaths
import com.kirin.desktop.data.DesktopStore
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class MediaTrackInfo(
    val index: Int,
    val type: String,
    val codec: String,
    val detail: String,
)

data class MediaInspection(
    val name: String,
    val sizeBytes: Long?,
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val bitrate: Long?,
    val tracks: List<MediaTrackInfo>,
)

data class MetadataEdits(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val genre: String = "",
    val removeExisting: Boolean = false,
)

data class ChapterMark(
    val title: String,
    val startSeconds: Double,
    val endSeconds: Double,
)

class MediaUtilityEngine(
    private val store: DesktopStore = DesktopStore(),
    private val processTimeoutSeconds: Long = 30 * 60L,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun inspect(input: Path): MediaInspection = withContext(Dispatchers.IO) {
        val source = requireReadableMedia(input)
        val ffprobe = resolveFfprobe()
            ?: throw IOException("FFprobe was not found. Place ffprobe.exe beside ffmpeg.exe, in runtime/tools, or on PATH.")
        val result = runProcess(
            buildProbeCommand(ffprobe, source),
            timeoutSeconds = PROBE_TIMEOUT_SECONDS,
            maxOutputBytes = MAX_PROBE_OUTPUT_BYTES,
        )
        if (result.exitCode != 0) {
            throw IOException(result.output.takeLast(MAX_ERROR_CHARS).ifBlank {
                "FFprobe could not inspect this media file."
            })
        }
        parseInspection(source, result.output)
    }

    suspend fun editMetadata(
        input: Path,
        edits: MetadataEdits,
        artwork: Path? = null,
    ): Path = withContext(Dispatchers.IO) {
        val source = requireReadableMedia(input)
        val ffmpeg = resolveFfmpeg()
            ?: throw IOException("FFmpeg was not found. Configure ffmpeg.exe in KirinDL Settings.")

        if (artwork != null) {
            require(Files.isRegularFile(artwork) && Files.isReadable(artwork)) {
                "The selected artwork file does not exist or cannot be read."
            }
            require(fileExtension(source) in AUDIO_ARTWORK_EXTENSIONS) {
                "Cover artwork replacement is supported for audio files only."
            }
        }

        val outputDirectory = AppPaths.defaultDownloadDirectory().resolve("Metadata Editor")
        ensureWritableDirectory(outputDirectory)
        val output = uniqueOutputPath(outputDirectory, source, "metadata")
        val temporary = createTemporaryOutput(outputDirectory, output.fileName.toString())

        try {
            val result = runProcess(
                buildMetadataCommand(ffmpeg, source, temporary, edits, artwork),
                timeoutSeconds = processTimeoutSeconds,
            )
            ensureOutput(result, temporary, "FFmpeg metadata edit")
            moveIntoPlace(temporary, output)
            output
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    suspend fun readChapters(input: Path): List<ChapterMark> = withContext(Dispatchers.IO) {
        val source = requireReadableMedia(input)
        val ffprobe = resolveFfprobe()
            ?: throw IOException("FFprobe was not found. Place ffprobe.exe beside ffmpeg.exe, in runtime/tools, or on PATH.")
        val result = runProcess(
            buildProbeCommand(ffprobe, source),
            timeoutSeconds = PROBE_TIMEOUT_SECONDS,
            maxOutputBytes = MAX_PROBE_OUTPUT_BYTES,
        )
        if (result.exitCode != 0) {
            throw IOException(result.output.takeLast(MAX_ERROR_CHARS).ifBlank {
                "FFprobe could not read embedded chapters."
            })
        }
        parseChapters(result.output)
    }

    suspend fun makeClip(
        input: Path,
        startSeconds: Double,
        endSeconds: Double,
        label: String? = null,
    ): Path = withContext(Dispatchers.IO) {
        validateClipRange(startSeconds, endSeconds)
        val source = requireReadableMedia(input)
        val ffmpeg = resolveFfmpeg()
            ?: throw IOException("FFmpeg was not found. Configure ffmpeg.exe in KirinDL Settings.")
        val outputDirectory = AppPaths.defaultDownloadDirectory().resolve("Clips")
        ensureWritableDirectory(outputDirectory)
        val output = uniqueOutputPath(outputDirectory, source, label ?: "clip")
        val temporary = createTemporaryOutput(outputDirectory, output.fileName.toString())

        try {
            val result = runProcess(
                buildClipCommand(ffmpeg, source, temporary, startSeconds, endSeconds),
                timeoutSeconds = processTimeoutSeconds,
            )
            ensureOutput(result, temporary, "FFmpeg clip creation")
            moveIntoPlace(temporary, output)
            output
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    suspend fun splitChapters(input: Path, chapters: List<ChapterMark>): List<Path> =
        withContext(Dispatchers.IO) {
            require(chapters.isNotEmpty()) { "No chapters are available to split." }
            require(chapters.size <= MAX_CHAPTERS_PER_SPLIT) {
                "A single split operation is limited to " + MAX_CHAPTERS_PER_SPLIT + " chapters."
            }
            chapters.forEach { validateClipRange(it.startSeconds, it.endSeconds) }

            val source = requireReadableMedia(input)
            val ffmpeg = resolveFfmpeg()
                ?: throw IOException("FFmpeg was not found. Configure ffmpeg.exe in KirinDL Settings.")
            val outputDirectory = AppPaths.defaultDownloadDirectory().resolve("Clips")
            ensureWritableDirectory(outputDirectory)
            val createdOutputs = mutableListOf<Path>()

            try {
                chapters.forEachIndexed { index, chapter ->
                    currentCoroutineContext().ensureActive()
                    val label = chapter.title.ifBlank { "Chapter " + (index + 1) }
                    val output = uniqueOutputPath(outputDirectory, source, label)
                    val temporary = createTemporaryOutput(outputDirectory, output.fileName.toString())
                    try {
                        val result = runProcess(
                            buildClipCommand(
                                ffmpeg, source, temporary,
                                chapter.startSeconds, chapter.endSeconds,
                            ),
                            timeoutSeconds = processTimeoutSeconds,
                        )
                        ensureOutput(result, temporary, "FFmpeg chapter split")
                        moveIntoPlace(temporary, output)
                        createdOutputs.add(output)
                    } finally {
                        Files.deleteIfExists(temporary)
                    }
                }
                createdOutputs.toList()
            } catch (error: Throwable) {
                createdOutputs.forEach { path -> runCatching { Files.deleteIfExists(path) } }
                throw error
            }
        }

    internal fun buildProbeCommand(ffprobe: String, input: Path): List<String> = listOf(
        ffprobe,
        "-v", "error",
        "-show_format",
        "-show_streams",
        "-show_chapters",
        "-of", "json",
        input.toAbsolutePath().normalize().toString(),
    )

    internal fun parseInspection(input: Path, output: String): MediaInspection {
        val root = json.parseToJsonElement(output).jsonObject
        val format = root.objectValue("format")
        val streams = root.arrayValue("streams").mapNotNull { it as? JsonObject }
        val size = format.longValue("size")?.takeIf { it >= 0L }
            ?: runCatching { Files.size(input) }.getOrNull()?.takeIf { it >= 0L }
        val video = streams.firstOrNull { it.stringValue("codec_type") == "video" }
        val duration = format.doubleValue("duration")
            ?: streams.mapNotNull { it.doubleValue("duration") }.maxOrNull()

        val tracks = streams.mapIndexed { index, stream ->
            val codecType = stream.stringValue("codec_type").orEmpty()
            val type = when (codecType) {
                "video" -> "Video"
                "audio" -> "Audio"
                "subtitle" -> "Subtitle"
                else -> "Other"
            }
            val details = buildList {
                val width = stream.longValue("width")?.takeIf { it > 0L }
                val height = stream.longValue("height")?.takeIf { it > 0L }
                if (width != null && height != null) add(width.toString() + "x" + height)
                stream.stringValue("avg_frame_rate")
                    ?.takeIf { it != "0/0" }
                    ?.let(::frameRate)
                    ?.let { add(it + " fps") }
                stream.longValue("bit_rate")?.takeIf { it > 0L }?.let {
                    add((it / 1000L).toString() + " kbps")
                }
                stream.longValue("sample_rate")?.takeIf { it > 0L }?.let { add(it.toString() + " Hz") }
                stream.longValue("channels")?.takeIf { it > 0L }?.let { add(it.toString() + " ch") }
                stream.objectValue("tags").stringValue("language")
                    ?.takeIf(String::isNotBlank)
                    ?.let(::add)
                stream.stringValue("profile")?.takeIf(String::isNotBlank)?.let(::add)
            }.joinToString(" • ")
            MediaTrackInfo(
                index = index,
                type = type,
                codec = stream.stringValue("codec_name")?.takeIf(String::isNotBlank) ?: "unknown",
                detail = details,
            )
        }

        val bitrate = format.longValue("bit_rate")?.takeIf { it > 0L }
            ?: streams.mapNotNull { it.longValue("bit_rate") }.maxOrNull()?.takeIf { it > 0L }

        return MediaInspection(
            name = input.fileName?.toString() ?: input.toString(),
            sizeBytes = size,
            durationMs = duration?.takeIf { it.isFinite() && it >= 0.0 }?.let { (it * 1000.0).toLong() },
            width = video?.longValue("width")?.toIntOrNullSafe(),
            height = video?.longValue("height")?.toIntOrNullSafe(),
            bitrate = bitrate,
            tracks = tracks,
        )
    }

    internal fun parseChapters(output: String): List<ChapterMark> {
        val root = json.parseToJsonElement(output).jsonObject
        return root.arrayValue("chapters").mapNotNull { element ->
            val chapter = element as? JsonObject ?: return@mapNotNull null
            val ratio = parseTimeBase(chapter.stringValue("time_base").orEmpty())
            val start = chapter.doubleValue("start_time")
                ?: chapter.longValue("start")?.toDouble()?.times(ratio)
            val end = chapter.doubleValue("end_time")
                ?: chapter.longValue("end")?.toDouble()?.times(ratio)
            if (start == null || end == null ||
                !start.isFinite() || !end.isFinite() ||
                start < 0.0 || end <= start
            ) return@mapNotNull null

            val title = chapter.objectValue("tags").stringValue("title")
                ?.takeIf(String::isNotBlank)
                ?: "Chapter " + ((chapter.intValue("id") ?: 0) + 1)
            ChapterMark(title, start, end)
        }.sortedBy(ChapterMark::startSeconds).take(MAX_CHAPTERS_PER_SPLIT)
    }

    internal fun buildMetadataCommand(
        ffmpeg: String,
        input: Path,
        output: Path,
        edits: MetadataEdits,
        artwork: Path? = null,
    ): List<String> = buildList {
        addAll(listOf(ffmpeg, "-y", "-hide_banner", "-nostdin", "-loglevel", "error"))
        addAll(listOf("-i", input.toAbsolutePath().normalize().toString()))
        if (artwork != null) {
            addAll(listOf("-i", artwork.toAbsolutePath().normalize().toString()))
            addAll(listOf("-map", "0:a?", "-map", "1:v:0"))
            addAll(listOf("-c:a", "copy", "-c:v", "mjpeg"))
            addAll(listOf("-disposition:v:0", "attached_pic"))
        } else {
            addAll(listOf("-map", "0", "-c", "copy"))
        }
        if (edits.removeExisting) addAll(listOf("-map_metadata", "-1"))
        else addAll(listOf("-map_metadata", "0"))

        edits.title.cleanMetadataValue()?.let { addAll(listOf("-metadata", "title=" + it)) }
        edits.artist.cleanMetadataValue()?.let { addAll(listOf("-metadata", "artist=" + it)) }
        edits.album.cleanMetadataValue()?.let { addAll(listOf("-metadata", "album=" + it)) }
        edits.year.cleanMetadataValue()?.let { addAll(listOf("-metadata", "date=" + it)) }
        edits.genre.cleanMetadataValue()?.let { addAll(listOf("-metadata", "genre=" + it)) }
        add(output.toAbsolutePath().normalize().toString())
    }

    internal fun buildClipCommand(
        ffmpeg: String,
        input: Path,
        output: Path,
        startSeconds: Double,
        endSeconds: Double,
    ): List<String> {
        validateClipRange(startSeconds, endSeconds)
        return listOf(
            ffmpeg,
            "-y",
            "-hide_banner",
            "-nostdin",
            "-loglevel", "error",
            "-ss", formatSeconds(startSeconds),
            "-i", input.toAbsolutePath().normalize().toString(),
            "-t", formatSeconds(endSeconds - startSeconds),
            "-map", "0",
            "-c", "copy",
            "-avoid_negative_ts", "make_zero",
            output.toAbsolutePath().normalize().toString(),
        )
    }

    private suspend fun runProcess(
        command: List<String>,
        timeoutSeconds: Long,
        maxOutputBytes: Int = MAX_PROCESS_OUTPUT_BYTES,
    ): ProcessOutput = suspendCancellableCoroutine { continuation ->
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (error: Exception) {
            continuation.resumeWithException(
                IOException("Unable to start " + Path.of(command.first()).fileName + ": " + error.message, error),
            )
            return@suspendCancellableCoroutine
        }

        continuation.invokeOnCancellation { destroyProcessTree(process) }

        thread(isDaemon = true, name = "kirindl-media-utility") {
            val bytes = AtomicReference<ByteArray?>()
            val readerFailure = AtomicReference<Exception?>()
            val reader = thread(isDaemon = true, name = "kirindl-media-utility-output") {
                try {
                    bytes.set(readBounded(process.inputStream, maxOutputBytes))
                } catch (error: Exception) {
                    readerFailure.compareAndSet(null, error)
                    destroyProcessTree(process)
                }
            }

            try {
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    destroyProcessTree(process)
                    throw IOException("Media utility process timed out after " + timeoutSeconds + " seconds.")
                }
                reader.join(READER_JOIN_MILLIS)
                if (reader.isAlive) {
                    destroyProcessTree(process)
                    throw IOException("Media utility output stream did not close cleanly.")
                }
                readerFailure.get()?.let { throw it }
                val result = ProcessOutput(
                    process.exitValue(),
                    String(bytes.get() ?: ByteArray(0), StandardCharsets.UTF_8).trim(),
                )
                if (continuation.isActive) continuation.resume(result)
            } catch (cancelled: CancellationException) {
                destroyProcessTree(process)
                if (continuation.isActive) continuation.resumeWithException(cancelled)
            } catch (error: Exception) {
                destroyProcessTree(process)
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun resolveFfmpeg(): String? {
        val configured = store.loadSettings().ffmpegExecutable
        if (configured.isNotBlank()) {
            val path = runCatching { Path.of(configured).toAbsolutePath().normalize() }.getOrNull()
            if (path != null && Files.isRegularFile(path)) return path.toString()
        }
        return resolveFromSearchPaths(listOf("ffmpeg.exe", "ffmpeg"))
    }

    private fun resolveFfprobe(): String? {
        val configuredFfmpeg = store.loadSettings().ffmpegExecutable
        val configuredDirectory = runCatching {
            Path.of(configuredFfmpeg).toAbsolutePath().normalize().parent
        }.getOrNull()
        val names = listOf("ffprobe.exe", "ffprobe")
        val candidates = buildList {
            configuredDirectory?.let { directory -> names.forEach { add(directory.resolve(it)) } }
            names.forEach { add(Path.of("").toAbsolutePath().resolve("runtime/tools").resolve(it)) }
            names.forEach { add(AppPaths.dataDirectory().resolve("runtime/tools").resolve(it)) }
        }
        candidates.firstOrNull { Files.isRegularFile(it) }?.let { return it.toString() }
        return resolveFromPathEnvironment(names)
    }

    private fun resolveFromSearchPaths(names: List<String>): String? {
        val candidates = buildList {
            names.forEach { name ->
                add(Path.of("").toAbsolutePath().resolve("runtime/tools").resolve(name))
                add(AppPaths.dataDirectory().resolve("runtime/tools").resolve(name))
                add(Path.of("").toAbsolutePath().resolve("runtime").resolve(name))
            }
        }
        candidates.firstOrNull { Files.isRegularFile(it) }?.let { return it.toString() }
        return resolveFromPathEnvironment(names)
    }

    private fun resolveFromPathEnvironment(names: List<String>): String? {
        for (directory in System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator)) {
            if (directory.isBlank()) continue
            for (name in names) {
                val candidate = runCatching { Path.of(directory).resolve(name) }.getOrNull()
                if (candidate != null && Files.isRegularFile(candidate)) return candidate.toString()
            }
        }
        return null
    }

    private fun requireReadableMedia(input: Path): Path {
        val source = input.toAbsolutePath().normalize()
        require(Files.isRegularFile(source) && Files.isReadable(source)) {
            "The selected media file does not exist or cannot be read."
        }
        return source
    }

    private fun ensureWritableDirectory(directory: Path) {
        Files.createDirectories(directory)
        if (!Files.isDirectory(directory) || !Files.isWritable(directory)) {
            throw IOException("Output directory is not writable: " + directory)
        }
    }

    private fun uniqueOutputPath(directory: Path, input: Path, label: String): Path {
        val base = sanitizeFileName(input.fileName.toString().substringBeforeLast('.', input.fileName.toString()))
        val suffix = sanitizeFileName(label).take(80)
        val extension = fileExtension(input)
        var candidate = directory.resolve(base + " - " + suffix + "." + extension)
        var index = 1
        while (Files.exists(candidate)) {
            candidate = directory.resolve(base + " - " + suffix + " (" + index + ")." + extension)
            index++
        }
        return candidate
    }

    private fun createTemporaryOutput(directory: Path, outputName: String): Path {
        val extension = outputName.substringAfterLast('.', "mkv")
        return Files.createTempFile(directory, ".kirindl-media-", ".part." + extension)
    }

    private fun ensureOutput(result: ProcessOutput, output: Path, action: String) {
        if (result.exitCode != 0 || !Files.isRegularFile(output) || Files.size(output) <= 0L) {
            Files.deleteIfExists(output)
            throw IOException(
                result.output.takeLast(MAX_ERROR_CHARS).ifBlank {
                    action + " failed with exit code " + result.exitCode + "."
                },
            )
        }
    }

    private fun moveIntoPlace(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
    }

    private fun readBounded(input: java.io.InputStream, maximumBytes: Int): ByteArray {
        val output = ByteArrayOutputStream(minOf(maximumBytes, 64 * 1024))
        input.use { stream ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > maximumBytes.toLong()) {
                    throw IOException("Media utility output exceeded the safe size limit.")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { children ->
                children.forEach { it.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private fun validateClipRange(start: Double, end: Double) {
        require(start.isFinite() && start >= 0.0) {
            "Start time must be finite and 0 seconds or greater."
        }
        require(end.isFinite() && end > start) {
            "End time must be finite and greater than start time."
        }
        require(end <= MAX_CLIP_SECONDS) { "A clip cannot exceed 7 days." }
    }

    private fun parseTimeBase(value: String): Double {
        val parts = value.split('/')
        val numerator = parts.getOrNull(0)?.toDoubleOrNull() ?: return 0.0
        val denominator = parts.getOrNull(1)?.toDoubleOrNull() ?: return 0.0
        if (!numerator.isFinite() || !denominator.isFinite() || numerator <= 0.0 || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }

    private fun frameRate(value: String): String? {
        val parts = value.split('/')
        val numerator = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
        val denominator = parts.getOrNull(1)?.toDoubleOrNull() ?: return null
        if (!numerator.isFinite() || !denominator.isFinite() || denominator <= 0.0) return null
        val fps = numerator / denominator
        return fps.takeIf { it > 0.0 }?.let {
            String.format(Locale.ROOT, "%.2f", it).trimEnd('0').trimEnd('.')
        }
    }

    private fun sanitizeFileName(value: String): String {
        val cleaned = value.map { character ->
            if (character in "<>:/\\|?*" || character.isISOControl()) '_' else character
        }.joinToString("")
            .trim()
            .trimEnd('.', ' ')
            .take(120)
            .ifBlank { "KirinDL" }
        val reserved = setOf(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
        )
        return if (cleaned.uppercase(Locale.ROOT) in reserved) "_" + cleaned else cleaned
    }

    private fun fileExtension(path: Path): String =
        path.fileName.toString().substringAfterLast('.', "mkv")
            .takeIf { it.matches(Regex("[A-Za-z0-9]{1,10}")) }
            ?.lowercase(Locale.ROOT)
            ?: "mkv"

    private fun String.cleanMetadataValue(): String? =
        takeIf { it.isNotBlank() }
            ?.filterNot { it.isISOControl() }
            ?.take(MAX_METADATA_LENGTH)

    private fun formatSeconds(value: Double): String = String.format(Locale.ROOT, "%.3f", value)

    private fun JsonObject.stringValue(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.doubleValue(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.longValue(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.intValue(key: String): Int? =
        longValue(key)?.toIntOrNullSafe()

    private fun JsonObject.objectValue(key: String): JsonObject =
        runCatching { this[key]?.jsonObject }.getOrNull() ?: JsonObject(emptyMap())

    private fun JsonObject.arrayValue(key: String): JsonArray =
        runCatching { this[key]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())

    private fun Long.toIntOrNullSafe(): Int? =
        takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()

    private data class ProcessOutput(val exitCode: Int, val output: String)

    private companion object {
        const val PROBE_TIMEOUT_SECONDS = 90L
        const val READER_JOIN_MILLIS = 5_000L
        const val MAX_PROBE_OUTPUT_BYTES = 16 * 1024 * 1024
        const val MAX_PROCESS_OUTPUT_BYTES = 2 * 1024 * 1024
        const val MAX_ERROR_CHARS = 12_000
        const val MAX_METADATA_LENGTH = 4_096
        const val MAX_CHAPTERS_PER_SPLIT = 200
        const val MAX_CLIP_SECONDS = 7.0 * 24.0 * 60.0 * 60.0
        val AUDIO_ARTWORK_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus")
    }
}
