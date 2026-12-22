package com.kirin.desktop.comments

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CommentDownloadStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val lock = Any()
    private val file = dataDirectory.resolve("comment-sets.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadAll(): List<SavedCommentSet> = synchronized(lock) {
        readAll().sortedByDescending(SavedCommentSet::savedAtMillis)
    }

    @Throws(IOException::class)
    fun save(snapshot: CommentDownloadSnapshot, now: Long = System.currentTimeMillis()): SavedCommentSet =
        synchronized(lock) {
            val saved = SavedCommentSet(
                id = UUID.randomUUID().toString(),
                videoTitle = snapshot.videoTitle,
                uploader = snapshot.uploader,
                videoUrl = snapshot.videoUrl,
                thumbnailUrl = snapshot.thumbnailUrl,
                comments = snapshot.comments,
                commentCount = snapshot.comments.size,
                savedAtMillis = now,
            )
            val updated = (listOf(saved) + readAll()).take(MAX_SAVED_SETS)
            saveAll(updated)
            saved
        }

    fun delete(id: String) = synchronized(lock) {
        saveAll(readAll().filterNot { it.id == id })
    }

    fun clear() = synchronized(lock) {
        saveAll(emptyList())
    }

    private fun readAll(): List<SavedCommentSet> {
        if (!Files.isRegularFile(file)) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedCommentSet>>(Files.readString(file))
        }.getOrDefault(emptyList())
    }

    private fun saveAll(records: List<SavedCommentSet>) {
        val content = json.encodeToString(records)
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_STORE_BYTES) {
            throw IOException("Saved comments reached the 128 MiB storage limit. Export or delete older sets.")
        }
        Files.createDirectories(dataDirectory)
        val temporary = Files.createTempFile(dataDirectory, "comment-sets-", ".tmp")
        try {
            Files.write(temporary, bytes)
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
        const val MAX_SAVED_SETS = 100
        const val MAX_STORE_BYTES = 128 * 1024 * 1024
    }
}
