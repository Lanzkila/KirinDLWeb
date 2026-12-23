package com.kirin.desktop.sources

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Global Feed source registry and lightweight browse cache.
 *
 * Search history lives in the same application directory but uses separate files. Deleting
 * Global Feed data never removes Kirin Search history or download history.
 */
class SavedSourcesStore(
    dataDirectory: Path = AppPaths.dataDirectory(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val root = dataDirectory.resolve("kirin-search")
    private val sourcesFile = root.resolve("saved-sources.json")
    private val lastOpenedFile = root.resolve("last-opened-source.txt")
    private val cacheDirectory = root.resolve("source-cache")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadSources(): List<SavedSource> = synchronized(lock) {
        readSources().sortedWith(
            compareByDescending<SavedSource> { it.pinned }
                .thenBy { it.order }
                .thenByDescending { it.createdAt },
        )
    }

    fun findDuplicate(url: String): SavedSource? {
        val comparable = normalizeComparableUrl(url)
        if (comparable.isBlank()) return null
        return synchronized(lock) {
            readSources().firstOrNull { normalizeComparableUrl(it.url) == comparable }
        }
    }

    fun addSource(
        url: String,
        kind: SavedSourceKind,
        customName: String = "",
        engine: SavedSourceEngine = SavedSourceEngine.AUTO,
    ): SavedSource = synchronized(lock) {
        val cleanUrl = url.trim()
        require(cleanUrl.isNotBlank()) { "Source URL cannot be empty." }
        val comparable = normalizeComparableUrl(cleanUrl)
        val current = readSources().toMutableList()
        current.firstOrNull { normalizeComparableUrl(it.url) == comparable }?.let { existing ->
            if (customName.isNotBlank() && customName.trim() != existing.customName) {
                val updated = existing.copy(customName = customName.trim())
                saveSources(current.map { if (it.id == existing.id) updated else it })
                return@synchronized updated
            }
            return@synchronized existing
        }
        require(current.size < MAX_SOURCES) { "Maximum of $MAX_SOURCES saved sources reached." }

        val nextOrder = (current.filter { !it.pinned }.maxOfOrNull(SavedSource::order) ?: -1) + 1
        val source = SavedSource(
            id = UUID.randomUUID().toString(),
            url = cleanUrl,
            kind = kind,
            engine = engine,
            customName = customName.trim().take(MAX_NAME_LENGTH),
            resolvedTitle = "",
            thumbnail = "",
            itemCount = 0,
            pinned = false,
            order = nextOrder,
            createdAt = clock(),
            lastFetchedAt = 0L,
        )
        saveSources(current + source)
        source
    }

    fun renameSource(id: String, name: String) = synchronized(lock) {
        val cleanName = name.trim().take(MAX_NAME_LENGTH)
        saveSources(readSources().map { source ->
            if (source.id == id) source.copy(customName = cleanName) else source
        })
    }

    fun togglePinned(id: String) = synchronized(lock) {
        val current = readSources()
        val target = current.firstOrNull { it.id == id } ?: return@synchronized
        val newPinned = !target.pinned
        val newOrder = (current.filter { it.pinned == newPinned && it.id != id }
            .maxOfOrNull(SavedSource::order) ?: -1) + 1
        saveSources(current.map { source ->
            if (source.id == id) source.copy(pinned = newPinned, order = newOrder) else source
        })
    }

    fun moveSource(id: String, direction: Int) = synchronized(lock) {
        if (direction == 0) return@synchronized
        val current = readSources()
        val target = current.firstOrNull { it.id == id } ?: return@synchronized
        val group = current.filter { it.pinned == target.pinned }
            .sortedWith(compareBy<SavedSource> { it.order }.thenByDescending { it.createdAt })
            .toMutableList()
        val index = group.indexOfFirst { it.id == id }
        if (index < 0) return@synchronized
        val nextIndex = (index + direction).coerceIn(0, group.lastIndex)
        if (nextIndex == index) return@synchronized
        val other = group[nextIndex]
        saveSources(current.map { source ->
            when (source.id) {
                target.id -> source.copy(order = other.order)
                other.id -> source.copy(order = target.order)
                else -> source
            }
        })
    }

    fun deleteSource(id: String) = synchronized(lock) {
        saveSources(readSources().filterNot { it.id == id })
        cachePath(id)?.let(Files::deleteIfExists)
        if (getLastOpenedSourceIdLocked() == id) Files.deleteIfExists(lastOpenedFile)
    }

    fun updateMetadata(
        id: String,
        title: String,
        thumbnail: String?,
        itemCount: Int,
        fetchedAt: Long,
    ) = synchronized(lock) {
        saveSources(readSources().map { source ->
            if (source.id != id) source else source.copy(
                resolvedTitle = title.takeIf(String::isNotBlank) ?: source.resolvedTitle,
                thumbnail = thumbnail?.takeIf(::isHttpUrl) ?: source.thumbnail,
                itemCount = itemCount.coerceAtLeast(0),
                lastFetchedAt = fetchedAt.coerceAtLeast(0L),
            )
        })
    }

    fun setLastOpenedSource(id: String) = synchronized(lock) {
        require(readSources().any { it.id == id }) { "Saved source no longer exists." }
        writeAtomically(lastOpenedFile, id)
    }

    fun getLastOpenedSourceId(): String? = synchronized(lock) {
        getLastOpenedSourceIdLocked()
    }

    fun loadLastOpenedSource(): SavedSource? {
        val id = getLastOpenedSourceId() ?: return null
        return loadSources().firstOrNull { it.id == id }
    }

    fun loadCache(sourceId: String): SavedSourceCache? = synchronized(lock) {
        val file = cachePath(sourceId) ?: return@synchronized null
        if (!Files.isRegularFile(file)) return@synchronized null
        val size = runCatching { Files.size(file) }.getOrDefault(0L)
        if (size !in 1..MAX_CACHE_BYTES.toLong()) return@synchronized null
        runCatching {
            json.decodeFromString<SavedSourceCache>(Files.readString(file))
        }.getOrNull()?.takeIf { it.sourceId == sourceId }
    }

    fun loadFreshCache(
        sourceId: String,
        now: Long = clock(),
    ): SavedSourceCache? {
        val cache = loadCache(sourceId) ?: return null
        val age = now - cache.fetchedAt
        return cache.takeIf { age in 0..CACHE_MAX_AGE_MS }
    }

    fun saveCache(cache: SavedSourceCache) = synchronized(lock) {
        require(cachePath(cache.sourceId) != null) { "Invalid source cache identifier." }
        require(cache.items.size <= MAX_CACHE_ITEMS) { "A cache may contain at most $MAX_CACHE_ITEMS items." }
        val normalized = cache.copy(
            title = cache.title.take(MAX_TITLE_LENGTH),
            creator = cache.creator.take(MAX_NAME_LENGTH),
            thumbnail = cache.thumbnail?.takeIf(::isHttpUrl),
            items = cache.items.map { item ->
                item.copy(
                    title = item.title.take(MAX_TITLE_LENGTH),
                    creator = item.creator.take(MAX_NAME_LENGTH),
                    url = item.url.take(MAX_URL_LENGTH),
                    thumbnail = item.thumbnail?.takeIf(::isHttpUrl),
                    extractor = item.extractor.take(MAX_NAME_LENGTH),
                )
            },
        )
        val encoded = json.encodeToString(normalized)
        if (encoded.toByteArray(Charsets.UTF_8).size > MAX_CACHE_BYTES) {
            throw IOException("Source preview exceeded the local cache size limit.")
        }
        Files.createDirectories(cacheDirectory)
        writeAtomically(cachePath(cache.sourceId)!!, encoded)
    }

    fun cleanupCache(now: Long = clock()) = synchronized(lock) {
        val validIds = readSources().mapTo(HashSet(), SavedSource::id)
        if (!Files.isDirectory(cacheDirectory)) return@synchronized
        Files.newDirectoryStream(cacheDirectory, "*.json").use { entries ->
            for (file in entries) {
                val id = file.fileName.toString().removeSuffix(".json")
                val cache = if (id in validIds) loadCache(id) else null
                val stale = cache == null || now - cache.fetchedAt > CACHE_RETENTION_MS ||
                    now - cache.fetchedAt < 0L
                if (stale) Files.deleteIfExists(file)
            }
        }
    }

    private fun readSources(): List<SavedSource> {
        if (!Files.isRegularFile(sourcesFile)) return emptyList()
        val size = runCatching { Files.size(sourcesFile) }.getOrDefault(0L)
        if (size !in 1..MAX_SOURCES_FILE_BYTES.toLong()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedSource>>(Files.readString(sourcesFile))
                .filter { source ->
                    source.id.isNotBlank() && source.url.isNotBlank() &&
                        runCatching { UUID.fromString(source.id) }.isSuccess &&
                        source.url.length <= MAX_URL_LENGTH
                }.take(MAX_SOURCES)
        }.getOrDefault(emptyList())
    }

    private fun saveSources(records: List<SavedSource>) {
        Files.createDirectories(root)
        writeAtomically(
            sourcesFile,
            json.encodeToString(records.take(MAX_SOURCES)),
        )
    }

    private fun getLastOpenedSourceIdLocked(): String? {
        if (!Files.isRegularFile(lastOpenedFile)) return null
        return runCatching { Files.readString(lastOpenedFile).trim() }
            .getOrNull()
            ?.takeIf { id -> runCatching { UUID.fromString(id) }.isSuccess }
    }

    private fun cachePath(sourceId: String): Path? {
        if (runCatching { UUID.fromString(sourceId) }.isFailure) return null
        return cacheDirectory.resolve(sourceId + ".json")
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

    private fun normalizeComparableUrl(value: String): String =
        value.trim().removeSuffix("/").lowercase()

    private fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() in setOf("http", "https") &&
            !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
    }

    private companion object {
        const val CACHE_MAX_AGE_MS = 30L * 60L * 1000L
        const val CACHE_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L
        const val MAX_SOURCES = 500
        const val MAX_CACHE_ITEMS = 50
        const val MAX_CACHE_BYTES = 8 * 1024 * 1024
        const val MAX_SOURCES_FILE_BYTES = 2 * 1024 * 1024
        const val MAX_URL_LENGTH = 2_048
        const val MAX_NAME_LENGTH = 300
        const val MAX_TITLE_LENGTH = 1_000
    }
}
