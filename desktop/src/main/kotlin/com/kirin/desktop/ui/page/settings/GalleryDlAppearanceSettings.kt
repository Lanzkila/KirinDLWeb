package com.kirin.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kirin.desktop.gallery.GalleryDlThemeStyle
import com.kirin.desktop.ui.theme.DesktopKirinPalette

@Composable
fun GalleryDlThemeDialog(
    selected: GalleryDlThemeStyle,
    customAccentColorHex: String,
    onDismiss: () -> Unit,
    onSelect: (GalleryDlThemeStyle) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Gallery DL theme")
                Text(
                    "Choose a Gallery DL accent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GalleryDlThemeStyle.entries.chunked(2).forEach { styles ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        styles.forEach { style ->
                            GalleryDlThemeTile(
                                style = style,
                                selected = selected == style,
                                customAccentColorHex = customAccentColorHex,
                                onSelect = onSelect,
                            )
                        }
                        if (styles.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun RowScope.GalleryDlThemeTile(
    style: GalleryDlThemeStyle,
    selected: Boolean,
    customAccentColorHex: String,
    onSelect: (GalleryDlThemeStyle) -> Unit,
) {
    val previewColor = when (style) {
        GalleryDlThemeStyle.APP_DEFAULT -> MaterialTheme.colorScheme.primary
        GalleryDlThemeStyle.CUSTOM -> DesktopKirinPalette.parseHexColor(
            customAccentColorHex,
            Color(0xFF18BFEA),
        )
        else -> DesktopKirinPalette.parseHexColor(
            style.accentHex ?: GalleryDlThemeStyle.DEFAULT_CUSTOM_ACCENT_HEX,
            MaterialTheme.colorScheme.primary,
        )
    }
    Card(
        Modifier.weight(1f).clickable { onSelect(style) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(previewColor),
            ) {
                if (selected) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp),
                            tint = DesktopKirinPalette.readableOnColor(previewColor),
                        )
                    }
                }
            }
            Text(
                style.title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                style.shortInfo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun GalleryDlCustomAccentDialog(
    currentHex: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(currentHex) { mutableStateOf(currentHex) }
    val valid = GalleryDlThemeStyle.isValidHexColor(value)
    val preview = DesktopKirinPalette.parseHexColor(
        value,
        MaterialTheme.colorScheme.primary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Gallery DL custom color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Set the Gallery DL accent only. Background and text continue following the active KirinDL theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Accent color") },
                    placeholder = { Text("#18BFEA") },
                    supportingText = { Text("Use #RRGGBB or #AARRGGBB") },
                    isError = !valid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = preview,
                ) {
                    Text(
                        "Gallery DL preview",
                        modifier = Modifier.padding(14.dp),
                        color = DesktopKirinPalette.readableOnColor(preview),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                TextButton(onClick = {
                    value = GalleryDlThemeStyle.DEFAULT_CUSTOM_ACCENT_HEX
                }) {
                    Text("Reset to Kirin Cyan")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(value) }) {
                Text("Save & use Custom")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
