package com.kirin.desktop.ui.page.command

import com.kirin.desktop.diagnostics.ProcessLogEntry
import com.kirin.desktop.diagnostics.ProcessLogStore
import com.kirin.desktop.data.CommandTemplate
import com.kirin.desktop.engine.DownloadProgress
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

fun interface CustomCommandExecutor {
    suspend fun execute(
        urls: List<String>,
        templateText: String,
        onProgress: (DownloadProgress) -> Unit,
        onOutputLine: (String) -> Unit,
    ): String
}

data class CommandTaskUiState(
    val tasks: List<CommandTask> = emptyList(),
    val errorMessage: String? = null,
)

class CommandTaskController(
    private val executor: CustomCommandExecutor,
    private val processLogs: ProcessLogStore = ProcessLogStore(),
) : AutoCloseable {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val mutableState = MutableStateFlow(CommandTaskUiState())
    val state = mutableState.asStateFlow()

    fun run(urlInput: String, template: CommandTemplate): String? {
        if (template.name.isBlank() || template.template.isBlank()) {
            setError("Choose a saved command template before starting the task.")
            return null
        }
        val urls = runCatching { parseCommandUrls(urlInput) }.getOrElse { error ->
            setError(error.message ?: "The supplied URLs are invalid.")
            return null
        }
        clearError()
        val task = CommandTask(
            id = UUID.randomUUID().toString(),
            urls = urls,
            template = template,
        )
        launchTask(task)
        return task.id
    }

    fun cancel(taskId: String): Boolean {
        val job = synchronized(lock) { jobs[taskId] } ?: return false
        job.cancel(CancellationException("Custom command canceled by the user."))
        return true
    }

    fun retry(taskId: String): Boolean {
        val task = state.value.tasks.firstOrNull { it.id == taskId } ?: return false
        if (task.status == CommandTaskStatus.RUNNING || task.status == CommandTaskStatus.QUEUED) {
            return false
        }
        launchTask(
            task.copy(
                status = CommandTaskStatus.QUEUED,
                progress = null,
                currentLine = "Queued for retry",
                output = "",
                error = null,
                createdAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    fun clearFinished() {
        mutableState.update { current ->
            current.copy(tasks = current.tasks.filter {
                it.status == CommandTaskStatus.QUEUED || it.status == CommandTaskStatus.RUNNING
            })
        }
    }

    fun clearError() {
        mutableState.update { it.copy(errorMessage = null) }
    }

    private fun launchTask(task: CommandTask) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            executeTask(task)
        }
        synchronized(lock) {
            if (jobs.containsKey(task.id)) {
                job.cancel()
                return
            }
            jobs[task.id] = job
            mutableState.update { current ->
                val updated = current.tasks.filterNot { it.id == task.id } + task
                current.copy(tasks = updated.takeLast(MAX_TASKS), errorMessage = null)
            }
        }
        job.invokeOnCompletion {
            synchronized(lock) {
                if (jobs[task.id] === job) jobs.remove(task.id)
            }
        }
        job.start()
    }

    private suspend fun executeTask(task: CommandTask) {
        record(task, "queued", "QUEUED")
        updateTask(task.id) {
            it.copy(status = CommandTaskStatus.RUNNING, currentLine = "Starting yt-dlp...")
        }
        record(task, "started", "RUNNING")

        try {
            val summary = executor.execute(
                urls = task.urls,
                templateText = task.template.template,
                onProgress = { progress ->
                    updateTask(task.id) {
                        it.copy(
                            progress = progress.percent.takeIf { value -> value >= 0f }?.coerceIn(0f, 100f),
                            currentLine = formatProgress(progress),
                        )
                    }
                },
                onOutputLine = { line -> appendOutput(task.id, line) },
            )
            if (summary.isNotBlank() && state.value.tasks.firstOrNull { it.id == task.id }?.output.isNullOrBlank()) {
                appendOutput(task.id, summary)
            }
            record(task, "completed", "COMPLETED")
            updateTask(task.id) {
                it.copy(
                    status = CommandTaskStatus.COMPLETED,
                    progress = 100f,
                    currentLine = "Completed",
                    error = null,
                )
            }
        } catch (canceled: CancellationException) {
            appendOutput(task.id, "Task canceled.")
            record(task, "cancelled", "CANCELED")
            updateTask(task.id) {
                it.copy(status = CommandTaskStatus.CANCELED, currentLine = "Canceled")
            }
        } catch (error: Exception) {
            val message = error.message?.take(MAX_ERROR_LENGTH)
                ?: error::class.java.simpleName
            appendOutput(task.id, "ERROR: $message")
            record(task, "failed", "FAILED", message.take(MAX_PROCESS_DETAIL))
            updateTask(task.id) {
                it.copy(
                    status = CommandTaskStatus.FAILED,
                    currentLine = "Failed",
                    error = message,
                )
            }
        }
    }

    private fun updateTask(taskId: String, transform: (CommandTask) -> CommandTask) {
        mutableState.update { current ->
            current.copy(
                tasks = current.tasks.map { task ->
                    if (task.id == taskId) transform(task) else task
                },
            )
        }
    }

    private fun appendOutput(taskId: String, line: String) {
        val safeLine = line.replace('\u0000', ' ').take(MAX_LINE_LENGTH)
        if (safeLine.isBlank()) return
        updateTask(taskId) { task ->
            val combined = task.output + safeLine + "\n"
            task.copy(
                output = if (combined.length > MAX_OUTPUT_CHARS) combined.takeLast(MAX_OUTPUT_CHARS) else combined,
                currentLine = safeLine.take(MAX_CURRENT_LINE_LENGTH),
            )
        }
    }

    private fun record(
        task: CommandTask,
        event: String,
        status: String,
        detail: String? = null,
    ) {
        processLogs.append(
            ProcessLogEntry(
                timestamp = System.currentTimeMillis(),
                component = "custom-command",
                taskId = task.id,
                event = event,
                status = status,
                detail = detail ?: task.template.name,
            ),
        )
    }

    private fun formatProgress(progress: DownloadProgress): String = buildString {
        append(progress.percent.toInt().coerceIn(0, 100)).append('%')
        progress.speed?.takeIf(String::isNotBlank)?.let { append(" · ").append(it) }
        progress.eta?.takeIf(String::isNotBlank)?.let { append(" · ETA ").append(it) }
    }

    private fun setError(message: String) {
        mutableState.update { it.copy(errorMessage = message) }
    }

    override fun close() {
        synchronized(lock) {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
        }
        scope.cancel()
    }

    private companion object {
        const val MAX_TASKS = 50
        const val MAX_OUTPUT_CHARS = 512 * 1024
        const val MAX_LINE_LENGTH = 2_000
        const val MAX_CURRENT_LINE_LENGTH = 300
        const val MAX_ERROR_LENGTH = 1_800
        const val MAX_PROCESS_DETAIL = 180
    }
}
