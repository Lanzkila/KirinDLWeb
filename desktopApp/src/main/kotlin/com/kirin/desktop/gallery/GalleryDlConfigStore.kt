package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

data class GalleryDlConfigPaths(
    val configFile: Path,
    val cookiesFile: Path,
    val cacheFile: Path,
)

data class GalleryDlConfigSnapshot(
    val configText: String,
    val configValid: Boolean,
    val cookiesImported: Boolean,
    val cookiesSize: Long,
    val cacheSize: Long,
)

class GalleryDlConfigStore(
    private val rootDirectory: Path = AppPaths.dataDirectory().resolve("gallery-dl-config"),
) {
    private val defaultConfig = """
        {
          "extractor": {},
          "downloader": {},
          "output": {},
          "postprocessor": {}
        }
    """.trimIndent() + "\n"

    fun prepare(): GalleryDlConfigPaths {
        Files.createDirectories(rootDirectory)
        val config = rootDirectory.resolve(CONFIG_FILE)
        if (!Files.exists(config)) {
            writeAtomically(config, defaultConfig)
        }
        return GalleryDlConfigPaths(
            configFile = config,
            cookiesFile = rootDirectory.resolve(COOKIES_FILE),
            cacheFile = rootDirectory.resolve(CACHE_FILE),
        )
    }

    fun snapshot(): GalleryDlConfigSnapshot {
        val paths = prepare()
        val configText = Files.readString(paths.configFile)
        return GalleryDlConfigSnapshot(
            configText = configText,
            configValid = validateConfig(configText).isSuccess,
            cookiesImported = Files.isRegularFile(paths.cookiesFile) && Files.size(paths.cookiesFile) > 0L,
            cookiesSize = if (Files.isRegularFile(paths.cookiesFile)) Files.size(paths.cookiesFile) else 0L,
            cacheSize = if (Files.isRegularFile(paths.cacheFile)) Files.size(paths.cacheFile) else 0L,
        )
    }

    fun validateConfig(text: String): Result<Unit> = runCatching {
        require(text.isNotBlank()) { "Gallery-DL configuration cannot be empty." }
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_CONFIG_BYTES) {
            "Gallery-DL configuration exceeds 1 MB."
        }
        Json.parseToJsonElement(text).jsonObject
        Unit
    }

    fun saveConfig(text: String) {
        validateConfig(text).getOrThrow()
        writeAtomically(prepare().configFile, text.trimEnd() + "\n")
    }

    fun resetConfig() {
        writeAtomically(prepare().configFile, defaultConfig)
    }

    fun importCookies(source: Path): Long {
        if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
            throw IOException("Selected cookies file cannot be read.")
        }
        val size = Files.size(source)
        if (size !in 1..MAX_COOKIES_BYTES) {
            throw IOException("Cookies file must be between 1 byte and 10 MB.")
        }
        val paths = prepare()
        val temporary = rootDirectory.resolve("$COOKIES_FILE.importing")
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING)
            if (Files.size(temporary) <= 0L) throw IOException("Selected cookies file is empty.")
            moveAtomically(temporary, paths.cookiesFile)
            return Files.size(paths.cookiesFile)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    fun clearCookies() {
        Files.deleteIfExists(prepare().cookiesFile)
    }

    fun clearCache() {
        Files.deleteIfExists(prepare().cacheFile)
    }

    fun persistUpdatedCookies(source: Path) {
        if (!Files.isRegularFile(source) || Files.size(source) <= 0L) return
        val paths = prepare()
        if (runCatching { source.toRealPath() == paths.cookiesFile.toRealPath() }.getOrDefault(false)) {
            return
        }
        val temporary = rootDirectory.resolve("$COOKIES_FILE.updated")
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING)
            moveAtomically(temporary, paths.cookiesFile)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun writeAtomically(target: Path, value: String) {
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, target.fileName.toString(), ".tmp")
        try {
            Files.writeString(temporary, value)
            moveAtomically(temporary, target)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun moveAtomically(source: Path, destination: Path) {
        try {
            Files.move(
                source,
                destination,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        private const val CONFIG_FILE = "config.json"
        private const val COOKIES_FILE = "cookies.txt"
        private const val CACHE_FILE = "cache.sqlite3"
        private const val MAX_CONFIG_BYTES = 1024 * 1024
        private const val MAX_COOKIES_BYTES = 10L * 1024L * 1024L
    }
}
