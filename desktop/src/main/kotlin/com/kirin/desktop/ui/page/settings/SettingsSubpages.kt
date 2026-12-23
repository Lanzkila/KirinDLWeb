package com.kirin.desktop.ui.screens

import androidx.compose.foundation.clickable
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
    onNavigateToLanguage: () -> Unit = {},
) {
    val settings = controller.settings
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Look and feel", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Personalize KirinDL's appearance. Changes preview immediately and can be saved below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Preview", style = MaterialTheme.typography.titleMedium)
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("KirinDL", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Media / yt-dlp",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            androidx.compose.material3.Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "VIDEO",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Text(
                            "Sample media title",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Ready to add to the download queue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Accent preview",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            androidx.compose.material3.Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    "Download",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Dark theme", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Choose how KirinDL follows the Windows appearance setting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DesktopThemeMode.entries.forEach { mode ->
                    ChoiceRow(
                        title = when (mode) {
                            DesktopThemeMode.SYSTEM -> "Follow system"
                            DesktopThemeMode.LIGHT -> "Light"
                            DesktopThemeMode.DARK -> "Dark"
                        },
                        selected = settings.themeMode == mode,
                        onClick = {
                            controller.updateSettings { it.copy(themeMode = mode) }
                        },
                    )
                }
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("KirinDL Colors", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Select the accent used by buttons, selected navigation items and highlights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DesktopAccentPreset.entries.forEach { preset ->
                    AccentChoiceRow(
                        preset = preset,
                        selected = settings.accentPreset == preset,
                        onClick = {
                            controller.updateSettings { it.copy(accentPreset = preset) }
                        },
                    )
                }
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(onClick = onNavigateToLanguage)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Language", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (settings.localeTag) {
                            "ms-MY" -> "Bahasa Melayu (Malaysia)"
                            "id-ID" -> "Bahasa Indonesia"
                            "en-US" -> "English (United States)"
                            else -> "Follow Windows / system"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "›",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = controller::saveSettings) { Text("Save appearance") }
            TextButton(onClick = {
                controller.updateSettings {
                    it.copy(
                        themeMode = DesktopThemeMode.DARK,
                        accentPreset = DesktopAccentPreset.BLUE,
                    )
                }
                controller.saveSettings()
            }) {
                Text("Reset appearance")
            }
        }
        controller.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        controller.actionMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun AccentChoiceRow(
    preset: DesktopAccentPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = when (preset) {
        DesktopAccentPreset.BLUE -> "Ocean blue"
        DesktopAccentPreset.CYAN -> "Kirin cyan"
        DesktopAccentPreset.GREEN -> "Emerald green"
        DesktopAccentPreset.VIOLET -> "Violet"
        DesktopAccentPreset.AMBER -> "Warm amber"
    }
    val swatch = when (preset) {
        DesktopAccentPreset.BLUE -> androidx.compose.ui.graphics.Color(0xFF4059B5)
        DesktopAccentPreset.CYAN -> androidx.compose.ui.graphics.Color(0xFF006B78)
        DesktopAccentPreset.GREEN -> androidx.compose.ui.graphics.Color(0xFF386A32)
        DesktopAccentPreset.VIOLET -> androidx.compose.ui.graphics.Color(0xFF6650A4)
        DesktopAccentPreset.AMBER -> androidx.compose.ui.graphics.Color(0xFF795900)
    }
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Surface(
            modifier = Modifier.size(24.dp),
            shape = androidx.compose.foundation.shape.CircleShape,
            color = swatch,
        ) {}
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (selected) "Selected accent" else "Use this accent",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RadioButton(selected = selected, onClick = onClick)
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
                androidx.compose.material3.HorizontalDivider()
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
    val selected = controller.settings.localeTag
    val options = listOf(
        "Follow Windows / system" to "",
        "English (United States)" to "en-US",
        "Bahasa Melayu (Malaysia)" to "ms-MY",
        "Bahasa Indonesia" to "id-ID",
    )
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Display locale", style = MaterialTheme.typography.titleLarge)
                Text(
                    "This controls locale-sensitive formatting such as dates and numbers. Desktop interface text remains English until translation resources are ported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                options.forEach { (title, tag) ->
                    ChoiceRow(title, selected == tag) {
                        controller.updateSettings { it.copy(localeTag = tag) }
                        DesktopLocale.apply(tag)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = controller::saveSettings) { Text("Save locale") }
            Button(onClick = {
                controller.updateSettings { it.copy(localeTag = "") }
                DesktopLocale.apply("")
                controller.saveSettings()
            }) { Text("Follow system") }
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ExternalLinkButton(title: String, url: String) {
    Button(onClick = {
        check(Desktop.isDesktopSupported()) { "A desktop browser is not available." }
        Desktop.getDesktop().browse(URI(url))
    }) { Text(title) }
}
