package com.kirin.desktop.search

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KirinSearchStoreTest {
    @Test
    fun historyMovesDuplicatesToTopAndPreservesFavouriteState() {
        val store = KirinSearchStore(Files.createTempDirectory("kirin-search-history"))
        store.addSearch("  example song  ", SearchSource.YOUTUBE, now = 100L)
        val first = store.loadSearches().single()
        store.toggleFavorite(first.id, now = 110L)
        store.addSearch("EXAMPLE SONG", SearchSource.YOUTUBE, now = 120L)

        val records = store.loadSearches()
        assertEquals(1, records.size)
        assertEquals("EXAMPLE SONG", records.single().query)
        assertTrue(records.single().favorite)
        assertEquals(120L, records.single().updatedAt)
    }

    @Test
    fun recentHistoryIsBoundedButFavouritesAreRetained() {
        val store = KirinSearchStore(Files.createTempDirectory("kirin-search-limit"))
        repeat(35) { index ->
            store.addSearch("query " + index, SearchSource.YOUTUBE, now = index.toLong())
        }
        val favourite = store.loadSearches().first()
        store.toggleFavorite(favourite.id, now = 100L)

        assertEquals(30, store.loadSearches().size)
        store.clearRecentSearches()
        assertEquals(listOf(favourite.id), store.loadSearches().map { it.id })
    }

    @Test
    fun sourceIsPartOfDuplicateIdentityAndUiStatePersists() {
        val store = KirinSearchStore(Files.createTempDirectory("kirin-search-state"))
        store.addSearch("same phrase", SearchSource.YOUTUBE, now = 1L)
        store.addSearch("same phrase", SearchSource.BILIBILI, now = 2L)
        val state = SearchUiState(
            query = "restore this query",
            source = SearchSource.BILIBILI,
            contentFilter = SearchFilter.ORIGINAL_AUDIO,
            sort = SearchSort.VIEWS,
        )
        store.saveUiState(state)

        assertEquals(2, store.loadSearches().size)
        assertEquals(state, store.loadUiState())
    }

    @Test
    fun corruptedStateFilesFallBackWithoutCrashing() {
        val directory = Files.createTempDirectory("kirin-search-corrupt")
        val store = KirinSearchStore(directory)
        store.saveUiState(SearchUiState(query = "valid"))
        val stateFile = directory.resolve("kirin-search").resolve("search-ui.json")
        Files.writeString(stateFile, "{ broken json")

        assertEquals(SearchUiState(), store.loadUiState())
        assertFalse(store.loadSearches().isNotEmpty())
    }
}
