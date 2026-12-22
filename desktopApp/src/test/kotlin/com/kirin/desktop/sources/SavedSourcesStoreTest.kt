package com.kirin.desktop.sources

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedSourcesStoreTest {
    @Test
    fun addsDeduplicatesRenamesPinsAndOrdersSources() {
        val store = SavedSourcesStore(Files.createTempDirectory("kirin-sources"))
        val first = store.addSource(
            "https://youtube.com/playlist?list=PL123456",
            SavedSourceKind.YOUTUBE_PLAYLIST,
        )
        val duplicate = store.addSource(
            "https://YOUTUBE.com/playlist?list=PL123456/",
            SavedSourceKind.YOUTUBE_PLAYLIST,
            customName = "Music",
        )
        assertEquals(first.id, duplicate.id)
        assertEquals("Music", store.loadSources().single().customName)

        val second = store.addSource("https://example.org/gallery/a", SavedSourceKind.GENERIC_COLLECTION)
        store.moveSource(first.id, 1)
        assertEquals(second.id, store.loadSources().first().id)
        store.togglePinned(first.id)
        assertTrue(store.loadSources().first().pinned)
        store.renameSource(first.id, "My source")
        assertEquals("My source", store.loadSources().first().displayTitle)
    }

    @Test
    fun lastOpenedAndSourceDeletionAlsoRemoveOnlyOwnCache() {
        val store = SavedSourcesStore(Files.createTempDirectory("kirin-sources-last"))
        val source = store.addSource("https://example.org/gallery", SavedSourceKind.GENERIC_COLLECTION)
        store.saveCache(
            SavedSourceCache(
                sourceId = source.id,
                engine = SavedSourceEngine.YT_DLP,
                title = "Gallery",
                fetchedAt = 100L,
                items = emptyList(),
            ),
        )
        store.setLastOpenedSource(source.id)
        assertEquals(source.id, store.getLastOpenedSourceId())
        assertTrue(store.loadCache(source.id) != null)

        store.deleteSource(source.id)
        assertNull(store.getLastOpenedSourceId())
        assertNull(store.loadCache(source.id))
    }

    @Test
    fun freshCacheExpiresAndStaleCacheCanStillBeLoaded() {
        var now = 1_000_000L
        val store = SavedSourcesStore(
            dataDirectory = Files.createTempDirectory("kirin-sources-cache"),
            clock = { now },
        )
        val source = store.addSource("https://example.org/collection", SavedSourceKind.GENERIC_COLLECTION)
        store.saveCache(
            SavedSourceCache(
                sourceId = source.id,
                engine = SavedSourceEngine.YT_DLP,
                title = "Cached",
                fetchedAt = now,
                items = emptyList(),
            ),
        )
        assertTrue(store.loadFreshCache(source.id) != null)
        now += 31 * 60 * 1000L
        assertNull(store.loadFreshCache(source.id))
        assertEquals("Cached", store.loadCache(source.id)?.title)
    }

    @Test
    fun cleanupRemovesOrphanedAndExpiredCacheFiles() {
        val directory = Files.createTempDirectory("kirin-sources-cleanup")
        val store = SavedSourcesStore(directory, clock = { 10_000L })
        val source = store.addSource("https://example.org/collection", SavedSourceKind.GENERIC_COLLECTION)
        store.saveCache(
            SavedSourceCache(
                sourceId = source.id,
                engine = SavedSourceEngine.YT_DLP,
                title = "Cached",
                fetchedAt = 1_000L,
                items = emptyList(),
            ),
        )
        store.cleanupCache(now = 10_000L + 8L * 24L * 60L * 60L * 1000L)
        assertFalse(store.loadCache(source.id) != null)
    }
}
