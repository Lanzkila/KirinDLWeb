package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.download.DownloadManager
import com.kirin.desktop.sources.SavedSource
import com.kirin.desktop.sources.SavedSourceBrowseResult
import com.kirin.desktop.sources.SavedSourceEngine
import com.kirin.desktop.sources.SavedSourceItem
import com.kirin.desktop.sources.SavedSourcesController
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import javax.swing.JOptionPane

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedSourcesScreen(
    controller: SavedSourcesController,
    downloads: DownloadManager,
    onOpenInGalleryDl: (String) -> Unit,
) {
    val selectedUrls = remember(controller.selectedSourceId) { mutableStateListOf<String>() }
    val selected = controller.selectedSource
    val result = controller.browseResult

    DisposableEffect(controller) { onDispose { controller.close() } }

    fun queue(items: List<SavedSourceItem>) {
        var success = 0
        var failed = 0
        items.distinctBy(SavedSourceItem::url).forEach { item ->
            val metadata = MediaMetadata(
                id = item.id,
                title = item.title,
                uploader = item.creator.takeIf(String::isNotBlank),
                extractor = item.extractor.takeIf(String::isNotBlank),
                thumbnail = item.thumbnail,
                originalUrl = item.url,
                durationSeconds = item.durationSeconds?.toDouble(),
            )
            if (runCatching { downloads.enqueue(item.url, metadata, MediaKind.VIDEO, null) }.isSuccess) {
                success++
            } else failed++
        }
        selectedUrls.clear()
        controller.reportStatus(
            if (failed == 0) "Added $success item(s) to the download queue."
            else "Added $success item(s); $failed could not be queued.",
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Global Feed", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Save and browse channels, playlists, collections and galleries. Single video URLs stay in Home or Kirin Search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = controller.addUrl,
                    onValueChange = controller::updateAddUrl,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Source URL") },
                )
                OutlinedTextField(
                    value = controller.nickname,
                    onValueChange = controller::updateNickname,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Nickname (optional)") },
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Engine", style = MaterialTheme.typography.labelLarge)
                    SavedSourceEngine.entries.forEach { option ->
                        FilterChip(
                            selected = controller.selectedEngine == option,
                            onClick = { controller.updateEngine(option) },
                            label = { Text(option.label) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = controller::addSource, enabled = controller.addUrl.isNotBlank() && !controller.isLoading) {
                        Text("Add source")
                    }
                }
            }
        }

        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (selected == null) {
            controller.lastOpenedSource?.let { source ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Continue last opened", style = MaterialTheme.typography.labelMedium)
                            Text(source.displayTitle, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { controller.openSource(source) }) { Text("Open") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Saved sources (" + controller.sources.size + ")", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
            }
            OutlinedTextField(
                value = controller.filterText,
                onValueChange = controller::updateFilter,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Find saved source") },
            )
            val pinned = controller.filteredSources.filter(SavedSource::pinned)
            val regular = controller.filteredSources.filterNot(SavedSource::pinned)
            if (pinned.isNotEmpty()) {
                Text("Pinned", style = MaterialTheme.typography.titleSmall)
                pinned.forEach { source ->
                    SavedSourceRow(source, controller, { controller.openSource(source) })
                }
            }
            if (regular.isNotEmpty()) {
                Text("Sources", style = MaterialTheme.typography.titleSmall)
                regular.forEach { source ->
                    SavedSourceRow(source, controller, { controller.openSource(source) })
                }
            }
            if (controller.filteredSources.isEmpty()) {
                Text(
                    if (controller.sources.isEmpty()) "No sources saved yet." else "No matching sources.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(selected.displayTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        selected.kind.label + " · " + (result?.engineUsed ?: selected.engine).label,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(selected.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = controller::closeBrowser) { Text("Back") }
                Button(onClick = controller::refreshSource, enabled = !controller.isLoading) { Text("Refresh") }
            }
            if (controller.isLoading) Text("Browsing source…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            result?.let { browse ->
                BrowseHeader(browse)
                if (browse.engineUsed == SavedSourceEngine.GALLERY_DL) {
                    Button(onClick = { onOpenInGalleryDl(selected.url) }) { Text("Open source in Gallery-DL") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(browse.items.size.toString() + " items", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (selectedUrls.isNotEmpty() && browse.engineUsed != SavedSourceEngine.GALLERY_DL) {
                        Text(selectedUrls.size.toString() + " selected")
                        Button(onClick = { queue(browse.items.filter { it.url in selectedUrls }) }) { Text("Queue selected") }
                        TextButton(onClick = { selectedUrls.clear() }) { Text("Clear") }
                    }
                }
                browse.items.forEach { item ->
                    SourceItemRow(
                        item = item,
                        galleryMode = browse.engineUsed == SavedSourceEngine.GALLERY_DL,
                        checked = item.url in selectedUrls,
                        onCheck = { checked ->
                            if (checked && item.url !in selectedUrls) selectedUrls.add(item.url)
                            else if (!checked) selectedUrls.remove(item.url)
                        },
                        onQueue = { queue(listOf(item)) },
                        onGallery = { onOpenInGalleryDl(item.url) },
                        onOpen = { openSourceLink(item.url, controller) },
                        onCopy = { copySourceLink(item.url, controller) },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SavedSourceRow(
    source: SavedSource,
    controller: SavedSourcesController,
    onOpen: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text((if (source.pinned) "★ " else "") + source.displayTitle, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text(
                        source.kind.label + " · " + source.engine.label +
                            if (source.lastFetchedAt > 0L) " · " + source.itemCount + " items" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = onOpen) { Text("Open") }
            }
            Text(source.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                TextButton(onClick = { controller.togglePinned(source) }) { Text(if (source.pinned) "Unpin" else "Pin") }
                TextButton(onClick = { controller.moveSource(source, -1) }) { Text("Up") }
                TextButton(onClick = { controller.moveSource(source, 1) }) { Text("Down") }
                TextButton(onClick = {
                    val value = JOptionPane.showInputDialog(null, "Source nickname", source.customName)
                    if (value != null) controller.renameSource(source, value)
                }) { Text("Rename") }
                TextButton(onClick = {
                    val answer = JOptionPane.showConfirmDialog(null, "Delete " + source.displayTitle + "?", "Delete saved source", JOptionPane.YES_NO_OPTION)
                    if (answer == JOptionPane.YES_OPTION) controller.deleteSource(source)
                }) { Text("Delete") }
                TextButton(onClick = { openSourceLink(source.url, controller) }) { Text("Original") }
            }
        }
    }
}

@Composable
private fun BrowseHeader(result: SavedSourceBrowseResult) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(result.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (result.creator.isNotBlank()) Text(result.creator, style = MaterialTheme.typography.bodySmall)
            Text(
                result.items.size.toString() + " preview items · " + result.engineUsed.label + " · " +
                    when {
                        result.cacheStale -> "Stale cache"
                        result.fromCache -> "Cached"
                        else -> "Fresh"
                    },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SourceItemRow(
    item: SavedSourceItem,
    galleryMode: Boolean,
    checked: Boolean,
    onCheck: (Boolean) -> Unit,
    onQueue: () -> Unit,
    onGallery: () -> Unit,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!galleryMode) Checkbox(checked = checked, onCheckedChange = onCheck)
                Column(Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            item.creator.takeIf(String::isNotBlank),
                            item.durationSeconds?.let(::sourceDuration),
                            item.extractor.takeIf(String::isNotBlank),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(item.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (galleryMode) Button(onClick = onGallery) { Text("Gallery-DL") }
                else Button(onClick = onQueue) { Text("Queue") }
                TextButton(onClick = onOpen) { Text("Open") }
                TextButton(onClick = onCopy) { Text("Copy") }
            }
        }
    }
}

private fun sourceDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun openSourceLink(url: String, controller: SavedSourcesController) {
    runCatching {
        check(Desktop.isDesktopSupported()) { "Opening web links is not supported." }
        Desktop.getDesktop().browse(URI(url))
    }.onFailure { controller.reportError(it.message ?: "Could not open this link.") }
}

private fun copySourceLink(url: String, controller: SavedSourcesController) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(url), null)
    }.onSuccess {
        controller.reportStatus("Link copied to clipboard.")
    }.onFailure {
        controller.reportError("Could not access the system clipboard.")
    }
}
