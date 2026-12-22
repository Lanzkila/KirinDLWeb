package com.kirin.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.converter.MediaConverterController
import com.kirin.desktop.comments.CommentDownloadController
import com.kirin.desktop.cookies.CookieProfilesController
import com.kirin.desktop.gallery.GalleryDlController
import com.kirin.desktop.sources.SavedSourcesController
import com.kirin.desktop.ui.components.Sidebar
import com.kirin.desktop.ui.navigation.AppDestination
import com.kirin.desktop.ui.screens.BatchUrlImportScreen
import com.kirin.desktop.ui.screens.CommentDownloadScreen
import com.kirin.desktop.ui.screens.CookieProfilesScreen
import com.kirin.desktop.ui.screens.DashboardScreen
import com.kirin.desktop.ui.screens.DownloadsScreen
import com.kirin.desktop.ui.screens.GalleryDlScreen
import com.kirin.desktop.ui.screens.HistoryScreen
import com.kirin.desktop.ui.screens.KirinSearchScreen
import com.kirin.desktop.ui.screens.MediaConverterScreen
import com.kirin.desktop.ui.screens.SettingsScreen
import com.kirin.desktop.ui.screens.SavedSourcesScreen
import com.kirin.desktop.ui.screens.ThumbnailScreen
import com.kirin.desktop.ui.screens.ToolsScreen
import com.kirin.desktop.ui.screens.VideoInformationScreen
import com.kirin.desktop.video.VideoInformationController
import com.kirin.desktop.ui.theme.KirinTheme

@Composable
fun KirinDLApp() {
    val controller = remember { DesktopAppController() }
    val converterController = remember { MediaConverterController() }
    val galleryController = remember { GalleryDlController() }
    val videoInformationController = remember { VideoInformationController() }
    val commentDownloadController = remember { CommentDownloadController() }
    val savedSourcesController = remember { SavedSourcesController() }
    val cookieProfilesController = remember { CookieProfilesController() }
    val downloadItems by controller.downloads.items.collectAsState()
    var selectedDestination by remember { mutableStateOf(AppDestination.DASHBOARD) }

    DisposableEffect(controller, converterController, galleryController, videoInformationController, commentDownloadController, savedSourcesController, cookieProfilesController) {
        onDispose {
            controller.close()
            converterController.close()
            galleryController.close()
            videoInformationController.close()
            commentDownloadController.close()
            savedSourcesController.close()
            cookieProfilesController.close()
        }
    }

    KirinTheme {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Sidebar(
                selectedDestination = selectedDestination,
                onDestinationSelected = { selectedDestination = it },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 32.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = selectedDestination.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = selectedDestination.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedDestination) {
                        AppDestination.DASHBOARD -> DashboardScreen(controller, downloadItems)
                        AppDestination.DOWNLOADS -> DownloadsScreen(controller, downloadItems)
                        AppDestination.HISTORY -> HistoryScreen(controller, downloadItems)
                        AppDestination.COOKIE_PROFILES -> CookieProfilesScreen(cookieProfilesController)
                        AppDestination.GLOBAL_FEED -> SavedSourcesScreen(
                            controller = savedSourcesController,
                            downloads = controller.downloads,
                            onOpenInGalleryDl = { url ->
                                galleryController.updateUrl(url)
                                selectedDestination = AppDestination.GALLERY_DL
                            },
                        )
                        AppDestination.KIRIN_SEARCH -> KirinSearchScreen(
                            downloads = controller.downloads,
                            onOpenInHome = { url ->
                                controller.urlInput = url
                                selectedDestination = AppDestination.DASHBOARD
                            },
                        )
                        AppDestination.BATCH_IMPORT -> BatchUrlImportScreen(controller.downloads)
                        AppDestination.VIDEO_INFO -> VideoInformationScreen(videoInformationController)
                        AppDestination.COMMENT_DOWNLOAD -> CommentDownloadScreen(commentDownloadController)
                        AppDestination.THUMBNAILS -> ThumbnailScreen()
                        AppDestination.CONVERTER -> MediaConverterScreen(converterController)
                        AppDestination.GALLERY_DL -> GalleryDlScreen(galleryController)
                        AppDestination.TOOLS -> ToolsScreen()
                        AppDestination.SETTINGS -> SettingsScreen(controller)
                    }
                }
            }
        }
    }
}
