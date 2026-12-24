package com.kirin.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.MediaFormat
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import java.util.Locale

data class ManualFormatSelection(
    val formatSelector: String?,
    val sectionStartSeconds: Double?,
    val sectionEndSeconds: Double?,
    val subtitleLanguagesOverride: String?,
    val manualSubtitlesOverride: Boolean?,
    val automaticSubtitlesOverride: Boolean?,
    val includeAudioOverride: Boolean?,
    val splitByChapterOverride: Boolean?,
    val customVideoTitleOverride: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualFormatSelectionScreen(
    info: MediaMetadata,
    kind: MediaKind,
    settings: DesktopSettings,
    ffmpegAvailable: Boolean,
    onBack: () -> Unit,
    onDownload: (ManualFormatSelection) -> Unit,
) {
    val allFormats = remember(info.formats) {
        info.formats.distinctBy(MediaFormat::formatId).sortedWith(
            compareByDescending<MediaFormat> { it.height ?: 0.0 }
                .thenByDescending { it.fps ?: 0.0 }
                .thenByDescending { it.fileSize ?: it.fileSizeApprox ?: 0L },
        )
    }
    val combinedFormats = remember(allFormats) { allFormats.filter { it.hasVideo && it.hasAudio } }
    val videoOnlyFormats = remember(allFormats) { allFormats.filter { it.hasVideo && !it.hasAudio } }
    val audioOnlyFormats = remember(allFormats) { allFormats.filter { !it.hasVideo && it.hasAudio } }
    val audioExtractFormats = remember(allFormats) { allFormats.filter(MediaFormat::hasAudio) }

    var mp4Only by remember(info.id, kind) { mutableStateOf(false) }
    var gridView by remember(info.id) { mutableStateOf(true) }
    var showAllCombined by remember(info.id) { mutableStateOf(false) }
    var showAllVideoOnly by remember(info.id) { mutableStateOf(false) }
    var showAllAudio by remember(info.id) { mutableStateOf(false) }
    var includeAudio by remember(info.id, kind) { mutableStateOf(true) }
    var splitByChapter by remember(info.id) { mutableStateOf(false) }
    var customTitle by remember(info.id) { mutableStateOf("") }

    var selectedCombinedId by remember(info.id, kind) {
        mutableStateOf(if (kind == MediaKind.VIDEO) combinedFormats.firstOrNull()?.formatId else null)
    }
    var selectedVideoOnlyId by remember(info.id, kind) {
        mutableStateOf(if (kind == MediaKind.VIDEO && combinedFormats.isEmpty()) videoOnlyFormats.firstOrNull()?.formatId else null)
    }
    var selectedAudioIds by remember(info.id, kind) {
        mutableStateOf(
            when (kind) {
                MediaKind.AUDIO -> audioExtractFormats.firstOrNull()?.let { setOf(it.formatId) }.orEmpty()
                MediaKind.VIDEO -> if (combinedFormats.isEmpty() && videoOnlyFormats.isNotEmpty()) {
                    audioOnlyFormats.firstOrNull()?.let { setOf(it.formatId) }.orEmpty()
                } else emptySet()
            },
        )
    }

    var clipEnabled by remember(info.id) { mutableStateOf(false) }
    val duration = info.durationSeconds?.takeIf { it.isFinite() && it >= 1.0 }
        ?.coerceAtMost(Int.MAX_VALUE.toDouble())?.toFloat() ?: 0f
    var clipStartText by remember(info.id) { mutableStateOf("00:00") }
    var clipEndText by remember(info.id, duration) { mutableStateOf(formatTimestamp(duration)) }
    val clipStart = parseTimestamp(clipStartText)
    val clipEnd = parseTimestamp(clipEndText)
    val clipValid = clipStart != null && clipEnd != null &&
        clipStart >= 0 && clipEnd > clipStart && clipEnd <= duration.toInt()
    val rangeStart = (clipStart?.toFloat() ?: 0f).coerceIn(0f, duration)
    val rangeEnd = (clipEnd?.toFloat() ?: duration).coerceIn(0f, duration)
    val clipRange = if (rangeEnd > rangeStart) rangeStart..rangeEnd else 0f..duration

    val filteredCombined = remember(combinedFormats, mp4Only) {
        combinedFormats.filter { !mp4Only || it.ext.equals("mp4", ignoreCase = true) }
    }
    val filteredVideoOnly = remember(videoOnlyFormats, mp4Only) {
        videoOnlyFormats.filter { !mp4Only || it.ext.equals("mp4", ignoreCase = true) }
    }
    val filteredAudioOnly = remember(audioOnlyFormats, mp4Only) {
        audioOnlyFormats.filter { !mp4Only || it.ext.equals("m4a", ignoreCase = true) || it.ext.equals("mp4", ignoreCase = true) }
    }

    val selectedCombined = selectedCombinedId?.let { id -> filteredCombined.firstOrNull { it.formatId == id } }
    val selectedVideoOnly = selectedVideoOnlyId?.let { id -> filteredVideoOnly.firstOrNull { it.formatId == id } }
    val visibleAudioIds = if (kind == MediaKind.AUDIO) {
        audioExtractFormats.map(MediaFormat::formatId).toSet()
    } else filteredAudioOnly.map(MediaFormat::formatId).toSet()
    val selectedAudioTracks = selectedAudioIds.filter { it in visibleAudioIds }

    val hasFormatSelection = when (kind) {
        MediaKind.VIDEO -> selectedCombined != null || selectedVideoOnly != null
        MediaKind.AUDIO -> selectedAudioTracks.isNotEmpty()
    }
    val needsStreamMerge = kind == MediaKind.VIDEO && includeAudio && selectedVideoOnly != null
    val canQueue = hasFormatSelection &&
        (!needsStreamMerge || ffmpegAvailable) &&
        (!splitByChapter || ffmpegAvailable) &&
        (!clipEnabled || (clipValid && ffmpegAvailable))

    val selector = when (kind) {
        MediaKind.AUDIO -> selectedAudioTracks.firstOrNull()
        MediaKind.VIDEO -> when {
            includeAudio && selectedCombined != null -> selectedCombined.formatId
            selectedVideoOnly != null -> buildString {
                append(selectedVideoOnly.formatId)
                if (includeAudio) {
                    if (selectedAudioTracks.isNotEmpty()) selectedAudioTracks.forEach { append("+").append(it) }
                    else append("+bestaudio/best")
                }
            }
            else -> null
        }
    }

    val subtitlesAvailable = info.manualSubtitleLanguages.isNotEmpty() || info.automaticSubtitleLanguages.isNotEmpty()
    var subtitlesExpanded by remember(info.id) { mutableStateOf(false) }
    var subtitleSelectionTouched by remember(info.id, settings.subtitleLanguages) { mutableStateOf(false) }
    val preferredLanguages = remember(info.id, settings.subtitleLanguages) {
        preferredSubtitleLanguages(info.manualSubtitleLanguages + info.automaticSubtitleLanguages, settings.subtitleLanguages)
    }
    var selectedManualLanguages by remember(info.id, settings.subtitleLanguages) {
        mutableStateOf(if (settings.downloadSubtitles) info.manualSubtitleLanguages.filter { it in preferredLanguages }.toSet() else emptySet())
    }
    var selectedAutomaticLanguages by remember(info.id, settings.subtitleLanguages) {
        mutableStateOf(if (settings.downloadSubtitles) info.automaticSubtitleLanguages.filter { it in preferredLanguages }.toSet() else emptySet())
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Format Selection", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (kind == MediaKind.VIDEO) "Choose video and audio streams" else "Choose an audio source",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { gridView = !gridView }) {
                Icon(if (gridView) Icons.Outlined.List else Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (gridView) "List" else "Grid")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(info.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(info.uploader, info.extractor, formatMediaDuration(info.durationSeconds)).joinToString(" · ").ifBlank { info.originalUrl },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    info.thumbnail ?: info.originalUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (kind == MediaKind.VIDEO) {
                FilterChip(
                    selected = mp4Only,
                    onClick = { mp4Only = !mp4Only },
                    label = { Text("MP4 only") },
                )
                FilterChip(
                    selected = includeAudio,
                    onClick = {
                        includeAudio = !includeAudio
                        if (!includeAudio) {
                            selectedCombinedId = null
                            selectedAudioIds = emptySet()
                            if (selectedVideoOnlyId == null) {
                                selectedVideoOnlyId = filteredVideoOnly.firstOrNull()?.formatId
                            }
                        } else if (selectedCombinedId == null && selectedVideoOnlyId == null) {
                            selectedCombinedId = filteredCombined.firstOrNull()?.formatId
                        }
                    },
                    label = { Text(if (includeAudio) "Include Audio" else "Video only") },
                )
            }
            Text(
                "Available: ${allFormats.size} formats",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyVerticalGrid(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            columns = if (gridView) GridCells.Adaptive(230.dp) else GridCells.Fixed(1),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (kind == MediaKind.VIDEO && includeAudio && filteredCombined.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FormatGroupHeader("Video with audio", filteredCombined.size, MaterialTheme.colorScheme.primary)
                }
                items(if (showAllCombined) filteredCombined else filteredCombined.take(24), key = { "combined-${it.formatId}" }) { format ->
                    FormatOptionCard(
                        format = format,
                        selected = selectedCombinedId == format.formatId,
                        accent = MaterialTheme.colorScheme.primary,
                    ) {
                        selectedCombinedId = if (selectedCombinedId == format.formatId) null else format.formatId
                        selectedVideoOnlyId = null
                        selectedAudioIds = emptySet()
                    }
                }
                if (!showAllCombined && filteredCombined.size > 24) item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = { showAllCombined = true }) { Text("Show all ${filteredCombined.size} video formats") }
                }
            }

            if (kind == MediaKind.AUDIO) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FormatGroupHeader("Audio", audioExtractFormats.size, MaterialTheme.colorScheme.secondary)
                }
                items(if (showAllAudio) audioExtractFormats else audioExtractFormats.take(24), key = { "audio-${it.formatId}" }) { format ->
                    FormatOptionCard(
                        format = format,
                        selected = selectedAudioIds.contains(format.formatId),
                        accent = MaterialTheme.colorScheme.secondary,
                    ) {
                        selectedAudioIds = if (selectedAudioIds.contains(format.formatId)) emptySet() else setOf(format.formatId)
                    }
                }
                if (!showAllAudio && audioExtractFormats.size > 24) item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = { showAllAudio = true }) { Text("Show all ${audioExtractFormats.size} audio formats") }
                }
            } else if (includeAudio && filteredAudioOnly.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FormatGroupHeader("Audio stream", filteredAudioOnly.size, MaterialTheme.colorScheme.secondary)
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (selectedVideoOnly == null) "Select a Video-only format first to pair it with an audio stream."
                        else if (settings.mergeAudioStreams) "Select one or more audio streams to merge with the video."
                        else "Choose the audio stream to merge with the selected video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(if (showAllAudio) filteredAudioOnly else filteredAudioOnly.take(24), key = { "audio-only-${it.formatId}" }) { format ->
                    FormatOptionCard(
                        format = format,
                        selected = selectedAudioIds.contains(format.formatId),
                        accent = MaterialTheme.colorScheme.secondary,
                        enabled = selectedVideoOnly != null,
                    ) {
                        if (selectedVideoOnly != null) {
                            selectedAudioIds = when {
                                selectedAudioIds.contains(format.formatId) -> selectedAudioIds - format.formatId
                                settings.mergeAudioStreams -> selectedAudioIds + format.formatId
                                else -> setOf(format.formatId)
                            }
                        }
                    }
                }
                if (!showAllAudio && filteredAudioOnly.size > 24) item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = { showAllAudio = true }) { Text("Show all ${filteredAudioOnly.size} audio formats") }
                }
            }

            if (kind == MediaKind.VIDEO && filteredVideoOnly.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FormatGroupHeader("Video only", filteredVideoOnly.size, MaterialTheme.colorScheme.tertiary)
                }
                items(if (showAllVideoOnly) filteredVideoOnly else filteredVideoOnly.take(24), key = { "video-only-${it.formatId}" }) { format ->
                    FormatOptionCard(
                        format = format,
                        selected = selectedVideoOnlyId == format.formatId,
                        accent = MaterialTheme.colorScheme.tertiary,
                    ) {
                        selectedCombinedId = null
                        selectedVideoOnlyId = if (selectedVideoOnlyId == format.formatId) null else format.formatId
                        if (selectedVideoOnlyId != null && selectedAudioIds.isEmpty()) {
                            audioOnlyFormats.firstOrNull()?.let { selectedAudioIds = setOf(it.formatId) }
                        }
                    }
                }
                if (!showAllVideoOnly && filteredVideoOnly.size > 24) item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = { showAllVideoOnly = true }) { Text("Show all ${filteredVideoOnly.size} video-only formats") }
                }
            }

            if (
                kind == MediaKind.VIDEO &&
                    filteredVideoOnly.isEmpty() &&
                    (!includeAudio || filteredCombined.isEmpty())
            ) item(span = { GridItemSpan(maxLineSpan) }) {
                FormatEmptyState("No usable video formats were returned for this URL.")
            }
            if (kind == MediaKind.AUDIO && audioExtractFormats.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                FormatEmptyState("No audio formats were returned for this URL.")
            }

            if (subtitlesAvailable) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(8.dp))
                        Text("Subtitle languages", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { subtitlesExpanded = !subtitlesExpanded }) { Text(if (subtitlesExpanded) "Hide" else "Choose") }
                    }
                }
                if (subtitlesExpanded && settings.downloadSubtitles) {
                    if (info.manualSubtitleLanguages.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            FormatGroupHeader("Manual / original", info.manualSubtitleLanguages.size, MaterialTheme.colorScheme.primary)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                info.manualSubtitleLanguages.forEach { code ->
                                    FilterChip(
                                        selected = code in selectedManualLanguages,
                                        onClick = {
                                            subtitleSelectionTouched = true
                                            selectedManualLanguages = if (code in selectedManualLanguages) selectedManualLanguages - code else selectedManualLanguages + code
                                        },
                                        label = { Text(code) },
                                    )
                                }
                            }
                        }
                    }
                    if (info.automaticSubtitleLanguages.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            FormatGroupHeader("Automatic captions", info.automaticSubtitleLanguages.size, MaterialTheme.colorScheme.secondary)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                info.automaticSubtitleLanguages.forEach { code ->
                                    FilterChip(
                                        selected = code in selectedAutomaticLanguages,
                                        onClick = {
                                            subtitleSelectionTouched = true
                                            selectedAutomaticLanguages = if (code in selectedAutomaticLanguages) selectedAutomaticLanguages - code else selectedAutomaticLanguages + code
                                        },
                                        label = { Text(code) },
                                    )
                                }
                            }
                        }
                    }
                } else if (settings.downloadSubtitles) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "The current subtitle language rule is ${settings.subtitleLanguages}. Use Choose to override it for this download.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Enable Download subtitles in the previous settings dialog to select available tracks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (kind == MediaKind.VIDEO && info.chapters.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${info.chapters.size} chapter(s) available",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterChip(
                            selected = splitByChapter,
                            enabled = ffmpegAvailable,
                            onClick = { splitByChapter = !splitByChapter },
                            label = { Text("Split by chapter") },
                        )
                    }
                }
            }

            if (kind == MediaKind.VIDEO) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { value ->
                            customTitle = value.filterNot { it.isISOControl() }.take(180)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Output title (optional)") },
                        supportingText = { Text("Leave empty to use the configured output title.") },
                    )
                }
            }

            if (kind == MediaKind.VIDEO && duration >= 1f) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.ContentCut, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.size(8.dp))
                                Text("Clip video", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                FilterChip(selected = clipEnabled, onClick = { clipEnabled = !clipEnabled }, label = { Text(if (clipEnabled) "Enabled" else "Off") })
                            }
                            if (clipEnabled) {
                                RangeSlider(value = clipRange, onValueChange = { range ->
                                    clipStartText = formatTimestamp(range.start)
                                    clipEndText = formatTimestamp(range.endInclusive)
                                }, valueRange = 0f..duration)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(value = clipStartText, onValueChange = { clipStartText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(8) }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Start (mm:ss)") }, isError = !clipValid)
                                    OutlinedTextField(value = clipEndText, onValueChange = { clipEndText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(8) }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("End (mm:ss)") }, isError = !clipValid)
                                }
                                if (!ffmpegAvailable) Text("FFmpeg is required for clipping.", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            when {
                                kind == MediaKind.AUDIO && selectedAudioTracks.isNotEmpty() -> "Audio: ${selectedAudioTracks.size} track selected"
                                selectedCombined != null -> "Video: ${selectedCombined.label}"
                                selectedVideoOnly != null && includeAudio -> "Video: ${selectedVideoOnly.label} + audio merge"
                                selectedVideoOnly != null -> "Video only: ${selectedVideoOnly.label}"
                                else -> "Choose a format"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (needsStreamMerge && selectedAudioTracks.isEmpty() && !ffmpegAvailable) Text("FFmpeg is unavailable. Select a combined Video+Audio format or configure FFmpeg.", color = MaterialTheme.colorScheme.error)
                        if (clipEnabled && !clipValid) Text("Clip range is invalid or outside the media duration.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val selectedLanguages = (selectedManualLanguages + selectedAutomaticLanguages).distinct()
                    val selectionOverrideEnabled = settings.downloadSubtitles && subtitlesAvailable && subtitleSelectionTouched
                    onDownload(
                        ManualFormatSelection(
                            formatSelector = selector,
                            sectionStartSeconds = if (clipEnabled) clipStart?.toDouble() else null,
                            sectionEndSeconds = if (clipEnabled) clipEnd?.toDouble() else null,
                            subtitleLanguagesOverride = if (selectionOverrideEnabled && selectedLanguages.isNotEmpty()) selectedLanguages.joinToString(",") else null,
                            manualSubtitlesOverride = if (selectionOverrideEnabled) selectedManualLanguages.isNotEmpty() else null,
                            automaticSubtitlesOverride = if (selectionOverrideEnabled) selectedAutomaticLanguages.isNotEmpty() else null,
                            includeAudioOverride = if (kind == MediaKind.VIDEO) includeAudio else null,
                            splitByChapterOverride = if (kind == MediaKind.VIDEO && info.chapters.isNotEmpty()) splitByChapter else null,
                            customVideoTitleOverride = customTitle.trim()
                                .takeIf { kind == MediaKind.VIDEO && it.isNotBlank() },
                        ),
                    )
                },
                enabled = canQueue,
            ) {
                Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (needsStreamMerge) "Download and merge" else "Start download")
            }
        }
    }
}

