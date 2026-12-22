package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.comments.CommentDownloadController
import com.kirin.desktop.comments.CommentExportFormat
import com.kirin.desktop.comments.CommentExporter
import com.kirin.desktop.comments.CommentFetchLimit
import com.kirin.desktop.comments.CommentSortMode
import com.kirin.desktop.comments.SavedCommentSet
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.filechooser.FileNameExtensionFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentDownloadScreen(controller: CommentDownloadController) {
    var currentPage by remember { mutableIntStateOf(0) }
    val activeSet = controller.activeSet
    val visibleComments = remember(activeSet, controller.showRepliesOnly) {
        activeSet?.comments?.let { comments ->
            if (controller.showRepliesOnly) comments.filter { it.isReply } else comments
        }.orEmpty()
    }
    val pageSize = 20
    val pageCount = maxOf(1, (visibleComments.size + pageSize - 1) / pageSize)
    val pageComments = visibleComments.drop(currentPage * pageSize).take(pageSize)

    LaunchedEffect(Unit) {
        controller.loadSavedSets()
    }
    LaunchedEffect(activeSet?.id, controller.showRepliesOnly) {
        currentPage = 0
    }
    LaunchedEffect(pageCount) {
        currentPage = currentPage.coerceIn(0, pageCount - 1)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Download YouTube comments", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Fetch comments and replies without downloading the video. Successful non-empty results are saved automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = controller.urlInput,
                    onValueChange = controller::updateUrl,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("YouTube video URL") },
                    trailingIcon = {
                        if (controller.urlInput.isNotBlank()) {
                            TextButton(onClick = { controller.updateUrl("") }) { Text("Clear") }
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val value = runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
                            }.getOrNull()
                            if (value.isNullOrBlank()) controller.reportError("Clipboard does not contain text.")
                            else controller.updateUrl(value.trim())
                        },
                        enabled = !controller.isFetching,
                    ) {
                        Text("Paste")
                    }
                    Button(
                        onClick = controller::fetchComments,
                        enabled = !controller.isFetching && controller.urlInput.isNotBlank(),
                    ) {
                        Text(if (controller.isFetching) "Fetching…" else "Fetch comments")
                    }
                    if (controller.isFetching) {
                        TextButton(onClick = controller::cancelFetch) { Text("Cancel") }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Limit", style = MaterialTheme.typography.labelLarge)
            CommentFetchLimit.entries.forEach { option ->
                FilterChip(
                    selected = controller.fetchLimit == option,
                    onClick = { controller.updateFetchLimit(option) },
                    label = { Text(option.label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sort", style = MaterialTheme.typography.labelLarge)
            CommentSortMode.entries.forEach { option ->
                FilterChip(
                    selected = controller.sortMode == option,
                    onClick = { controller.updateSortMode(option) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            "All comments are subject to a 64 MiB response limit and a four-minute timeout.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (controller.isFetching) {
            Text(
                "Retrieving comments. Large or heavily-commented videos may take a while.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (activeSet != null) {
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
                            Text("Comment preview", style = MaterialTheme.typography.titleMedium)
                            Text(
                                activeSet.videoTitle,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = controller::closeDetails) { Text("Close") }
                    }
                    Text(
                        listOfNotNull(
                            activeSet.uploader.takeIf(String::isNotBlank),
                            activeSet.commentCount.toString() + " comments",
                            activeSet.comments.count { it.isReply }.toString() + " replies",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = !controller.showRepliesOnly,
                            onClick = {
                                if (controller.showRepliesOnly) controller.toggleRepliesOnly()
                            },
                            label = { Text("All comments") },
                        )
                        FilterChip(
                            selected = controller.showRepliesOnly,
                            onClick = {
                                if (!controller.showRepliesOnly) controller.toggleRepliesOnly()
                            },
                            label = { Text("Replies only") },
                        )
                    }

                    if (pageComments.isEmpty()) {
                        Text(
                            "No comments match this filter.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        pageComments.forEach { comment ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (comment.isReply) 22.dp else 0.dp, top = 4.dp, bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        comment.author.ifBlank { "Unknown author" },
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    if (comment.authorIsUploader) {
                                        Text(
                                            "Creator",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (comment.authorIsVerified) {
                                        Text(
                                            "Verified",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Text(
                                    comment.text,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    listOfNotNull(
                                        comment.likeCount?.let { "$it likes" },
                                        comment.timestamp?.let(::formatCommentDate),
                                        if (comment.isPinned == true) "Pinned" else null,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (pageCount > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { currentPage = (currentPage - 1).coerceAtLeast(0) },
                                enabled = currentPage > 0,
                            ) { Text("Previous") }
                            Text("Page " + (currentPage + 1) + " / " + pageCount)
                            TextButton(
                                onClick = { currentPage = (currentPage + 1).coerceAtMost(pageCount - 1) },
                                enabled = currentPage < pageCount - 1,
                            ) { Text("Next") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CommentExportFormat.entries.forEach { format ->
                            TextButton(onClick = { exportComments(activeSet, format, controller) }) {
                                Text(format.extension.uppercase())
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                    java.awt.datatransfer.StringSelection(
                                        activeSet.comments.joinToString("\n\n") { comment ->
                                            comment.author + ": " + comment.text
                                        },
                                    ),
                                    null,
                                )
                            }.onSuccess {
                                controller.reportExported("clipboard")
                            }.onFailure {
                                controller.reportError("Could not access the system clipboard.")
                            }
                        },
                    ) {
                        Text("Copy all comments")
                    }
                }
            }
        }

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
                        Text("Saved comment sets", style = MaterialTheme.typography.titleMedium)
                        Text(
                            controller.savedSets.size.toString() + " saved set(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (controller.savedSets.isNotEmpty()) {
                        TextButton(onClick = {
                            val answer = JOptionPane.showConfirmDialog(
                                null,
                                "Delete all saved comment sets?",
                                "Clear comment history",
                                JOptionPane.YES_NO_OPTION,
                            )
                            if (answer == JOptionPane.YES_OPTION) controller.clearSaved()
                        }) { Text("Clear all") }
                    }
                }
                if (controller.savedSets.isEmpty()) {
                    Text(
                        "Fetched comment sets will appear here after a successful non-empty result.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    controller.savedSets.forEach { saved ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    saved.videoTitle,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    saved.commentCount.toString() + " comments · " +
                                        saved.uploader.ifBlank { "Unknown channel" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            TextButton(onClick = { controller.openSaved(saved.id) }) { Text("Open") }
                            TextButton(onClick = {
                                val answer = JOptionPane.showConfirmDialog(
                                    null,
                                    "Delete this saved comment set?",
                                    "Delete comments",
                                    JOptionPane.YES_NO_OPTION,
                                )
                                if (answer == JOptionPane.YES_OPTION) controller.deleteSaved(saved.id)
                            }) { Text("Delete") }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun formatCommentDate(epochSeconds: Long): String = runCatching {
    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", java.util.Locale.ROOT)
        .withZone(java.time.ZoneId.systemDefault())
        .format(java.time.Instant.ofEpochSecond(epochSeconds))
}.getOrDefault("")

private fun exportComments(
    set: SavedCommentSet,
    format: CommentExportFormat,
    controller: CommentDownloadController,
) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Export video comments"
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter(format.label, format.extension)
        selectedFile = File(
            CommentExporter.safeFileName(set.videoTitle) + " - Comments." + format.extension,
        )
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return

    var target = chooser.selectedFile.toPath()
    if (!target.fileName.toString().endsWith("." + format.extension, ignoreCase = true)) {
        target = target.resolveSibling(target.fileName.toString() + "." + format.extension)
    }
    if (target.toFile().exists()) {
        val answer = JOptionPane.showConfirmDialog(
            null,
            "The selected file already exists. Replace it?",
            "Confirm overwrite",
            JOptionPane.YES_NO_OPTION,
        )
        if (answer != JOptionPane.YES_OPTION) return
    }
    runCatching { CommentExporter.write(set, target, format) }
        .onSuccess { controller.reportExported(it.toString()) }
        .onFailure { controller.reportError(it.message ?: "Comment export failed.") }
}
