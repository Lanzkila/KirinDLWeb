package com.kirin.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.data.MediaKind
import com.kirin.desktop.data.MediaMetadata
import com.kirin.desktop.cookies.CookieProfilesStore
import com.kirin.desktop.ui.DesktopAppController

private enum class DownloadSelectionMode {
    PRESET,
    CUSTOM,
}

@Composable
fun DownloadConfigurationDialog(
    controller: DesktopAppController,
    info: MediaMetadata,
    onDismissRequest: () -> Unit,
    onPresetDownload: () -> Unit,
    onChooseCustomFormat: () -> Unit,
) {
    var selectedKind by remember(info.id, info.originalUrl) {
        mutableStateOf(controller.selectedKind)
    }
    var selectedProfileId by remember(info.id, info.originalUrl) {
        mutableStateOf(controller.settings.selectedDownloadProfileId)
    }
    var mode by remember(info.id, info.originalUrl) {
        mutableStateOf(DownloadSelectionMode.PRESET)
    }
    var options by remember(info.id, info.originalUrl) {
        mutableStateOf(controller.settings)
    }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    val activeCookieProfileName = remember {
        runCatching { CookieProfilesStore().getActiveProfile()?.name }.getOrNull()
    }

    val profiles = DownloadProfiles.forKind(selectedKind, options.customDownloadProfiles)
    val activeProfile = DownloadProfiles.resolve(
        selectedProfileId,
        selectedKind,
        options.customDownloadProfiles,
    )

    fun saveAndContinue(action: () -> Unit) {
        controller.selectQuickProfile(selectedKind, activeProfile.id, showMessage = false)
        controller.updateSettings {
            options.copy(
                selectedMediaKind = selectedKind,
                selectedDownloadProfileId = activeProfile.id,
            )
        }
        controller.saveSettings()
        if (controller.errorMessage == null) action()
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            brush = Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary,
                                ),
                            ),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.SettingsSuggest,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    "Settings Before Download",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    info.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DownloadConfigSectionLabel("Download type")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DownloadTypeChoice(
                        label = "Video",
                        description = "Video with available audio",
                        selected = selectedKind == MediaKind.VIDEO,
                        icon = { Icon(Icons.Outlined.VideoFile, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                        onClick = {
                            selectedKind = MediaKind.VIDEO
                            selectedProfileId = DownloadProfiles.VIDEO_BEST
                            options = options.copy(selectedMediaKind = MediaKind.VIDEO)
                        },
                    )
                    DownloadTypeChoice(
                        label = "Audio",
                        description = "Extract audio",
                        selected = selectedKind == MediaKind.AUDIO,
                        icon = { Icon(Icons.Outlined.AudioFile, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                        onClick = {
                            selectedKind = MediaKind.AUDIO
                            selectedProfileId = DownloadProfiles.AUDIO_ORIGINAL
                            options = options.copy(selectedMediaKind = MediaKind.AUDIO)
                        },
                    )
                }

                DownloadConfigSectionLabel("Format selection")
                DownloadFormatChoice(
                    title = "Preset",
                    description = "Use a saved quality and output profile.",
                    selected = mode == DownloadSelectionMode.PRESET,
                    icon = { Icon(Icons.Outlined.HighQuality, contentDescription = null) },
                    onClick = { mode = DownloadSelectionMode.PRESET },
                )
                DownloadFormatChoice(
                    title = "Custom",
                    description = "Choose exact video/audio streams, subtitles and clip range.",
                    selected = mode == DownloadSelectionMode.CUSTOM,
                    icon = { Icon(Icons.Outlined.SettingsSuggest, contentDescription = null) },
                    onClick = { mode = DownloadSelectionMode.CUSTOM },
                )

                if (mode == DownloadSelectionMode.PRESET) {
                    Box {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { profileMenuExpanded = true },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        activeProfile.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        activeProfile.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    "Change",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = profileMenuExpanded,
                            onDismissRequest = { profileMenuExpanded = false },
                        ) {
                            profiles.forEach { profile ->
                                DropdownMenuItem(
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(profile.name, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                profile.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedProfileId = profile.id
                                        profileMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Additional settings",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = { advancedExpanded = !advancedExpanded }) {
                        Text(if (advancedExpanded) "Hide" else "Show")
                    }
                }

                if (advancedExpanded) {
                    DownloadAdditionalSettings(
                        settings = options,
                        activeCookieProfileName = activeCookieProfileName,
                        onSettingsChanged = { options = it },
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            listOfNotNull(
                                info.uploader,
                                info.extractor,
                                info.durationString,
                            ).joinToString(" · ").ifBlank { info.originalUrl },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (mode == DownloadSelectionMode.PRESET) {
                                "The selected profile will be added directly to Download Center."
                            } else {
                                "Continue to choose formats and optionally clip the video."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    saveAndContinue {
                        if (mode == DownloadSelectionMode.PRESET) {
                            onPresetDownload()
                        } else {
                            onChooseCustomFormat()
                        }
                    }
                },
            ) {
                Icon(
                    if (mode == DownloadSelectionMode.PRESET) {
                        Icons.Outlined.Download
                    } else {
                        Icons.Outlined.SettingsSuggest
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(if (mode == DownloadSelectionMode.PRESET) "Download" else "Choose format")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun DownloadConfigSectionLabel(value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun DownloadTypeChoice(
    label: String,
    description: String,
    selected: Boolean,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(if (selected) 18.dp else 14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            CompositionSlotColor(
                selected = selected,
                content = icon,
            )
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun DownloadFormatChoice(
    title: String,
    description: String,
    selected: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(if (selected) 20.dp else 16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                CompositionSlotColor(selected = selected, content = icon)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CompositionSlotColor(
    selected: Boolean,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadAdditionalSettings(
    settings: DesktopSettings,
    activeCookieProfileName: String?,
    onSettingsChanged: (DesktopSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = settings.useCookieProfiles,
                onClick = {
                    onSettingsChanged(settings.copy(useCookieProfiles = !settings.useCookieProfiles))
                },
                label = { Text("Use cookies") },
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    activeCookieProfileName?.let { "Active: $it" } ?: "No active cookie profile",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    if (activeCookieProfileName == null) {
                        "Import and activate a profile under Settings > Network > Cookie Profiles."
                    } else {
                        "The active profile will be supplied to yt-dlp when enabled."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = settings.downloadSubtitles,
                onClick = {
                    val enabled = !settings.downloadSubtitles
                    onSettingsChanged(
                        settings.copy(
                            downloadSubtitles = enabled,
                            manualSubtitles = if (enabled &&
                                !settings.manualSubtitles && !settings.automaticSubtitles
                            ) true else settings.manualSubtitles,
                            embedSubtitles = settings.embedSubtitles && enabled,
                        ),
                    )
                },
                label = { Text("Download subtitles") },
                leadingIcon = if (settings.downloadSubtitles) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )
            FilterChip(
                selected = settings.saveThumbnails,
                onClick = {
                    onSettingsChanged(settings.copy(saveThumbnails = !settings.saveThumbnails))
                },
                label = { Text("Save thumbnail") },
            )
        }
        if (settings.downloadSubtitles) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.manualSubtitles,
                    onClick = {
                        val enableManual = !settings.manualSubtitles
                        onSettingsChanged(
                            settings.copy(
                                manualSubtitles = enableManual,
                                automaticSubtitles = if (!enableManual && !settings.automaticSubtitles) {
                                    true
                                } else {
                                    settings.automaticSubtitles
                                },
                            ),
                        )
                    },
                    label = { Text("Manual subtitles") },
                )
                FilterChip(
                    selected = settings.automaticSubtitles,
                    onClick = {
                        val enableAutomatic = !settings.automaticSubtitles
                        onSettingsChanged(
                            settings.copy(
                                automaticSubtitles = enableAutomatic,
                                manualSubtitles = if (!enableAutomatic && !settings.manualSubtitles) {
                                    true
                                } else {
                                    settings.manualSubtitles
                                },
                            ),
                        )
                    },
                    label = { Text("Auto subtitles") },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.embedSubtitles,
                    onClick = {
                        onSettingsChanged(settings.copy(embedSubtitles = !settings.embedSubtitles))
                    },
                    label = { Text("Embed in video") },
                )
                FilterChip(
                    selected = settings.keepSubtitleFiles,
                    enabled = settings.embedSubtitles,
                    onClick = {
                        onSettingsChanged(settings.copy(keepSubtitleFiles = !settings.keepSubtitleFiles))
                    },
                    label = { Text("Keep subtitle files") },
                )
            }
            OutlinedTextField(
                value = settings.subtitleLanguages,
                onValueChange = { value ->
                    onSettingsChanged(settings.copy(subtitleLanguages = value.take(200)))
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Subtitle languages") },
                supportingText = { Text("yt-dlp language pattern, e.g. all,-live_chat") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = settings.sponsorBlockEnabled,
                onClick = {
                    onSettingsChanged(settings.copy(sponsorBlockEnabled = !settings.sponsorBlockEnabled))
                },
                label = { Text("SponsorBlock") },
            )
            FilterChip(
                selected = settings.mergeToMkv,
                onClick = {
                    onSettingsChanged(settings.copy(mergeToMkv = !settings.mergeToMkv))
                },
                label = { Text("Merge to MKV") },
            )
        }
        Text(
            "Some subtitle, audio and post-processing options require FFmpeg. The download engine validates this before starting.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
