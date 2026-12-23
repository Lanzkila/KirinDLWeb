package com.kirin.desktop.ui.page.command

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.CommandTemplate
import com.kirin.desktop.ui.page.settings.command.CommandTemplateController

@Composable
fun CommandTasksScreen(
    controller: CommandTaskController,
    templateController: CommandTemplateController,
) {
    val taskState by controller.state.collectAsState()
    val templateState by templateController.state.collectAsState()
    var urlInput by remember { mutableStateOf("") }
    var selectedTemplateId by remember { mutableStateOf<Int?>(null) }
    var templateMenuExpanded by remember { mutableStateOf(false) }
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    val selectedTemplate = templateState.templates.firstOrNull { it.id == selectedTemplateId }
        ?: templateState.templates.firstOrNull()
    val selectedTask = taskState.tasks.firstOrNull { it.id == selectedTaskId }

    if (selectedTask != null) {
        CommandTaskLogScreen(
            task = selectedTask,
            onBack = { selectedTaskId = null },
            onCancel = { controller.cancel(selectedTask.id) },
            onRetry = { controller.retry(selectedTask.id) },
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Run a saved yt-dlp command template", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("One or more media URLs") },
                    placeholder = { Text("Paste URLs on separate lines") },
                    minLines = 3,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { templateMenuExpanded = true },
                            enabled = templateState.templates.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(selectedTemplate?.name ?: "No command template")
                        }
                        DropdownMenu(
                            expanded = templateMenuExpanded,
                            onDismissRequest = { templateMenuExpanded = false },
                        ) {
                            templateState.templates.forEach { template ->
                                DropdownMenuItem(
                                    text = { Text(template.name) },
                                    onClick = {
                                        selectedTemplateId = template.id
                                        templateMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            selectedTemplate?.let { controller.run(urlInput, it) }
                        },
                        enabled = selectedTemplate != null && urlInput.isNotBlank(),
                    ) {
                        Text("Start task")
                    }
                }
                Text(
                    "Each URL is passed as a separate process argument. Template options are written to a temporary yt-dlp config and removed after execution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                templateState.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                taskState.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Command tasks · ${taskState.tasks.size}", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = controller::clearFinished,
                enabled = taskState.tasks.any {
                    it.status == CommandTaskStatus.COMPLETED ||
                        it.status == CommandTaskStatus.FAILED ||
                        it.status == CommandTaskStatus.CANCELED
                },
            ) {
                Text("Clear finished")
            }
        }

        if (taskState.tasks.isEmpty()) {
            Text(
                "No custom command tasks yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(taskState.tasks.asReversed(), key = CommandTask::id) { task ->
                    CommandTaskCard(
                        task = task,
                        onOpen = { selectedTaskId = task.id },
                        onCancel = { controller.cancel(task.id) },
                        onRetry = { controller.retry(task.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandTaskCard(
    task: CommandTask,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(task.template.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    task.status.name.lowercase().replaceFirstChar(Char::uppercase),
                    style = MaterialTheme.typography.labelMedium,
                    color = when (task.status) {
                        CommandTaskStatus.FAILED -> MaterialTheme.colorScheme.error
                        CommandTaskStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                task.urlSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.status == CommandTaskStatus.RUNNING || task.status == CommandTaskStatus.QUEUED) {
                LinearProgressIndicator(
                    progress = (task.progress ?: 0f) / 100f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                task.currentLine,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpen) { Text("View log") }
                if (task.status == CommandTaskStatus.RUNNING || task.status == CommandTaskStatus.QUEUED) {
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                } else if (task.status == CommandTaskStatus.FAILED || task.status == CommandTaskStatus.CANCELED) {
                    OutlinedButton(onClick = onRetry) { Text("Retry") }
                }
            }
        }
    }
}
