package com.kirin.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kirin.desktop.comments.CommentDownloadController
import com.kirin.desktop.ui.page.tools.playlist.PlaylistExtractorController
import com.kirin.desktop.ui.page.tools.playlist.PlaylistExtractorScreen
import com.kirin.desktop.ui.page.tools.subtitles.SubtitleDownloaderController
import com.kirin.desktop.ui.page.tools.subtitles.SubtitleDownloaderScreen
import com.kirin.desktop.ui.page.command.CommandTaskController
import com.kirin.desktop.ui.page.command.CustomCommandExecutor
import com.kirin.desktop.engine.DownloadProgress
import com.kirin.desktop.ui.page.command.CommandTasksScreen
import com.kirin.desktop.ui.page.settings.command.CommandTemplateController
import com.kirin.desktop.ui.page.settings.command.CommandTemplatesScreen
import com.kirin.desktop.converter.MediaConverterController
import com.kirin.desktop.cookies.CookieProfilesController
import com.kirin.desktop.gallery.GalleryDlController
import com.kirin.desktop.security.DesktopSecurityController
import com.kirin.desktop.sources.SavedSourcesController
import com.kirin.desktop.ui.components.NavigationDrawerPanel
import com.kirin.desktop.ui.components.Sidebar
import com.kirin.desktop.ui.locale.DesktopLocale
import com.kirin.desktop.ui.navigation.AppDestination
import com.kirin.desktop.ui.page.tools.mangaconverter.MangaConverterController
import com.kirin.desktop.ui.page.tools.mangaconverter.MangaConverterScreen
import com.kirin.desktop.ui.screens.AboutScreen
import com.kirin.desktop.ui.screens.AppearanceScreen
import com.kirin.desktop.ui.screens.DarkThemeScreen
import com.kirin.desktop.ui.screens.BatchUrlImportScreen
import com.kirin.desktop.ui.screens.CommentDownloadScreen
import com.kirin.desktop.ui.screens.CookieProfilesScreen
import com.kirin.desktop.ui.screens.DashboardScreen
import com.kirin.desktop.ui.screens.DownloadsScreen
import com.kirin.desktop.ui.screens.GalleryDlScreen
import com.kirin.desktop.ui.screens.ManagedPythonSetupScreen
import com.kirin.desktop.ui.screens.HistoryScreen
import com.kirin.desktop.ui.screens.KirinSearchScreen
import com.kirin.desktop.ui.screens.LanguageScreen
import com.kirin.desktop.ui.screens.MediaConverterScreen
import com.kirin.desktop.ui.screens.SavedSourcesScreen
import com.kirin.desktop.ui.screens.SecurityScreen
import com.kirin.desktop.ui.screens.SecurityUnlockScreen
import com.kirin.desktop.ui.screens.SettingsScreen
import com.kirin.desktop.ui.screens.SettingsHomeScreen
import com.kirin.desktop.ui.screens.InteractionSettingsScreen
import com.kirin.desktop.ui.screens.DesktopSettingsSection
import com.kirin.desktop.ui.screens.ThumbnailScreen
import com.kirin.desktop.ui.screens.ToolsScreen
import com.kirin.desktop.ui.screens.TroubleshootingScreen
import com.kirin.desktop.ui.screens.VideoInformationScreen
import com.kirin.desktop.ui.theme.KirinTheme
import com.kirin.desktop.ui.theme.GalleryDlTheme
import com.kirin.desktop.video.VideoInformationController

@Composable
fun KirinDLApp() {
    val securityController = remember { DesktopSecurityController() }
    if (securityController.isUnlocked) {
        DesktopWorkspace(securityController)
    } else {
        KirinTheme { SecurityUnlockScreen(securityController) }
    }
}

