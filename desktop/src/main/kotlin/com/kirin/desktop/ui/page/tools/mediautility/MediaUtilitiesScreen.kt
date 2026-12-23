package com.kirin.desktop.ui.page.tools.mediautility

import java.nio.file.Files
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private enum class MediaUtilityTool(val title: String, val description: String) {
    INSPECTOR("Media Inspector", "Inspect local video/audio metadata and tracks."),
    METADATA("Metadata Editor", "Write tags to a new copy without re-encoding media."),
    CHAPTERS("Chapter / Clip Maker", "Split embedded chapters or create a manual clip."),
}

@Composable
fun MediaUtilitiesScreen(
    engine: MediaUtilityEngine = remember { MediaUtilityEngine() },
) {
    var selected by remember { mutableStateOf<MediaUtilityTool?>(null) }

    when (selected) {
        MediaUtilityTool.INSPECTOR -> MediaInspectorScreen(engine) { selected = null }
        MediaUtilityTool.METADATA -> MetadataEditorScreen(engine) { selected = null }
        MediaUtilityTool.CHAPTERS -> ChapterClipMakerScreen(engine) { selected = null }
        null -> MediaUtilitiesHome(onSelect = { selected = it })
    }
}

@Composable
private fun MediaUtilitiesHome(onSelect: (MediaUtilityTool) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Video and audio utilities", style = MaterialTheme.typography.titleLarge)
        Text(
            "These tools work with local media files and use the desktop FFmpeg/FFprobe installation.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MediaUtilityTool.entries.forEach { tool ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tool.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            tool.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = { onSelect(tool) }) { Text("Open") }
                }
            }
        }
    }
}

@Composable
private fun UtilityPage(
    title: String,
    description: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("Back to More Tools") }
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        content()
    }
}

@Composable
private fun UtilityCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

