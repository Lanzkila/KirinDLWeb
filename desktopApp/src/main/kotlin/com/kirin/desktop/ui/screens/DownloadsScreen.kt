package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.ui.DesktopAppController

@Composable
fun DownloadsScreen(controller: DesktopAppController, records: List<DownloadItem>) {
    val active = records.filter {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.PAUSED
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Active and paused downloads: " + active.size,
            style = MaterialTheme.typography.titleMedium,
        )
        if (active.isEmpty()) {
            EmptyState("No active or paused downloads. New tasks added from Home will appear here.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(active, key = DownloadItem::id) { item ->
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
