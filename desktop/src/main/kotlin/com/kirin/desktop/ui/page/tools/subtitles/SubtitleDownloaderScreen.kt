package com.kirin.desktop.ui.page.tools.subtitles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleDownloaderScreen(controller: SubtitleDownloaderController) {
    val state by controller.state.collectAsState()
    val currentProgress = state.progress
    var formatExpanded by remember { mutableStateOf(false) }
    val languages = state.available?.all.orEmpty()
    val formats = listOf("original", "srt", "vtt", "ass", "lrc")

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
                    Text("Subtitle Downloader", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Download manual or auto-generated subtitle tracks without downloading the video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.url,
                        onValueChange = controller::setUrl,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Video URL") },
                        singleLine = true,
                        enabled = !state.isBusy,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = controller::fetchLanguages,
                            enabled = state.url.isNotBlank() && !state.isBusy,
                        ) {
                            Text("Fetch subtitle tracks")
                        }
                        OutlinedButton(
                            onClick = controller::clearLog,
                            enabled = state.outputLog.isNotBlank() && !state.isBusy,
                        ) {
                            Text("Clear log")
                        }
                    }
                }
            }
        }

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
                    Text("Subtitle source", style = MaterialTheme.typography.titleMedium)
                    ToggleRow("Manual / original subtitles", state.includeManual, !state.isBusy) {
                        controller.setSources(it, state.includeAutomatic)
                    }
                    ToggleRow("Auto-generated subtitles", state.includeAutomatic, !state.isBusy) {
                        controller.setSources(state.includeManual, it)
                    }
                    OutlinedTextField(
                        value = state.selectedLanguage,
                        onValueChange = controller::setSelectedLanguage,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Language / yt-dlp pattern") },
                        supportingText = { Text("Examples: en, en.*, ja, all") },
                        singleLine = true,
                        enabled = !state.isBusy,
                    )
                    if (languages.isNotEmpty()) {
                        Text("Available languages", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(languages, key = { it }) { language ->
                                FilterChip(
                                    selected = state.selectedLanguage == language,
                                    onClick = { controller.setSelectedLanguage(language) },
                                    label = { Text(language) },
                                    enabled = !state.isBusy,
                                )
                            }
                        }
                    } else if (state.available != null) {
                        Text(
                            "No subtitle languages were returned. You can still type a language pattern above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text("Output format", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(
                            onClick = { formatExpanded = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.outputFormat == "original") "Original format" else state.outputFormat.uppercase())
                        }
                        DropdownMenu(
                            expanded = formatExpanded,
                            onDismissRequest = { formatExpanded = false },
                        ) {
                            formats.forEach { format ->
                                DropdownMenuItem(
                                    text = { Text(if (format == "original") "Original format" else format.uppercase()) },
                                    onClick = {
                                        controller.setOutputFormat(format)
                                        formatExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    if (state.isBusy && currentProgress != null) {
                        LinearProgressIndicator(
                            progress = currentProgress,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = controller::download,
                            enabled = !state.isBusy && state.url.isNotBlank() &&
                                state.selectedLanguage.isNotBlank() &&
                                (state.includeManual || state.includeAutomatic),
                        ) {
                            Text("Download subtitles")
                        }
                        if (state.isBusy) {
                            OutlinedButton(onClick = controller::cancel) {
                                Text("Cancel")
                            }
                        }
                    }
                    state.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.outputDirectory?.let {
                        Text("Output folder: $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (state.outputLog.isNotBlank()) {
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
                        Text("Task log", style = MaterialTheme.typography.titleMedium)
                        SelectionContainer {
                            Text(
                                state.outputLog,
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}
