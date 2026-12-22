package com.kirin.desktop.ui.screens

import java.awt.image.BufferedImage
import javax.swing.ImageIcon
import javax.swing.JLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.AppPaths
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.formatByteSize
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.thumbnail.ThumbnailDownloader
import com.kirin.desktop.thumbnail.ThumbnailFormat
import com.kirin.desktop.thumbnail.ThumbnailPreview
import com.kirin.desktop.thumbnail.ThumbnailQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ThumbnailScreen() {
    val scope = rememberCoroutineScope()
    val downloader = remember { ThumbnailDownloader() }
    val store = remember { DesktopStore() }
    val engine = remember { YtDlpEngine(store) }

    var url by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<ThumbnailPreview?>(null) }
    var selectedFormat by remember { mutableStateOf(ThumbnailFormat.JPG) }
    var selectedQuality by remember { mutableStateOf(ThumbnailQuality.ORIGINAL) }
    var isInspecting by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resultMessage by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("YouTube Thumbnail Downloader", style = MaterialTheme.typography.titleLarge)
                Text(
                    "KirinDL checks maxresdefault first and falls back to a smaller YouTube thumbnail when needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            preview = null
                            errorMessage = null
                            resultMessage = null
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("YouTube video URL") },
                        placeholder = { Text("https://www.youtube.com/watch?v=...") },
                    )
                    Button(
                        onClick = {
                            if (!isInspecting) {
                                isInspecting = true
                                errorMessage = null
                                resultMessage = null
                                scope.launch {
                                    try {
                                        preview = downloader.fetchPreview(url)
                                        fileName = "thumbnail-" + preview?.videoId.orEmpty()
                                    } catch (error: Exception) {
                                        errorMessage = error.message
                                            ?: "Could not read this video thumbnail."
                                    } finally {
                                        isInspecting = false
                                    }
                                }
                            }
                        },
                        enabled = !isInspecting && url.isNotBlank(),
                    ) {
                        Text(if (isInspecting) "Checking..." else "Preview")
                    }
                }
            }
        }

        preview?.let { image ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Thumbnail preview", style = MaterialTheme.typography.titleMedium)
                    key(image.videoId + image.sourceSize + image.sourceUrl) {
                        SwingPanel(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                            factory = {
                                JLabel(ImageIcon(scalePreview(image.image, 880, 280))).apply {
                                    horizontalAlignment = JLabel.CENTER
                                }
                            },
                        )
                    }
                    Text(
                        image.width.toString() + " × " + image.height + " · " +
                            image.sourceSize + " · " + image.sourceUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Output file name") },
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThumbnailDropdown(
                            label = "Format",
                            value = selectedFormat.label,
                            values = ThumbnailFormat.entries.map { it.label },
                            onSelected = { value ->
                                selectedFormat = ThumbnailFormat.entries.first { it.label == value }
                            },
                        )
                        ThumbnailDropdown(
                            label = "Quality",
                            value = selectedQuality.label,
                            values = ThumbnailQuality.entries.map { it.label },
                            onSelected = { value ->
                                selectedQuality = ThumbnailQuality.entries.first { it.label == value }
                            },
                        )
                    }

                    if (selectedFormat == ThumbnailFormat.WEBP) {
                        Text(
                            "WebP output uses FFmpeg configured in Settings or detected in Windows PATH. The FFmpeg build must include libwebp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Button(
                        onClick = {
                            if (!isSaving) {
                                isSaving = true
                                errorMessage = null
                                resultMessage = null
                                scope.launch {
                                    try {
                                        val saved = withContext(Dispatchers.IO) {
                                            val ffmpeg = if (selectedFormat == ThumbnailFormat.WEBP) {
                                                engine.checkFfmpeg().executable
                                            } else null
                                            downloader.save(
                                                preview = image,
                                                outputDirectory = AppPaths.defaultDownloadDirectory()
                                                    .resolve("Thumbnails"),
                                                fileName = fileName,
                                                format = selectedFormat,
                                                quality = selectedQuality,
                                                ffmpegExecutable = ffmpeg,
                                            )
                                        }
                                        resultMessage = "Saved: " + saved.path +
                                            " (" + formatByteSize(saved.size) + ")"
                                    } catch (error: Exception) {
                                        errorMessage = error.message
                                            ?: "Could not save the thumbnail."
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            }
                        },
                        enabled = !isSaving && fileName.isNotBlank(),
                    ) {
                        Text(if (isSaving) "Saving..." else "Save thumbnail")
                    }
                }
            }
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        resultMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ThumbnailDropdown(
    label: String,
    value: String,
    values: List<String>,
    onSelected: (String) -> Unit,
) {
    var expanded by remember(label) { mutableStateOf(false) }
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { expanded = true }) { Text(value) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}

private fun scalePreview(source: BufferedImage, maxWidth: Int, maxHeight: Int): BufferedImage {
    val scale = minOf(
        maxWidth.toDouble() / source.width,
        maxHeight.toDouble() / source.height,
        1.0,
    )
    val width = (source.width * scale).toInt().coerceAtLeast(1)
    val height = (source.height * scale).toInt().coerceAtLeast(1)
    val target = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = target.createGraphics()
    try {
        graphics.drawImage(source, 0, 0, width, height, null)
    } finally {
        graphics.dispose()
    }
    return target
}
