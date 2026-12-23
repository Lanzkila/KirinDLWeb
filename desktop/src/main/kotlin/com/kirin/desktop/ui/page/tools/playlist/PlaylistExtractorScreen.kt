package com.kirin.desktop.ui.page.tools.playlist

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.MediaKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistExtractorScreen(controller: PlaylistExtractorController) {
    val state by controller.state.collectAsState()
    var limitMenuExpanded by remember { mutableStateOf(false) }
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf(PlaylistExportFormat.TXT) }
    val clipboard = LocalClipboardManager.current
    val collection = state.collection
    val selected = collection?.entries?.filter { it.id in state.selectedIds }.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Playlist / Channel Extractor", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Extract, select, copy, export or queue links from supported collections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.url,
                        onValueChange = controller::setUrl,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Playlist / channel URL") },
                        singleLine = true,
                        enabled = !state.isBusy,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = controller::extract,
                            enabled = state.url.isNotBlank() && !state.isBusy,
                        ) {
                            Text("Extract links")
                        }
                        if (state.isBusy) {
                            OutlinedButton(onClick = controller::cancel) { Text("Cancel") }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Entry limit", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.foundation.layout.Box {
                            OutlinedButton(
                                onClick = { limitMenuExpanded = true },
                                enabled = !state.isBusy,
                            ) { Text(state.limit.toString()) }
                            DropdownMenu(
                                expanded = limitMenuExpanded,
                                onDismissRequest = { limitMenuExpanded = false },
                            ) {
                                listOf(10, 25, 50).forEach { value ->
                                    DropdownMenuItem(
                                        text = { Text(value.toString()) },
                                        onClick = {
                                            controller.setLimit(value)
                                            limitMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        FilterChip(
                            selected = state.mediaKind == MediaKind.VIDEO,
                            onClick = { controller.setMediaKind(MediaKind.VIDEO) },
                            label = { Text("Video") },
                            enabled = !state.isBusy,
                        )
                        FilterChip(
                            selected = state.mediaKind == MediaKind.AUDIO,
                            onClick = { controller.setMediaKind(MediaKind.AUDIO) },
                            label = { Text("Audio") },
                            enabled = !state.isBusy,
                        )
                    }
                    if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    state.status.takeIf(String::isNotBlank)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }

        if (collection != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(collection.title, style = MaterialTheme.typography.titleMedium)
                        if (collection.creator.isNotBlank()) {
                            Text(collection.creator, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "${state.selectedIds.size} of ${collection.entries.size} selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = controller::selectAll) { Text("Select all") }
                            OutlinedButton(onClick = controller::clearSelection) { Text("None") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(selected.joinToString("\n") { it.url }))
                                },
                                enabled = selected.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) { Text("Copy selected") }
                            Button(
                                onClick = { controller.queueSelected() },
                                enabled = selected.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) { Text("Queue selected") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.foundation.layout.Box {
                                OutlinedButton(onClick = { exportMenuExpanded = true }) {
                                    Text("Export ${exportFormat.label}")
                                }
                                DropdownMenu(
                                    expanded = exportMenuExpanded,
                                    onDismissRequest = { exportMenuExpanded = false },
                                ) {
                                    PlaylistExportFormat.entries.forEach { format ->
                                        DropdownMenuItem(
                                            text = { Text(format.label) },
                                            onClick = {
                                                exportFormat = format
                                                exportMenuExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val content = buildPlaylistExport(exportFormat, collection, selected)
                                    clipboard.setText(AnnotatedString(content))
                                },
                                enabled = selected.isNotEmpty(),
                            ) { Text("Copy export") }
                        }
                    }
                }
            }
            items(collection.entries, key = PlaylistExtractorItem::id) { item ->
                val isSelected = item.id in state.selectedIds
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { controller.toggleSelection(item.id) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { controller.toggleSelection(item.id) },
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                item.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.creator.isNotBlank() || item.durationSeconds != null) {
                                Text(
                                    listOfNotNull(item.creator.takeIf(String::isNotBlank), item.durationSeconds?.let(::formatDuration))
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
