package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaFormat
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.ui.DesktopAppController

@Composable
fun DashboardScreen(controller: DesktopAppController, downloads: List<DownloadItem>) {
    var profileExpanded by remember(controller.selectedKind) { mutableStateOf(false) }
    var customSaveExpanded by remember { mutableStateOf(false) }
    val activeCount = downloads.count {
        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
    }
    val completedCount = downloads.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = downloads.count {
        it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED
    }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard("Active", activeCount.toString(), "Queued and running", Modifier.weight(1f))
            SummaryCard("Completed", completedCount.toString(), "Saved to your device", Modifier.weight(1f))
            SummaryCard("Failed", failedCount.toString(), "Can be retried", Modifier.weight(1f))
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Start a download", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Paste a media URL. KirinDL reads its available formats before adding it to the queue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = controller.urlInput,
                        onValueChange = { controller.urlInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Media URL") },
                        placeholder = { Text("https://...") },
                    )
                    Button(
                        onClick = controller::inspectUrl,
                        enabled = !controller.isInspecting && controller.urlInput.isNotBlank(),
                        modifier = Modifier.height(56.dp),
                    ) {
                        Text(if (controller.isInspecting) "Checking..." else "Inspect")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { controller.setSelectedKind(MediaKind.VIDEO) },
                        colors = kindButtonColors(controller.selectedKind == MediaKind.VIDEO),
                    ) { Text("Video") }
                    Button(
                        onClick = { controller.setSelectedKind(MediaKind.AUDIO) },
                        colors = kindButtonColors(controller.selectedKind == MediaKind.AUDIO),
                    ) { Text("Audio") }
                }

                val activeProfile = DownloadProfiles.resolve(
                    controller.settings.selectedDownloadProfileId,
                    controller.selectedKind,
                    controller.settings.customDownloadProfiles,
                )
                val showMetadata = controller.settings.embedMetadataOverride ?: activeProfile.embedMetadata
                val showThumbnail = controller.settings.embedThumbnailOverride ?: activeProfile.embedThumbnail
                val showChapters = controller.settings.embedChaptersOverride ?: activeProfile.embedChapters
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = { profileExpanded = true }) {
                        Text("Profile: " + activeProfile.name)
                    }
                    DropdownMenu(
                        expanded = profileExpanded,
                        onDismissRequest = { profileExpanded = false },
                    ) {
                        DownloadProfiles.forKind(
                        controller.selectedKind,
                        controller.settings.customDownloadProfiles,
                    ).forEach { profile ->
                            DropdownMenuItem(
                                text = { Text(profile.name) },
                                onClick = {
                                    controller.selectDownloadProfile(profile.id)
                                    profileExpanded = false
                                },
                            )
                        }
                    }
                    Text(
                        activeProfile.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { customSaveExpanded = true }) {
                        Text("Save profile")
                    }
                    DropdownMenu(
                        expanded = customSaveExpanded,
                        onDismissRequest = { customSaveExpanded = false },
                    ) {
                        DownloadProfiles.customSlotIds.forEach { slotId ->
                            DropdownMenuItem(
                                text = { Text(DownloadProfiles.customSlotLabel(slotId)) },
                                onClick = {
                                    controller.saveCurrentProfileToCustom(slotId)
                                    customSaveExpanded = false
                                },
                            )
                        }
                    }
                }

                controller.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                controller.actionMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }

                if (!controller.ytDlpStatus.available) {
                    Text(
                        "yt-dlp is not ready. Open Settings to configure yt-dlp.exe before inspecting URLs.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        "Engine ready · " + (controller.ytDlpStatus.version
                            ?: controller.ytDlpStatus.executable.orEmpty()),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                controller.previewInfo?.let { info ->
                    MediaPreview(
                        info = info,
                        kind = controller.selectedKind,
                        formats = availableFormats(
                            info,
                            controller.selectedKind,
                            controller.ffmpegStatus.available,
                        ),
                        selectedFormatId = controller.selectedFormatId,
                        onFormatSelected = { controller.selectedFormatId = it },
                        onDownload = controller::enqueueDownload,
                        ffmpegAvailable = controller.ffmpegStatus.available,
                    )
                }
            }
        }

        Text("Recent activity", style = MaterialTheme.typography.titleLarge)
        val recent = downloads.take(4)
        if (recent.isEmpty()) {
            EmptyState("No downloads yet. Paste a media URL above to begin.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                recent.forEach { item ->
                    DownloadItemCard(
                        item = item,
                        onCancel = {},
                        onRetry = {},
                        onRemove = {},
                        onOpen = {},
                        showActions = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun kindButtonColors(selected: Boolean) = ButtonDefaults.buttonColors(
    containerColor = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant,
    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun MediaPreview(
    info: MediaMetadata,
    kind: MediaKind,
    formats: List<MediaFormat>,
    selectedFormatId: String?,
    onFormatSelected: (String?) -> Unit,
    onDownload: () -> Unit,
    ffmpegAvailable: Boolean,
) {
    var expanded by remember(info.id) { mutableStateOf(false) }
    val selectedFormat = formats.firstOrNull { it.formatId == selectedFormatId }
    val selectedLabel = selectedFormat?.label ?: "Best available quality"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(info.title, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    info.uploader,
                    info.extractor,
                    formatDuration(info.durationSeconds),
                ).joinToString(" · ").ifBlank { info.originalUrl },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { expanded = true }, enabled = formats.isNotEmpty()) {
                    Text("Format: " + selectedLabel)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Best available quality") },
                        onClick = {
                            onFormatSelected(null)
                            expanded = false
                        },
                    )
                    formats.forEach { format ->
                        DropdownMenuItem(
                            text = { Text(format.label) },
                            onClick = {
                                onFormatSelected(format.formatId)
                                expanded = false
                            },
                        )
                    }
                }
                Button(onClick = onDownload) { Text("Add to queue") }
            }
            if (kind == MediaKind.AUDIO && !ffmpegAvailable) {
                Text(
                    "FFmpeg is not configured. Audio will be saved in its source format without MP3 conversion.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (formats.isEmpty()) {
                Text(
                    "No selectable format details were returned. The engine will use its default selector.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun availableFormats(
    info: MediaMetadata,
    kind: MediaKind,
    ffmpegAvailable: Boolean,
): List<MediaFormat> = info.formats
    .filter { format ->
        when (kind) {
            MediaKind.VIDEO -> format.hasVideo && (format.hasAudio || ffmpegAvailable)
            MediaKind.AUDIO -> format.hasAudio && !format.hasVideo
        }
    }
    .distinctBy(MediaFormat::formatId)
    .sortedByDescending { it.height ?: 0.0 }
    .take(24)

@Composable
private fun SummaryCard(
    title: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal fun formatDuration(seconds: Double?): String? {
    if (seconds == null || !seconds.isFinite() || seconds < 0.0) return null
    val total = seconds.toLong()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val remaining = total % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, remaining)
    } else String.format("%d:%02d", minutes, remaining)
}