@Composable
private fun MediaInspectorScreen(engine: MediaUtilityEngine, onBack: () -> Unit) {
    var file by remember { mutableStateOf<Path?>(null) }
    var result by remember { mutableStateOf<MediaInspection?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    UtilityPage("Media Inspector", "Inspect codec, bitrate, resolution and tracks.", onBack) {
        UtilityCard {
            Text(
                file?.fileName?.toString() ?: "No media file selected",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    chooseFile("Choose local media")?.let { picked ->
                        file = picked
                        result = null
                        status = ""
                    }
                },
                enabled = !busy,
            ) { Text("Choose media file") }
            Button(
                onClick = {
                    val input = file ?: return@Button
                    scope.launch {
                        busy = true
                        status = "Inspecting media…"
                        runCatching { engine.inspect(input) }
                            .onSuccess {
                                result = it
                                status = "Inspection complete."
                            }
                            .onFailure { status = it.message ?: "Unable to inspect media." }
                        busy = false
                    }
                },
                enabled = file != null && !busy,
            ) { Text(if (busy) "Inspecting…" else "Inspect") }
        }
        result?.let { media ->
            UtilityCard {
                Text(media.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                InfoLine("Size", media.sizeBytes?.let(::formatBytes) ?: "Unknown")
                InfoLine("Duration", media.durationMs?.let(::formatDuration) ?: "Unknown")
                InfoLine(
                    "Resolution",
                    if (media.width != null && media.height != null) {
                        media.width.toString() + "×" + media.height
                    } else "N/A",
                )
                InfoLine(
                    "Bitrate",
                    media.bitrate?.takeIf { it > 0L }?.let { (it / 1000L).toString() + " kbps" } ?: "Unknown",
                )
            }
            UtilityCard {
                Text("Tracks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (media.tracks.isEmpty()) Text("No stream tracks were reported.")
                media.tracks.forEachIndexed { index, track ->
                    if (index > 0) HorizontalDivider()
                    Text(
                        (track.index + 1).toString() + ". " + track.type + " · " + track.codec,
                        fontWeight = FontWeight.Medium,
                    )
                    if (track.detail.isNotBlank()) {
                        Text(
                            track.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        StatusText(status)
    }
}

@Composable
private fun MetadataEditorScreen(engine: MediaUtilityEngine, onBack: () -> Unit) {
    var file by remember { mutableStateOf<Path?>(null) }
    var artwork by remember { mutableStateOf<Path?>(null) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var removeExisting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    UtilityPage("Metadata Editor", "Write tags to a new copy using stream-copy.", onBack) {
        UtilityCard {
            Text(
                file?.fileName?.toString() ?: "No media file selected",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    chooseFile("Choose media file")?.let {
                        file = it
                        artwork = null
                        status = ""
                    }
                },
                enabled = !busy,
            ) { Text(if (file == null) "Choose media file" else "Choose another file") }
            listOf(
                "Title" to title,
                "Artist" to artist,
                "Album" to album,
                "Year" to year,
                "Genre" to genre,
            ).forEach { (label, value) ->
                OutlinedTextField(
                    value = value,
                    onValueChange = { changed ->
                        when (label) {
                            "Title" -> title = changed
                            "Artist" -> artist = changed
                            "Album" -> album = changed
                            "Year" -> year = changed
                            "Genre" -> genre = changed
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(label) },
                    singleLine = true,
                )
            }
        }
        UtilityCard {
            Text("Cover artwork", style = MaterialTheme.typography.titleSmall)
            Text(
                artwork?.fileName?.toString() ?: "No replacement artwork selected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { chooseFile("Choose cover artwork", imagesOnly = true)?.let { artwork = it } },
                    enabled = !busy,
                ) { Text("Choose image") }
                OutlinedButton(onClick = { artwork = null }, enabled = artwork != null && !busy) {
                    Text("Clear")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Remove existing metadata")
                    Text(
                        "Clear old tags before applying the fields above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = removeExisting,
                    onCheckedChange = { removeExisting = it },
                    enabled = !busy,
                )
            }
            Button(
                onClick = {
                    val input = file ?: return@Button
                    scope.launch {
                        busy = true
                        status = "Writing metadata…"
                        runCatching {
                            engine.editMetadata(
                                input,
                                MetadataEdits(title, artist, album, year, genre, removeExisting),
                                artwork,
                            )
                        }.onSuccess { status = "Saved edited copy to $it" }
                            .onFailure { status = it.message ?: "Metadata edit failed." }
                        busy = false
                    }
                },
                enabled = file != null && !busy,
            ) { Text(if (busy) "Saving…" else "Save edited copy") }
        }
        StatusText(status)
    }
}

@Composable
private fun ChapterClipMakerScreen(engine: MediaUtilityEngine, onBack: () -> Unit) {
    var file by remember { mutableStateOf<Path?>(null) }
    var chapters by remember { mutableStateOf<List<ChapterMark>>(emptyList()) }
    var selectedChapter by remember { mutableStateOf<ChapterMark?>(null) }
    var start by remember { mutableStateOf("0") }
    var end by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    UtilityPage("Chapter / Clip Maker", "Split embedded chapters or make a manual clip.", onBack) {
        UtilityCard {
            Text(
                file?.fileName?.toString() ?: "No media file selected",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    chooseFile("Choose media file")?.let { picked ->
                        file = picked
                        chapters = emptyList()
                        selectedChapter = null
                        start = "0"
                        end = ""
                        scope.launch {
                            busy = true
                            status = "Reading chapters…"
                            runCatching { engine.readChapters(picked) }
                                .onSuccess {
                                    chapters = it
                                    status = if (it.isEmpty()) {
                                        "No embedded chapters found. Manual clipping is available."
                                    } else "Found " + it.size + " chapter(s)."
                                }
                                .onFailure {
                                    status = "Could not read chapters: " + (it.message ?: "unknown error")
                                }
                            busy = false
                        }
                    }
                },
                enabled = !busy,
            ) { Text(if (file == null) "Choose media file" else "Choose another file") }
        }
        if (chapters.isNotEmpty()) {
            UtilityCard {
                Text("Embedded chapters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                chapters.forEach { chapter ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            checked = selectedChapter == chapter,
                            onCheckedChange = {
                                selectedChapter = if (it) chapter else null
                                if (it) {
                                    start = chapter.startSeconds.toString()
                                    end = chapter.endSeconds.toString()
                                }
                            },
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(chapter.title, fontWeight = FontWeight.Medium)
                            Text(
                                formatSeconds(chapter.startSeconds) + "s → " +
                                    formatSeconds(chapter.endSeconds) + "s",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val input = file ?: return@Button
                        scope.launch {
                            busy = true
                            status = "Splitting " + chapters.size + " chapters…"
                            runCatching { engine.splitChapters(input, chapters) }
                                .onSuccess {
                                    status = "Created " + it.size + " chapter clips in Downloads/KirinDL/Clips."
                                }
                                .onFailure { status = it.message ?: "Chapter split failed." }
                            busy = false
                        }
                    },
                    enabled = file != null && !busy,
                ) { Text(if (busy) "Splitting…" else "Split all chapters") }
            }
        }
        UtilityCard {
            Text("Clip range", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Start (seconds)") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("End (seconds)") },
                    singleLine = true,
                )
            }
            Text(
                "FFmpeg stream-copy is used; video/audio are not re-encoded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    val input = file ?: return@Button
                    val startValue = start.toDoubleOrNull() ?: return@Button
                    val endValue = end.toDoubleOrNull() ?: return@Button
                    scope.launch {
                        busy = true
                        status = "Creating clip…"
                        runCatching { engine.makeClip(input, startValue, endValue) }
                            .onSuccess { status = "Saved clip to $it" }
                            .onFailure { status = it.message ?: "Clip creation failed." }
                        busy = false
                    }
                },
                enabled = file != null && !busy &&
                    start.toDoubleOrNull()?.isFinite() == true &&
                    end.toDoubleOrNull()?.isFinite() == true &&
                    (end.toDoubleOrNull() ?: 0.0) > (start.toDoubleOrNull() ?: 0.0),
            ) { Text(if (busy) "Creating…" else "Create clip") }
        }
        StatusText(status)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatusText(value: String) {
    if (value.isNotBlank()) {
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun chooseFile(title: String, imagesOnly: Boolean = false): Path? {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        isFileSelectionEnabled = true
        isDirectorySelectionEnabled = false
        isAcceptAllFileFilterUsed = !imagesOnly
        if (imagesOnly) {
            fileFilter = FileNameExtensionFilter("Images (JPG, PNG, WebP)", "jpg", "jpeg", "png", "webp")
        }
    }
    if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return null
    return chooser.selectedFile?.toPath()?.toAbsolutePath()?.normalize()
        ?.takeIf { Files.isRegularFile(it) }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (index == 0) "$bytes B"
    else String.format(java.util.Locale.ROOT, "%.1f %s", value, units[index])
}

private fun formatDuration(durationMs: Long): String {
    val total = durationMs.coerceAtLeast(0L) / 1000L
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

private fun formatSeconds(seconds: Double): String = String.format(java.util.Locale.ROOT, "%.3f", seconds)
