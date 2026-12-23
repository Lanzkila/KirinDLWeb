package com.kirin.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kirin.desktop.diagnostics.DesktopDiagnostics
import com.kirin.desktop.ui.navigation.AppDestination

@Composable
fun Sidebar(
    selectedDestination: AppDestination,
    onMenuClick: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
) {
    val railDestination = when (selectedDestination) {
        AppDestination.GENERAL_SETTINGS,
        AppDestination.DOWNLOAD_DIRECTORY,
        AppDestination.DOWNLOAD_FORMAT,
        AppDestination.NETWORK_SETTINGS,
        AppDestination.INTERACTION_SETTINGS,
        AppDestination.APPEARANCE,
        AppDestination.DARK_THEME,
        AppDestination.LANGUAGE,
        AppDestination.SECURITY,
        AppDestination.TROUBLESHOOTING,
        AppDestination.ABOUT,
        AppDestination.COOKIE_PROFILES -> AppDestination.SETTINGS
        AppDestination.COMMAND_TEMPLATES -> AppDestination.COMMAND_TASKS
        else -> selectedDestination
    }

    Surface(
        modifier = Modifier.width(84.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "Open navigation menu",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Divider(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            RailItem(
                destination = AppDestination.DASHBOARD,
                selectedDestination = railDestination,
                icon = Icons.Filled.Download,
                onClick = onDestinationSelected,
            )
            RailItem(
                destination = AppDestination.DOWNLOADS,
                selectedDestination = railDestination,
                icon = Icons.Outlined.Subscriptions,
                onClick = onDestinationSelected,
            )
            RailItem(
                destination = AppDestination.COMMAND_TASKS,
                selectedDestination = railDestination,
                icon = Icons.Outlined.Terminal,
                onClick = onDestinationSelected,
            )

            Spacer(Modifier.weight(1f))

            RailItem(
                destination = AppDestination.TOOLS,
                selectedDestination = railDestination,
                icon = Icons.Outlined.Build,
                onClick = onDestinationSelected,
            )
            RailItem(
                destination = AppDestination.SETTINGS,
                selectedDestination = railDestination,
                icon = Icons.Outlined.Settings,
                onClick = onDestinationSelected,
            )
            Text(
                text = DesktopDiagnostics.APP_VERSION,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RailItem(
    destination: AppDestination,
    selectedDestination: AppDestination,
    icon: ImageVector,
    onClick: (AppDestination) -> Unit,
) {
    val selected = destination == selectedDestination
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier.size(56.dp).clip(shape).clickable { onClick(destination) },
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = destination.title,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
fun NavigationDrawerPanel(
    selectedDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp),
    ) {
        DrawerHeader()

        DrawerGroup(
            title = "Library",
            destinations = listOf(
                AppDestination.DASHBOARD,
                AppDestination.DOWNLOADS,
                AppDestination.HISTORY,
                AppDestination.KIRIN_SEARCH,
                AppDestination.GLOBAL_FEED,
            ),
            selectedDestination = selectedDestination,
            onDestinationSelected = onDestinationSelected,
        )

        DrawerGroup(
            title = "Download tools",
            destinations = listOf(
                AppDestination.COOKIE_PROFILES,
                AppDestination.BATCH_IMPORT,
                AppDestination.VIDEO_INFO,
                AppDestination.COMMENT_DOWNLOAD,
                AppDestination.SUBTITLE_DOWNLOADER,
                AppDestination.PLAYLIST_EXTRACTOR,
                AppDestination.THUMBNAILS,
                AppDestination.CONVERTER,
                AppDestination.MANGA_CONVERTER,
                AppDestination.GALLERY_DL,
                AppDestination.MANAGED_PYTHON,
            ),
            selectedDestination = selectedDestination,
            onDestinationSelected = onDestinationSelected,
        )

        DrawerGroup(
            title = "Commands",
            destinations = listOf(
                AppDestination.COMMAND_TASKS,
                AppDestination.COMMAND_TEMPLATES,
                AppDestination.TOOLS,
            ),
            selectedDestination = selectedDestination,
            onDestinationSelected = onDestinationSelected,
        )

        Divider(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        DrawerGroup(
            title = "Application",
            destinations = listOf(
                AppDestination.SETTINGS,
                AppDestination.APPEARANCE,
                AppDestination.DARK_THEME,
                AppDestination.LANGUAGE,
                AppDestination.SECURITY,
                AppDestination.TROUBLESHOOTING,
                AppDestination.ABOUT,
            ),
            selectedDestination = selectedDestination,
            onDestinationSelected = onDestinationSelected,
        )
    }
}

@Composable
private fun DrawerHeader() {
    val shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ),
            )
            .padding(horizontal = 24.dp, vertical = 26.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "KirinDL",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = "WINDOWS DESKTOP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            ) {
                Text(
                    text = "v${DesktopDiagnostics.APP_VERSION}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun DrawerGroup(
    title: String,
    destinations: List<AppDestination>,
    selectedDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        destinations.forEach { destination ->
            NavigationDrawerItem(
                label = { Text(destination.title) },
                icon = {
                    Icon(
                        imageVector = destination.icon(),
                        contentDescription = null,
                    )
                },
                selected = destination == selectedDestination,
                onClick = { onDestinationSelected(destination) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

private fun AppDestination.icon(): ImageVector = when (this) {
    AppDestination.DASHBOARD -> Icons.Filled.Download
    AppDestination.DOWNLOADS -> Icons.Outlined.Subscriptions
    AppDestination.HISTORY -> Icons.Outlined.History
    AppDestination.KIRIN_SEARCH -> Icons.Outlined.Search
    AppDestination.GLOBAL_FEED -> Icons.Outlined.FolderOpen
    AppDestination.COOKIE_PROFILES -> Icons.Outlined.VpnKey
    AppDestination.BATCH_IMPORT -> Icons.Outlined.PlaylistAdd
    AppDestination.VIDEO_INFO -> Icons.Outlined.Description
    AppDestination.COMMENT_DOWNLOAD -> Icons.Outlined.Chat
    AppDestination.SUBTITLE_DOWNLOADER -> Icons.Outlined.ClosedCaption
    AppDestination.PLAYLIST_EXTRACTOR -> Icons.Outlined.PlaylistAdd
    AppDestination.THUMBNAILS -> Icons.Outlined.Image
    AppDestination.CONVERTER -> Icons.Outlined.Transform
    AppDestination.MANGA_CONVERTER -> Icons.Outlined.Description
    AppDestination.COMMAND_TASKS -> Icons.Outlined.Terminal
    AppDestination.COMMAND_TEMPLATES -> Icons.Outlined.Code
    AppDestination.GALLERY_DL -> Icons.Outlined.PhotoLibrary
    AppDestination.MANAGED_PYTHON -> Icons.Outlined.Code
    AppDestination.TOOLS -> Icons.Outlined.Build
    AppDestination.SETTINGS -> Icons.Outlined.Settings
    AppDestination.GENERAL_SETTINGS -> Icons.Outlined.Settings
    AppDestination.DOWNLOAD_DIRECTORY -> Icons.Outlined.FolderOpen
    AppDestination.DOWNLOAD_FORMAT -> Icons.Outlined.Description
    AppDestination.NETWORK_SETTINGS -> Icons.Outlined.VpnKey
    AppDestination.INTERACTION_SETTINGS -> Icons.Outlined.Palette
    AppDestination.APPEARANCE -> Icons.Outlined.Palette
    AppDestination.DARK_THEME -> Icons.Outlined.Palette
    AppDestination.LANGUAGE -> Icons.Outlined.Language
    AppDestination.SECURITY -> Icons.Outlined.Lock
    AppDestination.TROUBLESHOOTING -> Icons.Outlined.Build
    AppDestination.ABOUT -> Icons.Outlined.Info
}
