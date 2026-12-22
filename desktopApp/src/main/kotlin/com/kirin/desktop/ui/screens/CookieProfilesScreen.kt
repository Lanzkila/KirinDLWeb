package com.kirin.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kirin.desktop.cookies.CookieProfile
import com.kirin.desktop.cookies.CookieProfilesController
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun CookieProfilesScreen(controller: CookieProfilesController) {
    DisposableEffect(controller) { onDispose { controller.close() } }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Cookie Profiles", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Import Netscape-format cookie files and choose which profile yt-dlp should use.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Cookie files contain login/session credentials. They are stored as plaintext in your Windows user profile. Only import files you trust, protect your Windows account, and never share exported cookie files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(
                    onClick = {
                        val chooser = JFileChooser().apply {
                            dialogTitle = "Import Netscape cookies"
                            isAcceptAllFileFilterUsed = false
                            addChoosableFileFilter(
                                FileNameExtensionFilter("Cookie text files (*.txt, *.cookies)", "txt", "cookies"),
                            )
                        }
                        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                            val file = chooser.selectedFile
                            controller.importFile(file.toPath(), file.nameWithoutExtension)
                        }
                    },
                    enabled = !controller.isBusy,
                ) { Text("Import cookie file") }
            }
        }

        controller.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (controller.isBusy) Text("Importing cookie profile…", color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Saved profiles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(controller.profiles.size.toString() + " profile(s)", style = MaterialTheme.typography.bodySmall)
            }
            if (controller.activeProfileId != null) {
                TextButton(onClick = { controller.activate(null) }) { Text("Disable active") }
            }
        }

        if (controller.profiles.isEmpty()) {
            Text("No cookie profiles imported.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            controller.profiles.forEach { profile ->
                CookieProfileRow(
                    profile = profile,
                    isActive = profile.id == controller.activeProfileId,
                    onActivate = { controller.activate(profile.id) },
                    onRename = {
                        val value = JOptionPane.showInputDialog(null, "Profile name", profile.name)
                        if (value != null) controller.rename(profile.id, value)
                    },
                    onExport = {
                        val safeName = profile.name.map { character ->
                            if (character in "<>:\"/\\|?*" || character.isISOControl()) '_' else character
                        }.joinToString("")
                        val chooser = JFileChooser().apply {
                            dialogTitle = "Export cookie profile"
                            isAcceptAllFileFilterUsed = false
                            fileFilter = FileNameExtensionFilter("Netscape cookie file (*.txt)", "txt")
                            selectedFile = File(safeName + ".txt")
                        }
                        if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                            var target = chooser.selectedFile.toPath()
                            if (!target.fileName.toString().endsWith(".txt", ignoreCase = true)) {
                                target = target.resolveSibling(target.fileName.toString() + ".txt")
                            }
                            if (target.toFile().exists()) {
                                val answer = JOptionPane.showConfirmDialog(
                                    null,
                                    "The selected file exists. Replace it?",
                                    "Confirm overwrite",
                                    JOptionPane.YES_NO_OPTION,
                                )
                                if (answer != JOptionPane.YES_OPTION) return@CookieProfileRow
                            }
                            controller.export(profile.id, target)
                        }
                    },
                    onDelete = {
                        val answer = JOptionPane.showConfirmDialog(
                            null,
                            "Delete cookie profile " + profile.name + "?",
                            "Delete cookie profile",
                            JOptionPane.YES_NO_OPTION,
                        )
                        if (answer == JOptionPane.YES_OPTION) controller.delete(profile.id)
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CookieProfileRow(
    profile: CookieProfile,
    isActive: Boolean,
    onActivate: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        profile.cookieCount.toString() + " cookies · " + profile.domainCount + " domains" +
                            if (profile.expiredCookieCount > 0) " · " + profile.expiredCookieCount + " expired" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onActivate, enabled = !isActive) {
                    Text(if (isActive) "Active" else "Activate")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRename) { Text("Rename") }
                TextButton(onClick = onExport) { Text("Export") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}
