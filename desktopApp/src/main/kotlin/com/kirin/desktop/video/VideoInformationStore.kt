package com.kirin.desktop.video

import com.kirin.desktop.data.AppPaths
import com.kirin.desktop.data.MediaMetadata
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Persistent metadata snapshots for the Video Information tool. */
class VideoInformationStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val lock = Any()
    private val file = dataDirectory.resolve("video-information.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadAll(): List<SavedVideoInformation> = synchronized(lock) {
        readAll().sortedByDescending(SavedVideoInformation::savedAtMillis)
    }

    fun save(
        metadata: MediaMetadata,
        now: Long = System.currentTimeMillis(),
    ): SavedVideoInformation = synchronized(lock) {
        val current = readAll().toMutableList()
        val url = metadata.originalUrl.trim()
        val existing = current.firstOrNull {
            it.metadata.originalUrl.trim().equals(url, ignoreCase = true)
        }
        if (existing != null) current.removeAll { it.id == existing.id }

        val saved = SavedVideoInformation(
            id = existing?.id ?: UUID.randomUUID().toString(),
            metadata = metadata.copy(formats = emptyList()),
            savedAtMillis = now,
        )
        saveAll((listOf(saved) + current).take(MAX_SAVED_RECORDS))
        saved
    }

    fun delete(id: String) = synchronized(lock) {
        saveAll(readAll().filterNot { it.id == id })
    }

    fun clear() = synchronized(lock) {
        saveAll(emptyList())
    }

    private fun readAll(): List<SavedVideoInformation> {
        if (!Files.isRegularFile(file)) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedVideoInformation>>(Files.readString(file))
        }.getOrDefault(emptyList())
    }

    private fun saveAll(records: List<SavedVideoInformation>) {
        Files.createDirectories(dataDirectory)
        val temporary = Files.createTempFile(dataDirectory, "video-information-", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(records))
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

    private companion object {
        const val MAX_SAVED_RECORDS = 500
    }
}
