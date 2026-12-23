package com.kirin.desktop.engine

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Remembers the last successful yt-dlp extractor for each host.
 *
 * Only desktop-local metadata is persisted. URLs, cookies and personal data are not stored.
 */
class ExtractorHealthStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class Record(
        val host: String,
        val extractor: String,
        val updatedAt: Long,
    )

    @Serializable
    private data class Snapshot(val records: List<Record> = emptyList())

    private val lock = Any()
    private val file = dataDirectory.resolve("extractor-health.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun remember(url: String, extractor: String) {
        val host = hostKey(url) ?: return
        val name = extractor.trim().take(MAX_EXTRACTOR_LENGTH)
        if (name.isBlank()) return

        synchronized(lock) {
            val next = readSnapshot().records
                .filterNot { it.host == host } +
                Record(host = host, extractor = name, updatedAt = clock())

            writeSnapshot(Snapshot(next.sortedByDescending(Record::updatedAt).take(MAX_RECORDS)))
        }
    }

    fun previousExtractor(url: String): String? {
        val host = hostKey(url) ?: return null
        return synchronized(lock) {
            readSnapshot().records
                .firstOrNull { it.host == host }
                ?.extractor
                ?.takeIf(String::isNotBlank)
        }
    }

    fun decorateFailure(url: String, error: Throwable): Throwable {
        val detail = error.message.orEmpty()
        if (!looksUnavailable(detail)) return error

        val host = hostKey(url) ?: "this site"
        val previous = previousExtractor(url)
        val headline = if (previous != null) {
            "yt-dlp extractor '$previous' previously handled $host but is no longer active."
        } else {
            "yt-dlp has no active extractor for $host."
        }
        val explanation = if (previous != null) {
            "The extractor may have been removed or disabled upstream in the current yt-dlp version."
        } else {
            "The site may no longer be supported, or its extractor may have been removed upstream."
        }
        val suffix = detail.takeLast(MAX_ERROR_CHARS)
            .takeIf(String::isNotBlank)
            ?.let { " Engine detail: $it" }
            .orEmpty()
        return IllegalStateException("$headline $explanation$suffix", error)
    }

    private fun readSnapshot(): Snapshot {
        if (!Files.isRegularFile(file)) return Snapshot()
        val size = runCatching { Files.size(file) }.getOrDefault(0L)
        if (size !in 1..MAX_FILE_BYTES.toLong()) return Snapshot()
        return runCatching {
            json.decodeFromString<Snapshot>(Files.readString(file))
        }.getOrDefault(Snapshot()).let { snapshot ->
            Snapshot(
                snapshot.records
                    .filter { it.host.isNotBlank() && it.extractor.isNotBlank() }
                    .take(MAX_RECORDS),
            )
        }
    }

    private fun writeSnapshot(snapshot: Snapshot) {
        val encoded = json.encodeToString(snapshot)
        if (encoded.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw IOException("Extractor health data exceeded its safe size limit.")
        }
        Files.createDirectories(dataDirectory)
        val temporary = Files.createTempFile(dataDirectory, "extractor-health-", ".tmp")
        try {
            Files.writeString(temporary, encoded)
            try {
                Files.move(
                    temporary,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun hostKey(url: String): String? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.userInfo != null) return null
        return uri.host
            ?.lowercase()
            ?.removePrefix("www.")
            ?.takeIf { it.isNotBlank() && it.length <= MAX_HOST_LENGTH }
    }

    private fun looksUnavailable(message: String): Boolean {
        val value = message.lowercase()
        return UNAVAILABLE_TOKENS.any(value::contains)
    }

    private companion object {
        const val MAX_RECORDS = 500
        const val MAX_FILE_BYTES = 512 * 1024
        const val MAX_HOST_LENGTH = 253
        const val MAX_EXTRACTOR_LENGTH = 160
        const val MAX_ERROR_CHARS = 1_800
        val UNAVAILABLE_TOKENS = listOf(
            "unsupported url",
            "no suitable extractor",
            "no extractor",
            "extractor not found",
            "extractor is disabled",
            "extractor has been disabled",
            "no active extractor",
        )
    }
}
