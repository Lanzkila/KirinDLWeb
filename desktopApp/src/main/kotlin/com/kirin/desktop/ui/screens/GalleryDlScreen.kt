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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.gallery.GalleryDlController
import com.kirin.desktop.gallery.GalleryExportFilter

@Composable
fun GalleryDlScreen(controller: GalleryDlController) {
    var showAdvanced by remember { mutableStateOf(false) }
    val preferences = controller.preferences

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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Gallery-DL Engine", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Install the upstream Gallery-DL source from Codeberg and run it in an isolated Python environment.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (controller.engineVersion.isBlank()) "Engine: Not installed"
                    else "Engine: " + controller.engineVersion,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (controller.engineVersion.isBlank()) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
                if (controller.engineSource.isNotBlank()) {
                    Text(controller.engineSource, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    controller.pythonStatus?.message ?: "Python runtime status is not available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (controller.pythonStatus?.ready == true) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = preferences.pythonExecutable,
                    onValueChange = controller::updatePythonExecutable,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Python executable (blank = auto-detect)") },
                    placeholder = { Text("C:/Python312/python.exe") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                            dialogTitle = "Select Python executable"
                            fileSelectionMode = JFileChooser.FILES_ONLY
                            isMultiSelectionEnabled = false
                            fileFilter = FileNameExtensionFilter("Python executable", "exe")
                        }
                        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                            controller.updatePythonExecutable(chooser.selectedFile.absolutePath)
                        }
                    }) { Text("Browse Python") }
                    Button(onClick = controller::savePreferences, enabled = !controller.isBusy) {
                        Text("Save")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = controller::setupPython, enabled = !controller.isBusy) {
                        Text("Setup Python")
                    }
                    Button(
                        onClick = controller::installOrUpdateEngine,
                        enabled = !controller.isBusy && controller.pythonStatus?.ready == true,
                    ) { Text("Install / Update Engine") }
                    OutlinedButton(
                        onClick = controller::runDiagnostics,
                        enabled = !controller.isBusy && controller.engineVersion.isNotBlank() &&
                            controller.pythonStatus?.ready == true,
                    ) { Text("Diagnostics") }
                }
                controller.diagnostics?.let { report ->
                    Text("Gallery-DL " + report.engineVersion, style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Ready modules: " + report.readyModules.joinToString(", ")
                            .ifBlank { "None reported" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (report.missingOptionalModules.isNotEmpty()) {
                        Text(
                            "Optional modules missing: " + report.missingOptionalModules.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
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
                Text("Inspect and download", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = controller.urlInput,
                    onValueChange = controller::updateUrl,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Gallery URL") },
                    placeholder = { Text("https://...") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = controller::inspectUrl,
                        enabled = !controller.isBusy && controller.engineVersion.isNotBlank() &&
                            controller.pythonStatus?.ready == true && controller.urlInput.isNotBlank(),
                    ) { Text("Inspect URL") }
                    Button(
                        onClick = controller::requestDownload,
                        enabled = !controller.isBusy && controller.extractorInfo?.supported == true,
                    ) { Text("Download") }
                    OutlinedButton(
                        onClick = controller::cancelCurrentAction,
                        enabled = controller.isBusy,
                    ) { Text("Cancel") }
                }

                controller.extractorInfo?.let { info ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                if (info.supported) info.label else "Extractor not supported",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (info.title.isNotBlank()) Text(info.title, style = MaterialTheme.typography.bodyMedium)
                            if (info.author.isNotBlank()) Text("By " + info.author, style = MaterialTheme.typography.bodySmall)
                            val itemCount = if (info.estimatedItemCount == null) "" else {
                                " · " + info.estimatedItemCount + if (info.itemCountExact) " items" else " estimated/scanned"
                            }
                            Text(
                                info.mediaType.ifBlank { "Unknown media" } + itemCount,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (info.preflightError.isNotBlank()) {
                                Text(info.preflightError, color = MaterialTheme.colorScheme.tertiary)
                            }
                            if (info.previewItems.isNotEmpty()) {
                                Text("Preview items", style = MaterialTheme.typography.labelLarge)
                                info.previewItems.take(8).forEach { item ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(item.title, style = MaterialTheme.typography.bodySmall)
                                        if (item.creator.isNotBlank()) {
                                            Text(item.creator, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Download settings", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = controller.outputDirectory,
                    onValueChange = controller::updateOutputDirectory,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Gallery output folder") },
                )
                OutlinedButton(onClick = {
                    val current = File(controller.outputDirectory)
                    val chooser = JFileChooser(
                        current.takeIf(File::isDirectory)
                            ?: FileSystemView.getFileSystemView().homeDirectory,
                    ).apply {
                        dialogTitle = "Choose Gallery-DL output folder"
                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                        isAcceptAllFileFilterUsed = false
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        controller.updateOutputDirectory(chooser.selectedFile.absolutePath)
                    }
                }) { Text("Browse output folder") }
                GalleryDropdown(
                    value = GalleryExportFilter.entries.firstOrNull { it.id == preferences.exportFilter }
                        ?: GalleryExportFilter.ALL,
                    onSelected = controller::setExportFilter,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(
                        checked = preferences.confirmBeforeDownload,
                        onCheckedChange = { value ->
                            controller.updatePreferences { it.copy(confirmBeforeDownload = value) }
                        },
                    )
                    Text("Confirm before starting each download")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(
                        checked = preferences.expertConfigEnabled,
                        onCheckedChange = { value ->
                            controller.updatePreferences { it.copy(expertConfigEnabled = value) }
                        },
                    )
                    Text("Use custom Gallery-DL config")
                }
                Button(onClick = controller::savePreferences, enabled = !controller.isBusy) {
                    Text("Save download settings")
                }
                Button(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (showAdvanced) "Hide advanced settings" else "Advanced config and cookies") }

                if (showAdvanced) {
                    OutlinedTextField(
                        value = controller.configText,
                        onValueChange = controller::updateConfigText,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 340.dp),
                        label = { Text("config.json") },
                        minLines = 8,
                        maxLines = 16,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = controller::saveConfig) { Text("Save config") }
                        OutlinedButton(onClick = controller::resetConfig) { Text("Reset") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                                dialogTitle = "Import Gallery-DL config"
                                fileSelectionMode = JFileChooser.FILES_ONLY
                                fileFilter = FileNameExtensionFilter("JSON files", "json")
                            }
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                controller.importConfig(chooser.selectedFile.toPath())
                            }
                        }) { Text("Import config") }
                        OutlinedButton(onClick = {
                            val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                                dialogTitle = "Export Gallery-DL config"
                                selectedFile = File("gallery-dl-config.json")
                                fileSelectionMode = JFileChooser.FILES_ONLY
                            }
                            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                controller.exportConfig(chooser.selectedFile.toPath())
                            }
                        }) { Text("Export config") }
                    }
                    Text(
                        "Cookies are stored privately and copied to a temporary per-download file. Their contents are never displayed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val chooser = JFileChooser(FileSystemView.getFileSystemView().homeDirectory).apply {
                                dialogTitle = "Import Netscape cookies.txt"
                                fileSelectionMode = JFileChooser.FILES_ONLY
                                fileFilter = FileNameExtensionFilter("Cookie files", "txt")
                            }
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                controller.importCookies(chooser.selectedFile.toPath())
                            }
                        }) { Text("Import cookies") }
                        OutlinedButton(onClick = controller::clearCookies) { Text("Clear cookies") }
                        OutlinedButton(onClick = controller::clearCache) { Text("Clear cache") }
                    }
                }
            }
        }

        if (controller.isBusy) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(controller.statusMessage.orEmpty(), style = MaterialTheme.typography.titleSmall)
                    val state = controller.progress
                    if (state?.estimatedTotal != null && state.estimatedTotal > 0) {
                        LinearProgressIndicator(
                            progress = (state.completedFiles.toFloat() / state.estimatedTotal.toFloat())
                                .coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        state?.stage.orEmpty() +
                            if (state == null) "" else " · " + state.completedFiles + " file(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        controller.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.lastResult?.let { result ->
            Text("Downloaded files: " + result.savedCount, style = MaterialTheme.typography.titleMedium)
            Text(result.destinationDirectory.toString(), style = MaterialTheme.typography.bodySmall)
            result.savedFiles.take(20).forEach { file ->
                Text(file.fileName.toString(), style = MaterialTheme.typography.bodySmall)
            }
        }

        if (controller.history.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("History", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = controller::clearHistory) { Text("Clear history") }
            }
            controller.history.take(12).forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            if (item.success) item.extractorLabel.ifBlank { "Completed" } else "Failed",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (item.success) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                        )
                        Text(item.url, style = MaterialTheme.typography.bodySmall)
                        if (item.error.isNotBlank()) {
                            Text(item.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(
                                item.savedFiles.size.toString() + " file(s) · " + item.destinationDirectory,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }

    if (controller.showDownloadConfirmation) {
        AlertDialog(
            onDismissRequest = controller::dismissDownloadConfirmation,
            title = { Text("Start Gallery-DL download?") },
            text = {
                Text(
                    controller.extractorInfo?.label?.ifBlank { controller.urlInput }
                        ?: controller.urlInput,
                )
            },
            confirmButton = {
                TextButton(onClick = controller::confirmDownload) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = controller::dismissDownloadConfirmation) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun GalleryDropdown(
    value: GalleryExportFilter,
    onSelected: (GalleryExportFilter) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text("Export filter", style = MaterialTheme.typography.labelMedium)
        Button(onClick = { expanded = true }) { Text(value.label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GalleryExportFilter.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}
