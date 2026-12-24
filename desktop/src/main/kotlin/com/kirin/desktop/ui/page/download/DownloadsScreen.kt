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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

private enum class DownloadCenterFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    QUEUE("Queue"),
    PAUSED("Paused"),
    FAILED("Failed"),
    COMPLETED("Completed"),
}

private enum class DownloadCenterSort(val label: String) {
    ACTIVE_FIRST("Active first"),
    NEWEST("Newest"),
    OLDEST("Oldest"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(controller: DesktopAppController, records: List<DownloadItem>) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(DownloadCenterFilter.ALL) }
    var selectedSort by remember { mutableStateOf(DownloadCenterSort.ACTIVE_FIRST) }
    var actionsExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var showClearCompletedDialog by remember { mutableStateOf(false) }

    val activeCount = records.count { it.status == DownloadStatus.DOWNLOADING }
    val queueCount = records.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED }
    val failedCount = records.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    val completedCount = records.count { it.status == DownloadStatus.COMPLETED }

    val visibleItems = remember(records, query, selectedFilter, selectedSort) {
        val normalizedQuery = query.trim()
        records.asSequence()
            .filter { item ->
                when (selectedFilter) {
                    DownloadCenterFilter.ALL -> true
                    DownloadCenterFilter.ACTIVE -> item.status == DownloadStatus.DOWNLOADING
                    DownloadCenterFilter.QUEUE -> item.status == DownloadStatus.QUEUED
                    DownloadCenterFilter.PAUSED -> item.status == DownloadStatus.PAUSED
                    DownloadCenterFilter.FAILED ->
                        item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELED
                    DownloadCenterFilter.COMPLETED -> item.status == DownloadStatus.COMPLETED
                }
            }
            .filter { item ->
                normalizedQuery.isBlank() ||
                    item.title.contains(normalizedQuery, ignoreCase = true) ||
                    item.uploader.orEmpty().contains(normalizedQuery, ignoreCase = true) ||
                    item.url.contains(normalizedQuery, ignoreCase = true) ||
                    item.outputFile.orEmpty().contains(normalizedQuery, ignoreCase = true) ||
                    item.error.orEmpty().contains(normalizedQuery, ignoreCase = true)
            }
            .let { filtered ->
                when (selectedSort) {
                    DownloadCenterSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
                    DownloadCenterSort.OLDEST -> filtered.sortedBy { it.createdAt }
                    DownloadCenterSort.ACTIVE_FIRST -> filtered.sortedWith(
                        compareBy<DownloadItem> { downloadStatusPriority(it.status) }
                            .thenByDescending { it.createdAt },
                    )
                }
            }
            .toList()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("Download Center", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Search and manage every video and audio download task.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${records.size} task(s)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            IconButton(onClick = { actionsExpanded = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "Download Center actions")
            }
            DropdownMenu(
                expanded = actionsExpanded,
                onDismissRequest = { actionsExpanded = false },
            ) {
                if (failedCount > 0) {
                    DropdownMenuItem(
                        text = { Text("Retry Failed") },
                        onClick = {
                            actionsExpanded = false
                            records.asSequence()
                                .filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
                                .forEach { controller.downloads.retry(it.id) }
                        },
                    )
                }
                if (completedCount > 0) {
                    DropdownMenuItem(
                        text = { Text("Clear Completed") },
                        onClick = {
                            actionsExpanded = false
                            showClearCompletedDialog = true
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DownloadMetricCard("Active", activeCount, Modifier.weight(1f))
            DownloadMetricCard("Queue", queueCount, Modifier.weight(1f))
            DownloadMetricCard("Failed", failedCount, Modifier.weight(1f))
            DownloadMetricCard("Done", completedCount, Modifier.weight(1f))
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DownloadCenterFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { sortExpanded = true }) {
                            Text("Sort: ${selectedSort.label}")
                        }
                        DropdownMenu(
                            expanded = sortExpanded,
                            onDismissRequest = { sortExpanded = false },
                        ) {
                            DownloadCenterSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label) },
                                    onClick = {
                                        selectedSort = sort
                                        sortExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (visibleItems.isEmpty()) {
            EmptyState(
                if (records.isEmpty()) {
                    "New video and audio downloads will appear here."
                } else {
                    "No download activity matches the current search or status filter."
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
                        onRetry = { controller.downloads.retry(item.id) },
                        onRemove = { controller.downloads.remove(item.id) },
                        onOpen = { openDownloadedFile(item.outputFile) },
                    )
                }
            }
        }
    }

    if (showClearCompletedDialog) {
        AlertDialog(
            onDismissRequest = { showClearCompletedDialog = false },
            title = { Text("Clear completed downloads?") },
            text = {
                Text("This removes completed download records from the list. Downloaded files are kept.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.downloads.clearCompleted()
                        showClearCompletedDialog = false
                    },
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCompletedDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun downloadStatusPriority(status: DownloadStatus): Int = when (status) {
    DownloadStatus.DOWNLOADING -> 0
    DownloadStatus.QUEUED -> 1
    DownloadStatus.PAUSED -> 2
    DownloadStatus.FAILED, DownloadStatus.CANCELED -> 3
    DownloadStatus.COMPLETED -> 4
}
