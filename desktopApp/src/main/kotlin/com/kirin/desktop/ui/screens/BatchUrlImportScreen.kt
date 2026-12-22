package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.batch.BatchUrlParser
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.download.DownloadManager
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchUrlImportScreen(downloads: DownloadManager) {
    var inputText by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf(MediaKind.VIDEO) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsed = remember(inputText) {
        runCatching { BatchUrlParser.extract(inputText) }
    }
    val urls = parsed.getOrNull()?.urls.orEmpty()
    val parseError = parsed.exceptionOrNull()?.message

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Paste video links", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Paste text containing one or more HTTP(S) links. Duplicate links are removed automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it.take(BatchUrlParser.MAX_INPUT_LENGTH)
                        message = null
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                    maxLines = 12,
                    label = { Text("URLs or copied text") },
                    supportingText = {
                        Text(inputText.length.toString() + " / " + BatchUrlParser.MAX_INPUT_LENGTH)
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val clipboardText = runCatching {
                            Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
                        }.getOrNull()
                        if (clipboardText.isNullOrBlank()) {
                            error = "Clipboard does not contain text."
                            message = null
                        } else {
                            inputText = clipboardText.take(BatchUrlParser.MAX_INPUT_LENGTH)
                            error = null
                            message = "Clipboard text pasted."
                        }
                    }) {
                        Text("Paste clipboard")
                    }
                    TextButton(onClick = {
                        inputText = ""
                        error = null
                        message = null
                    }, enabled = inputText.isNotEmpty()) {
                        Text("Clear")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Download type", style = MaterialTheme.typography.labelLarge)
            FilterChip(
                selected = selectedKind == MediaKind.VIDEO,
                onClick = { selectedKind = MediaKind.VIDEO },
                label = { Text("Video") },
            )
            FilterChip(
                selected = selectedKind == MediaKind.AUDIO,
                onClick = { selectedKind = MediaKind.AUDIO },
                label = { Text("Extract audio") },
            )
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        parseError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            urls.size.toString() + " link(s) detected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Maximum " + BatchUrlParser.MAX_URLS + " unique URLs per batch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (urls.isNotEmpty()) {
                        Button(onClick = {
                            var queued = 0
                            var failed = 0
                            urls.forEach { url ->
                                val title = runCatching {
                                    val uri = URI(url)
                                    val pathName = uri.path.orEmpty().trim('/').substringAfterLast('/')
                                    listOf(uri.host, pathName).filter(String::isNotBlank).joinToString(" · ")
                                }.getOrDefault(url)
                                val metadata = MediaMetadata(
                                    title = title.ifBlank { url },
                                    originalUrl = url,
                                )
                                if (runCatching {
                                    downloads.enqueue(url, metadata, selectedKind, null)
                                }.isSuccess) {
                                    queued++
                                } else {
                                    failed++
                                }
                            }
                            message = if (failed == 0) {
                                "Added " + queued + " task(s) to the download queue."
                            } else {
                                "Added " + queued + " task(s); " + failed + " could not be queued."
                            }
                            error = null
                        }) {
                            Text("Queue " + urls.size)
                        }
                    }
                }
                if (urls.isEmpty()) {
                    Text(
                        "Detected links will appear here. Supported links must use HTTP or HTTPS and include a host name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    urls.forEachIndexed { index, url ->
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                "Link " + (index + 1),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                url,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
