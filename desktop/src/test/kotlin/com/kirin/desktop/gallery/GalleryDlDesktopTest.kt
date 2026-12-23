package com.kirin.desktop.gallery

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GalleryDlDesktopTest {
    @Test
    fun validatesHttpUrlsAndExtractorPrefixedUrls() {
        assertEquals(
            "https://example.com/gallery/42",
            GalleryDlRunner.validateGalleryUrl("https://example.com/gallery/42"),
        )
        assertEquals(
            "pixiv:https://www.pixiv.net/en/artworks/42",
            GalleryDlRunner.validateGalleryUrl("pixiv:https://www.pixiv.net/en/artworks/42"),
        )
    }

    @Test
    fun rejectsInvalidAndLocalFileUrls() {
        assertFailsWith<IllegalArgumentException> {
            GalleryDlRunner.validateGalleryUrl("file:///C:/private/photos")
        }
        assertFailsWith<IllegalArgumentException> {
            GalleryDlRunner.validateGalleryUrl("javascript:alert(1)")
        }
        assertFailsWith<IllegalArgumentException> {
            GalleryDlRunner.validateGalleryUrl("https://")
        }
    }

    @Test
    fun configStoreValidatesJsonAndKeepsDefaultSections() {
        val directory = Files.createTempDirectory("kirindl-gallery-config")
        try {
            val store = GalleryDlConfigStore(directory)
            val snapshot = store.snapshot()
            assertTrue(snapshot.configValid)
            assertTrue(snapshot.configText.contains("\"extractor\""))
            assertTrue(snapshot.configText.contains("\"downloader\""))
            assertTrue(snapshot.configText.contains("\"output\""))
            assertTrue(snapshot.configText.contains("\"postprocessor\""))
            assertFalse(store.validateConfig("{ invalid }").isSuccess)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun configStoreAtomicallySavesAndResetsConfiguration() {
        val directory = Files.createTempDirectory("kirindl-gallery-config-save")
        try {
            val store = GalleryDlConfigStore(directory)
            val custom = """{"extractor":{"base-directory":"C:/Pictures"},"downloader":{},"output":{},"postprocessor":{}}"""
            store.saveConfig(custom)
            assertTrue(store.snapshot().configText.contains("C:/Pictures"))
            store.resetConfig()
            assertFalse(store.snapshot().configText.contains("C:/Pictures"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun preferencesPersistOutputAndExportFilter() {
        val directory = Files.createTempDirectory("kirindl-gallery-preferences")
        try {
            val file = directory.resolve("preferences.json")
            val preferences = GalleryDlPreferences(file)
            val updated = GalleryDlPreferencesData(
                pythonExecutable = "C:/Python/python.exe",
                outputDirectory = "C:/Downloads/GalleryDL",
                exportFilter = GalleryExportFilter.VIDEOS.id,
                expertConfigEnabled = true,
                confirmBeforeDownload = false,
            )
            preferences.save(updated)
            assertEquals(updated, GalleryDlPreferences(file).load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun historyStorePersistsAndSortsNewestFirst() {
        val directory = Files.createTempDirectory("kirindl-gallery-history")
        try {
            val store = GalleryDlHistoryStore(directory.resolve("history.json"))
            val old = GalleryDlHistoryRecord(
                id = "old",
                url = "https://example.com/old",
                extractorLabel = "Example",
                destinationDirectory = "C:/Downloads/old",
                savedFiles = listOf("old.jpg"),
                completedAt = 10L,
                success = true,
            )
            val recent = old.copy(id = "recent", completedAt = 20L)
            store.save(listOf(old, recent))
            assertEquals(listOf("recent", "old"), store.load().map { it.id })
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
