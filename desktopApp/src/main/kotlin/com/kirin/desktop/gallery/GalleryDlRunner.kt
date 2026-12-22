package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.TimeUnit

enum class GalleryExportFilter(val label: String, val id: Int) {
    ALL("All files", 0),
    IMAGES("Images only", 1),
    VIDEOS("Videos only", 2),
    MEDIA("Images + videos", 3),
}

data class GalleryPreviewItem(
    val id: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String,
    val creator: String,
)

data class GalleryExtractorInfo(
    val supported: Boolean,
    val baseCategory: String,
    val category: String,
    val subcategory: String,
    val className: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String,
    val mediaType: String,
    val isCollection: Boolean,
    val estimatedItemCount: Int?,
    val itemCountExact: Boolean,
    val scannedItemCount: Int,
    val largeGallery: Boolean,
    val cookiesLoaded: Boolean,
    val preflightStatus: String,
    val preflightError: String,
    val previewItems: List<GalleryPreviewItem>,
) {
    val label: String
        get() = listOf(category, subcategory)
            .filter(String::isNotBlank)
            .joinToString(" / ")
            .ifBlank { className }
}

data class GalleryRuntimeDiagnostics(
    val engineVersion: String,
    val pythonVersion: String,
    val requestsVersion: String,
    val readyModules: List<String>,
    val missingOptionalModules: List<String>,
)

data class GalleryDlDownloadResult(
    val engineVersion: String,
    val savedFiles: List<Path>,
    val destinationDirectory: Path,
    val extractorLabel: String,
    val configLoaded: Boolean,
    val cookiesLoaded: Boolean,
) {
    val savedCount: Int get() = savedFiles.size
}

data class GalleryDownloadProgress(
    val completedFiles: Int,
    val estimatedTotal: Int?,
    val stage: String,
)

