package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class GalleryDlInstallInfo(
    val version: String,
    val commit: String,
    val installedAt: Long,
)

class GalleryDlEngine(
    private val rootDirectory: Path = AppPaths.dataDirectory().resolve("gallery-dl-engine"),
) {
    private val json = Json { ignoreUnknownKeys = true }

    val currentDirectory: Path
        get() = rootDirectory.resolve(CURRENT_DIRECTORY)

    fun installedVersion(): String? {
        if (!Files.isRegularFile(currentDirectory.resolve("gallery_dl/__init__.py"))) return null
        return readMarker(VERSION_FILE)
    }

    fun installedSource(): String? {
        if (installedVersion() == null) return null
        return readMarker(SOURCE_FILE)
    }

    suspend fun latestMasterCommit(): String = withContext(Dispatchers.IO) {
        resolveMasterCommit()
    }

    suspend fun installLatest(
        onProgress: (String) -> Unit = {},
    ): GalleryDlInstallInfo = withContext(Dispatchers.IO) {
        Files.createDirectories(rootDirectory)
        val commit = resolveMasterCommit()
        val shortCommit = commit.take(12)
        val archiveFile = rootDirectory.resolve("gallery-dl-" + shortCommit + ".zip")
        val stageDirectory = rootDirectory.resolve("stage-" + UUID.randomUUID())

        try {
            onProgress("Downloading Gallery-DL source")
            downloadArchive(commit, archiveFile)

            onProgress("Extracting Gallery-DL package")
            extractPackageSafely(archiveFile, stageDirectory)
            val initFile = stageDirectory.resolve("gallery_dl/__init__.py")
            if (!Files.isRegularFile(initFile)) {
                throw IOException("Codeberg archive does not contain the gallery_dl package.")
            }

            val version = detectPackageVersion(stageDirectory) ?: "codeberg-" + shortCommit
            onProgress("Installing Gallery-DL " + version)
            installStagedEngine(stageDirectory)
            writeMarker(VERSION_FILE, version)
            writeMarker(SOURCE_FILE, "codeberg:" + commit)
            onProgress("Gallery-DL engine installed")
            GalleryDlInstallInfo(version, commit, System.currentTimeMillis())
        } finally {
            Files.deleteIfExists(archiveFile)
            stageDirectory.toFile().deleteRecursively()
        }
    }

    private fun resolveMasterCommit(): String {
        val connection = openCodebergConnection(BRANCH_METADATA_URL)
        val metadata = try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IOException("Codeberg branch request failed (HTTP " + status + ").")
            }
            connection.inputStream.use { input ->
                input.readNBytes(MAX_METADATA_BYTES + 1).also {
                    if (it.size > MAX_METADATA_BYTES) {
                        throw IOException("Codeberg branch metadata exceeded its size limit.")
                    }
                }.toString(StandardCharsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }

        val commitObject = runCatching {
            json.parseToJsonElement(metadata).jsonObject["commit"]?.jsonObject
        }.getOrNull() ?: throw IOException("Codeberg branch response has no commit metadata.")
        val commit = (
            commitObject["id"]?.jsonPrimitive?.contentOrNull
                ?: commitObject["sha"]?.jsonPrimitive?.contentOrNull
                ?: ""
            ).lowercase()

        if (!COMMIT_PATTERN.matches(commit)) {
            throw IOException("Codeberg returned an invalid gallery-dl commit ID.")
        }
        return commit
    }

    private fun downloadArchive(commit: String, destination: Path) {
        val archiveUrl = ARCHIVE_BASE_URL + commit + ".zip"
        val connection = openCodebergConnection(archiveUrl)
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IOException("Codeberg source archive failed (HTTP " + status + ").")
            }
            val contentLength = connection.contentLengthLong
            if (contentLength > MAX_ARCHIVE_BYTES) {
                throw IOException("Gallery-DL source archive is larger than the 100 MB limit.")
            }

            connection.inputStream.use { input ->
                Files.newOutputStream(destination).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_ARCHIVE_BYTES) {
                            throw IOException("Gallery-DL source archive exceeded the 100 MB limit.")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!Files.isRegularFile(destination) || Files.size(destination) <= 0L) {
                throw IOException("Gallery-DL source archive download produced no data.")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openCodebergConnection(initialUrl: String): HttpURLConnection {
        var current = URI(initialUrl)
        repeat(MAX_REDIRECTS + 1) { index ->
            if (current.scheme != "https" || current.host?.lowercase() != CODEBERG_HOST) {
                throw IOException("Gallery-DL update URL is not on the trusted Codeberg host.")
            }
            val connection = (URL(current.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MILLIS
                readTimeout = READ_TIMEOUT_MILLIS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, application/zip, application/octet-stream")
            }

            val status = try {
                connection.responseCode
            } catch (error: Exception) {
                connection.disconnect()
                throw IOException("Could not contact Codeberg: " + error.message, error)
            }

            if (status in REDIRECT_CODES) {
                if (index == MAX_REDIRECTS) {
                    connection.disconnect()
                    throw IOException("Codeberg redirected the request too many times.")
                }
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Codeberg redirect did not include a destination.")
                }
                current = current.resolve(location)
            } else {
                return connection
            }
        }
        throw IOException("Could not follow Codeberg redirect.")
    }

    private fun extractPackageSafely(archive: Path, stageDirectory: Path) {
        stageDirectory.toFile().deleteRecursively()
        Files.createDirectories(stageDirectory)
        val safeRoot = stageDirectory.toRealPath()
        var extractedFileCount = 0
        var extractedBytes = 0L

        ZipInputStream(Files.newInputStream(archive).buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val normalizedEntry = entry.name.replace('\\', '/')
                val markerIndex = normalizedEntry.indexOf(PACKAGE_MARKER)

                if (markerIndex >= 0) {
                    val relativeName = normalizedEntry.substring(markerIndex)
                    val output = stageDirectory.resolve(relativeName).normalize()
                    if (!output.startsWith(stageDirectory.normalize())) {
                        throw SecurityException("Unsafe path in Gallery-DL archive.")
                    }

                    if (entry.isDirectory) {
                        Files.createDirectories(output)
                    } else {
                        extractedFileCount++
                        if (extractedFileCount > MAX_PACKAGE_FILES) {
                            throw IOException("Gallery-DL archive contains too many package files.")
                        }
                        Files.createDirectories(output.parent)
                        Files.newOutputStream(output).use { target ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                extractedBytes += count
                                if (extractedBytes > MAX_EXTRACTED_BYTES) {
                                    throw IOException("Extracted Gallery-DL package exceeded the 100 MB limit.")
                                }
                                target.write(buffer, 0, count)
                            }
                        }
                        val realOutput = output.toRealPath()
                        if (!realOutput.startsWith(safeRoot)) {
                            throw SecurityException("Gallery-DL archive attempted to escape its staging folder.")
                        }
                    }
                }
                zip.closeEntry()
            }
        }

        if (extractedFileCount == 0) {
            throw IOException("No gallery_dl package files were found in the Codeberg archive.")
        }
    }

    private fun detectPackageVersion(stageDirectory: Path): String? {
        val candidates = listOf(
            stageDirectory.resolve("gallery_dl/version.py"),
            stageDirectory.resolve("gallery_dl/__init__.py"),
        )
        for (file in candidates) {
            if (!Files.isRegularFile(file)) continue
            val content = runCatching { Files.readString(file) }.getOrNull() ?: continue
            val match = VERSION_PATTERN.find(content) ?: continue
            return match.groupValues.getOrNull(1)?.takeIf(String::isNotBlank)
        }
        return null
    }

    private fun installStagedEngine(stageDirectory: Path) {
        val current = currentDirectory
        val previous = rootDirectory.resolve(PREVIOUS_DIRECTORY)
        previous.toFile().deleteRecursively()

        if (Files.exists(current)) {
            try {
                Files.move(current, previous, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(current, previous)
            }
        }

        try {
            try {
                Files.move(stageDirectory, current, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(stageDirectory, current)
            }
            previous.toFile().deleteRecursively()
        } catch (error: Exception) {
            current.toFile().deleteRecursively()
            if (Files.exists(previous)) {
                runCatching {
                    Files.move(previous, current, StandardCopyOption.REPLACE_EXISTING)
                }
            }
            throw IOException("Could not install Gallery-DL. Previous engine was restored.", error)
        }
    }

    private fun readMarker(name: String): String? =
        runCatching {
            val marker = rootDirectory.resolve(name)
            if (!Files.isRegularFile(marker)) null
            else Files.readString(marker).trim().takeIf(String::isNotBlank)
        }.getOrNull()

    private fun writeMarker(name: String, value: String) {
        val target = rootDirectory.resolve(name)
        val temporary = Files.createTempFile(rootDirectory, name, ".tmp")
        try {
            Files.writeString(temporary, value + "\n")
            try {
                Files.move(
                    temporary,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    companion object {
        private const val CODEBERG_HOST = "codeberg.org"
        private const val BRANCH_METADATA_URL =
            "https://codeberg.org/api/v1/repos/mikf/gallery-dl/branches/master"
        private const val ARCHIVE_BASE_URL =
            "https://codeberg.org/api/v1/repos/mikf/gallery-dl/archive/"
        private const val USER_AGENT = "KirinDL Desktop Gallery-DL updater"
        private const val CURRENT_DIRECTORY = "current"
        private const val PREVIOUS_DIRECTORY = "previous"
        private const val VERSION_FILE = "VERSION"
        private const val SOURCE_FILE = "SOURCE"
        private const val PACKAGE_MARKER = "gallery_dl/"
        private const val MAX_REDIRECTS = 3
        private const val MAX_METADATA_BYTES = 2 * 1024 * 1024
        private const val MAX_ARCHIVE_BYTES = 100L * 1024L * 1024L
        private const val MAX_EXTRACTED_BYTES = 100L * 1024L * 1024L
        private const val MAX_PACKAGE_FILES = 20_000
        private const val CONNECT_TIMEOUT_MILLIS = 20_000
        private const val READ_TIMEOUT_MILLIS = 90_000
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val COMMIT_PATTERN = Regex("^[0-9a-f]{7,64}$")
        private val VERSION_PATTERN = Regex("""__version__\s*=\s*["']([^"']+)["']""")
    }

}
