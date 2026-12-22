package com.kirin.desktop.gallery

import com.kirin.desktop.data.AppPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class GalleryDlHistoryRecord(
    val id: String,
    val url: String,
    val extractorLabel: String,
    val destinationDirectory: String,
    val savedFiles: List<String>,
    val completedAt: Long,
    val success: Boolean,
    val error: String = "",
)

class GalleryDlHistoryStore(
    private val file: Path = AppPaths.dataDirectory().resolve("gallery-dl-history.json"),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): List<GalleryDlHistoryRecord> {
        if (!Files.isRegularFile(file)) return emptyList()
        return runCatching {
            json.decodeFromString<List<GalleryDlHistoryRecord>>(Files.readString(file))
        }.getOrElse { emptyList() }
            .sortedByDescending(GalleryDlHistoryRecord::completedAt)
    }

    fun add(record: GalleryDlHistoryRecord) {
        save(listOf(record) + load())
    }

    fun save(records: List<GalleryDlHistoryRecord>) {
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "gallery-history-", ".tmp")
        try {
            Files.writeString(
                temporary,
                json.encodeToString(records.sortedByDescending(GalleryDlHistoryRecord::completedAt).take(300)),
            )
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    fun clear() {
        Files.deleteIfExists(file)
    }
}
