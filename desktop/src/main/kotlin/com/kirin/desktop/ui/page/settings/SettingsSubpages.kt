package com.kirin.desktop.ui.screens

import androidx.compose.foundation.clickable
import com.kirin.desktop.ui.theme.DesktopKirinPalette
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kirin.desktop.data.DesktopAccentPreset
import com.kirin.desktop.gallery.GalleryDlController
import com.kirin.desktop.gallery.GalleryDlThemeStyle
import com.kirin.desktop.data.DesktopThemeMode
import com.kirin.desktop.diagnostics.DesktopDiagnostics
import com.kirin.desktop.security.DesktopSecurityController
import com.kirin.desktop.ui.DesktopAppController
import com.kirin.desktop.ui.locale.DesktopLocale
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

@Composable
fun AppearanceScreen(
    controller: DesktopAppController,
    galleryController: GalleryDlController,
    onNavigateToLanguage: () -> Unit = {},
    onNavigateToDarkTheme: () -> Unit = {},
) {
    val settings = controller.settings
    val galleryPreferences = galleryController.preferences
    val galleryThemeStyle = GalleryDlThemeStyle.fromId(galleryPreferences.themeStyleId)
    var showGalleryThemeDialog by remember { mutableStateOf(false) }
    var showGalleryCustomAccentDialog by remember { mutableStateOf(false) }
    val darkPreview = when (settings.themeMode) {
        DesktopThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        DesktopThemeMode.LIGHT -> false
        DesktopThemeMode.DARK -> true
    }
    var showBodyColorDialog by remember { mutableStateOf(false) }
    var showAccentColorDialog by remember { mutableStateOf(false) }
    var showCustomThemeDialog by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Look and feel", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Preview the app theme and tune the body and accent colors separately.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        KirinColorPairPreview(settings = settings, darkTheme = darkPreview)

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            AppearancePreferenceRow(
                title = "Dark theme",
                description = when (settings.themeMode) {
                    DesktopThemeMode.SYSTEM -> "Follow system"
                    DesktopThemeMode.LIGHT -> "Off • Light theme"
                    DesktopThemeMode.DARK -> "On • Dark theme"
                },
                icon = androidx.compose.material.icons.Icons.Outlined.Palette,
                onClick = onNavigateToDarkTheme,
            )
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    "KirinDL Colors",
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                AppearancePreferenceRow(
                    title = "App body color",
                    description = DesktopKirinPalette.label(settings.bodyColorPreset),
                    icon = androidx.compose.material.icons.Icons.Outlined.Palette,
                    onClick = { showBodyColorDialog = true },
                )
                AppearancePreferenceRow(
                    title = "Buttons & accent color",
                    description = DesktopKirinPalette.label(settings.accentPreset),
                    icon = androidx.compose.material.icons.Icons.Outlined.Colorize,
                    onClick = { showAccentColorDialog = true },
                )
                AppearancePreferenceRow(
                    title = "Custom Light / Dark colors",
                    description = "Set separate body and accent colors for Light and Dark mode",
                    icon = androidx.compose.material.icons.Icons.Outlined.Colorize,
                    onClick = { showCustomThemeDialog = true },
                )
                androidx.compose.material3.Divider(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                AppearancePreferenceRow(
                    title = "Save favorite color pair",
                    description = "Remember the current body and button combination",
                    icon = androidx.compose.material.icons.Icons.Outlined.FavoriteBorder,
                    onClick = {
                        controller.updateSettings {
                            it.copy(
                                favoriteBodyColorPreset = it.bodyColorPreset,
                                favoriteAccentPreset = it.accentPreset,
                            )
                        }
                    },
                )
                AppearancePreferenceRow(
                    title = "Apply favorite color pair",
                    description = "${DesktopKirinPalette.label(settings.favoriteBodyColorPreset)} + ${DesktopKirinPalette.label(settings.favoriteAccentPreset)}",
                    icon = androidx.compose.material.icons.Icons.Outlined.Palette,
                    onClick = {
                        controller.updateSettings {
                            it.copy(
                                bodyColorPreset = it.favoriteBodyColorPreset,
                                accentPreset = it.favoriteAccentPreset,
                            )
                        }
                    },
                )
                AppearancePreferenceRow(
                    title = "Reset KirinDL colors",
                    description = "Return body and buttons to the active Material theme",
                    icon = androidx.compose.material.icons.Icons.Outlined.RestartAlt,
                    onClick = {
                        controller.updateSettings {
                            it.copy(
                                bodyColorPreset = DesktopAccentPreset.FOLLOW_THEME,
                                accentPreset = DesktopAccentPreset.FOLLOW_THEME,
                            )
                        }
                    },
                )
                Text(
                    "Wallpaper-based Dynamic Color and SealPlus theme bridging are Android-only features.",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            AppearancePreferenceRow(
                title = "Language",
                description = DesktopLocale.preferenceLabel(settings.localeTag),
                icon = androidx.compose.material.icons.Icons.Outlined.Language,
                onClick = onNavigateToLanguage,
            )
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            AppearancePreferenceRow(
                title = "Gallery DL appearance",
                description = if (galleryThemeStyle == GalleryDlThemeStyle.CUSTOM) {
                    "${galleryThemeStyle.title} • ${galleryPreferences.customAccentColorHex}"
                } else {
                    "${galleryThemeStyle.title} • ${galleryThemeStyle.shortInfo}"
                },
                icon = androidx.compose.material.icons.Icons.Outlined.Palette,
                onClick = { showGalleryThemeDialog = true },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = controller::saveSettings) { Text("Save appearance") }
            TextButton(onClick = {
                controller.updateSettings {
                    it.copy(
                        themeMode = DesktopThemeMode.DARK,
                        accentPreset = DesktopAccentPreset.FOLLOW_THEME,
                        bodyColorPreset = DesktopAccentPreset.FOLLOW_THEME,
                        customLightBodyColorHex = "#FFF8F9FC",
                        customLightAccentColorHex = "#FF6750A4",
                        customDarkBodyColorHex = "#FF111318",
                        customDarkAccentColorHex = "#FFD0BCFF",
                        favoriteBodyColorPreset = DesktopAccentPreset.FOLLOW_THEME,
                        favoriteAccentPreset = DesktopAccentPreset.FOLLOW_THEME,
                    )
                }
                controller.saveSettings()
            }) {
                Text("Reset appearance")
            }
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }

    if (showBodyColorDialog) {
        DesktopKirinColorPresetDialog(
            title = "App body color",
            selected = settings.bodyColorPreset,
            settings = settings,
            darkTheme = darkPreview,
            bodyMode = true,
            onDismiss = { showBodyColorDialog = false },
            onSelect = { preset ->
                controller.updateSettings { it.copy(bodyColorPreset = preset) }
                showBodyColorDialog = false
            },
        )
    }
    if (showAccentColorDialog) {
        DesktopKirinColorPresetDialog(
            title = "Buttons & accent color",
            selected = settings.accentPreset,
            settings = settings,
            darkTheme = darkPreview,
            bodyMode = false,
            onDismiss = { showAccentColorDialog = false },
            onSelect = { preset ->
                controller.updateSettings { it.copy(accentPreset = preset) }
                showAccentColorDialog = false
            },
        )
    }
    if (showCustomThemeDialog) {
        DesktopCustomThemeColorDialog(
            settings = settings,
            onDismiss = { showCustomThemeDialog = false },
            onSave = { updated ->
                controller.updateSettings {
                    it.copy(
                        customLightBodyColorHex = updated.customLightBodyColorHex,
                        customLightAccentColorHex = updated.customLightAccentColorHex,
                        customDarkBodyColorHex = updated.customDarkBodyColorHex,
                        customDarkAccentColorHex = updated.customDarkAccentColorHex,
                        bodyColorPreset = DesktopAccentPreset.CUSTOM,
                        accentPreset = DesktopAccentPreset.CUSTOM,
                    )
                }
                showCustomThemeDialog = false
            },
        )
    }
    if (showGalleryThemeDialog) {
        GalleryDlThemeDialog(
            selected = galleryThemeStyle,
            customAccentColorHex = galleryPreferences.customAccentColorHex,
            onDismiss = { showGalleryThemeDialog = false },
            onSelect = { style ->
                if (style == GalleryDlThemeStyle.CUSTOM) {
                    showGalleryThemeDialog = false
                    showGalleryCustomAccentDialog = true
                } else {
                    galleryController.setGalleryThemeStyle(style)
                    showGalleryThemeDialog = false
                }
            },
        )
    }
    if (showGalleryCustomAccentDialog) {
        GalleryDlCustomAccentDialog(
            currentHex = galleryPreferences.customAccentColorHex,
            onDismiss = { showGalleryCustomAccentDialog = false },
            onSave = { value ->
                galleryController.setGalleryCustomAccentColor(value)
                showGalleryCustomAccentDialog = false
            },
        )
    }

}

@Composable
private fun AppearancePreferenceRow(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(
            Modifier.weight(1f).padding(start = 18.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Icon(
            imageVector = androidx.compose.material.icons.Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun KirinColorPairPreview(
    settings: com.kirin.desktop.data.DesktopSettings,
    darkTheme: Boolean,
) {
    val body = DesktopKirinPalette.bodyColor(settings.bodyColorPreset, settings, darkTheme)
    val accent = DesktopKirinPalette.accentColor(settings.accentPreset, settings, darkTheme)
    val onBody = DesktopKirinPalette.readableOnColor(body)
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = body),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("KirinDL", style = MaterialTheme.typography.titleLarge, color = onBody)
                    Text("Media / yt-dlp", style = MaterialTheme.typography.bodySmall, color = onBody.copy(alpha = 0.72f))
                }
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(50),
                    color = accent,
                ) {
                    Text(
                        "VIDEO",
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = DesktopKirinPalette.readableOnColor(accent),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Sample media title", style = MaterialTheme.typography.titleMedium, color = onBody)
                    Text("Ready to add to Download Center", style = MaterialTheme.typography.bodySmall, color = onBody.copy(alpha = 0.72f))
                }
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(50),
                    color = accent,
                ) {
                    Text(
                        "Download",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = DesktopKirinPalette.readableOnColor(accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopKirinColorPresetDialog(
    title: String,
    selected: DesktopAccentPreset,
    settings: com.kirin.desktop.data.DesktopSettings,
    darkTheme: Boolean,
    bodyMode: Boolean,
    onDismiss: () -> Unit,
    onSelect: (DesktopAccentPreset) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title)
                Text(
                    if (bodyMode) "Choose the main app background color"
                    else "Choose the color used by buttons and accents",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                DesktopKirinPalette.presetOrder.chunked(2).forEach { presets ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        presets.forEach { preset ->
                            val previewColor = DesktopKirinPalette.previewColor(
                                preset, settings, darkTheme, bodyMode,
                            )
                            Card(
                                Modifier.weight(1f).clickable { onSelect(preset) },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selected == preset) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            ) {
                                Column(
                                    Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(previewColor),
                                    ) {
                                        if (selected == preset) {
                                            androidx.compose.material3.Icon(
                                                androidx.compose.material.icons.Icons.Outlined.Check,
                                                contentDescription = "Selected",
                                                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp),
                                                tint = DesktopKirinPalette.readableOnColor(previewColor),
                                            )
                                        }
                                    }
                                    Text(
                                        DesktopKirinPalette.label(preset),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected == preset) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        if (selected == preset) "Selected" else "Choose preset",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (presets.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun DesktopCustomThemeColorDialog(
    settings: com.kirin.desktop.data.DesktopSettings,
    onDismiss: () -> Unit,
    onSave: (com.kirin.desktop.data.DesktopSettings) -> Unit,
) {
    var lightBody by remember(settings.customLightBodyColorHex) { mutableStateOf(settings.customLightBodyColorHex) }
    var lightAccent by remember(settings.customLightAccentColorHex) { mutableStateOf(settings.customLightAccentColorHex) }
    var darkBody by remember(settings.customDarkBodyColorHex) { mutableStateOf(settings.customDarkBodyColorHex) }
    var darkAccent by remember(settings.customDarkAccentColorHex) { mutableStateOf(settings.customDarkAccentColorHex) }

    val validLightBody = DesktopKirinPalette.isValidHexColor(lightBody)
    val validLightAccent = DesktopKirinPalette.isValidHexColor(lightAccent)
    val validDarkBody = DesktopKirinPalette.isValidHexColor(darkBody)
    val validDarkAccent = DesktopKirinPalette.isValidHexColor(darkAccent)
    val valid = validLightBody && validLightAccent && validDarkBody && validDarkAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Custom Light / Dark colors") },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text(
                    "Use #RRGGBB or #AARRGGBB. Saving selects the Custom preset for both body and accent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Light mode", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = lightBody,
                    onValueChange = { lightBody = it },
                    label = { Text("Light body") },
                    isError = !validLightBody,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = lightAccent,
                    onValueChange = { lightAccent = it },
                    label = { Text("Light accent") },
                    isError = !validLightAccent,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopColorPreviewBox(
                        DesktopKirinPalette.parseHexColor(lightBody, MaterialTheme.colorScheme.surfaceVariant),
                        "Body",
                        Modifier.weight(1f),
                    )
                    DesktopColorPreviewBox(
                        DesktopKirinPalette.parseHexColor(lightAccent, MaterialTheme.colorScheme.primary),
                        "Accent",
                        Modifier.weight(1f),
                    )
                }
                Text("Dark mode", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = darkBody,
                    onValueChange = { darkBody = it },
                    label = { Text("Dark body") },
                    isError = !validDarkBody,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = darkAccent,
                    onValueChange = { darkAccent = it },
                    label = { Text("Dark accent") },
                    isError = !validDarkAccent,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopColorPreviewBox(
                        DesktopKirinPalette.parseHexColor(darkBody, MaterialTheme.colorScheme.surfaceVariant),
                        "Body",
                        Modifier.weight(1f),
                    )
                    DesktopColorPreviewBox(
                        DesktopKirinPalette.parseHexColor(darkAccent, MaterialTheme.colorScheme.primary),
                        "Accent",
                        Modifier.weight(1f),
                    )
                }
                TextButton(onClick = {
                    lightBody = "#FFF8F9FC"
                    lightAccent = "#FF6750A4"
                    darkBody = "#FF111318"
                    darkAccent = "#FFD0BCFF"
                }) {
                    Text("Reset fields")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        settings.copy(
                            customLightBodyColorHex = lightBody,
                            customLightAccentColorHex = lightAccent,
                            customDarkBodyColorHex = darkBody,
                            customDarkAccentColorHex = darkAccent,
                            bodyColorPreset = DesktopAccentPreset.CUSTOM,
                            accentPreset = DesktopAccentPreset.CUSTOM,
                        ),
                    )
                },
            ) { Text("Save & use Custom") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DesktopColorPreviewBox(
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            color = DesktopKirinPalette.readableOnColor(color),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}


@Composable
fun DarkThemeScreen(controller: DesktopAppController) {
    val settings = controller.settings
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Dark theme", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Choose when KirinDL uses its dark color scheme. Follow system reads the current Windows appearance setting.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ChoiceRow(
                    title = "Follow system",
                    selected = settings.themeMode == DesktopThemeMode.SYSTEM,
                    onClick = { controller.updateSettings { it.copy(themeMode = DesktopThemeMode.SYSTEM) } },
                )
                ChoiceRow(
                    title = "On",
                    selected = settings.themeMode == DesktopThemeMode.DARK,
                    onClick = { controller.updateSettings { it.copy(themeMode = DesktopThemeMode.DARK) } },
                )
                ChoiceRow(
                    title = "Off",
                    selected = settings.themeMode == DesktopThemeMode.LIGHT,
                    onClick = { controller.updateSettings { it.copy(themeMode = DesktopThemeMode.LIGHT) } },
                )
            }
        }
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("High contrast", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Increase text and outline contrast throughout the Desktop app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.highContrastEnabled,
                    onCheckedChange = { enabled ->
                        controller.updateSettings { it.copy(highContrastEnabled = enabled) }
                    },
                )
            }
        }
        Text(
            "Gradient Dark is not available in the Windows build.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = controller::saveSettings) { Text("Save dark theme") }
            TextButton(onClick = {
                controller.updateSettings {
                    it.copy(themeMode = DesktopThemeMode.DARK, highContrastEnabled = false)
                }
                controller.saveSettings()
            }) { Text("Reset") }
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun InteractionSettingsScreen(controller: DesktopAppController) {
    val rememberPrevious = controller.settings.rememberPreviousMediaKind
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Interface & interaction", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Choose how KirinDL handles the Video / Audio selection before a download.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Settings before download", style = MaterialTheme.typography.titleMedium)
                ChoiceRow(
                    title = "Remember previous selection",
                    selected = rememberPrevious,
                    onClick = { controller.setRememberPreviousMediaKind(true) },
                )
                Text(
                    "KirinDL keeps the last Video or Audio mode selected when the app is reopened.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.Divider()
                ChoiceRow(
                    title = "No default",
                    selected = !rememberPrevious,
                    onClick = { controller.setRememberPreviousMediaKind(false) },
                )
                Text(
                    "Choose Video or Audio manually for every new app session before inspecting a URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun LanguageScreen(controller: DesktopAppController) {
    val selectedTag = controller.settings.localeTag
    val suggestedLocales = DesktopLocale.suggestedLocales()
    val otherLocales = DesktopLocale.otherLocales(suggestedLocales)
    var translationError by remember { mutableStateOf<String?>(null) }

    fun selectLocale(tag: String) {
        controller.updateSettings { it.copy(localeTag = tag) }
        DesktopLocale.apply(tag)
        controller.saveSettings()
    }

    fun openTranslationPage() {
        runCatching {
            check(Desktop.isDesktopSupported()) { "A desktop browser is not available." }
            Desktop.getDesktop().browse(URI(DesktopLocale.TRANSLATION_URL))
        }.onFailure { error ->
            translationError = error.message ?: "Could not open the translation page."
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Language", style = MaterialTheme.typography.headlineSmall)
        Card(
            Modifier.fillMaxWidth().clickable(onClick = ::openTranslationPage),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(26.dp),
                )
                Column(
                    Modifier.weight(1f).padding(start = 14.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        "Help translate KirinDL",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        "Contribute or improve a language translation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                    )
                }
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.OpenInNew,
                    contentDescription = "Open translation website",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        Text(
            "Suggested",
            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ChoiceRow(
                    title = "Follow Windows / system",
                    selected = selectedTag.isBlank(),
                    onClick = { selectLocale("") },
                )
                suggestedLocales.forEach { locale ->
                    ChoiceRow(
                        title = DesktopLocale.displayName(locale),
                        selected = selectedTag.equals(DesktopLocale.tag(locale), ignoreCase = true),
                        onClick = { selectLocale(DesktopLocale.tag(locale)) },
                    )
                }
            }
        }

        Text(
            "All languages",
            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                otherLocales.forEach { locale ->
                    ChoiceRow(
                        title = DesktopLocale.displayName(locale),
                        selected = selectedTag.equals(DesktopLocale.tag(locale), ignoreCase = true),
                        onClick = { selectLocale(DesktopLocale.tag(locale)) },
                    )
                }
            }
        }

        Text(
            "This setting changes locale-sensitive formatting such as dates and numbers. Desktop interface text remains English until translated UI resources are added.",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        translationError?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.actionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

private enum class SecurityDialogMode { NONE, ENABLE, CHANGE_PIN, DISABLE, RESET }

@Composable
fun SecurityScreen(controller: DesktopSecurityController) {
    val settings = controller.settings
    var dialogMode by remember { mutableStateOf(SecurityDialogMode.NONE) }
    var pin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var timeoutExpanded by remember { mutableStateOf(false) }

    fun openDialog(mode: SecurityDialogMode) {
        dialogMode = mode
        pin = ""
        newPin = ""
        confirmation = ""
        dialogError = null
        controller.clearMessage()
    }
    fun closeDialog() {
        dialogMode = SecurityDialogMode.NONE
        pin = ""
        newPin = ""
        confirmation = ""
        dialogError = null
    }
    fun submitDialog() {
        val success = when (dialogMode) {
            SecurityDialogMode.ENABLE -> controller.enableWithPin(pin, confirmation)
            SecurityDialogMode.CHANGE_PIN -> controller.changePin(pin, newPin, confirmation)
            SecurityDialogMode.DISABLE -> controller.disable(pin)
            SecurityDialogMode.RESET -> controller.reset(pin)
            SecurityDialogMode.NONE -> false
        }
        if (success) closeDialog()
        else dialogError = controller.message ?: "The security action could not be completed."
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("App lock", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Enable app lock", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (settings.securityEnabled) "A PIN is required when the launch timeout has elapsed."
                            else "Protect the KirinDL interface with a four-digit PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = settings.securityEnabled, onCheckedChange = { enabled ->
                        openDialog(if (enabled) SecurityDialogMode.ENABLE else SecurityDialogMode.DISABLE)
                    })
                }
                if (settings.securityEnabled) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Require PIN on launch", style = MaterialTheme.typography.bodyLarge)
                            Text("The next launch checks the time since the last successful unlock.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.requireAuthOnLaunch, onCheckedChange = {
                            controller.setRequireAuthOnLaunch(it)
                        })
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Authentication timeout", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (settings.authTimeoutMinutes == 0) "Every launch"
                            else "Require PIN again after ${settings.authTimeoutMinutes} minutes between launches.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { timeoutExpanded = true }) { Text("Change timeout") }
                        DropdownMenu(expanded = timeoutExpanded, onDismissRequest = { timeoutExpanded = false }) {
                            DesktopSecurityController.TIMEOUT_OPTIONS.forEach { minutes ->
                                DropdownMenuItem(
                                    text = { Text(if (minutes == 0) "Every launch" else "$minutes minutes") },
                                    onClick = {
                                        controller.setAuthTimeout(minutes)
                                        timeoutExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { openDialog(SecurityDialogMode.CHANGE_PIN) }, enabled = settings.hasPin()) {
                        Text("Change PIN")
                    }
                    Button(onClick = { openDialog(SecurityDialogMode.RESET) }, enabled = settings.hasPin()) {
                        Text("Reset app lock")
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Desktop security notes", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Biometric unlock is not available in this desktop build. The PIN is stored as a salted PBKDF2 hash and is never saved as plain text.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "App lock only gates the KirinDL interface. It does not encrypt downloads, cookie files or settings, and it does not replace your Windows account password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        controller.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }

    if (dialogMode != SecurityDialogMode.NONE) {
        val title = when (dialogMode) {
            SecurityDialogMode.ENABLE -> if (settings.hasPin()) "Verify PIN to enable app lock" else "Create app PIN"
            SecurityDialogMode.CHANGE_PIN -> "Change app PIN"
            SecurityDialogMode.DISABLE -> "Disable app lock"
            SecurityDialogMode.RESET -> "Reset app lock"
            SecurityDialogMode.NONE -> ""
        }
        AlertDialog(
            onDismissRequest = ::closeDialog,
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dialogMode == SecurityDialogMode.ENABLE && settings.hasPin()) {
                        PinField("Current four-digit PIN", pin) { pin = it }
                    } else if (dialogMode == SecurityDialogMode.ENABLE) {
                        PinField("New four-digit PIN", pin) { pin = it }
                        PinField("Confirm PIN", confirmation) { confirmation = it }
                    }
                    if (dialogMode == SecurityDialogMode.CHANGE_PIN) {
                        PinField("Current PIN", pin) { pin = it }
                        PinField("New PIN", newPin) { newPin = it }
                        PinField("Confirm new PIN", confirmation) { confirmation = it }
                    }
                    if (dialogMode == SecurityDialogMode.DISABLE || dialogMode == SecurityDialogMode.RESET) {
                        PinField("Current PIN", pin) { pin = it }
                    }
                    dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = ::submitDialog) {
                    Text(when (dialogMode) {
                        SecurityDialogMode.ENABLE -> "Enable"
                        SecurityDialogMode.CHANGE_PIN -> "Save PIN"
                        SecurityDialogMode.DISABLE -> "Disable"
                        SecurityDialogMode.RESET -> "Reset"
                        SecurityDialogMode.NONE -> "OK"
                    })
                }
            },
            dismissButton = { TextButton(onClick = ::closeDialog) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PinField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 4 && input.all { it in '0'..'9' }) onValueChange(input)
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

@Composable
fun SecurityUnlockScreen(controller: DesktopSecurityController) {
    var pin by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("KirinDL is locked", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Enter your four-digit app PIN to continue.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { input -> if (input.length <= 4 && input.all { it in '0'..'9' }) pin = input },
            label = { Text("App PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = { if (controller.unlock(pin)) pin = "" }, enabled = pin.length == 4) {
            Text("Unlock")
        }
        controller.message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun TroubleshootingScreen(controller: DesktopAppController, securityController: DesktopSecurityController) {
    var report by remember(controller, securityController) {
        mutableStateOf(
            DesktopDiagnostics.createReport(
                controller.settings, controller.ytDlpStatus, controller.ffmpegStatus,
                controller.aria2Status, securityController.settings,
            ),
        )
    }
    var feedback by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Diagnostics", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Create a shareable system and engine report. Cookie values, PIN material, download URLs and personal folder paths are excluded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        report = DesktopDiagnostics.createReport(
                            controller.settings, controller.ytDlpStatus, controller.ffmpegStatus,
                            controller.aria2Status, securityController.settings,
                        )
                        feedback = "Diagnostics refreshed."
                    }) { Text("Refresh report") }
                    Button(onClick = {
                        runCatching {
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(report), null)
                        }.onSuccess {
                            feedback = "Diagnostics copied to clipboard."
                        }.onFailure {
                            feedback = "Could not access the clipboard: " + (it.message ?: "unknown error")
                        }
                    }) { Text("Copy report") }
                }
                Text("Run engine checks in Settings, then refresh this report.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Issue trackers", style = MaterialTheme.typography.titleLarge)
                ExternalLinkButton("KirinDL Desktop issues", "https://github.com/Lanzkila/KirinDLWeb/issues")
                ExternalLinkButton("KirinDL Android issues", "https://github.com/Lanzkila/KirinDL/issues")
                ExternalLinkButton("yt-dlp issues", "https://github.com/yt-dlp/yt-dlp/issues")
            }
        }
        feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun AboutScreen() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("KirinDL Desktop", style = MaterialTheme.typography.headlineSmall)
                Text("Version ${DesktopDiagnostics.APP_VERSION} · Windows x64")
                Text(
                    "Media downloader and gallery collection manager built with Kotlin and Compose Multiplatform.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("License: GNU General Public License v3.0 (GPL-3.0).")
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Project", style = MaterialTheme.typography.titleLarge)
                ExternalLinkButton("Desktop source repository", "https://github.com/Lanzkila/KirinDLWeb")
                ExternalLinkButton("Android source repository", "https://github.com/Lanzkila/KirinDL")
                ExternalLinkButton("Desktop releases", "https://github.com/Lanzkila/KirinDLWeb/releases")
                ExternalLinkButton("Project README", "https://github.com/Lanzkila/KirinDLWeb/blob/main/README.md")
                ExternalLinkButton("GPL-3.0 license", "https://github.com/Lanzkila/KirinDLWeb/blob/main/LICENSE")
                ExternalLinkButton("Report a bug", "https://github.com/Lanzkila/KirinDLWeb/issues")
                ExternalLinkButton("yt-dlp", "https://github.com/yt-dlp/yt-dlp")
                ExternalLinkButton("gallery-dl", "https://github.com/mikf/gallery-dl")
                ExternalLinkButton("FFmpeg", "https://ffmpeg.org/")
            }
        }
    }
}

@Composable
private fun ChoiceRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            title,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun ExternalLinkButton(title: String, url: String) {
    Button(onClick = {
        check(Desktop.isDesktopSupported()) { "A desktop browser is not available." }
        Desktop.getDesktop().browse(URI(url))
    }) { Text(title) }
}
