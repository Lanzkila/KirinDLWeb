package com.kirin.desktop.ui.screens

import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import javax.swing.filechooser.FileSystemView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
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
import com.kirin.desktop.converter.AudioCodec
import com.kirin.desktop.converter.AudioContainer
import com.kirin.desktop.converter.MediaConverterController
import com.kirin.desktop.converter.MediaConverterPreset
import com.kirin.desktop.converter.MediaConverterSettings
import com.kirin.desktop.converter.MediaOutputType
import com.kirin.desktop.converter.VideoCodec
import com.kirin.desktop.converter.VideoContainer

@Composable
fun MediaConverterScreen(controller: MediaConverterController) {
    var showAdvanced by remember { mutableStateOf(false) }
    val settings = controller.settings

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Media Converter", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Convert local video and audio files with FFmpeg for Windows.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                                dialogTitle = "Select media files"
                                isMultiSelectionEnabled = true
                                fileSelectionMode = JFileChooser.FILES_ONLY
                                fileFilter = FileNameExtensionFilter(
                                    "Media files",
                                    "mp4", "mkv", "mov", "avi", "webm", "flv", "wmv",
                                    "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus",
                                )
                            }
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                controller.addFiles(chooser.selectedFiles.map { it.toPath() })
                            }
                        },
                        enabled = !controller.isRunning,
                    ) { Text("Select media") }
                    OutlinedButton(
                        onClick = controller::clearFiles,
                        enabled = !controller.isRunning && controller.inputFiles.isNotEmpty(),
                    ) { Text("Clear list") }
                }

                if (controller.inputFiles.isEmpty()) {
                    Text(
                        "No input files selected.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        controller.inputFiles.forEach { path ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(path.fileName.toString(), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        path.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { controller.removeFile(path) },
                                    enabled = !controller.isRunning,
                                ) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Conversion settings", style = MaterialTheme.typography.titleLarge)
                EnumDropdown(
                    label = "Preset",
                    value = controller.selectedPreset,
                    options = MediaConverterPreset.entries,
                    labelOf = { it.label },
                    onSelected = controller::setPreset,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EnumDropdown(
                        label = "Output type",
                        value = settings.outputType,
                        options = MediaOutputType.entries,
                        labelOf = { it.label },
                        onSelected = { type ->
                            controller.updateSettings {
                                if (type == MediaOutputType.AUDIO) {
                                    it.copy(
                                        outputType = type,
                                        audioContainer = AudioContainer.MP3,
                                        audioCodec = AudioCodec.MP3,
                                        fastRemux = false,
                                    )
                                } else {
                                    it.copy(
                                        outputType = type,
                                        videoContainer = VideoContainer.MP4,
                                        videoCodec = VideoCodec.H264,
                                        audioCodec = AudioCodec.AAC,
                                        fastRemux = false,
                                    )
                                }
                            }
                        },
                    )
                    if (settings.outputType == MediaOutputType.VIDEO) {
                        EnumDropdown(
                            label = "Container",
                            value = settings.videoContainer,
                            options = VideoContainer.entries,
                            labelOf = { it.label },
                            onSelected = { container ->
                                controller.updateSettings { current ->
                                    if (container == VideoContainer.WEBM) {
                                        current.copy(
                                            videoContainer = container,
                                            videoCodec = VideoCodec.VP9,
                                            audioCodec = AudioCodec.OPUS,
                                            fastRemux = false,
                                        )
                                    } else {
                                        current.copy(
                                            videoContainer = container,
                                            videoCodec = if (current.videoCodec == VideoCodec.COPY) {
                                                VideoCodec.H264
                                            } else current.videoCodec,
                                            audioCodec = if (current.audioCodec == AudioCodec.COPY) {
                                                AudioCodec.AAC
                                            } else current.audioCodec,
                                            fastRemux = false,
                                        )
                                    }
                                }
                            },
                        )
                    } else {
                        EnumDropdown(
                            label = "Audio format",
                            value = settings.audioContainer,
                            options = AudioContainer.entries,
                            labelOf = { it.label },
                            onSelected = { container ->
                                val codec = when (container) {
                                    AudioContainer.MP3 -> AudioCodec.MP3
                                    AudioContainer.M4A -> AudioCodec.AAC
                                    AudioContainer.OPUS -> AudioCodec.OPUS
                                    AudioContainer.OGG -> AudioCodec.VORBIS
                                    AudioContainer.FLAC -> AudioCodec.FLAC
                                    AudioContainer.WAV -> AudioCodec.PCM
                                }
                                controller.updateSettings {
                                    it.copy(audioContainer = container, audioCodec = codec, fastRemux = false)
                                }
                            },
                        )
                    }
                }

                if (settings.outputType == MediaOutputType.VIDEO) {
                    EnumDropdown(
                        label = "Video codec",
                        value = settings.videoCodec,
                        options = VideoCodec.entries,
                        labelOf = { it.label },
                        onSelected = { codec ->
                            controller.updateSettings {
                                it.copy(videoCodec = codec, fastRemux = codec == VideoCodec.COPY)
                            }
                        },
                    )
                }
                EnumDropdown(
                    label = "Audio codec",
                    value = settings.audioCodec,
                    options = AudioCodec.entries,
                    labelOf = { it.label },
                    onSelected = { codec ->
                        controller.updateSettings { it.copy(audioCodec = codec) }
                    },
                )

                OutlinedButton(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !controller.isRunning,
                ) { Text(if (showAdvanced) "Hide advanced settings" else "Advanced settings") }

                if (showAdvanced) {
                    AdvancedConverterSettings(settings, controller::updateSettings)
                }

                Text(
                    controller.ffmpegMessage,
                    color = if (controller.ffmpegMessage.contains("ready", ignoreCase = true)) {
                        MaterialTheme.colorScheme.primary
                    } else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = controller.outputDirectory,
                    onValueChange = controller::updateOutputDirectory,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Output folder") },
                )
                OutlinedButton(onClick = {
                    val current = File(controller.outputDirectory)
                    val chooser = JFileChooser(
                        current.takeIf(File::isDirectory)
                            ?: FileSystemView.getFileSystemView().homeDirectory,
                    ).apply {
                        dialogTitle = "Choose conversion output folder"
                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                        isAcceptAllFileFilterUsed = false
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        controller.updateOutputDirectory(chooser.selectedFile.absolutePath)
                    }
                }) { Text("Browse output folder") }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = controller::saveSettings,
                        enabled = !controller.isRunning,
                    ) { Text("Save settings") }
                    Button(
                        onClick = controller::startConversion,
                        enabled = !controller.isRunning && controller.inputFiles.isNotEmpty(),
                    ) { Text("Convert all") }
                    OutlinedButton(
                        onClick = controller::cancel,
                        enabled = controller.isRunning,
                    ) { Text("Cancel") }
                }
            }
        }

        if (controller.isRunning) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Converting " + controller.currentFileIndex + " of " +
                            controller.inputFiles.size + ": " + controller.currentFile.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val state = controller.progress
                    if (state?.fraction == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = state.fraction.coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val detail = state?.detail?.takeIf(String::isNotBlank)
                    Text(
                        state?.stage.orEmpty() + if (detail == null) "" else " · " + detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        controller.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (controller.completed.isNotEmpty()) {
            Text("Completed", style = MaterialTheme.typography.titleMedium)
            controller.completed.forEach { result ->
                Text(
                    result.sourceName + " → " + result.outputPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (controller.failed.isNotEmpty()) {
            Text("Failed", style = MaterialTheme.typography.titleMedium)
            controller.failed.forEach { failure ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(failure.sourceName, style = MaterialTheme.typography.bodySmall)
                    Text(
                        failure.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedConverterSettings(
    settings: MediaConverterSettings,
    onChange: ((MediaConverterSettings) -> MediaConverterSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (settings.outputType == MediaOutputType.VIDEO) {
            NumericField(
                "Video bitrate (kbps)",
                settings.videoBitrateKbps?.toString().orEmpty(),
            ) { value -> onChange { it.copy(videoBitrateKbps = value.toIntOrNull()) } }
            NumericField(
                "Resolution height",
                settings.resolutionHeight?.toString().orEmpty(),
            ) { value -> onChange { it.copy(resolutionHeight = value.toIntOrNull()) } }
            NumericField(
                "FPS",
                settings.fps?.toString().orEmpty(),
            ) { value -> onChange { it.copy(fps = value.toIntOrNull()) } }
            NumericField(
                "CRF (0–51)",
                settings.crf?.toString().orEmpty(),
            ) { value -> onChange { it.copy(crf = value.toIntOrNull()) } }
        }
        NumericField(
            "Audio bitrate (kbps)",
            settings.audioBitrateKbps?.toString().orEmpty(),
        ) { value -> onChange { it.copy(audioBitrateKbps = value.toIntOrNull()) } }
        NumericField(
            "Sample rate (Hz)",
            settings.sampleRate?.toString().orEmpty(),
        ) { value -> onChange { it.copy(sampleRate = value.toIntOrNull()) } }
        NumericField(
            "Audio channels",
            settings.audioChannels?.toString().orEmpty(),
        ) { value -> onChange { it.copy(audioChannels = value.toIntOrNull()) } }
        NumericField(
            "Trim start (seconds)",
            settings.trimStartSeconds?.toString().orEmpty(),
        ) { value -> onChange { it.copy(trimStartSeconds = value.toDoubleOrNull()) } }
        NumericField(
            "Trim end (seconds)",
            settings.trimEndSeconds?.toString().orEmpty(),
        ) { value -> onChange { it.copy(trimEndSeconds = value.toDoubleOrNull()) } }
        CheckSetting("Keep metadata", settings.keepMetadata) { value ->
            onChange { it.copy(keepMetadata = value) }
        }
        CheckSetting("Keep subtitles", settings.keepSubtitles) { value ->
            onChange { it.copy(keepSubtitles = value) }
        }
        if (settings.outputType == MediaOutputType.VIDEO) {
            CheckSetting("Remove audio from output video", settings.removeAudio) { value ->
                onChange { it.copy(removeAudio = value) }
            }
        }
    }
}

@Composable
private fun NumericField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
    )
}

@Composable
private fun CheckSetting(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun <T> EnumDropdown(
    label: String,
    value: T,
    options: List<T>,
    labelOf: (T) -> String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember(label) { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Button(onClick = { expanded = true }) { Text(labelOf(value)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelOf(option)) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}
