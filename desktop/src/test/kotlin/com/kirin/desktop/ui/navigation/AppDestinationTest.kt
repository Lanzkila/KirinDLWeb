package com.kirin.desktop.ui.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AppDestinationTest {
    @Test
    fun everyDestinationHasNonBlankMetadata() {
        assertFalse(AppDestination.entries.isEmpty())
        AppDestination.entries.forEach { destination ->
            assertFalse(destination.title.isBlank())
            assertFalse(destination.description.isBlank())
        }
    }

    @Test
    fun desktopNavigationContainsExpectedSections() {
        assertEquals(
            listOf(
                "Home", "Downloads", "History", "Kirin Search", "Global Feed", "Cookie Profiles", "Batch URL Import", "Video Information", "Comment Download", "Subtitle Downloader", "Playlist / Channel Extractor", "Thumbnails",
                "Media Converter", "Manga Converter", "Custom Commands", "Command Templates", "Gallery-DL", "Python Runtime", "More Tools", "Settings", "General", "Download directory", "Format", "Network", "Interface & interaction", "Appearance", "Dark theme", "Language & Locale", "Security", "Troubleshooting", "About",
            ),
            AppDestination.entries.map(AppDestination::title),
        )
    }
}