@Composable
private fun DesktopWorkspace(securityController: DesktopSecurityController) {
    val controller = remember { DesktopAppController() }
    val converterController = remember { MediaConverterController() }
    val mangaConverterController = remember { MangaConverterController() }
    val galleryController = remember { GalleryDlController() }
    val videoInformationController = remember { VideoInformationController() }
    val commentDownloadController = remember { CommentDownloadController() }
    val savedSourcesController = remember { SavedSourcesController() }
    val cookieProfilesController = remember { CookieProfilesController() }
    val commandTemplateController = remember { CommandTemplateController() }
    val subtitleDownloaderController = remember { SubtitleDownloaderController() }
    val playlistExtractorController = remember(controller) {
        PlaylistExtractorController(controller.downloads)
    }
    val commandTaskExecutor = remember(controller) {
        CustomCommandExecutor { urls: List<String>,
            templateText: String,
            onProgress: (DownloadProgress) -> Unit,
            onOutputLine: (String) -> Unit,
            ->
            controller.executeCustomCommand(urls, templateText, onProgress, onOutputLine)
        }
    }
    val commandTaskController = remember(commandTaskExecutor) {
        CommandTaskController(executor = commandTaskExecutor)
    }
    val downloadItems by controller.downloads.items.collectAsState()
    var selectedDestination by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var drawerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(controller.settings.localeTag) {
        DesktopLocale.apply(controller.settings.localeTag)
    }

    DisposableEffect(
        controller, converterController, mangaConverterController, galleryController, videoInformationController,
        commentDownloadController, savedSourcesController, cookieProfilesController,
        commandTemplateController, commandTaskController, subtitleDownloaderController, playlistExtractorController,
    ) {
        onDispose {
            controller.close()
            converterController.close()
            mangaConverterController.close()
            galleryController.close()
            videoInformationController.close()
            commentDownloadController.close()
            savedSourcesController.close()
            cookieProfilesController.close()
            commandTemplateController.close()
            commandTaskController.close()
            subtitleDownloaderController.close()
            playlistExtractorController.close()
        }
    }

    KirinTheme(settings = controller.settings) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(
                    selectedDestination = selectedDestination,
                    onMenuClick = { drawerOpen = true },
                    onDestinationSelected = { selectedDestination = it },
                )

                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 17.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = selectedDestination.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = selectedDestination.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { selectedDestination = AppDestination.KIRIN_SEARCH },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Kirin Search",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { selectedDestination = AppDestination.DOWNLOADS },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = "Download Center",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Divider(color = MaterialTheme.colorScheme.outlineVariant)

                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(
                            horizontal = 26.dp,
                            vertical = 20.dp,
                        ),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().fillMaxHeight().widthIn(max = 1440.dp),
                        ) {
                            when (selectedDestination) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    controller = controller,
                                    downloads = downloadItems,
                                    onNavigate = { selectedDestination = it },
                                    onOpenPlaylist = { url ->
                                        playlistExtractorController.cancel()
                                        playlistExtractorController.setUrl(url)
                                        selectedDestination = AppDestination.PLAYLIST_EXTRACTOR
                                        playlistExtractorController.extract()
                                    },
                                )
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
                                        controller.updateUrlInput(url)
                                        selectedDestination = AppDestination.DASHBOARD
                                    },
                                )
                                AppDestination.BATCH_IMPORT -> BatchUrlImportScreen(controller.downloads)
                                AppDestination.VIDEO_INFO -> VideoInformationScreen(videoInformationController)
                                AppDestination.COMMENT_DOWNLOAD -> CommentDownloadScreen(commentDownloadController)
                                AppDestination.SUBTITLE_DOWNLOADER -> SubtitleDownloaderScreen(subtitleDownloaderController)
                                AppDestination.PLAYLIST_EXTRACTOR -> PlaylistExtractorScreen(playlistExtractorController)
                                AppDestination.THUMBNAILS -> ThumbnailScreen()
                                AppDestination.CONVERTER -> MediaConverterScreen(converterController)
                                AppDestination.MANGA_CONVERTER -> MangaConverterScreen(mangaConverterController)
                                AppDestination.COMMAND_TASKS -> CommandTasksScreen(commandTaskController, commandTemplateController)
                                AppDestination.COMMAND_TEMPLATES -> CommandTemplatesScreen(commandTemplateController)
                                AppDestination.GALLERY_DL -> GalleryDlTheme(galleryController.preferences) {
                                    GalleryDlScreen(galleryController)
                                }
                                AppDestination.MANAGED_PYTHON -> ManagedPythonSetupScreen()
                                AppDestination.TOOLS -> ToolsScreen()
                                AppDestination.SETTINGS -> SettingsHomeScreen { selectedDestination = it }
                                AppDestination.GENERAL_SETTINGS -> SettingsScreen(
                                    controller,
                                    DesktopSettingsSection.GENERAL,
                                )
                                AppDestination.DOWNLOAD_DIRECTORY -> SettingsScreen(
                                    controller,
                                    DesktopSettingsSection.DIRECTORY,
                                )
                                AppDestination.DOWNLOAD_FORMAT -> SettingsScreen(
                                    controller,
                                    DesktopSettingsSection.FORMAT,
                                )
                                AppDestination.NETWORK_SETTINGS -> SettingsScreen(
                                    controller,
                                    DesktopSettingsSection.NETWORK,
                                ) {
                                    selectedDestination = AppDestination.COOKIE_PROFILES
                                }
                                AppDestination.INTERACTION_SETTINGS -> InteractionSettingsScreen(controller)
                                AppDestination.APPEARANCE -> AppearanceScreen(
                                    controller = controller,
                                    galleryController = galleryController,
                                    onNavigateToLanguage = { selectedDestination = AppDestination.LANGUAGE },
                                    onNavigateToDarkTheme = { selectedDestination = AppDestination.DARK_THEME },
                                )
                                AppDestination.DARK_THEME -> DarkThemeScreen(controller)
                                AppDestination.LANGUAGE -> LanguageScreen(controller)
                                AppDestination.SECURITY -> SecurityScreen(securityController)
                                AppDestination.TROUBLESHOOTING -> TroubleshootingScreen(controller, securityController)
                                AppDestination.ABOUT -> AboutScreen()
                            }
                        }
                    }
                }
            }

            if (drawerOpen) {
                Box(
                    modifier = Modifier.fillMaxSize().zIndex(10f),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable { drawerOpen = false },
                    )
                    Surface(
                        modifier = Modifier.align(Alignment.CenterStart)
                            .width(360.dp)
                            .fillMaxHeight()
                            .shadow(18.dp)
                            .zIndex(1f),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        NavigationDrawerPanel(
                            selectedDestination = selectedDestination,
                            onDestinationSelected = {
                                selectedDestination = it
                                drawerOpen = false
                            },
                        )
                    }
                }
            }
        }
    }
}
