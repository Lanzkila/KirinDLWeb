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

    @Test
    fun everySiteSpecificSourceProfileAndEngineSurvivesStoreReload() {
        val directory = Files.createTempDirectory("kirin-source-profiles")
        val store = SavedSourcesStore(directory, clock = { 50_000L })
        val kinds = SavedSourceKind.values()
        val engines = SavedSourceEngine.values()

        val added = kinds.mapIndexed { index, kind ->
            store.addSource(
                url = "https://profiles.example/collection/$index",
                kind = kind,
                customName = if (index == 0) "" else "Profile $index",
                engine = engines[index % engines.size],
            ).also { source ->
                store.updateMetadata(
                    id = source.id,
                    title = "Resolved title $index",
                    thumbnail = "https://cdn.example/$index.jpg",
                    itemCount = index + 1,
                    fetchedAt = 60_000L + index,
                )
            }
        }
        store.togglePinned(added.first().id)

        val reloaded = SavedSourcesStore(directory, clock = { 70_000L }).loadSources()
            .associateBy(SavedSource::id)
        assertEquals(kinds.size, reloaded.size)

        added.forEachIndexed { index, original ->
            val actual = requireNotNull(reloaded[original.id])
            assertEquals(original.kind, actual.kind)
            assertEquals(original.engine, actual.engine)
            assertEquals("Resolved title $index", actual.resolvedTitle)
            assertEquals("https://cdn.example/$index.jpg", actual.thumbnail)
            assertEquals(index + 1, actual.itemCount)
            assertEquals(60_000L + index, actual.lastFetchedAt)
            assertEquals(index == 0, actual.pinned)
            assertEquals(
                if (index == 0) "Resolved title 0" else "Profile $index",
                actual.displayTitle,
            )
        }
    }

    @Test
    fun sourceRegistryReadsOlderRecordsWithDefaultProfileFields() {
        val directory = Files.createTempDirectory("kirin-source-legacy")
        val root = directory.resolve("kirin-search")
        Files.createDirectories(root)
        val id = "49f9a1d5-75ec-4074-9d6d-1b49a18ab25d"
        Files.writeString(
            root.resolve("saved-sources.json"),
            """
                [{
                  "id":"$id",
                  "url":"https://example.org/collection",
                  "kind":"GENERIC_COLLECTION",
                  "createdAt":1234
                }]
            """.trimIndent(),
        )

        val source = SavedSourcesStore(directory).loadSources().single()
        assertEquals(SavedSourceEngine.AUTO, source.engine)
        assertEquals("", source.customName)
        assertEquals("", source.resolvedTitle)
        assertEquals("", source.thumbnail)
        assertEquals(0, source.itemCount)
        assertFalse(source.pinned)
        assertEquals(0L, source.lastFetchedAt)
        assertEquals(SavedSourceKind.GENERIC_COLLECTION.label, source.displayTitle)
    }
}
