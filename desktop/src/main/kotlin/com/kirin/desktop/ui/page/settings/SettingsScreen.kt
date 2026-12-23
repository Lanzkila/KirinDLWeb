package com.kirin.desktop.ui.screens

import javax.swing.JFileChooser
import javax.swing.filechooser.FileSystemView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.ui.DesktopAppController

@Composable
enum class DesktopSettingsSection(
    val title: String,
    val description: String,
) {
    GENERAL("General", "Configure yt-dlp, FFmpeg, aria2 and audio conversion."),
    DIRECTORY("Download directory", "Choose where downloaded videos and audio files are saved."),
    NETWORK("Network", "Tune transfer limits, concurrency, cookies and connection safety."),
    FORMAT("Format", "Configure subtitles, output metadata, chapters and post-processing."),
}

@Composable
fun SettingsScreen(
    controller: DesktopAppController,
    section: DesktopSettingsSection,
    onNavigateToCookies: (() -> Unit)? = null,
) {
    val activeProfile = DownloadProfiles.resolve(
        controller.settings.selectedDownloadProfileId,
        controller.settings.selectedMediaKind,
        controller.settings.customDownloadProfiles,
    )
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(section.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                section.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        if (section == DesktopSettingsSection.DIRECTORY) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsSectionHeader("Storage", "Choose where downloaded media is saved.", Icons.Outlined.Folder)
                OutlinedTextField(
                    value = controller.settings.outputDirectory,
                    onValueChange = {
                        controller.updateSettings { settings -> settings.copy(outputDirectory = it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Download folder") },
                )
                Button(onClick = {
                    val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                        dialogTitle = "Choose KirinDL download folder"
                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                        isAcceptAllFileFilterUsed = false
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        controller.updateSettings { settings ->
                            settings.copy(outputDirectory = chooser.selectedFile.absolutePath)
                        }
                    }
                }) { Text("Browse folder") }
            }
        }
        }

        if (section == DesktopSettingsSection.GENERAL) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsSectionHeader("Download engines", "Configure yt-dlp, FFmpeg and aria2 executable paths.", Icons.Outlined.Download)
                OutlinedTextField(
                    value = controller.settings.ytDlpExecutable,
                    onValueChange = {
                        controller.updateSettings { settings -> settings.copy(ytDlpExecutable = it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("yt-dlp.exe path (blank = auto-detect)") },
                )
                Text(
                    controller.ytDlpStatus.message,
                    color = if (controller.ytDlpStatus.available) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = controller.settings.ffmpegExecutable,
                    onValueChange = {
                        controller.updateSettings { settings -> settings.copy(ffmpegExecutable = it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("ffmpeg.exe path (blank = auto-detect)") },
                )
                Text(
                    controller.ffmpegStatus.message,
                    color = if (controller.ffmpegStatus.available) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = controller.settings.aria2Executable,
                    onValueChange = { controller.updateSettings { s -> s.copy(aria2Executable = it) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("aria2c.exe path (blank = auto-detect)") },
                )
                Text(
                    controller.aria2Status.message,
                    color = if (controller.aria2Status.available) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = controller.settings.audioFormat,
                    onValueChange = {
                        controller.updateSettings { settings ->
                            settings.copy(audioFormat = it.trim().lowercase())
                        }
                    },
                    singleLine = true,
                    label = { Text("Audio conversion format") },
                )
                Text(
                    "Auto-detection checks runtime/tools and your Windows PATH. Engine executables are not bundled in the source repository.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        }

        if (section == DesktopSettingsSection.NETWORK) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSectionHeader("Network and downloads", "Tune transfer limits, concurrency, network access and cookies.", Icons.Outlined.Settings)
                NetworkSettingRow("Limit download speed", "Maximum transfer rate for downloads.",
                    controller.settings.rateLimitEnabled) { enabled ->
                    controller.updateSettings { it.copy(rateLimitEnabled = enabled) }
                }
                OutlinedTextField(
                    value = controller.settings.maxDownloadRateKbps.toString(),
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) controller.updateSettings {
                            it.copy(maxDownloadRateKbps = value.toIntOrNull() ?: 0)
                        }
                    },
                    enabled = controller.settings.rateLimitEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Maximum rate (KB/s)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = controller.settings.rateLimitEnabled &&
                        controller.settings.maxDownloadRateKbps !in 1..1_000_000,
                )
                NetworkSettingRow("Concurrent fragments", "Parallel DASH/HLS fragments; count 1 disables parallel fragments.",
                    controller.settings.concurrentFragments > 1) { enabled ->
                    controller.updateSettings { it.copy(concurrentFragments = if (enabled) 8 else 1) }
                }
                OutlinedTextField(
                    value = controller.settings.concurrentFragments.toString(),
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) controller.updateSettings {
                            it.copy(concurrentFragments = value.toIntOrNull() ?: 0)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Concurrent fragment count (1–32)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = controller.settings.concurrentFragments !in 1..32,
                )
                OutlinedTextField(
                    value = controller.settings.maxConcurrentDownloads.toString(),
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) controller.updateSettings {
                            it.copy(maxConcurrentDownloads = value.toIntOrNull() ?: 0)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Simultaneous downloads (1–8)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = controller.settings.maxConcurrentDownloads !in 1..8,
                )
                Text(
                    "Limits independent downloads. Fragment concurrency below controls segments inside each download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NetworkSettingRow("Use Aria2", "Aria2 handles direct HTTP/HTTPS/FTP; yt-dlp handles DASH/HLS fragments.",
                    controller.settings.aria2Enabled) { enabled ->
                    controller.updateSettings { it.copy(aria2Enabled = enabled) }
                }
                OutlinedTextField(
                    value = controller.settings.aria2Connections.toString(),
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) controller.updateSettings {
                            it.copy(aria2Connections = value.toIntOrNull() ?: 0)
                        }
                    },
                    enabled = controller.settings.aria2Enabled,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Aria2 connections (2, 4, 8, 16 or 32)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = controller.settings.aria2Connections !in setOf(2, 4, 8, 16, 32),
                )
                NetworkSettingRow("Force IPv4", "Use IPv4 if available; explicit IPv4/IPv6 flags take precedence.",
                    controller.settings.forceIpv4) { enabled ->
                    controller.updateSettings { it.copy(forceIpv4 = enabled) }
                }
                NetworkSettingRow("Disable certificate verification",
                    "Unsafe: disables HTTPS certificate checks. Keep off unless diagnosing a trusted endpoint.",
                    controller.settings.disableCertificateCheck) { enabled ->
                    controller.updateSettings { it.copy(disableCertificateCheck = enabled) }
                }
                if (controller.settings.disableCertificateCheck) {
                    Text("Warning: HTTPS certificates will not be validated. Downloads and login sessions may be exposed to interception.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                NetworkSettingRow("Use saved cookie profile", "Attach the active Netscape cookie profile to yt-dlp requests.",
                    controller.settings.useCookieProfiles) { enabled ->
                    controller.updateSettings { it.copy(useCookieProfiles = enabled) }
                }
                Text("YouTube retry recovery is bounded and preserves selected formats, playlist options and cookie profiles.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (onNavigateToCookies != null) {
                    Button(onClick = onNavigateToCookies) { Text("Manage cookie profiles") }
                }
            }
        }
        }

        if (section == DesktopSettingsSection.FORMAT) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsSectionHeader("Video and subtitles", "Manage captions, output metadata and post-processing behavior.", Icons.Outlined.VideoFile)
                NetworkSettingRow(
                    "Download subtitles",
                    "Include sidecar subtitles with normal video downloads.",
                    controller.settings.downloadSubtitles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(downloadSubtitles = enabled) } },
                )
                NetworkSettingRow(
                    "Manual / original subtitles",
                    "Download subtitle tracks supplied by the source.",
                    controller.settings.manualSubtitles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(manualSubtitles = enabled) } },
                    enabled = controller.settings.downloadSubtitles,
                )
                NetworkSettingRow(
                    "Automatic subtitles",
                    "Include generated captions when available.",
                    controller.settings.automaticSubtitles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(automaticSubtitles = enabled) } },
                    enabled = controller.settings.downloadSubtitles,
                )
                NetworkSettingRow(
                    "Allow translated YouTube subtitles",
                    "By default KirinDL skips translated caption variants.",
                    controller.settings.autoTranslatedSubtitles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(autoTranslatedSubtitles = enabled) } },
                    enabled = controller.settings.downloadSubtitles && controller.settings.automaticSubtitles,
                )
                OutlinedTextField(
                    value = controller.settings.subtitleLanguages,
                    onValueChange = { value -> controller.updateSettings { settings -> settings.copy(subtitleLanguages = value) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Subtitle languages / yt-dlp pattern") },
                    enabled = controller.settings.downloadSubtitles,
                )
                OutlinedTextField(
                    value = controller.settings.subtitleOutputFormat,
                    onValueChange = { value -> controller.updateSettings { settings -> settings.copy(subtitleOutputFormat = value.trim().lowercase()) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Subtitle output (original, srt, vtt, ass or lrc)") },
                    enabled = controller.settings.downloadSubtitles,
                )
                NetworkSettingRow(
                    "Embed subtitles in video",
                    "Requires FFmpeg and a video download. Embedding may remux the output to MKV.",
                    controller.settings.embedSubtitles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(embedSubtitles = enabled) } },
                    enabled = controller.settings.downloadSubtitles &&
                        controller.settings.selectedMediaKind == com.kirin.desktop.data.MediaKind.VIDEO,
                )
                NetworkSettingRow(
                    "Keep subtitle files after embedding",
                    "Write the selected subtitle tracks alongside the video as well.",
                    controller.settings.keepSubtitleFiles,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(keepSubtitleFiles = enabled) } },
                    enabled = controller.settings.downloadSubtitles && controller.settings.embedSubtitles,
                )
                Divider()
                Text("Post-processing", style = MaterialTheme.typography.titleMedium)
                NetworkSettingRow(
                    "Embed metadata",
                    "Write media metadata into the output when FFmpeg is available.",
                    controller.settings.embedMetadataOverride ?: activeProfile.embedMetadata,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(embedMetadataOverride = enabled) } },
                )
                NetworkSettingRow(
                    "Embed thumbnail",
                    "Attach the cover image to supported output containers.",
                    controller.settings.embedThumbnailOverride ?: activeProfile.embedThumbnail,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(embedThumbnailOverride = enabled) } },
                )
                NetworkSettingRow(
                    "Embed chapters",
                    "Write chapter markers into supported video containers.",
                    controller.settings.embedChaptersOverride ?: activeProfile.embedChapters,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(embedChaptersOverride = enabled) } },
                )
                NetworkSettingRow(
                    "Save thumbnail image",
                    "Save the source thumbnail beside the downloaded media. JPEG is used when embedding the cover.",
                    controller.settings.saveThumbnails,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(saveThumbnails = enabled) } },
                )
                NetworkSettingRow(
                    "Merge multiple audio streams",
                    "Preserve selected multi-audio tracks during muxing.",
                    controller.settings.mergeAudioStreams,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(mergeAudioStreams = enabled) } },
                )
                NetworkSettingRow(
                    "Remux output to MKV",
                    "Use MKV for the final container. Requires FFmpeg.",
                    controller.settings.mergeToMkv,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(mergeToMkv = enabled) } },
                    enabled = controller.settings.selectedMediaKind == com.kirin.desktop.data.MediaKind.VIDEO,
                )
                NetworkSettingRow(
                    "Split download by chapters",
                    "Create a separate output file for each embedded chapter. Requires FFmpeg.",
                    controller.settings.splitByChapter,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(splitByChapter = enabled) } },
                    enabled = controller.settings.selectedMediaKind == com.kirin.desktop.data.MediaKind.VIDEO,
                )
                OutlinedTextField(
                    value = controller.settings.customVideoTitle,
                    onValueChange = { value -> controller.updateSettings { settings -> settings.copy(customVideoTitle = value) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Replace output title (optional)") },
                )
                Divider()
                Text("SponsorBlock", style = MaterialTheme.typography.titleMedium)
                NetworkSettingRow(
                    "Remove SponsorBlock segments",
                    "Skip supported sponsor and filler segments during processing.",
                    controller.settings.sponsorBlockEnabled,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(sponsorBlockEnabled = enabled) } },
                )
                OutlinedTextField(
                    value = controller.settings.sponsorBlockCategories,
                    onValueChange = { value -> controller.updateSettings { settings -> settings.copy(sponsorBlockCategories = value) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("SponsorBlock categories (comma-separated)") },
                    enabled = controller.settings.sponsorBlockEnabled,
                )
                NetworkSettingRow(
                    "Use download archive",
                    "Skip media already recorded in KirinDL's local download archive.",
                    controller.settings.downloadArchiveEnabled,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(downloadArchiveEnabled = enabled) } },
                )
                NetworkSettingRow(
                    "Restrict output filenames",
                    "Use yt-dlp's portable filename mode for downloaded files.",
                    controller.settings.restrictFilenames,
                    onCheckedChange = { enabled -> controller.updateSettings { it.copy(restrictFilenames = enabled) } },
                )
            }
        }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = controller::saveSettings) { Text("Save settings") }
            Button(
                onClick = controller::refreshEngineStatus,
                enabled = !controller.isCheckingEngines,
            ) {
                Text(if (controller.isCheckingEngines) "Checking..." else "Check engines")
            }
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    description: String,
    icon: ImageVector,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.padding(10.dp).size(24.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NetworkSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
