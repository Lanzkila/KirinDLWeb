package com.kirin.desktop.ui.page.command

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun CommandTaskLogScreen(
    task: CommandTask,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back to tasks") }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(task.output)) }) {
                Text("Copy log")
            }
            if (task.status == CommandTaskStatus.RUNNING || task.status == CommandTaskStatus.QUEUED) {
                Button(onClick = onCancel) { Text("Cancel") }
            } else if (task.status == CommandTaskStatus.FAILED || task.status == CommandTaskStatus.CANCELED) {
                Button(onClick = onRetry) { Text("Retry") }
            }
        }
        Text(task.template.name, style = MaterialTheme.typography.titleLarge)
        Text(
            "Status: ${task.status.name.lowercase().replaceFirstChar(Char::uppercase)}",
            style = MaterialTheme.typography.labelLarge,
            color = when (task.status) {
                CommandTaskStatus.FAILED -> MaterialTheme.colorScheme.error
                CommandTaskStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Text(task.urlSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        task.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Output log", style = MaterialTheme.typography.titleMedium)
        SelectionContainer {
            Text(
                task.output.ifBlank { "No output has been received yet." },
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
    }
}