class GalleryDlRunner(
    private val engine: GalleryDlEngine = GalleryDlEngine(),
    private val configStore: GalleryDlConfigStore = GalleryDlConfigStore(),
    private val preferences: GalleryDlPreferences = GalleryDlPreferences(),
    private val pythonRuntime: GalleryDlPythonRuntime = GalleryDlPythonRuntime(preferences),
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun installOrUpdateEngine(
        onProgress: (String) -> Unit = {},
    ): GalleryDlInstallInfo = engine.installLatest(onProgress)

    suspend fun setupPython(): GalleryPythonRuntimeStatus = pythonRuntime.setup()

    suspend fun runtimeDiagnostics(): GalleryRuntimeDiagnostics = mutex.withLock {
        withContext(Dispatchers.IO) {
            val version = engine.installedVersion()
                ?: throw IllegalStateException("Install Gallery-DL before running diagnostics.")
            val pythonStatus = pythonRuntime.check()
            if (!pythonStatus.ready) {
                throw IllegalStateException(pythonStatus.message)
            }
            configStore.prepare()
            val result = invokeBridge(
                command = listOf(
                    "diagnostics",
                    engine.currentDirectory.toString(),
                ),
                outputDirectory = null,
            )
            val root = parseResult(result)
            if (!root.booleanValue("ok")) {
                throw IOException(root.stringValue("error").ifBlank {
                    "Gallery-DL runtime diagnostics failed."
                })
            }
            GalleryRuntimeDiagnostics(
                engineVersion = root.stringValue("version").ifBlank { version },
                pythonVersion = pythonStatus.version.orEmpty(),
                requestsVersion = pythonStatus.requestsVersion.orEmpty(),
                readyModules = root.stringList("ready"),
                missingOptionalModules = root.stringList("missing_optional"),
            )
        }
    }

    suspend fun inspectUrl(url: String): GalleryExtractorInfo = mutex.withLock {
        withContext(Dispatchers.IO) {
            val normalized = validateGalleryUrl(url)
            val version = engine.installedVersion()
                ?: throw IllegalStateException("Install the Gallery-DL engine first.")
            val python = pythonRuntime.check()
            if (!python.ready) throw IllegalStateException(python.message)

            val paths = configStore.prepare()
            val settings = preferences.load()
            val configPath = if (settings.expertConfigEnabled) paths.configFile.toString() else ""
            val cookiesPath = if (Files.isRegularFile(paths.cookiesFile) &&
                Files.size(paths.cookiesFile) > 0L
            ) paths.cookiesFile.toString() else ""

            val result = invokeBridge(
                command = listOf(
                    "inspect",
                    normalized,
                    engine.currentDirectory.toString(),
                    configPath,
                    cookiesPath,
                    paths.cacheFile.toString(),
                ),
                outputDirectory = null,
            )
            val root = parseResult(result)
            if (!root.booleanValue("ok")) {
                throw IOException(root.stringValue("error").ifBlank {
                    "Gallery-DL could not inspect this URL."
                })
            }

            GalleryExtractorInfo(
                supported = root.booleanValue("supported"),
                baseCategory = root.stringValue("base_category"),
                category = root.stringValue("category"),
                subcategory = root.stringValue("subcategory"),
                className = root.stringValue("class_name"),
                title = root.stringValue("title"),
                author = root.stringValue("author"),
                thumbnailUrl = root.stringValue("thumbnail"),
                mediaType = root.stringValue("media_type"),
                isCollection = root.booleanValue("collection"),
                estimatedItemCount = root["estimated_count"]?.jsonPrimitive?.intOrNull,
                itemCountExact = root.booleanValue("count_exact"),
                scannedItemCount = root.intValue("scanned_count"),
                largeGallery = root.booleanValue("large_gallery"),
                cookiesLoaded = root.booleanValue("cookies_loaded"),
                preflightStatus = root.stringValue("preflight_status").ifBlank { "ready" },
                preflightError = root.stringValue("preflight_error"),
                previewItems = root["preview_items"]?.asJsonArray()?.mapNotNull { element ->
                    val item = element as? JsonObject ?: return@mapNotNull null
                    val itemUrl = item.stringValue("url")
                    if (!isHttpUrl(itemUrl)) return@mapNotNull null
                    GalleryPreviewItem(
                        id = item.stringValue("id").ifBlank { itemUrl },
                        title = item.stringValue("title").ifBlank { itemUrl },
                        url = itemUrl,
                        thumbnailUrl = item.stringValue("thumbnail"),
                        creator = item.stringValue("creator"),
                    )
                }.orEmpty(),
            ).also {
                if (it.supported && it.preflightStatus == "ready") {
                    if (version.isBlank()) throw IllegalStateException("Gallery-DL version marker is empty.")
                }
            }
        }
    }

    suspend fun download(
        url: String,
        estimatedTotal: Int? = null,
        onProgress: (GalleryDownloadProgress) -> Unit = {},
    ): GalleryDlDownloadResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val normalized = validateGalleryUrl(url)
            val version = engine.installedVersion()
                ?: throw IllegalStateException("Install the Gallery-DL engine first.")
            val python = pythonRuntime.check()
            if (!python.ready) throw IllegalStateException(python.message)

            val paths = configStore.prepare()
            val settings = preferences.load()
            val jobsRoot = AppPaths.dataDirectory().resolve("gallery-dl-jobs")
            Files.createDirectories(jobsRoot)
            val jobDirectory = Files.createTempDirectory(
                jobsRoot,
                "job-",
            )
            val outputDirectory = Files.createDirectory(jobDirectory.resolve("output"))
            val logDirectory = Files.createDirectory(jobDirectory.resolve("logs"))
            val jobCookies = copyCookiesToJob(paths.cookiesFile, jobDirectory)
            val configPath = if (settings.expertConfigEnabled) paths.configFile.toString() else ""
            val filter = GalleryExportFilter.entries.firstOrNull { it.id == settings.exportFilter }
                ?: GalleryExportFilter.ALL

            try {
                onProgress(GalleryDownloadProgress(0, estimatedTotal, "Preparing"))
                val raw = invokeBridge(
                    command = listOf(
                        "download",
                        normalized,
                        outputDirectory.toString(),
                        engine.currentDirectory.toString(),
                        configPath,
                        jobCookies?.toString().orEmpty(),
                        paths.cacheFile.toString(),
                    ),
                    outputDirectory = outputDirectory,
                    logDirectory = logDirectory,
                    progressTotal = estimatedTotal,
                    onProgress = onProgress,
                )
                jobCookies?.let { configStore.persistUpdatedCookies(it) }

                val result = parseResult(raw)
                if (!result.booleanValue("ok")) {
                    throw IOException(result.stringValue("error").ifBlank {
                        "Gallery-DL could not download this URL."
                    })
                }

                val safeOutput = outputDirectory.toRealPath()
                val generatedFiles = result.stringList("files").mapNotNull { fileName ->
                    val file = runCatching { Path.of(fileName).toRealPath() }.getOrNull()
                        ?: return@mapNotNull null
                    if (!file.startsWith(safeOutput) || !Files.isRegularFile(file)) {
                        return@mapNotNull null
                    }
                    file
                }.distinct()

                if (generatedFiles.isEmpty()) {
                    throw IOException("Gallery-DL completed but did not produce any safe files.")
                }

                val selectedFiles = filterFiles(generatedFiles, filter)
                if (selectedFiles.isEmpty()) {
                    throw IOException("No downloaded files match the selected export filter: " + filter.label)
                }

                val destination = buildDestination(
                    rootDirectory = Path.of(settings.outputDirectory.ifBlank {
                        defaultOutputDirectory().toString()
                    }),
                    url = normalized,
                    extractorLabel = result.stringValue("extractor"),
                )
                Files.createDirectories(destination)
                if (!Files.isDirectory(destination) || !Files.isWritable(destination)) {
                    throw IOException("Gallery-DL output directory is not writable.")
                }

                val savedFiles = selectedFiles.map { source ->
                    exportFileSafely(source, destination)
                }
                onProgress(GalleryDownloadProgress(savedFiles.size, savedFiles.size, "Done"))

                GalleryDlDownloadResult(
                    engineVersion = result.stringValue("version").ifBlank { version },
                    savedFiles = savedFiles,
                    destinationDirectory = destination,
                    extractorLabel = result.stringValue("extractor"),
                    configLoaded = result.booleanValue("config_loaded"),
                    cookiesLoaded = result.booleanValue("cookies_loaded"),
                )
            } finally {
                jobDirectory.toFile().deleteRecursively()
            }
        }
    }

    fun defaultOutputDirectory(): Path =
        Path.of(System.getProperty("user.home"), "Downloads", "KirinDL", "GalleryDL")

    private fun copyCookiesToJob(source: Path, jobDirectory: Path): Path? {
        if (!Files.isRegularFile(source) || Files.size(source) <= 0L) return null
        val target = jobDirectory.resolve("cookies.txt")
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
        return target
    }

    private suspend fun invokeBridge(
        command: List<String>,
        outputDirectory: Path?,
        logDirectory: Path? = null,
        progressTotal: Int? = null,
        onProgress: (GalleryDownloadProgress) -> Unit = {},
    ): String {
        val executable = pythonRuntime.pythonExecutable()
        val script = pythonRuntime.cliScript()
        val ownsLogDirectory = logDirectory == null
        val logsRoot = AppPaths.dataDirectory()
        Files.createDirectories(logsRoot)
        val effectiveLogDirectory = logDirectory ?: Files.createTempDirectory(logsRoot, "gallery-dl-log-")
        Files.createDirectories(effectiveLogDirectory)
        val stdoutFile = effectiveLogDirectory.resolve("bridge-output.json")
        val stderrFile = effectiveLogDirectory.resolve("bridge-error.log")
        val process = ProcessBuilder(
            listOf(executable.toString(), script.toString()) + command,
        ).redirectOutput(stdoutFile.toFile()).redirectError(stderrFile.toFile()).start()

        try {
            var lastCount = -1
            while (process.isAlive) {
                if (outputDirectory != null) {
                    val count = countOutputFiles(outputDirectory)
                    if (count != lastCount) {
                        lastCount = count
                        onProgress(GalleryDownloadProgress(count, progressTotal, "Downloading"))
                    }
                }
                try {
                    process.waitFor(400, TimeUnit.MILLISECONDS)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw CancellationException("Gallery-DL process was interrupted.")
                }
                currentCoroutineContext().ensureActive()
            }

            val output = readLimitedText(stdoutFile, MAX_BRIDGE_OUTPUT_BYTES)
            if (process.exitValue() != 0) {
                val errorLog = readLimitedText(stderrFile, MAX_ERROR_LOG_BYTES).takeLast(1800)
                throw IOException(
                    errorLog.ifBlank {
                        output.takeLast(1800).ifBlank {
                            "Gallery-DL bridge exited with code " + process.exitValue() + "."
                        }
                    },
                )
            }
            return output.trim()
        } catch (cancelled: CancellationException) {
            destroyProcessTree(process)
            throw cancelled
        } catch (error: Exception) {
            destroyProcessTree(process)
            throw error
        } finally {
            if (process.isAlive) destroyProcessTree(process)
            if (ownsLogDirectory) effectiveLogDirectory.toFile().deleteRecursively()
        }
    }

    private fun countOutputFiles(directory: Path): Int =
        runCatching {
            Files.walk(directory).use { paths ->
                paths.filter { Files.isRegularFile(it) }.limit(MAX_COUNT_SCAN.toLong()).count().toInt()
            }
        }.getOrDefault(0)

    private fun readLimitedText(file: Path, maximumBytes: Int): String {
        if (!Files.isRegularFile(file)) return ""
        val size = Files.size(file)
        if (size > maximumBytes) {
            throw IOException("Gallery-DL bridge output exceeded the " + maximumBytes + " byte limit.")
        }
        return Files.newByteChannel(file).use { channel ->
            val buffer = java.nio.ByteBuffer.allocate(size.toInt())
            while (buffer.hasRemaining() && channel.read(buffer) > 0) Unit
            buffer.flip()
            StandardCharsets.UTF_8.decode(buffer).toString()
        }
    }

    private fun parseResult(raw: String): JsonObject =
        runCatching { json.parseToJsonElement(raw).jsonObject }.getOrElse {
            throw IOException("Gallery-DL returned invalid JSON: " + raw.takeLast(800), it)
        }

    private fun filterFiles(files: List<Path>, filter: GalleryExportFilter): List<Path> =
        when (filter) {
            GalleryExportFilter.ALL -> files
            GalleryExportFilter.IMAGES -> files.filter { it.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in IMAGE_EXTENSIONS }
            GalleryExportFilter.VIDEOS -> files.filter { it.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in VIDEO_EXTENSIONS }
            GalleryExportFilter.MEDIA -> files.filter {
                it.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in IMAGE_EXTENSIONS ||
                    it.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in VIDEO_EXTENSIONS
            }
        }

    private fun buildDestination(rootDirectory: Path, url: String, extractorLabel: String): Path {
        val realUrl = extractHttpUrl(url)
        val uri = URI(realUrl)
        val host = uri.host?.removePrefix("www.").orEmpty()
        val siteName = sanitizePathSegment(host, "Unknown Site")
        val segments = uri.path.split('/').filter(String::isNotBlank)
        val last = segments.lastOrNull().orEmpty()
        val candidate = when {
            last.isNotBlank() && !looksLikeSingleMediaFile(last) -> last
            segments.size >= 2 -> segments[segments.lastIndex - 1]
            else -> queryIdentifier(uri) ?: extractorLabel.ifBlank { "Gallery" }
        }
        Files.createDirectories(rootDirectory)
        val root = rootDirectory.toAbsolutePath().normalize().toRealPath()
        val site = root.resolve(siteName).normalize()
        val gallery = site.resolve(sanitizePathSegment(candidate, "Gallery")).normalize()
        if (!site.startsWith(root) || !gallery.startsWith(root)) {
            throw SecurityException("Gallery-DL output path escaped the configured root.")
        }
        Files.createDirectories(gallery)
        val realSite = site.toRealPath()
        val realGallery = gallery.toRealPath()
        if (!realSite.startsWith(root) || !realGallery.startsWith(root)) {
            throw SecurityException("Gallery-DL output directory resolves outside the configured root.")
        }
        return realGallery
    }

    private fun exportFileSafely(source: Path, destinationDirectory: Path): Path {
        val sourceReal = source.toRealPath()
        val safeRoot = destinationDirectory.toRealPath()
        if (!Files.isRegularFile(sourceReal)) {
            throw IOException("Gallery-DL produced a file that is no longer available.")
        }
        val safeName = safeFileName(sourceReal.fileName.toString())
        var destination = safeRoot.resolve(safeName)
        var index = 1
        while (Files.exists(destination)) {
            val extension = destination.fileName.toString().substringAfterLast('.', "")
            val base = safeName.substringBeforeLast('.', safeName)
            val suffix = if (extension.isBlank()) "" else "." + extension
            destination = safeRoot.resolve(base + " (" + index + ")" + suffix)
            index++
        }

        val temporary = Files.createTempFile(safeRoot, ".gallery-export-", ".tmp")
        try {
            Files.copy(sourceReal, temporary, StandardCopyOption.REPLACE_EXISTING)
            val extension = safeName.substringAfterLast('.', "").takeIf(String::isNotBlank)
            val base = if (extension == null) safeName else safeName.substringBeforeLast('.')
            val suffix = extension?.let { ".$it" }.orEmpty()
            var index = 0
            while (true) {
                val candidateName = if (index == 0) safeName else "$base ($index)$suffix"
                val candidate = safeRoot.resolve(candidateName)
                try {
                    Files.move(temporary, candidate)
                    return candidate
                } catch (_: java.nio.file.FileAlreadyExistsException) {
                    index++
                }
            }
        } finally {
            Files.deleteIfExists(temporary)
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
        private const val MAX_BRIDGE_OUTPUT_BYTES = 16 * 1024 * 1024
        private const val MAX_ERROR_LOG_BYTES = 256 * 1024
        private const val MAX_COUNT_SCAN = 20_000L
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "avif", "bmp", "tif", "tiff", "heic", "heif",
        )
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "webm", "mov", "mkv", "m4v", "avi", "flv", "ts", "mpeg", "mpg",
        )

        fun validateGalleryUrl(value: String): String {
            val input = value.trim()
            if (input.isBlank()) throw IllegalArgumentException("Enter a Gallery-DL URL.")
            val httpIndex = listOf(input.indexOf("https://"), input.indexOf("http://"))
                .filter { it >= 0 }
                .minOrNull()
                ?: throw IllegalArgumentException("Enter a valid HTTP or HTTPS URL.")
            val actualUrl = input.substring(httpIndex)
            val uri = runCatching { URI(actualUrl) }.getOrElse {
                throw IllegalArgumentException("Enter a valid HTTP or HTTPS URL.")
            }
            if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.host.isNullOrBlank()) {
                throw IllegalArgumentException("Enter a valid HTTP or HTTPS URL.")
            }
            return input
        }

        private fun isHttpUrl(value: String): Boolean =
            runCatching {
                val uri = URI(value)
                uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") && !uri.host.isNullOrBlank()
            }.getOrDefault(false)

        private fun extractHttpUrl(value: String): String {
            val index = listOf(value.indexOf("https://"), value.indexOf("http://"))
                .filter { it >= 0 }
                .minOrNull()
                ?: throw IllegalArgumentException("Enter a valid Gallery-DL URL.")
            val url = value.substring(index)
            if (!isHttpUrl(url)) throw IllegalArgumentException("Enter a valid Gallery-DL URL.")
            return url
        }

        private fun queryIdentifier(uri: URI): String? {
            val query = uri.rawQuery ?: return null
            val ids = setOf("id", "gid", "gallery", "album", "post")
            return query.split('&').firstNotNullOfOrNull { part ->
                val key = part.substringBefore('=')
                if (key in ids) part.substringAfter('=', "").takeIf(String::isNotBlank) else null
            }
        }

        private fun looksLikeSingleMediaFile(name: String): Boolean =
            name.substringAfterLast('.', "").lowercase(Locale.ROOT) in
                (IMAGE_EXTENSIONS + VIDEO_EXTENSIONS)

        private fun sanitizePathSegment(value: String, fallback: String): String {
            val sanitized = value.map { character ->
                if (character.isISOControl() || character in "<>:/\\|?*") '_' else character
            }.joinToString("")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trim('.')
                .take(96)
                .trim()
                .trim('.')
            return sanitized.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: fallback
        }

        private fun safeFileName(name: String): String {
            val base = name.substringBeforeLast('.', name)
            val extension = name.substringAfterLast('.', "").takeIf {
                name.contains('.') && it.isNotBlank()
            }.orEmpty()
            val cleanBase = sanitizePathSegment(base, "file").take(120)
            val cleanExtension = sanitizePathSegment(extension, "").replace(".", "").take(20)
            val stem = if (cleanExtension.isBlank()) cleanBase else cleanBase + "." + cleanExtension
            val reserved = setOf(
                "CON", "PRN", "AUX", "NUL",
                "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
                "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
            )
            return if (cleanBase.uppercase(Locale.ROOT) in reserved) "_" + stem else stem
        }
    }
}

private fun JsonObject.stringValue(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.booleanValue(key: String): Boolean =
    this[key]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false

private fun JsonObject.intValue(key: String): Int =
    this[key]?.jsonPrimitive?.intOrNull ?: 0

private fun JsonObject.stringList(key: String): List<String> =
    this[key]?.asJsonArray()?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

private fun kotlinx.serialization.json.JsonElement.asJsonArray(): JsonArray? =
    runCatching { jsonArray }.getOrNull()
