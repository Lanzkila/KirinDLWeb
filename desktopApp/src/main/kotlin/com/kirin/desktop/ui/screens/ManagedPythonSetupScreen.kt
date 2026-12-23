package com.kirin.desktop.ui.screens

import java.awt.Desktop
import java.net.URI
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.gallery.ManagedPythonInstallResult
import com.kirin.desktop.gallery.ManagedPythonInstaller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.swing.Swing

@Composable
fun ManagedPythonSetupScreen() {
    val installer = remember { ManagedPythonInstaller() }
    val scope = rememberCoroutineScope()
    var installedRuntime by remember { mutableStateOf<ManagedPythonInstallResult?>(null) }
    var managerAvailable by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Checking the managed Python runtime...") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(installer) {
        installedRuntime = installer.inspectInstalledRuntime()
        managerAvailable = withContext(Dispatchers.IO) { installer.pythonManagerAvailable() }
        statusMessage = if (installedRuntime == null) {
            "No valid managed Python runtime is installed."
        } else {
            "Managed Python runtime is ready."
        }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Managed Python for Gallery-DL", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Install Python 3.14 inside KirinDL's private data folder. " +
                        "The managed runtime does not modify the Windows PATH or replace a system-wide Python installation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Runtime status", style = MaterialTheme.typography.labelLarge)
                if (installedRuntime == null) {
                    Text("Not installed", color = MaterialTheme.colorScheme.error)
                } else {
                    Text(installedRuntime!!.version, color = MaterialTheme.colorScheme.primary)
                    Text(
                        installedRuntime!!.executable.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (managerAvailable) {
                        "Python Install Manager detected."
                    } else {
                        "The official Python Install Manager is required before KirinDL can install a runtime."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(statusMessage, style = MaterialTheme.typography.bodyMedium)
                errorMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (!managerAvailable) {
                                openPythonInstallManagerPage()
                            } else if (!isBusy) {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    statusMessage = "Preparing Python installation..."
                                    try {
                                        val result = installer.installOrUpdate { stage ->
                                            scope.launch(Dispatchers.Swing) { statusMessage = stage }
                                        }
                                        installedRuntime = result
                                        statusMessage = "Python " + result.version +
                                            " is ready. Gallery-DL will use it the next time its private environment is set up."
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        errorMessage = error.message ?: "Managed Python installation failed."
                                        statusMessage = "Installation did not complete."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            }
                        },
                        enabled = !isBusy,
                    ) {
                        Text(
                            when {
                                isBusy -> "Installing..."
                                managerAvailable -> "Install / Update Python 3.14"
                                else -> "Get Python Install Manager"
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (!isBusy) {
                                scope.launch {
                                    managerAvailable = withContext(Dispatchers.IO) {
                                        installer.pythonManagerAvailable()
                                    }
                                    installedRuntime = installer.inspectInstalledRuntime()
                                    statusMessage = "Runtime status refreshed."
                                    errorMessage = null
                                }
                            }
                        },
                        enabled = !isBusy,
                    ) {
                        Text("Refresh status")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Runtime safety", style = MaterialTheme.typography.titleMedium)
                Text(
                    "KirinDL downloads through the official Python Install Manager into a staging folder. " +
                        "It checks the Python version, creates a test virtual environment and verifies pip before activation. " +
                        "The previous managed runtime is retained if installation or validation fails.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "A Python executable selected manually in Gallery-DL settings remains the preferred interpreter. " +
                        "The managed runtime is the automatic fallback when no manual executable is configured.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = ::openPythonInstallManagerPage) {
                    Text("Official Python downloads")
                }
            }
        }
    }
}

private fun openPythonInstallManagerPage() {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(PYTHON_DOWNLOADS_URL))
        }
    }
}

private const val PYTHON_DOWNLOADS_URL = "https://www.python.org/downloads/windows/"
