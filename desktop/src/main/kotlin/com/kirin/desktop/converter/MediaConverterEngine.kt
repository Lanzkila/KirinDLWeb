package com.kirin.desktop.converter

import com.kirin.desktop.data.AppPaths
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.engine.YtDlpEngine
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class MediaConverterEngine(
    private val store: DesktopStore = DesktopStore(),
) {
    suspend fun convert(
        input: Path,
        settings: MediaConverterSettings,
        outputDirectory: Path = defaultOutputDirectory(),
        onProgress: (MediaConversionProgress) -> Unit = {},
    ): MediaConversionResult = withContext(Dispatchers.IO) {
        val source = input.toAbsolutePath().normalize()
        if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
            throw IOException("The selected input file does not exist or cannot be read.")
        }
        validateSettings(settings)

        val ffmpeg = YtDlpEngine(store).checkFfmpeg().executable
            ?: throw IOException("FFmpeg was not found. Configure ffmpeg.exe in KirinDL Settings.")
        Files.createDirectories(outputDirectory)
        if (!Files.isDirectory(outputDirectory) || !Files.isWritable(outputDirectory)) {
            throw IOException("The conversion output folder is not writable: " + outputDirectory)
        }

        val duration = probeDuration(source, ffmpeg)
        val output = uniqueOutputPath(outputDirectory, source.fileName.toString(), settings.outputExtension)
        val temporary = Files.createTempFile(
            outputDirectory,
            ".kirindl-convert-" + UUID.randomUUID() + "-",
            ".part." + settings.outputExtension,
        )

        try {
            onProgress(MediaConversionProgress("Preparing", 0f, source.fileName.toString()))
            val processResult = runFfmpeg(
                ffmpeg = ffmpeg,
                arguments = buildCommand(source, temporary, settings),
                durationSeconds = duration,
                onProgress = onProgress,
            )
            if (processResult.exitCode != 0) {
                throw IOException(
                    processResult.output.takeLast(2000).ifBlank {
                        "FFmpeg conversion failed with exit code " + processResult.exitCode + "."
                    },
                )
            }
            if (!Files.isRegularFile(temporary) || Files.size(temporary) <= 0L) {
                throw IOException("FFmpeg finished without creating an output file.")
            }

            try {
                Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, output)
            }
            onProgress(MediaConversionProgress("Done", 1f, output.fileName.toString()))
            MediaConversionResult(source.fileName.toString(), output.toString())
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    internal fun buildCommand(
        input: Path,
        output: Path,
        settings: MediaConverterSettings,
    ): List<String> {
        validateSettings(settings)
        return buildList {
            addAll(listOf("-y", "-hide_banner", "-nostdin", "-loglevel", "error"))
            addAll(listOf("-progress", "pipe:1", "-stats_period", "0.5"))
            settings.trimStartSeconds?.takeIf { it > 0.0 }?.let {
                addAll(listOf("-ss", formatSeconds(it)))
            }
            addAll(listOf("-i", input.toAbsolutePath().normalize().toString()))
            settings.trimEndSeconds?.takeIf { it > 0.0 }?.let {
                addAll(listOf("-to", formatSeconds(it)))
            }

            if (settings.keepMetadata) addAll(listOf("-map_metadata", "0"))
            else addAll(listOf("-map_metadata", "-1"))

            if (settings.outputType == MediaOutputType.AUDIO) {
                addAll(listOf("-map", "0:a:0?", "-vn"))
                settings.audioCodec.ffmpegName?.let { addAll(listOf("-c:a", it)) }
                settings.audioBitrateKbps
                    ?.takeIf { it > 0 && settings.audioCodec != AudioCodec.COPY }
                    ?.let { addAll(listOf("-b:a", it.toString() + "k")) }
                settings.sampleRate?.takeIf { it > 0 }?.let {
                    addAll(listOf("-ar", it.toString()))
                }
                settings.audioChannels?.takeIf { it in 1..8 }?.let {
                    addAll(listOf("-ac", it.toString()))
                }
            } else {
                addAll(listOf("-map", "0:v:0?"))
                if (!settings.removeAudio) addAll(listOf("-map", "0:a?"))
                if (settings.keepSubtitles) addAll(listOf("-map", "0:s?"))

                val videoCodec = if (settings.fastRemux) VideoCodec.COPY else settings.videoCodec
                val audioCodec = if (settings.fastRemux) AudioCodec.COPY else settings.audioCodec
                videoCodec.ffmpegName?.let { addAll(listOf("-c:v", it)) }
                if (!settings.removeAudio) audioCodec.ffmpegName?.let {
                    addAll(listOf("-c:a", it))
                } else {
                    add("-an")
                }

                if (!settings.fastRemux && videoCodec != VideoCodec.COPY) {
                    settings.videoBitrateKbps?.takeIf { it > 0 }?.let {
                        addAll(listOf("-b:v", it.toString() + "k"))
                    }
                    if (settings.videoBitrateKbps == null) {
                        settings.crf?.coerceIn(0, 51)?.let {
                            addAll(listOf("-crf", it.toString()))
                        }
                    }
                    settings.resolutionHeight?.takeIf { it > 0 }?.let {
                        addAll(listOf("-vf", "scale=-2:" + it))
                    }
                    settings.fps?.takeIf { it > 0 }?.let {
                        addAll(listOf("-r", it.toString()))
                    }
                    if (videoCodec == VideoCodec.H264 || videoCodec == VideoCodec.HEVC) {
                        addAll(listOf("-preset", "medium"))
                    }
                }

                if (!settings.removeAudio && audioCodec != AudioCodec.COPY) {
                    settings.audioBitrateKbps?.takeIf { it > 0 }?.let {
                        addAll(listOf("-b:a", it.toString() + "k"))
                    }
                    settings.sampleRate?.takeIf { it > 0 }?.let {
                        addAll(listOf("-ar", it.toString()))
                    }
                    settings.audioChannels?.takeIf { it in 1..8 }?.let {
                        addAll(listOf("-ac", it.toString()))
                    }
                }

                if (settings.keepSubtitles) {
                    when (settings.videoContainer) {
                        VideoContainer.MP4, VideoContainer.MOV ->
                            addAll(listOf("-c:s", "mov_text"))
                        else -> addAll(listOf("-c:s", "copy"))
                    }
                } else {
                    add("-sn")
                }
            }
            add(output.toAbsolutePath().normalize().toString())
        }
    }

    private suspend fun probeDuration(input: Path, ffmpeg: String): Double? =
        withContext(Dispatchers.IO) {
            val executable = resolveFfprobe(ffmpeg) ?: return@withContext null
            val process = runCatching {
                ProcessBuilder(
                    executable,
                    "-v", "error",
                    "-show_entries", "format=duration",
                    "-of", "default=noprint_wrappers=1:nokey=1",
                    input.toString(),
                ).redirectErrorStream(true).start()
            }.getOrNull() ?: return@withContext null
            try {
                if (!process.waitFor(12, TimeUnit.SECONDS)) {
                    destroyProcessTree(process)
                    return@withContext null
                }
                if (process.exitValue() != 0) return@withContext null
                process.inputStream.bufferedReader().use {
                    it.readText().trim().toDoubleOrNull()
                }?.takeIf { it.isFinite() && it > 0.0 }
            } catch (_: Exception) {
                destroyProcessTree(process)
                null
            }
        }

    private fun resolveFfprobe(ffmpeg: String): String? {
        val configuredParent = runCatching { Path.of(ffmpeg).toAbsolutePath().parent }.getOrNull()
        val names = listOf("ffprobe.exe", "ffprobe")
        val candidates = buildList {
            configuredParent?.let { parent -> names.forEach { add(parent.resolve(it)) } }
            names.forEach { add(Path.of("").toAbsolutePath().resolve("runtime/tools").resolve(it)) }
            names.forEach { add(AppPaths.dataDirectory().resolve("runtime/tools").resolve(it)) }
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

    private suspend fun runFfmpeg(
        ffmpeg: String,
        arguments: List<String>,
        durationSeconds: Double?,
        onProgress: (MediaConversionProgress) -> Unit,
    ): ProcessResult = suspendCancellableCoroutine { continuation ->
        val process = try {
            ProcessBuilder(listOf(ffmpeg) + arguments).redirectErrorStream(true).start()
        } catch (error: Exception) {
            continuation.resumeWithException(
                IOException("Unable to start FFmpeg: " + error.message, error),
            )
            return@suspendCancellableCoroutine
        }
        continuation.invokeOnCancellation { destroyProcessTree(process) }

        thread(isDaemon = true, name = "kirindl-ffmpeg-convert") {
            try {
                val logLines = ArrayDeque<String>()
                process.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        when {
                            line.startsWith("out_time=") -> {
                                val elapsed = parseTimestamp(line.substringAfter('='))
                                if (durationSeconds != null && elapsed != null) {
                                    val fraction = (elapsed / durationSeconds)
                                        .toFloat().coerceIn(0f, 0.99f)
                                    onProgress(
                                        MediaConversionProgress(
                                            "Converting",
                                            fraction,
                                            formatDuration(elapsed),
                                        ),
                                    )
                                }
                            }
                            line == "progress=end" ->
                                onProgress(MediaConversionProgress("Finalizing", 0.99f))
                            line.isNotBlank() -> {
                                logLines.addLast(line.take(400))
                                while (logLines.size > MAX_LOG_LINES) logLines.removeFirst()
                            }
                        }
                    }
                }
                val result = ProcessResult(process.waitFor(), logLines.joinToString("\n"))
                if (continuation.isActive) continuation.resume(result)
            } catch (cancelled: CancellationException) {
                destroyProcessTree(process)
                if (continuation.isActive) continuation.resumeWithException(cancelled)
            } catch (error: Exception) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun validateSettings(settings: MediaConverterSettings) {
        if (settings.videoBitrateKbps != null && settings.videoBitrateKbps !in 1..200_000) {
            throw IllegalArgumentException("Video bitrate must be between 1 and 200000 kbps.")
        }
        if (settings.audioBitrateKbps != null && settings.audioBitrateKbps !in 1..1_500) {
            throw IllegalArgumentException("Audio bitrate must be between 1 and 1500 kbps.")
        }
        if (settings.resolutionHeight != null && settings.resolutionHeight !in 1..8_640) {
            throw IllegalArgumentException("Resolution height must be between 1 and 8640.")
        }
        if (settings.fps != null && settings.fps !in 1..240) {
            throw IllegalArgumentException("FPS must be between 1 and 240.")
        }
        if (settings.crf != null && settings.crf !in 0..51) {
            throw IllegalArgumentException("CRF must be between 0 and 51.")
        }
        if (settings.sampleRate != null && settings.sampleRate !in 8_000..384_000) {
            throw IllegalArgumentException("Sample rate must be between 8000 and 384000 Hz.")
        }
        if (settings.audioChannels != null && settings.audioChannels !in 1..8) {
            throw IllegalArgumentException("Audio channels must be between 1 and 8.")
        }
        if (settings.trimStartSeconds != null &&
            (!settings.trimStartSeconds.isFinite() || settings.trimStartSeconds < 0.0)
        ) {
            throw IllegalArgumentException("Trim start must be a finite non-negative time.")
        }
        if (settings.trimEndSeconds != null &&
            (!settings.trimEndSeconds.isFinite() || settings.trimEndSeconds <= 0.0)
        ) {
            throw IllegalArgumentException("Trim end must be a finite positive time.")
        }
        if (settings.trimStartSeconds != null && settings.trimEndSeconds != null &&
            settings.trimEndSeconds <= settings.trimStartSeconds
        ) {
            throw IllegalArgumentException("Trim end must be greater than trim start.")
        }
        if (settings.outputType == MediaOutputType.AUDIO &&
            settings.audioCodec == AudioCodec.COPY &&
            settings.audioContainer in setOf(AudioContainer.MP3, AudioContainer.FLAC, AudioContainer.WAV)
        ) {
            throw IllegalArgumentException(
                "Copy mode is not compatible with this audio container. Choose a matching codec or encoder.",
            )
        }
    }

    private fun uniqueOutputPath(directory: Path, sourceName: String, extension: String): Path {
        val safeBase = sanitizeFileName(sourceName.substringBeforeLast('.', sourceName))
        var candidate = directory.resolve(safeBase + "." + extension)
        var index = 1
        while (Files.exists(candidate)) {
            candidate = directory.resolve(safeBase + " (" + index + ")." + extension)
            index++
        }
        return candidate
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { children ->
                children.forEach { it.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private fun parseTimestamp(value: String): Double? {
        val match = TIMESTAMP.matchEntire(value.trim()) ?: return null
        val hours = match.groupValues[1].toDoubleOrNull() ?: return null
        val minutes = match.groupValues[2].toDoubleOrNull() ?: return null
        val seconds = match.groupValues[3].toDoubleOrNull() ?: return null
        return hours * 3600.0 + minutes * 60.0 + seconds
    }

    private fun formatDuration(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0L)
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val remaining = total % 60L
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, remaining)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, remaining)
        }
    }

    private fun formatSeconds(value: Double): String = String.format(Locale.US, "%.3f", value)

    companion object {
        private const val MAX_LOG_LINES = 16
        private val TIMESTAMP = Regex("""^(\d{2,}):(\d{2}):(\d{2}(?:\.\d+)?)$""")

        fun defaultOutputDirectory(): Path =
            Path.of(System.getProperty("user.home"), "Downloads", "KirinDL", "Media Converter")

        fun sanitizeFileName(value: String): String {
            val cleaned = value.map { character ->
                if (character in "<>:/\\|?*" || character.isISOControl()) '_' else character
            }.joinToString("")
                .trim()
                .trimEnd('.')
                .take(120)
                .ifBlank { "KirinDL-converted" }
            val reserved = setOf(
                "CON", "PRN", "AUX", "NUL",
                "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
                "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
            )
            return if (cleaned.uppercase(Locale.ROOT) in reserved) "_" + cleaned else cleaned
        }
    }

    private data class ProcessResult(val exitCode: Int, val output: String)
}
