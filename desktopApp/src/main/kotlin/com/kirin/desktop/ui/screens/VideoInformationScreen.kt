package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.video.SavedVideoInformation
import com.kirin.desktop.video.VideoInformationController
import com.kirin.desktop.video.VideoInformationExportFormat
import com.kirin.desktop.video.VideoInformationExporter
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun VideoInformationScreen(controller: VideoInformationController) {
    var exportFormat by remember { mutableStateOf(VideoInformationExportFormat.JSON) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Fetch YouTube video information", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Enter a YouTube watch, Shorts, embed, live or youtu.be URL. Successful results are saved automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = controller.urlInput,
                    onValueChange = controller::updateUrl,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("YouTube video URL") },
                    trailingIcon = {
                        if (controller.urlInput.isNotBlank()) {
                            TextButton(onClick = { controller.updateUrl("") }) { Text("Clear") }
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pasteFromClipboard(controller) },
                        enabled = !controller.isFetching,
                    ) {
                        Text("Paste")
                    }
                    Button(
                        onClick = controller::fetchInfo,
                        enabled = !controller.isFetching && controller.urlInput.isNotBlank(),
                    ) {
                        Text(if (controller.isFetching) "Fetching…" else "Fetch information")
                    }
                }
            }
        }

        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        controller.currentInfo?.let { metadata ->
            VideoInformationDetailCard(
                metadata = metadata,
                saved = controller.selectedSavedInfo,
                exportFormat = exportFormat,
                onSelectFormat = { exportFormat = it },
                onCopy = ::copyText,
                onOpenUrl = { openExternal(metadata.originalUrl, controller) },
                onExport = { saved, format -> exportSavedInfo(saved, format, controller) },
                onClose = controller::closeDetails,
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Saved video information", style = MaterialTheme.typography.titleMedium)
                        Text(
                            controller.savedItems.size.toString() + " saved item(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (controller.savedItems.isNotEmpty()) {
                        TextButton(onClick = {
                            val answer = JOptionPane.showConfirmDialog(
                                null,
                                "Delete all saved video information?",
                                "Clear saved information",
                                JOptionPane.YES_NO_OPTION,
                            )
                            if (answer == JOptionPane.YES_OPTION) controller.clearSaved()
                        }) {
                            Text("Clear all")
                        }
                    }
                }

                if (controller.savedItems.isEmpty()) {
                    Text(
                        "Saved information will appear here after a successful fetch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    controller.savedItems.forEach { saved ->
                        SavedVideoInformationRow(
                            saved = saved,
                            selected = controller.selectedSavedInfo?.id == saved.id,
                            onOpen = { controller.openSaved(saved.id) },
                            onDelete = {
                                val answer = JOptionPane.showConfirmDialog(
                                    null,
                                    "Delete this saved video information?",
                                    "Delete saved information",
                                    JOptionPane.YES_NO_OPTION,
                                )
                                if (answer == JOptionPane.YES_OPTION) controller.deleteSaved(saved.id)
                            },
                            onExport = { format -> exportSavedInfo(saved, format, controller) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun SavedVideoInformationRow(
    saved: SavedVideoInformation,
    selected: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onExport: (VideoInformationExportFormat) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    saved.metadata.title.ifBlank { "Untitled video" },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        saved.metadata.uploader?.takeIf(String::isNotBlank),
                        durationLabel(saved.metadata).takeIf(String::isNotBlank),
                        saved.metadata.uploadDate?.takeIf(String::isNotBlank),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            TextButton(onClick = onOpen) { Text(if (selected) "Opened" else "Details") }
            TextButton(onClick = { onExport(VideoInformationExportFormat.JSON) }) { Text("JSON") }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}

@Composable
private fun VideoInformationDetailCard(
    metadata: MediaMetadata,
    saved: SavedVideoInformation?,
    exportFormat: VideoInformationExportFormat,
    onSelectFormat: (VideoInformationExportFormat) -> Unit,
    onCopy: (String) -> Unit,
    onOpenUrl: () -> Unit,
    onExport: (SavedVideoInformation, VideoInformationExportFormat) -> Unit,
    onClose: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Video details", style = MaterialTheme.typography.titleMedium)
                    Text(
                        metadata.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(onClick = onClose) { Text("Close") }
            }
            DetailLine("Uploader", metadata.uploader)
            DetailLine("Duration", durationLabel(metadata))
            DetailLine("Upload date", metadata.uploadDate)
            DetailLine("Views", metadata.viewCount?.takeIf { it >= 0L }?.toString())
            DetailLine("Likes", metadata.likeCount?.takeIf { it >= 0L }?.toString())
            DetailLine("Extractor", metadata.extractor)
            DetailLine("Thumbnail URL", metadata.thumbnail)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenUrl) { Text("Open video") }
                TextButton(onClick = { onCopy(metadata.originalUrl) }) { Text("Copy URL") }
            }

            if (metadata.tags.isNotEmpty()) {
                Text("Tags (" + metadata.tags.size + ")", fontWeight = FontWeight.SemiBold)
                Text(metadata.tags.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onCopy(metadata.tags.joinToString(", ")) }) {
                    Text("Copy tags")
                }
            }
            if (metadata.description.isNotBlank()) {
                Text("Description", fontWeight = FontWeight.SemiBold)
                Text(metadata.description, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onCopy(metadata.description) }) {
                    Text("Copy description")
                }
            }

            Text(
                metadata.formats.size.toString() + " media format(s) returned by yt-dlp",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (saved != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onSelectFormat(VideoInformationExportFormat.TXT) }) {
                        Text(if (exportFormat == VideoInformationExportFormat.TXT) "• TXT" else "TXT")
                    }
                    TextButton(onClick = { onSelectFormat(VideoInformationExportFormat.JSON) }) {
                        Text(if (exportFormat == VideoInformationExportFormat.JSON) "• JSON" else "JSON")
                    }
                    Button(onClick = { onExport(saved, exportFormat) }) { Text("Export") }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun durationLabel(metadata: MediaMetadata): String {
    metadata.durationString?.takeIf(String::isNotBlank)?.let { return it }
    val total = metadata.durationSeconds?.toInt()?.takeIf { it >= 0 } ?: return ""
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(java.util.Locale.ROOT, hours, minutes, seconds)
    } else {
        "%d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }
}

private fun pasteFromClipboard(controller: VideoInformationController) {
    val text = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
    if (text.isNullOrBlank()) controller.reportError("Clipboard does not contain text.")
    else controller.updateUrl(text.trim())
}

private fun copyText(value: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(value), null)
    }
}