@Composable
private fun FormatGroupHeader(title: String, count: Int, accent: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(4.dp, 22.dp).background(accent, RoundedCornerShape(4.dp)))
        Text(title, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.SemiBold)
        Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FormatOptionCard(
    format: MediaFormat,
    selected: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(format.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(format.formatId, format.videoCodec?.takeUnless { it == "none" }, format.audioCodec?.takeUnless { it == "none" }, format.description).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = accent)
        }
    }
}

@Composable
private fun FormatEmptyState(message: String) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.VideoFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun preferredSubtitleLanguages(codes: List<String>, pattern: String): Set<String> {
    val rules = pattern.split(',').map(String::trim).filter(String::isNotBlank)
    val positive = rules.filterNot { it.startsWith("-") }
    val negative = rules.filter { it.startsWith("-") }.map { it.removePrefix("-") }
    return codes.filter { code ->
        val included = positive.any { rule ->
            rule == "all" || rule == "*" || runCatching { Regex(rule).matches(code) }.getOrDefault(rule == code)
        }
        val excluded = negative.any { rule ->
            runCatching { Regex(rule).matches(code) }.getOrDefault(rule == code)
        }
        included && !excluded
    }.toSet()
}

private fun parseTimestamp(value: String): Int? {
    val parts = value.trim().split(':')
    if (parts.size !in 2..3 || parts.any { it.isBlank() || it.any { ch -> !ch.isDigit() } }) return null
    val numbers = parts.map { it.toIntOrNull() ?: return null }
    val seconds = numbers.last()
    if (seconds !in 0..59) return null
    return when (numbers.size) {
        2 -> numbers[0].takeIf { it >= 0 }?.let { it * 60 + seconds }
        3 -> {
            val (hours, minutes, _) = numbers
            if (hours >= 0 && minutes in 0..59) hours * 3600 + minutes * 60 + seconds else null
        }
        else -> null
    }
}

private fun formatTimestamp(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%02d:%02d".format(Locale.ROOT, total / 60, total % 60)
}

private fun formatMediaDuration(seconds: Double?): String? {
    if (seconds == null || !seconds.isFinite() || seconds < 0.0) return null
    val total = seconds.toLong()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val remaining = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, remaining)
    else "%d:%02d".format(Locale.ROOT, minutes, remaining)
}
