package com.kirin.desktop.diagnostics

import com.kirin.desktop.data.AppPaths
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ProcessLogEntry(
    val timestamp: Long,
    val component: String,
    val taskId: String,
    val event: String,
    val status: String,
    val durationMillis: Long? = null,
    val detail: String? = null,
)

class ProcessLogStore(
    private val directory: Path = AppPaths.dataDirectory().resolve("logs"),
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }
    val logFilePath: Path = directory.resolve(LOG_FILE_NAME)
    private val rotatedFile = directory.resolve(LOG_FILE_NAME + ".1")

    init {
        require(maxBytes >= MIN_MAX_BYTES) { "Process log limit is too small." }
    }

    fun append(entry: ProcessLogEntry): Boolean = synchronized(lock) {
        runCatching {
            val safeEntry = entry.copy(
                component = clean(entry.component, MAX_COMPONENT_LENGTH),
                taskId = clean(entry.taskId, MAX_TASK_ID_LENGTH),
                event = clean(entry.event, MAX_EVENT_LENGTH),
                status = clean(entry.status, MAX_STATUS_LENGTH),
                detail = entry.detail?.let { clean(it, MAX_DETAIL_LENGTH) },
            )
            val bytes = (json.encodeToString(safeEntry) + "\n").toByteArray(StandardCharsets.UTF_8)
            if (bytes.size.toLong() > maxBytes) {
                false
            } else {
                Files.createDirectories(directory)
                rotateIfRequired(bytes.size.toLong())
                Files.write(
                    logFilePath,
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND,
                )
                true
            }
        }.getOrDefault(false)
    }

    fun readRecent(limit: Int = DEFAULT_READ_LIMIT): List<ProcessLogEntry> {
        require(limit in 1..MAX_READ_LIMIT) { "Recent log limit must be between 1 and $MAX_READ_LIMIT." }
        return synchronized(lock) {
            runCatching {
                listOf(rotatedFile, logFilePath)
                    .filter { Files.isRegularFile(it) }
                    .flatMap { file ->
                        Files.readAllLines(file, StandardCharsets.UTF_8).mapNotNull { line ->
                            runCatching { json.decodeFromString<ProcessLogEntry>(line) }.getOrNull()
                        }
                    }
                    .takeLast(limit)
            }.getOrDefault(emptyList())
        }
    }

    private fun rotateIfRequired(incomingBytes: Long) {
        if (!Files.isRegularFile(logFilePath)) return
        if (Files.size(logFilePath) + incomingBytes <= maxBytes) return
        Files.deleteIfExists(rotatedFile)
        try {
            Files.move(logFilePath, rotatedFile, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(logFilePath, rotatedFile, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun clean(value: String, maximumLength: Int): String =
        value.replace('\r', ' ').replace('\n', ' ').trim().take(maximumLength)

    companion object {
        private const val LOG_FILE_NAME = "process-events.jsonl"
        private const val DEFAULT_MAX_BYTES = 2L * 1024L * 1024L
        private const val MIN_MAX_BYTES = 256L
        private const val DEFAULT_READ_LIMIT = 200
        private const val MAX_READ_LIMIT = 1000
        private const val MAX_COMPONENT_LENGTH = 48
        private const val MAX_TASK_ID_LENGTH = 80
        private const val MAX_EVENT_LENGTH = 40
        private const val MAX_STATUS_LENGTH = 32
        private const val MAX_DETAIL_LENGTH = 180
    }
}
