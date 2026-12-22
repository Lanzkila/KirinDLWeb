package com.kirin.desktop.ui.screens

import javax.swing.JFileChooser
import javax.swing.filechooser.FileSystemView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.ui.DesktopAppController

@Composable
fun SettingsScreen(controller: DesktopAppController) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Storage", style = MaterialTheme.typography.titleLarge)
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

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Download engines", style = MaterialTheme.typography.titleLarge)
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
                    value = controller.settings.audioFormat,
                    onValueChange = {
                        controller.updateSettings { settings ->
                            settings.copy(audioFormat = it.trim().lowercase())
                        }
                    },
                    singleLine = true,
                    label = { Text("Audio conversion format") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = controller::saveSettings) { Text("Save settings") }
                    Button(
                        onClick = controller::refreshEngineStatus,
                        enabled = !controller.isCheckingEngines,
                    ) {
                        Text(if (controller.isCheckingEngines) "Checking..." else "Check engines")
                    }
                }
                Text(
                    "Auto-detection checks runtime/tools and your Windows PATH. Engine executables are not bundled in the source repository.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}
