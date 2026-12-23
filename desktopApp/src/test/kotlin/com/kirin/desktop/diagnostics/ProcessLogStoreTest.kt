package com.kirin.desktop.diagnostics

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProcessLogStoreTest {
    @Test
    fun writesStructuredEventsAndReadsThemInOrder() {
        val directory = Files.createTempDirectory("kirindl-process-logs")
        try {
            val store = ProcessLogStore(directory, maxBytes = 2048)
            assertTrue(store.append(entry("queued", 100L)))
            assertTrue(store.append(entry("started", 200L)))
            assertTrue(store.append(entry("completed", 300L)))

            val recent = store.readRecent(10)

            assertEquals(listOf("queued", "started", "completed"), recent.map(ProcessLogEntry::event))
            assertEquals("opaque-task-id", recent.last().taskId)
            assertEquals(1500L, recent.last().durationMillis)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rotatesLogsAndKeepsEachFileWithinTheConfiguredLimit() {
        val directory = Files.createTempDirectory("kirindl-process-log-rotation")
        try {
            val store = ProcessLogStore(directory, maxBytes = 512)
            repeat(8) { index ->
                assertTrue(
                    store.append(
                        entry(
                            event = "event-" + index,
                            timestamp = index.toLong(),
                            detail = "x".repeat(70),
                        ),
                    ),
                )
            }

            val current = store.logFilePath
            val rotated = current.resolveSibling(current.fileName.toString() + ".1")
            assertTrue(Files.isRegularFile(current))
            assertTrue(Files.isRegularFile(rotated))
            assertTrue(Files.size(current) <= 512L)
            assertTrue(Files.size(rotated) <= 512L)
            val recent = store.readRecent(10)
            assertTrue(recent.isNotEmpty())
            assertEquals("event-7", recent.last().event)
            assertTrue(recent.size <= 4)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    private fun entry(
        event: String,
        timestamp: Long,
        detail: String? = null,
    ) = ProcessLogEntry(
        timestamp = timestamp,
        component = "yt-dlp-download",
        taskId = "opaque-task-id",
        event = event,
        status = event,
        durationMillis = if (event == "completed") 1500L else null,
        detail = detail,
    )
}
