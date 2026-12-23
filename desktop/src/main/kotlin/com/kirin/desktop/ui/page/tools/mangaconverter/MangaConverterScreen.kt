package com.kirin.desktop.ui.page.tools.mangaconverter

import java.nio.file.Files
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun MangaConverterScreen(controller: MangaConverterController) {
    val state by controller.state.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "ZIP / CBZ manga conversion",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Supported: ZIP → CBZ, CBZ → ZIP, ZIP → PDF and CBZ → PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { chooseArchives()?.let(controller::addFiles) },
                        enabled = !state.isRunning,
                    ) {
                        Text(if (state.inputs.isEmpty()) "Select ZIP / CBZ" else "Add files")
                    }
                    OutlinedButton(
                        onClick = controller::clearInputs,
                        enabled = state.inputs.isNotEmpty() && !state.isRunning,
                    ) {
                        Text("Clear")
                    }
                }
                Text(
                    "Output: ${state.outputDirectory}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { chooseOutputDirectory(state.outputDirectory)?.let(controller::setOutputDirectory) },
                    enabled = !state.isRunning,
                ) {
                    Text("Change output folder")
                }
            }
        }

        if (state.inputs.isNotEmpty()) {
            item {
                Text("Input files · ${state.inputs.size}", style = MaterialTheme.typography.titleSmall)
            }
            items(state.inputs, key = { it.path.toString() }) { input ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(input.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            input.sizeBytes?.let(::formatBytes) ?: "Size unknown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { controller.removeInput(input.path) },
                        enabled = !state.isRunning,
                    ) {
                        Text("Remove")
                    }
                }
            }
        }

        item {
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeDropdown(
                    selected = state.settings.mode,
                    enabled = !state.isRunning,
                    onSelected = { mode -> controller.updateSettings { it.copy(mode = mode) } },
                )
                ToggleRow("Natural page sorting", state.settings.naturalSort, !state.isRunning) { value ->
                    controller.updateSettings { it.copy(naturalSort = value) }
                }
                ToggleRow("Remove junk files", state.settings.removeJunkFiles, !state.isRunning) { value ->
                    controller.updateSettings { it.copy(removeJunkFiles = value) }
                }
                if (state.settings.mode == MangaConversionMode.ZIP_TO_CBZ) {
                    ToggleRow("Create ComicInfo.xml", state.settings.includeComicInfo, !state.isRunning) { value ->
                        controller.updateSettings { it.copy(includeComicInfo = value) }
                    }
                    if (state.settings.includeComicInfo) {
                        OutlinedTextField(
                            value = state.settings.title,
                            onValueChange = { value -> controller.updateSettings { it.copy(title = value) } },
                            label = { Text("Manga title") },
                            enabled = !state.isRunning,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = state.settings.author,
                            onValueChange = { value -> controller.updateSettings { it.copy(author = value) } },
                            label = { Text("Author / writer") },
                            enabled = !state.isRunning,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (state.isRunning || state.progress != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.stage, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        state.currentItem,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LinearProgressIndicator(
                        progress = { (state.progress ?: 0f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        state.errorMessage?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }

        if (state.completed.isNotEmpty()) {
            item {
                Text("Completed · ${state.completed.size}", style = MaterialTheme.typography.titleSmall)
            }
            items(state.completed, key = { it.outputPath }) { result ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(result.sourceName, fontWeight = FontWeight.Medium)
                    Text(
                        result.outputPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${result.pageCount} image page(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.failures.isNotEmpty()) {
            item { Text("Failed · ${state.failures.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error) }
            items(state.failures, key = { it.sourceName }) { failure ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(failure.sourceName, fontWeight = FontWeight.Medium)
                    Text(failure.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            if (state.isRunning) {
                OutlinedButton(onClick = controller::cancel, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancel conversion")
                }
            } else {
                Button(
                    onClick = controller::convertAll,
                    enabled = state.inputs.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Convert ${state.inputs.size.coerceAtLeast(1)} file(s)")
                }
            }
        }
    }
}

@Composable
private fun ModeDropdown(
    selected: MangaConversionMode,
    enabled: Boolean,
    onSelected: (MangaConversionMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Conversion", style = MaterialTheme.typography.labelMedium)
        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(selected.label)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                MangaConversionMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(mode.label) },
                        onClick = {
                            expanded = false
                            onSelected(mode)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

private fun chooseArchives(): List<Path>? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select manga archives"
        isMultiSelectionEnabled = true
        fileSelectionMode = JFileChooser.FILES_ONLY
        isAcceptAllFileFilterUsed = false
        addChoosableFileFilter(FileNameExtensionFilter("ZIP / CBZ archives", "zip", "cbz"))
    }
    if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return null
    return chooser.selectedFiles.map { it.toPath() }.ifEmpty { listOf(chooser.selectedFile.toPath()) }
}

private fun chooseOutputDirectory(current: Path): Path? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Choose manga output folder"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isAcceptAllFileFilterUsed = false
        currentDirectory = current.takeIf { Files.isDirectory(it) }?.toFile()
            ?: Path.of(System.getProperty("user.home"), "Downloads").toFile()
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile.toPath()
    } else null
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(java.util.Locale.ROOT, "%.1f %s", value, units[unit])
}
