package com.kirin.desktop.ui.page.command

import com.kirin.desktop.data.CommandTemplate
import com.kirin.desktop.diagnostics.ProcessLogStore
import com.kirin.desktop.engine.DownloadProgress
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandTaskControllerTest {
    @Test
    fun commandRunsWithUniqueUrlsAndStreamsTaskOutput() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-command-task")
        val receivedUrls = CompletableDeferred<List<String>>()
        val controller = CommandTaskController(
            executor = CustomCommandExecutor { urls, templateText, onProgress, onOutputLine ->
                receivedUrls.complete(urls)
                assertEquals("--simulate", templateText)
                onProgress(
                    DownloadProgress(
                        percent = 50f,
                        downloadedBytes = 500L,
                        totalBytes = 1_000L,
                        speed = "1 MB/s",
                        eta = "1s",
                    ),
                )
                onOutputLine("Resolving media")
                "Finished"
            },
            processLogs = ProcessLogStore(directory.resolve("logs")),
        )
        try {
            val template = CommandTemplate(1, "Simulation", "--simulate")
            val taskId = assertNotNull(
                controller.run(
                    "Check https://example.com/video,\nhttps://example.com/playlist?id=2\nhttps://example.com/video",
                    template,
                ),
            )
            assertEquals(
                listOf("https://example.com/video", "https://example.com/playlist?id=2"),
                withTimeout(5_000) { receivedUrls.await() },
            )

            val task = withTimeout(5_000) {
                controller.state.first { state ->
                    state.tasks.any { it.id == taskId && it.status == CommandTaskStatus.COMPLETED }
                }.tasks.first { it.id == taskId }
            }
            assertEquals(100f, task.progress)
            assertTrue(task.output.contains("Resolving media"))
            assertEquals(
                listOf("queued", "started", "completed"),
                ProcessLogStore(directory.resolve("logs")).readRecent()
                    .filter { it.taskId == taskId }
                    .map { it.event },
            )
        } finally {
            controller.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun runningTaskCanBeCanceled() = runBlocking {
        val directory = Files.createTempDirectory("kirindl-command-cancel")
        val started = CompletableDeferred<Unit>()
        val controller = CommandTaskController(
            executor = CustomCommandExecutor { _, _, _, _ ->
                started.complete(Unit)
                awaitCancellation()
            },
            processLogs = ProcessLogStore(directory.resolve("logs")),
        )
        try {
            val taskId = assertNotNull(
                controller.run(
                    "https://example.com/video",
                    CommandTemplate(1, "Wait", "--simulate"),
                ),
            )
            withTimeout(5_000) { started.await() }
            assertTrue(controller.cancel(taskId))

            val task = withTimeout(5_000) {
                controller.state.first { state ->
                    state.tasks.any { it.id == taskId && it.status == CommandTaskStatus.CANCELED }
                }.tasks.first { it.id == taskId }
            }
            assertEquals(CommandTaskStatus.CANCELED, task.status)
        } finally {
            controller.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun invalidUrlInputDoesNotCreateTask() {
        val controller = CommandTaskController(
            executor = CustomCommandExecutor { _, _, _, _ -> "unused" },
            processLogs = ProcessLogStore(Files.createTempDirectory("kirindl-command-invalid")),
        )
        try {
            val taskId = controller.run(
                "file:///C:/private.txt",
                CommandTemplate(1, "Simulation", "--simulate"),
            )
            assertNull(taskId)
            assertTrue(controller.state.value.tasks.isEmpty())
            assertTrue(controller.state.value.errorMessage.orEmpty().isNotBlank())
        } finally {
            controller.close()
        }
    }
}
