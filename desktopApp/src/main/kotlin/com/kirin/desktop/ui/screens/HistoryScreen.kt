package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.ui.DesktopAppController

@Composable
fun HistoryScreen(controller: DesktopAppController, records: List<DownloadItem>) {
    val history = records.filter {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.CANCELED
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Download history", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = controller.downloads::clearFinished,
                enabled = history.isNotEmpty(),
            ) { Text("Clear history") }
        }
        if (history.isEmpty()) {
            EmptyState("Completed and failed downloads will appear here.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(history, key = DownloadItem::id) { item ->
                    DownloadItemCard(
                        item = item,
                        onCancel = {},
                        onRetry = { controller.downloads.retry(item.id) },
                        onRemove = { controller.downloads.remove(item.id) },
                        onOpen = { openDownloadedFile(item.outputFile) },
                    )
                }
            }
        }
    }
}
