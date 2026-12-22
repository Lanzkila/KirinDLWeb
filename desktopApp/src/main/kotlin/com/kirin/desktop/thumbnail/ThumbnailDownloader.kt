package com.kirin.desktop.thumbnail

import com.kirin.desktop.data.formatByteSize
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

enum class ThumbnailFormat(val label: String, val extension: String) {
    JPG("JPG", "jpg"),
    PNG("PNG", "png"),
    WEBP("WebP", "webp"),
}

enum class ThumbnailQuality(val label: String, val value: Int) {
    ORIGINAL("Original", 100),
    HIGH("High", 92),
    MEDIUM("Medium", 75),
    COMPRESSED("Compressed", 50),
}

data class ThumbnailPreview(
    val videoId: String,
    val sourceUrl: String,
    val imageBytes: ByteArray,
    val image: BufferedImage,
    val width: Int,
    val height: Int,
) {
    val sourceSize: String
        get() = formatByteSize(imageBytes.size.toLong())
}

data class SavedThumbnail(
    val path: Path,
    val size: Long,
)

class ThumbnailDownloader(
    private val maximumDownloadBytes: Long = DEFAULT_MAX_DOWNLOAD_BYTES,
) {
    init {
        require(maximumDownloadBytes in 1..DEFAULT_MAX_DOWNLOAD_BYTES) {
            "Thumbnail download size limit must be between 1 byte and 20 MB."
        }
    }

    fun extractVideoId(value: String): String {
        val uri = parseYoutubeUri(value)
        val host = uri.host.lowercase(Locale.ROOT)
        val videoId = when {
            host == "youtu.be" -> uri.path.trim('/').substringBefore('/')
            uri.path.equals("/watch", ignoreCase = true) -> {
                uri.rawQuery.orEmpty()
                    .split('&')
                    .firstNotNullOfOrNull { parameter ->
                        if (parameter.substringBefore('=') == "v") {
                            parameter.substringAfter('=', "").decodeQueryValue()
                        } else null
                    }.orEmpty()
            }
            else -> {
                val segments = uri.path.split('/').filter(String::isNotBlank)
                val videoSegmentIndex = segments.indexOfFirst {
                    it.lowercase(Locale.ROOT) in VIDEO_PATH_SEGMENTS
                }
                if (videoSegmentIndex >= 0 && videoSegmentIndex + 1 < segments.size) {
                    segments[videoSegmentIndex + 1]
                } else ""
            }
        }

        if (!VIDEO_ID.matches(videoId)) {
            throw IllegalArgumentException("The URL does not contain a valid YouTube video ID.")
        }
        return videoId
    }

    suspend fun fetchPreview(url: String): ThumbnailPreview =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val videoId = extractVideoId(url)
            val candidates = listOf(
                "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            )
            var lastFailure: Exception? = null

            for (candidate in candidates) {
                try {
                    val bytes = downloadImageBytes(candidate)
                    val image = ImageIO.read(ByteArrayInputStream(bytes))
                        ?: throw IOException("YouTube returned an unsupported thumbnail image.")
                    if (candidate.contains("maxresdefault") &&
                        image.width <= 120 && image.height <= 90
                    ) {
                        image.flush()
                        throw IOException("YouTube returned its low-resolution placeholder thumbnail.")
                    }

                    return@withContext ThumbnailPreview(
                        videoId = videoId,
                        sourceUrl = candidate,
                        imageBytes = bytes,
                        image = image,
                        width = image.width,
                        height = image.height,
                    )
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    lastFailure = error
                }
            }

            throw IOException(
                lastFailure?.message ?: "YouTube did not provide a usable thumbnail.",
                lastFailure,
            )
        }

    fun save(
        preview: ThumbnailPreview,
        outputDirectory: Path,
        fileName: String,
        format: ThumbnailFormat,
        quality: ThumbnailQuality,
        ffmpegExecutable: String? = null,
    ): SavedThumbnail {
        if (fileName.isBlank()) throw IllegalArgumentException("Enter an output file name.")
        Files.createDirectories(outputDirectory)
        if (!Files.isDirectory(outputDirectory) || !Files.isWritable(outputDirectory)) {
            throw IOException("The thumbnail output folder is not writable.")
        }

        val safeName = sanitizeFileName(fileName)
            .removeSuffix(".jpg")
            .removeSuffix(".png")
            .removeSuffix(".webp")
            .ifBlank { "thumbnail" }
        val output = uniqueOutputPath(outputDirectory, safeName, format.extension)
        val temporary = Files.createTempFile(outputDirectory, ".kirindl-thumb-", ".tmp")

        try {
            when (format) {
                ThumbnailFormat.JPG -> Files.write(temporary, encodeJpeg(preview, quality))
                ThumbnailFormat.PNG -> Files.write(temporary, encodePng(preview))
                ThumbnailFormat.WEBP -> encodeWebp(preview, quality, ffmpegExecutable, temporary)
            }
            if (!Files.isRegularFile(temporary) || Files.size(temporary) <= 0L) {
                throw IOException("Thumbnail conversion produced an empty file.")
            }
            moveWithoutOverwrite(temporary, output)
            return SavedThumbnail(output, Files.size(output))
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun encodeJpeg(
        preview: ThumbnailPreview,
        quality: ThumbnailQuality,
    ): ByteArray {
        if (quality == ThumbnailQuality.ORIGINAL &&
            preview.sourceUrl.endsWith(".jpg", ignoreCase = true)
        ) {
            return preview.imageBytes
        }

        val rgbImage = BufferedImage(
            preview.image.width,
            preview.image.height,
            BufferedImage.TYPE_INT_RGB,
        )
        val graphics = rgbImage.createGraphics()
        try {
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, rgbImage.width, rgbImage.height)
            graphics.drawImage(preview.image, 0, 0, null)
        } finally {
            graphics.dispose()
        }

        val writer = ImageIO.getImageWritersByFormatName("jpeg").asSequence().firstOrNull()
            ?: throw IOException("The Java runtime does not provide a JPEG encoder.")
        val output = ByteArrayOutputStream()
        try {
            val imageOutput = ImageIO.createImageOutputStream(output)
                ?: throw IOException("Unable to create a JPEG output stream.")
            imageOutput.use {
                writer.output = it
                val parameters = writer.defaultWriteParam
                if (parameters.canWriteCompressed()) {
                    parameters.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    parameters.compressionQuality = quality.value / 100f
                }
                writer.write(null, IIOImage(rgbImage, null, null), parameters)
            }
        } finally {
            writer.dispose()
            rgbImage.flush()
        }
        return output.toByteArray()
    }

    private fun encodePng(preview: ThumbnailPreview): ByteArray {
        val output = ByteArrayOutputStream()
        if (!ImageIO.write(preview.image, "png", output)) {
            throw IOException("The Java runtime does not provide a PNG encoder.")
        }
        return output.toByteArray()
    }

    private fun encodeWebp(
        preview: ThumbnailPreview,
        quality: ThumbnailQuality,
        ffmpegExecutable: String?,
        output: Path,
    ) {
        val ffmpegPath = ffmpegExecutable
            ?.takeIf(String::isNotBlank)
            ?.let { runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull() }
            ?.takeIf { Files.isRegularFile(it) }
            ?: throw IOException("WebP output requires a valid ffmpeg.exe path in Settings.")

        val input = Files.createTempFile(output.parent, ".kirindl-thumb-input-", ".png")
        try {
            Files.write(input, encodePng(preview))
            val command = listOf(
                ffmpegPath.toString(),
                "-y",
                "-hide_banner",
                "-loglevel", "error",
                "-nostdin",
                "-i", input.toString(),
                "-frames:v", "1",
                "-c:v", "libwebp",
                "-quality", quality.value.toString(),
                "-compression_level", "6",
                "-f", "webp",
                output.toString(),
            )
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val messages = ArrayDeque<String>()
            val reader = Thread({
                process.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isNotBlank()) {
                            messages.addLast(line.take(400))
                            while (messages.size > 12) messages.removeFirst()
                        }
                    }
                }
            }, "kirindl-thumbnail-webp").apply {
                isDaemon = true
                start()
            }

            if (!process.waitFor(WEBP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                destroyProcessTree(process)
                throw IOException("FFmpeg timed out while creating the WebP thumbnail.")
            }
            reader.join(3000)
            if (process.exitValue() != 0) {
                throw IOException(
                    messages.joinToString("\n").ifBlank {
                        "FFmpeg WebP encoding failed. Check whether this build includes libwebp."
                    },
                )
            }
        } finally {
            Files.deleteIfExists(input)
        }
    }

    private fun downloadImageBytes(initialUrl: String): ByteArray {
        var currentUri = URI(initialUrl)
        for (redirectIndex in 0..MAX_REDIRECTS) {
            validateThumbnailUri(currentUri)
            val connection = (URL(currentUri.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MILLIS
                readTimeout = READ_TIMEOUT_MILLIS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "image/jpeg,image/png,image/webp")
            }

            try {
                val responseCode = connection.responseCode
                if (responseCode in REDIRECT_CODES) {
                    if (redirectIndex == MAX_REDIRECTS) {
                        throw IOException("Thumbnail server redirected too many times.")
                    }
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Thumbnail redirect did not include a destination.")
                    currentUri = currentUri.resolve(location)
                    continue
                }
                if (responseCode !in 200..299) {
                    throw IOException("Thumbnail request failed with HTTP $responseCode.")
                }

                val contentType = connection.contentType.orEmpty().substringBefore(';')
                    .trim().lowercase(Locale.ROOT)
                if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                    throw IOException("Thumbnail server returned a non-image response.")
                }

                val length = connection.contentLengthLong
                if (length > maximumDownloadBytes) {
                    throw IOException("Thumbnail response exceeds the 20 MB safety limit.")
                }
                return connection.inputStream.use { input ->
                    val capacity = if (length in 1..Int.MAX_VALUE.toLong()) {
                        length.toInt()
                    } else 16 * 1024
                    val output = ByteArrayOutputStream(capacity)
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > maximumDownloadBytes) {
                            throw IOException("Thumbnail response exceeds the 20 MB safety limit.")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Thumbnail redirect could not be completed.")
    }

    private fun parseYoutubeUri(value: String): URI {
        val uri = runCatching { URI(value.trim()) }.getOrElse {
            throw IllegalArgumentException("Enter a valid YouTube video URL.")
        }
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") ||
            host !in YOUTUBE_HOSTS
        ) {
            throw IllegalArgumentException("Only YouTube video URLs are supported.")
        }
        return uri
    }

    private fun validateThumbnailUri(uri: URI) {
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (uri.scheme?.lowercase(Locale.ROOT) != "https" ||
            !(host == "ytimg.com" || host.endsWith(".ytimg.com"))
        ) {
            throw IOException("Thumbnail URL is not hosted on a trusted YouTube image domain.")
        }
    }

    private fun uniqueOutputPath(directory: Path, baseName: String, extension: String): Path {
        var candidate = directory.resolve("$baseName.$extension")
        var index = 1
        while (Files.exists(candidate)) {
            candidate = directory.resolve("$baseName ($index).$extension")
            index++
        }
        return candidate
    }

    private fun moveWithoutOverwrite(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { children ->
                children.forEach { it.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    companion object {
        private const val DEFAULT_MAX_DOWNLOAD_BYTES = 20L * 1024L * 1024L
        private const val MAX_REDIRECTS = 3
        private const val CONNECT_TIMEOUT_MILLIS = 8_000
        private const val READ_TIMEOUT_MILLIS = 15_000
        private const val WEBP_TIMEOUT_SECONDS = 90L
        private const val USER_AGENT = "KirinDL Desktop/3.2.7"
        private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
        private val VIDEO_PATH_SEGMENTS = setOf("shorts", "embed", "v", "live")
        private val YOUTUBE_HOSTS = setOf(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtube-nocookie.com",
            "www.youtube-nocookie.com",
            "youtu.be",
        )
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun sanitizeFileName(value: String): String {
            val cleaned = value.map { character ->
                if (character in "<>:/\\|?*" || character.isISOControl()) '_' else character
            }.joinToString("")
                .trim()
                .trimEnd('.')
                .take(100)
                .ifBlank { "thumbnail" }
            val reserved = setOf(
                "CON", "PRN", "AUX", "NUL",
                "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
                "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
            )
            return if (cleaned.uppercase(Locale.ROOT) in reserved) "_$cleaned" else cleaned
        }
    }
}

private fun String.decodeQueryValue(): String =
    runCatching {
        java.net.URLDecoder.decode(this, StandardCharsets.UTF_8)
    }.getOrDefault(this)
