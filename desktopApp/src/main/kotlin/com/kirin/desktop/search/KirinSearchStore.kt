package com.kirin.desktop.search

import com.kirin.desktop.data.AppPaths
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persistent Kirin Search history and UI state.
 *
 * Search history is kept separate from download history so clearing search history can never
 * remove or mutate queued/completed downloads.
 */
class KirinSearchStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val searchDirectory = dataDirectory.resolve("kirin-search")
    private val searchesFile = searchDirectory.resolve("searches.json")
    private val uiStateFile = searchDirectory.resolve("search-ui.json")

    fun loadSearches(): List<SearchRecord> = synchronized(lock) {
        readSearches()
    }

    fun loadUiState(): SearchUiState = synchronized(lock) {
        if (!Files.isRegularFile(uiStateFile)) return@synchronized SearchUiState()
        runCatching {
            json.decodeFromString<SearchUiState>(Files.readString(uiStateFile))
        }.getOrDefault(SearchUiState())
    }

    fun saveUiState(state: SearchUiState) = synchronized(lock) {
        val safeState = state.copy(query = state.query.take(MAX_QUERY_LENGTH))
        writeAtomically(uiStateFile, json.encodeToString(safeState))
    }

    fun addSearch(query: String, source: SearchSource, now: Long = System.currentTimeMillis()) =
        synchronized(lock) {
            val clean = query.trim().take(MAX_QUERY_LENGTH)
            if (clean.isBlank()) return@synchronized

            val current = readSearches().toMutableList()
            val existingIndex = current.indexOfFirst {
                it.source == source && it.query.equals(clean, ignoreCase = true)
            }
            val favorite = current.getOrNull(existingIndex)?.favorite ?: false
            if (existingIndex >= 0) current.removeAt(existingIndex)

            current.add(
                0,
                SearchRecord(
                    id = UUID.randomUUID().toString(),
                    query = clean,
                    source = source,
                    favorite = favorite,
                    updatedAt = now,
                ),
            )
            saveSearches(trimSearches(current))
        }

    fun toggleFavorite(id: String, now: Long = System.currentTimeMillis()) = synchronized(lock) {
        val updated = readSearches().map { record ->
            if (record.id == id) {
                record.copy(favorite = !record.favorite, updatedAt = now)
            } else {
                record
            }
        }
        saveSearches(trimSearches(updated))
    }

    fun deleteSearch(id: String) = synchronized(lock) {
        saveSearches(readSearches().filterNot { it.id == id })
    }

    /** Clears ordinary recent searches and intentionally retains all favourites. */
    fun clearRecentSearches() = synchronized(lock) {
        saveSearches(readSearches().filter(SearchRecord::favorite))
    }

    private fun readSearches(): List<SearchRecord> {
        if (!Files.isRegularFile(searchesFile)) return emptyList()
        val records = runCatching {
            json.decodeFromString<List<SearchRecord>>(Files.readString(searchesFile))
        }.getOrElse { return emptyList() }

        return trimSearches(records).sortedWith(
            compareByDescending<SearchRecord> { it.favorite }
                .thenByDescending { it.updatedAt },
        )
    }

    private fun saveSearches(records: List<SearchRecord>) {
        writeAtomically(searchesFile, json.encodeToString(records))
    }

    private fun trimSearches(records: List<SearchRecord>): List<SearchRecord> {
        val favorites = records
            .filter(SearchRecord::favorite)
            .distinctBy(SearchRecord::id)
        val recent = records
            .filterNot(SearchRecord::favorite)
            .distinctBy { "${it.source.name}:${it.query.lowercase()}" }
            .take(MAX_RECENT_SEARCHES)
        return favorites + recent
    }

    private fun writeAtomically(target: Path, content: String) {
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, target.fileName.toString(), ".tmp")
        try {
            Files.writeString(temporary, content)
            try {
                Files.move(
                    temporary,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private companion object {
        const val MAX_RECENT_SEARCHES = 30
        const val MAX_QUERY_LENGTH = 300
    }
}
