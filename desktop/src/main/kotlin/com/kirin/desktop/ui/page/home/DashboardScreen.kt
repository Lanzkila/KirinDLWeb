package com.kirin.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.MediaFormat
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.ui.DesktopAppController
import com.kirin.desktop.ui.navigation.AppDestination

private data class HomeQuickTool(
    val title: String,
    val icon: ImageVector,
    val destination: AppDestination,
)

@Composable
fun DashboardScreen(
    controller: DesktopAppController,
    downloads: List<DownloadItem>,
    onNavigate: (AppDestination) -> Unit = {},
) {
    var profileExpanded by remember(controller.selectedKind) { mutableStateOf(false) }
    var customSaveExpanded by remember { mutableStateOf(false) }

    val activeCount = downloads.count { it.status == DownloadStatus.DOWNLOADING }
    val queuedCount = downloads.count { it.status == DownloadStatus.QUEUED }
    val completedCount = downloads.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = downloads.count {
        it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED
    }
    val activeProfile = DownloadProfiles.resolve(
        controller.settings.selectedDownloadProfileId,
        controller.selectedKind,
        controller.settings.customDownloadProfiles,
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "KirinDL",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Download media from your favourite platforms",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val quickTools = listOf(
            HomeQuickTool("Batch URL", Icons.Outlined.PlaylistAdd, AppDestination.BATCH_IMPORT),
            HomeQuickTool("Thumbnails", Icons.Outlined.Image, AppDestination.THUMBNAILS),
            HomeQuickTool("Video info", Icons.Outlined.Description, AppDestination.VIDEO_INFO),
            HomeQuickTool("Comments", Icons.Outlined.Chat, AppDestination.COMMENT_DOWNLOAD),
            HomeQuickTool("Gallery-DL", Icons.Outlined.PhotoLibrary, AppDestination.GALLERY_DL),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            quickTools.forEach { tool ->
                QuickToolButton(
                    tool = tool,
                    onClick = { onNavigate(tool.destination) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .clickable { profileExpanded = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Quick profile",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = activeProfile.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = activeProfile.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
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
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(profile.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        profile.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            onClick = {
                                controller.selectDownloadProfile(profile.id)
                                profileExpanded = false
                            },
                        )
                    }
                }
            }

            Box {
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
        }

        SectionDivider("Media / yt-dlp")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Start a download",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Paste a media URL. KirinDL will inspect its available formats before adding it to the queue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = controller.urlInput,
                        onValueChange = { controller.urlInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Media URL") },
                        placeholder = { Text("https://...") },
                        shape = RoundedCornerShape(16.dp),
                    )
                    Button(
                        onClick = controller::inspectUrl,
                        enabled = !controller.isInspecting && controller.urlInput.isNotBlank() && controller.isMediaKindSelected,
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(if (controller.isInspecting) "Checking..." else "Inspect")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { controller.changeSelectedKind(MediaKind.VIDEO) },
                        colors = kindButtonColors(controller.isMediaKindSelected && controller.selectedKind == MediaKind.VIDEO),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Video") }
                    Button(
                        onClick = { controller.changeSelectedKind(MediaKind.AUDIO) },
                        colors = kindButtonColors(controller.isMediaKindSelected && controller.selectedKind == MediaKind.AUDIO),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Audio") }
                    Text(
                        text = if (controller.isMediaKindSelected) activeProfile.name else "Choose a download type",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                controller.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                controller.actionMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EngineStatus(
                        label = "yt-dlp",
                        available = controller.ytDlpStatus.available,
                        detail = controller.ytDlpStatus.version
                            ?: controller.ytDlpStatus.executable.orEmpty(),
                    )
                    EngineStatus(
                        label = "FFmpeg",
                        available = controller.ffmpegStatus.available,
                        detail = controller.ffmpegStatus.executable.orEmpty(),
                    )
                }

                if (!controller.ytDlpStatus.available) {
                    Text(
                        text = "yt-dlp is not ready. Open Settings to configure yt-dlp.exe before inspecting URLs.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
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

        SectionDivider("Download Center")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActivityMetric("Active", activeCount, Modifier.weight(1f))
                ActivityMetric("Queue", queuedCount, Modifier.weight(1f))
                ActivityMetric("Completed", completedCount, Modifier.weight(1f))
                ActivityMetric("Failed", failedCount, Modifier.weight(1f))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Recent activity", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { onNavigate(AppDestination.DOWNLOADS) }) {
                Text("View all")
            }
        }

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
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun QuickToolButton(
    tool: HomeQuickTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = when (tool.destination) {
        AppDestination.BATCH_IMPORT -> MaterialTheme.colorScheme.primaryContainer
        AppDestination.THUMBNAILS -> MaterialTheme.colorScheme.secondaryContainer
        AppDestination.VIDEO_INFO -> MaterialTheme.colorScheme.tertiaryContainer
        AppDestination.COMMENT_DOWNLOAD -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val content = when (tool.destination) {
        AppDestination.BATCH_IMPORT -> MaterialTheme.colorScheme.onPrimaryContainer
        AppDestination.THUMBNAILS -> MaterialTheme.colorScheme.onSecondaryContainer
        AppDestination.VIDEO_INFO -> MaterialTheme.colorScheme.onTertiaryContainer
        AppDestination.COMMENT_DOWNLOAD -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = container,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(tool.icon, contentDescription = null, tint = content, modifier = Modifier.size(23.dp))
            Text(
                text = tool.title,
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SectionDivider(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Divider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        Divider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ActivityMetric(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (count > 0) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EngineStatus(
    label: String,
    available: Boolean,
    detail: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier = Modifier.size(8.dp),
            shape = RoundedCornerShape(50),
            color = if (available) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error,
        ) {}
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = if (available) "$label ready" else "$label missing",
                style = MaterialTheme.typography.labelMedium,
                color = if (available) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaPreview(
    info: MediaMetadata,
    kind: MediaKind,
    formats: List<MediaFormat>,
    selectedFormatId: String?,
    onFormatSelected: (String?) -> Unit,
    onDownload: (Double?, Double?) -> Unit,
    ffmpegAvailable: Boolean,
) {
    var expanded by remember(info.id) { mutableStateOf(false) }
    var clipEnabled by remember(info.id) { mutableStateOf(false) }
    val clipDuration = info.durationSeconds
        ?.takeIf { it.isFinite() && it >= 1.0 }
        ?.toInt()
        ?.toFloat()
        ?: 0f
    var clipStartText by remember(info.id) { mutableStateOf("00:00") }
    var clipEndText by remember(info.id, clipDuration) {
        mutableStateOf(formatClipTimestamp(clipDuration))
    }

    val selectedFormat = formats.firstOrNull { it.formatId == selectedFormatId }
    val selectedLabel = selectedFormat?.label ?: "Best available quality"
    val clipStart = parseClipTimestamp(clipStartText)
    val clipEnd = parseClipTimestamp(clipEndText)
    val clipRangeValid = clipStart != null &&
        clipEnd != null &&
        clipStart >= 0 &&
        clipEnd > clipStart &&
        clipEnd <= clipDuration.toInt()
    val sliderStart = (clipStart?.toFloat() ?: 0f).coerceIn(0f, clipDuration)
    val sliderEnd = (clipEnd?.toFloat() ?: clipDuration).coerceIn(0f, clipDuration)
    val sliderRange = if (sliderEnd > sliderStart) sliderStart..sliderEnd else 0f..clipDuration
    val canQueue = !clipEnabled || (clipRangeValid && ffmpegAvailable)

    Card(
        shape = RoundedCornerShape(18.dp),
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
                Box {
                    OutlinedButton(onClick = { expanded = true }, enabled = formats.isNotEmpty()) {
                        Text("Format: $selectedLabel")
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
                }
                Button(
                    onClick = {
                        onDownload(
                            if (clipEnabled) clipStart?.toDouble() else null,
                            if (clipEnabled) clipEnd?.toDouble() else null,
                        )
                    },
                    enabled = canQueue,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Add to queue")
                }
            }

            if (kind == MediaKind.VIDEO) {
                FilterChip(
                    selected = clipEnabled,
                    onClick = { clipEnabled = !clipEnabled },
                    enabled = clipDuration >= 1f,
                    label = { Text("Clip video") },
                )
                if (clipEnabled) {
                    Text(
                        "Choose the section to download. FFmpeg is required for accurate cuts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RangeSlider(
                        value = sliderRange,
                        onValueChange = { range ->
                            clipStartText = formatClipTimestamp(range.start)
                            clipEndText = formatClipTimestamp(range.endInclusive)
                        },
                        valueRange = 0f..clipDuration,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = clipStartText,
                            onValueChange = { clipStartText = it.filter { char -> char.isDigit() || char == ':' }.take(8) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Start (mm:ss)") },
                            isError = !clipRangeValid,
                        )
                        OutlinedTextField(
                            value = clipEndText,
                            onValueChange = { clipEndText = it.filter { char -> char.isDigit() || char == ':' }.take(8) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("End (mm:ss)") },
                            isError = !clipRangeValid,
                        )
                    }
                    if (!ffmpegAvailable) {
                        Text(
                            "FFmpeg is not configured. Video clipping cannot be queued.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (!clipRangeValid) {
                        Text(
                            "Enter a valid range: start must be before end, within the video duration.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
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

private fun parseClipTimestamp(value: String): Int? {
    val parts = value.trim().split(':')
    if (parts.size !in 2..3 || parts.any { it.isBlank() || it.any { char -> !char.isDigit() } }) {
        return null
    }
    val numbers = parts.map { it.toIntOrNull() ?: return null }
    val seconds = numbers.last()
    if (seconds !in 0..59) return null
    return when (numbers.size) {
        2 -> {
            val minutes = numbers[0]
            if (minutes < 0) null else minutes * 60 + seconds
        }
        3 -> {
            val (hours, minutes, _) = numbers
            if (hours < 0 || minutes !in 0..59) null else hours * 3600 + minutes * 60 + seconds
        }
        else -> null
    }
}

private fun formatClipTimestamp(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%02d:%02d".format(java.util.Locale.ROOT, total / 60, total % 60)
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

internal fun formatDuration(seconds: Double?): String? {
    if (seconds == null || !seconds.isFinite() || seconds < 0.0) return null
    val total = seconds.toLong()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val remaining = total % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, remaining)
    } else {
        String.format("%d:%02d", minutes, remaining)
    }
}
