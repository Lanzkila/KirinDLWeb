package com.kirin.desktop.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ViewComfy
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SignalWifi4Bar
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kirin.desktop.ui.navigation.AppDestination

private data class SettingsNavigationItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val destination: AppDestination,
)

@Composable
fun SettingsHomeScreen(onNavigate: (AppDestination) -> Unit) {
    val downloadItems = listOf(
        SettingsNavigationItem("General", "yt-dlp, FFmpeg, aria2 and audio conversion", Icons.Rounded.SettingsApplications, AppDestination.GENERAL_SETTINGS),
        SettingsNavigationItem("Download directory", "Choose where videos and audio files are saved", Icons.Rounded.Folder, AppDestination.DOWNLOAD_DIRECTORY),
        SettingsNavigationItem("Format", "Subtitles, video output and post-processing", Icons.Rounded.VideoFile, AppDestination.DOWNLOAD_FORMAT),
        SettingsNavigationItem("Network", "Rate limit, downloader concurrency and cookies", Icons.Rounded.SignalWifi4Bar, AppDestination.NETWORK_SETTINGS),
        SettingsNavigationItem("Custom command", "Create and manage reusable yt-dlp templates", Icons.Rounded.Terminal, AppDestination.COMMAND_TEMPLATES),
    )
    val appItems = listOf(
        SettingsNavigationItem("Look & feel", "Dark theme, KirinDL accent colors and language", Icons.Rounded.Palette, AppDestination.APPEARANCE),
        SettingsNavigationItem("Interface & interaction", "Choose the default Video / Audio selection", Icons.Rounded.ViewComfy, AppDestination.INTERACTION_SETTINGS),
        SettingsNavigationItem("Engine updates", "Check yt-dlp, FFmpeg and aria2 runtime status", Icons.Rounded.Stars, AppDestination.GENERAL_SETTINGS),
        SettingsNavigationItem("Security", "Protect the Desktop app with a local PIN", Icons.Rounded.SettingsApplications, AppDestination.SECURITY),
        SettingsNavigationItem("Troubleshooting", "Diagnostics and issue reporting", Icons.Rounded.BugReport, AppDestination.TROUBLESHOOTING),
        SettingsNavigationItem("About", "Version, repositories, licenses and engine links", Icons.Rounded.Info, AppDestination.ABOUT),
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "Settings",
            modifier = Modifier.padding(start = 12.dp, bottom = 10.dp),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        downloadItems.forEach { SettingsNavigationRow(it, onNavigate) }
        Divider(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        appItems.forEach { SettingsNavigationRow(it, onNavigate) }
    }
}

@Composable
private fun SettingsNavigationRow(item: SettingsNavigationItem, onNavigate: (AppDestination) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onNavigate(item.destination) }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            item.icon,
            contentDescription = null,
            modifier = Modifier.size(25.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Text(item.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