private fun openExternal(url: String, controller: VideoInformationController) {
    runCatching {
        require(Desktop.isDesktopSupported()) { "Opening links is not supported on this desktop." }
        Desktop.getDesktop().browse(URI(url))
    }.onFailure {
        controller.reportError(it.message ?: "Could not open the video URL.")
    }
}

private fun exportSavedInfo(
    saved: SavedVideoInformation,
    format: VideoInformationExportFormat,
    controller: VideoInformationController,
) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Export video information"
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter(format.label, format.extension)
        selectedFile = File(
            VideoInformationExporter.safeFileName(saved.metadata.title) + " - Info." + format.extension,
        )
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return

    var target = chooser.selectedFile.toPath()
    if (!target.fileName.toString().endsWith("." + format.extension, ignoreCase = true)) {
        target = target.resolveSibling(target.fileName.toString() + "." + format.extension)
    }
    if (target.toFile().exists()) {
        val answer = JOptionPane.showConfirmDialog(
            null,
            "The selected file already exists. Replace it?",
            "Confirm overwrite",
            JOptionPane.YES_NO_OPTION,
        )
        if (answer != JOptionPane.YES_OPTION) return
    }

    runCatching { VideoInformationExporter.write(saved, target, format) }
        .onSuccess { controller.reportExported(it.toString()) }
        .onFailure { controller.reportError(it.message ?: "Export failed.") }
}
