package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.ui.DesktopAppController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(controller: DesktopAppController, records: List<DownloadItem>) {
    val history = records.filter {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.CANCELED
    }
    val completedCount = history.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = history.count { it.status == DownloadStatus.FAILED }
    val canceledCount = history.count { it.status == DownloadStatus.CANCELED }

    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    val visibleItems = history.filter { item ->
        val matchesQuery = query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            item.uploader.orEmpty().contains(query, ignoreCase = true) ||
            item.outputFile.orEmpty().contains(query, ignoreCase = true) ||
            item.error.orEmpty().contains(query, ignoreCase = true)
        val matchesStatus = when (selectedFilter) {
            "Completed" -> item.status == DownloadStatus.COMPLETED
            "Failed" -> item.status == DownloadStatus.FAILED
            "Canceled" -> item.status == DownloadStatus.CANCELED
            else -> true
        }
        matchesQuery && matchesStatus
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Download history", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Review completed, failed and canceled download tasks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = controller.downloads::clearFinished,
                enabled = history.isNotEmpty(),
            ) {
                Text("Clear history")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DownloadMetricCard("Completed", completedCount, Modifier.weight(1f))
            DownloadMetricCard("Failed", failedCount, Modifier.weight(1f))
            DownloadMetricCard("Canceled", canceledCount, Modifier.weight(1f))
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search download history") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Completed", "Failed", "Canceled").forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) },
                        )
                    }
                }
            }
        }

        if (visibleItems.isEmpty()) {
            EmptyState(
                if (history.isEmpty()) {
                    "Completed and failed downloads will appear here."
                } else {
                    "No history items match the current search or status filter."
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleItems, key = DownloadItem::id) { item ->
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
