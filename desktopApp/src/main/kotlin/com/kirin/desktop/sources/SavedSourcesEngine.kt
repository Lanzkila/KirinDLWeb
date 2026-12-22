package com.kirin.desktop.sources

import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.engine.YtDlpEngine
import com.kirin.desktop.gallery.GalleryDlRunner
import com.kirin.desktop.search.KirinSearchEngine
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class SavedSourcesEngine(
    private val store: SavedSourcesStore = SavedSourcesStore(),
    private val ytDlp: YtDlpEngine = YtDlpEngine(DesktopStore()),
    private val galleryRunner: GalleryDlRunner = GalleryDlRunner(),
    private val clock: Clock = Clock.systemUTC(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun browse(
        source: SavedSource,
        forceRefresh: Boolean = false,
        limit: Int = DEFAULT_LIMIT,
    ): SavedSourceBrowseResult {
        require(limit in 10..50) { "Preview limit must be between 10 and 50." }
        if (!forceRefresh) {
            store.loadFreshCache(source.id)?.let { cached ->
                return cached.toBrowseResult(fromCache = true, cacheStale = false)
            }
        }

        val networkResult = try {
            executeBrowse(source, limit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val stale = store.loadCache(source.id)
            if (stale != null && stale.items.isNotEmpty() &&
                clock.millis() - stale.fetchedAt in 0..CACHE_RETENTION_MS
            ) {
                return stale.toBrowseResult(fromCache = true, cacheStale = true)
            }
            throw error
        }

        val cache = SavedSourceCache(
            sourceId = source.id,
            engine = networkResult.engineUsed,
            title = networkResult.title,
            thumbnail = networkResult.thumbnail,
            creator = networkResult.creator,
            fetchedAt = networkResult.fetchedAt,
            items = networkResult.items.take(MAX_CACHE_ITEMS),
        )
        store.saveCache(cache)
        store.updateMetadata(
            id = source.id,
            title = networkResult.title,
            thumbnail = networkResult.thumbnail,
            itemCount = networkResult.items.size,
            fetchedAt = networkResult.fetchedAt,
        )
        return networkResult
    }

    private suspend fun executeBrowse(
        source: SavedSource,
        limit: Int,
    ): SavedSourceBrowseResult {
        if (SavedSourcesEngine.isHentaiMangaCollectionKind(source.kind)) return browseGallery(source, limit)
        return when (source.engine) {
            SavedSourceEngine.YT_DLP -> browseYtDlp(source, limit)
            SavedSourceEngine.GALLERY_DL -> browseGallery(source, limit)
            SavedSourceEngine.AUTO -> {
                val ytResult = try {
                    browseYtDlp(source, limit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    null
                }
                if (ytResult != null && ytResult.items.isNotEmpty()) {
                    ytResult
                } else {
                    try {
                        browseGallery(source, limit)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (galleryError: Exception) {
                        if (ytResult != null) ytResult else throw galleryError
                    }
                }
            }
        }
    }

    private suspend fun browseYtDlp(source: SavedSource, limit: Int): SavedSourceBrowseResult =
        withContext(Dispatchers.IO) {
            val raw = ytDlp.fetchCollectionJson(source.url, limit)
            parseYtDlpCollection(raw, source, limit, clock.millis())
        }

    private suspend fun browseGallery(source: SavedSource, limit: Int): SavedSourceBrowseResult =
        withContext(Dispatchers.IO) {
            val info = galleryRunner.inspectUrl(source.url)
            if (!info.supported) {
                throw IllegalArgumentException(
                    info.preflightError.ifBlank { "gallery-dl does not support this source." },
                )
            }
            val items = info.previewItems.take(limit).mapNotNull { item ->
                if (!isHttpUrl(item.url)) return@mapNotNull null
                SavedSourceItem(
                    id = item.id.ifBlank { item.url },
                    title = item.title.ifBlank { item.url },
                    url = item.url,
                    thumbnail = item.thumbnailUrl.takeIf(::isHttpUrl),
                    creator = item.creator.ifBlank { info.author },
                    durationSeconds = null,
                    extractor = info.label.ifBlank { "gallery-dl" },
                )
            }
            SavedSourceBrowseResult(
                sourceId = source.id,
                engineUsed = SavedSourceEngine.GALLERY_DL,
                title = info.title.ifBlank { source.displayTitle },
                thumbnail = info.thumbnailUrl.takeIf(::isHttpUrl) ?: source.thumbnail.takeIf(::isHttpUrl),
                creator = info.author,
                fetchedAt = clock.millis(),
                fromCache = false,
                items = items,
            )
        }

    fun classifySourceUrl(value: String): SavedSourceKind? {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
        if (uri.userInfo != null) return null
        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        val path = uri.path.orEmpty()
        val lowerPath = path.lowercase(Locale.ROOT)
        if (KirinSearchEngine.looksLikeDirectVideoUrl(value)) return null

        classifyHentaiMangaCollection(uri, host, lowerPath)?.let { return it }

        return when {
            host == "music.youtube.com" -> when {
                lowerPath == "/playlist" && !queryParameter(uri, "list").isNullOrBlank() ->
                    SavedSourceKind.YOUTUBE_MUSIC_COLLECTION
                lowerPath.startsWith("/browse/") -> SavedSourceKind.YOUTUBE_MUSIC_COLLECTION
                else -> null
            }
            host == "youtube.com" || host.endsWith(".youtube.com") -> when {
                lowerPath == "/playlist" && !queryParameter(uri, "list").isNullOrBlank() ->
                    SavedSourceKind.YOUTUBE_PLAYLIST
                lowerPath.startsWith("/channel/") ||
                    lowerPath.startsWith("/@") ||
                    lowerPath.startsWith("/c/") ||
                    lowerPath.startsWith("/user/") -> SavedSourceKind.YOUTUBE_CHANNEL
                else -> null
            }
            host == "space.bilibili.com" -> {
                val first = path.trim('/').substringBefore('/').trim()
                when {
                    first.toLongOrNull() == null -> null
                    lowerPath.contains("/lists/") || lowerPath.contains("/favlist") ->
                        SavedSourceKind.BILIBILI_COLLECTION
                    else -> SavedSourceKind.BILIBILI_SPACE
                }
            }
            host == "bilibili.com" || host.endsWith(".bilibili.com") -> when {
                lowerPath.startsWith("/medialist/") ||
                    lowerPath.startsWith("/list/") ||
                    lowerPath.startsWith("/favlist") -> SavedSourceKind.BILIBILI_COLLECTION
                else -> null
            }
            else -> SavedSourceKind.GENERIC_COLLECTION
        }
    }

    fun validationMessage(value: String): String {
        val raw = value.trim()
        if (raw.isBlank()) return "Paste a feed, channel, playlist, collection or gallery URL."
        if (KirinSearchEngine.looksLikeDirectVideoUrl(raw)) {
            return "Direct video URLs belong in Kirin Search or Home, not Global Feed."
        }
        return "Use a valid HTTP(S) collection or gallery URL supported by yt-dlp or gallery-dl."
    }

    private fun classifyHentaiMangaCollection(
        uri: URI,
        host: String,
        lowerPath: String,
    ): SavedSourceKind? {
        if (!looksLikeHentaiMangaHost(host)) return null
        fun kindForField(field: String): SavedSourceKind? = when (field.trim().lowercase(Locale.ROOT)) {
            "artist", "artists", "author", "authors", "creator", "creators" -> SavedSourceKind.HENTAI_MANGA_ARTIST
            "publisher", "publishers" -> SavedSourceKind.HENTAI_MANGA_PUBLISHER
            "group", "groups", "circle", "circles" -> SavedSourceKind.HENTAI_MANGA_GROUP
            "magazine", "magazines" -> SavedSourceKind.HENTAI_MANGA_MAGAZINE
            "series", "parody", "parodies" -> SavedSourceKind.HENTAI_MANGA_SERIES
            "character", "characters" -> SavedSourceKind.HENTAI_MANGA_CHARACTER
            "tag", "tags" -> SavedSourceKind.HENTAI_MANGA_TAG
            "language", "languages", "lang" -> SavedSourceKind.HENTAI_MANGA_LANGUAGE
            "category", "categories", "genre", "genres" -> SavedSourceKind.HENTAI_MANGA_CATEGORY
            else -> null
        }

        val query = queryParameter(uri, "q").orEmpty()
        if (query.isNotBlank()) {
            kindForField(query.substringBefore(':', "").trim())?.let { return it }
        }
        return lowerPath.trim('/').split('/').asSequence()
            .filter(String::isNotBlank)
            .mapNotNull(::kindForField)
            .firstOrNull()
    }

    private fun looksLikeHentaiMangaHost(host: String): Boolean {
        val knownHosts = setOf(
            "hentainexus.com", "nhentai.net", "imhentai.xxx", "hentaifox.com",
            "hentaiera.com", "hentairox.com", "hentaienvy.com", "hentaizap.com",
            "hentaihand.com", "hentai2read.com", "hentaihere.com", "simply-hentai.com",
            "hitomi.la", "e-hentai.org", "exhentai.org",
        )
        return host in knownHosts || knownHosts.any { host.endsWith(".$it") } ||
            "hentai" in host || "doujin" in host
    }

    internal fun parseForTest(payload: String, source: SavedSource): SavedSourceBrowseResult =
        parseYtDlpCollection(payload, source, DEFAULT_LIMIT, 0L)

    private fun parseYtDlpCollection(
        payload: String,
        source: SavedSource,
        limit: Int,
        fetchedAt: Long,
    ): SavedSourceBrowseResult {
        val root = json.parseToJsonElement(payload).jsonObject
        val entries = root["entries"] as? JsonArray ?: JsonArray(listOf(root))
        val items = entries.mapNotNull { element ->
            val entry = element as? JsonObject ?: return@mapNotNull null
            parseEntry(entry, source.kind)
        }.distinctBy(SavedSourceItem::url).take(limit)
        val title = sequenceOf(
            root.stringValue("title"),
            root.stringValue("playlist_title"),
            root.stringValue("channel"),
            root.stringValue("uploader"),
        ).firstOrNull(String::isNotBlank) ?: source.displayTitle
        val creator = sequenceOf(
            root.stringValue("channel"),
            root.stringValue("uploader"),
            root.stringValue("artist"),
        ).firstOrNull(String::isNotBlank).orEmpty()

        return SavedSourceBrowseResult(
            sourceId = source.id,
            engineUsed = SavedSourceEngine.YT_DLP,
            title = title,
            thumbnail = extractThumbnail(root) ?: source.thumbnail.takeIf(::isHttpUrl),
            creator = creator,
            fetchedAt = fetchedAt,
            fromCache = false,
            items = items,
        )
    }

    private fun parseEntry(entry: JsonObject, kind: SavedSourceKind): SavedSourceItem? {
        val id = entry.stringValue("id")
        val title = entry.stringValue("title").ifBlank { entry.stringValue("fulltitle") }
        val rawUrl = entry.stringValue("webpage_url")
            .ifBlank { entry.stringValue("original_url") }
            .ifBlank { entry.stringValue("url") }
        val url = normalizeMediaUrl(rawUrl, id, kind) ?: return null
        val creator = sequenceOf(
            entry.stringValue("artist"),
            entry.stringValue("channel"),
            entry.stringValue("uploader"),
            entry.stringValue("uploader_id"),
        ).firstOrNull(String::isNotBlank).orEmpty()
        val duration = entry["duration"]?.jsonPrimitive?.doubleOrNull
            ?.takeIf { it.isFinite() && it >= 0.0 && it <= Int.MAX_VALUE.toDouble() }?.toInt()
        val extractor = entry.stringValue("extractor_key").ifBlank { entry.stringValue("extractor") }
        val thumbnail = extractThumbnail(entry) ?: youtubeThumbnailFallback(id, kind)
        return SavedSourceItem(
            id = id.ifBlank { url },
            title = title.ifBlank { url },
            url = url,
            thumbnail = thumbnail,
            creator = creator,
            durationSeconds = duration,
            extractor = extractor,
        )
    }

    private fun normalizeMediaUrl(rawUrl: String, id: String, kind: SavedSourceKind): String? {
        if (isHttpUrl(rawUrl)) {
            if (KirinSearchEngine.looksLikeDirectVideoUrl(rawUrl)) return rawUrl
            return when (kind) {
                SavedSourceKind.YOUTUBE_CHANNEL,
                SavedSourceKind.YOUTUBE_PLAYLIST,
                SavedSourceKind.YOUTUBE_MUSIC_COLLECTION ->
                    id.takeIf { it.isNotBlank() && !it.startsWith("UC") && VIDEO_ID.matches(it) }
                        ?.let { "https://www.youtube.com/watch?v=$it" }
                SavedSourceKind.BILIBILI_SPACE,
                SavedSourceKind.BILIBILI_COLLECTION ->
                    normalizeBilibiliId(id)
                else -> rawUrl
            }
        }
        return when (kind) {
            SavedSourceKind.YOUTUBE_CHANNEL,
            SavedSourceKind.YOUTUBE_PLAYLIST,
            SavedSourceKind.YOUTUBE_MUSIC_COLLECTION ->
                id.takeIf { it.isNotBlank() && !it.startsWith("UC") && VIDEO_ID.matches(it) }
                    ?.let { "https://www.youtube.com/watch?v=$it" }
            SavedSourceKind.BILIBILI_SPACE,
            SavedSourceKind.BILIBILI_COLLECTION -> normalizeBilibiliId(rawUrl.ifBlank { id })
            else -> null
        }
    }

    private fun normalizeBilibiliId(value: String): String? {
        val candidate = value.trim()
        return when {
            candidate.matches(Regex("BV[0-9A-Za-z]{10}")) -> "https://www.bilibili.com/video/$candidate"
            candidate.matches(Regex("(?i)av[0-9]+")) -> "https://www.bilibili.com/video/$candidate"
            else -> null
        }
    }

    private fun extractThumbnail(root: JsonObject): String? {
        root.stringValue("thumbnail").takeIf(::isHttpUrl)?.let { return it }
        val thumbnails = root["thumbnails"] as? JsonArray ?: return null
        for (entry in thumbnails.reversed()) {
            val url = (entry as? JsonObject)?.stringValue("url")
            if (url != null && isHttpUrl(url)) return url
        }
        return null
    }

    private fun youtubeThumbnailFallback(id: String, kind: SavedSourceKind): String? =
        if (id.isNotBlank() && kind in setOf(
                SavedSourceKind.YOUTUBE_CHANNEL,
                SavedSourceKind.YOUTUBE_PLAYLIST,
                SavedSourceKind.YOUTUBE_MUSIC_COLLECTION,
            )
        ) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null

    private fun SavedSourceCache.toBrowseResult(
        fromCache: Boolean,
        cacheStale: Boolean,
    ) = SavedSourceBrowseResult(
        sourceId = sourceId,
        engineUsed = engine,
        title = title,
        thumbnail = thumbnail,
        creator = creator,
        fetchedAt = fetchedAt,
        fromCache = fromCache,
        cacheStale = cacheStale,
        items = items,
    )

    private fun queryParameter(uri: URI, name: String): String? =
        uri.rawQuery?.split('&')?.firstNotNullOfOrNull { part ->
            val key = URLDecoder.decode(part.substringBefore('='), StandardCharsets.UTF_8)
            if (key == name) {
                URLDecoder.decode(part.substringAfter('=', ""), StandardCharsets.UTF_8)
            } else null
        }

    private fun JsonObject.stringValue(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
            !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
    }

    companion object {
        internal fun isHentaiMangaCollectionKind(kind: SavedSourceKind): Boolean =
            kind in setOf(
                SavedSourceKind.HENTAI_MANGA_ARTIST,
                SavedSourceKind.HENTAI_MANGA_PUBLISHER,
                SavedSourceKind.HENTAI_MANGA_GROUP,
                SavedSourceKind.HENTAI_MANGA_MAGAZINE,
                SavedSourceKind.HENTAI_MANGA_SERIES,
                SavedSourceKind.HENTAI_MANGA_CHARACTER,
                SavedSourceKind.HENTAI_MANGA_TAG,
                SavedSourceKind.HENTAI_MANGA_LANGUAGE,
                SavedSourceKind.HENTAI_MANGA_CATEGORY,
            )

        const val DEFAULT_LIMIT = 40
        const val MAX_CACHE_ITEMS = 50
        const val CACHE_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L
        val VIDEO_ID = Regex("^[A-Za-z0-9_-]{6,}$")
    }
}
