package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
fun DownloadsScreen(controller: DesktopAppController, records: List<DownloadItem>) {
    val active = records.filter {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.PAUSED
    }
    val downloadingCount = active.count { it.status == DownloadStatus.DOWNLOADING }
    val queuedCount = active.count { it.status == DownloadStatus.QUEUED }
    val pausedCount = active.count { it.status == DownloadStatus.PAUSED }

    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val visibleItems = active.filter { item ->
        val matchesQuery = query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            item.uploader.orEmpty().contains(query, ignoreCase = true) ||
            item.outputFile.orEmpty().contains(query, ignoreCase = true) ||
            item.error.orEmpty().contains(query, ignoreCase = true)
        val matchesStatus = when (selectedFilter) {
            "Downloading" -> item.status == DownloadStatus.DOWNLOADING
            "Queued" -> item.status == DownloadStatus.QUEUED
            "Paused" -> item.status == DownloadStatus.PAUSED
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
                Text("Download Center", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Monitor active tasks, queued items and paused downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${active.size} active item(s)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DownloadMetricCard("Downloading", downloadingCount, Modifier.weight(1f))
            DownloadMetricCard("Queued", queuedCount, Modifier.weight(1f))
            DownloadMetricCard("Paused", pausedCount, Modifier.weight(1f))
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
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text("Search downloads") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Downloading", "Queued", "Paused").forEach { filter ->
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
                if (active.isEmpty()) {
                    "No active or paused downloads. New tasks added from Home will appear here."
                } else {
                    "No downloads match the current search or status filter."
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
                        onCancel = { controller.downloads.cancel(item.id) },
                        onPause = { controller.downloads.pause(item.id) },
                        onResume = { controller.downloads.resume(item.id) },
                        onRetry = {},
                        onRemove = {},
                        onOpen = {},
                    )
                }
            }
        }
    }
}
