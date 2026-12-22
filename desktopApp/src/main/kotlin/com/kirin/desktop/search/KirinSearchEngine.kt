package com.kirin.desktop.search

import com.kirin.desktop.engine.YtDlpEngine
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.coroutineContext

/**
 * Discovery-only search adapter. Search results are never downloaded by this class; queueing
 * remains owned by the desktop DownloadManager.
 */
class KirinSearchEngine(
    private val ytDlp: YtDlpEngine,
    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class CacheEntry(val createdAt: Long, val items: List<SearchResult>)

    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true)
    private var cachedExecutable: String? = null
    private var executableCheckedAt = 0L

    suspend fun search(
        query: String,
        source: SearchSource,
        youtubeContent: YoutubeContent = YoutubeContent.ALL,
        limit: Int = DEFAULT_LIMIT,
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        require(clean.isNotBlank()) { "Enter a search query." }
        require(clean.length <= MAX_QUERY_LENGTH) {
            "Search query is too long (maximum " + MAX_QUERY_LENGTH + " characters)."
        }

        val boundedLimit = limit.coerceIn(8, 30)
        val cacheKey = listOf(
            source.name,
            youtubeContent.name,
            clean.lowercase(),
            boundedLimit.toString(),
        ).joinToString(":")
        getCached(cacheKey)?.let { return@withContext it }

        val items = when (source) {
            SearchSource.YOUTUBE -> searchYouTube(clean, youtubeContent, boundedLimit)
            SearchSource.BILIBILI -> {
                try {
                    searchBilibiliRich(clean, boundedLimit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    coroutineContext.ensureActive()
                    executeDiscovery(
                        target = "bilisearch" + boundedLimit + ":" + clean,
                        source = SearchSource.BILIBILI,
                        limit = boundedLimit,
                    )
                }
            }
        }.distinctBy(SearchResult::url).take(boundedLimit)

        putCached(cacheKey, items)
        items
    }

    private suspend fun searchYouTube(
        query: String,
        content: YoutubeContent,
        limit: Int,
    ): List<SearchResult> {
        val poolLimit = when (content) {
            YoutubeContent.ALL -> limit
            YoutubeContent.VIDEO -> (limit * 2).coerceAtMost(30)
            YoutubeContent.ORIGINAL_AUDIO -> (limit + 12).coerceAtMost(30)
        }
        val primary = executeDiscovery(
            target = "ytsearch" + poolLimit + ":" + query,
            source = SearchSource.YOUTUBE,
            limit = poolLimit,
        )

        return when (content) {
            YoutubeContent.ALL -> primary.take(limit)
            YoutubeContent.VIDEO -> primary.filterNot(::isMusicResult).take(limit)
            YoutubeContent.ORIGINAL_AUDIO -> {
                val focused = try {
                    executeDiscovery(
                        target = "ytsearch" + poolLimit + ":" + query + " original audio",
                        source = SearchSource.YOUTUBE,
                        limit = poolLimit,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }

                val strict = (primary.filter(::isOriginalAudioResult) +
                    focused.filter(::isOriginalAudioResult))
                    .distinctBy(SearchResult::url)
                    .sortedByDescending(::originalAudioPriority)

                if (strict.isNotEmpty()) {
                    strict.take(limit)
                } else {
                    focused.filter(::isOriginalAudioCandidate)
                        .distinctBy(SearchResult::url)
                        .sortedByDescending(::originalAudioPriority)
                        .take(limit)
                }
            }
        }
    }

    private suspend fun searchBilibiliRich(query: String, limit: Int): List<SearchResult> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val url = "https://api.bilibili.com/x/web-interface/search/type" +
            "?Search_key=" + encoded +
            "&keyword=" + encoded +
            "&page=1&context=&duration=0&tids_2=&__refresh__=true" +
            "&search_type=video&tids=0&highlight=1"
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(12))
            .header("User-Agent", "Mozilla/5.0 KirinDL Desktop")
            .header("Referer", "https://www.bilibili.com/")
            .header("Cookie", "buvid3=" + UUID.randomUUID() + "infoc")
            .GET()
            .build()
        val response = sendCancellable(request)
        if (response.statusCode() !in 200..299) {
            throw IOException("Bilibili search HTTP " + response.statusCode())
        }

        val root = JSON.parseToJsonElement(response.body()).jsonObject
        val code = root.longValue("code") ?: -1L
        if (code != 0L) {
            throw IOException(root.stringValue("message").ifBlank { "Bilibili search unavailable." })
        }
        val entries = (root["data"] as? JsonObject)?.get("result") as? JsonArray
            ?: return emptyList()

        return entries.mapNotNull { element ->
            val entry = element as? JsonObject ?: return@mapNotNull null
            val bvid = entry.stringValue("bvid")
            val aid = entry.stringValue("aid")
            val rawUrl = entry.stringValue("arcurl")
            val mediaUrl = rawUrl.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: bvid.takeIf(String::isNotBlank)?.let {
                    "https://www.bilibili.com/video/" + it
                }
                ?: return@mapNotNull null
            val rawThumbnail = entry.stringValue("pic")
            val thumbnail = when {
                rawThumbnail.startsWith("//") -> "https:" + rawThumbnail
                rawThumbnail.startsWith("https://") || rawThumbnail.startsWith("http://") ->
                    rawThumbnail
                else -> null
            }
            SearchResult(
                id = bvid.ifBlank { aid.ifBlank { mediaUrl } },
                title = cleanBilibiliText(entry.stringValue("title")).ifBlank { mediaUrl },
                url = mediaUrl,
                thumbnail = thumbnail,
                creator = cleanBilibiliText(entry.stringValue("author")),
                durationSeconds = parseBilibiliDuration(entry["duration"]),
                source = SearchSource.BILIBILI,
                extractor = "BiliBiliSearch",
                viewCount = parseLongValue(entry["play"]),
                uploadTimestamp = parseLongValue(entry["pubdate"]),
            )
        }.distinctBy(SearchResult::url).take(limit)
    }

    private suspend fun sendCancellable(
        request: HttpRequest,
    ): HttpResponse<String> = suspendCancellableCoroutine { continuation ->
        val future: CompletableFuture<HttpResponse<String>> = httpClient.sendAsync(
            request,
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8),
        )
        continuation.invokeOnCancellation { future.cancel(true) }
        future.whenComplete { response, failure ->
            if (!continuation.isActive) return@whenComplete
            if (failure != null) {
                val cause = (failure as? CompletionException)?.cause ?: failure
                continuation.resumeWithException(cause)
            } else if (response != null) {
                continuation.resume(response)
            } else {
                continuation.resumeWithException(IOException("Bilibili returned no response."))
            }
        }
    }

    private suspend fun executeDiscovery(
        target: String,
        source: SearchSource,
        limit: Int,
    ): List<SearchResult> {
        val executable = resolveYtDlpExecutable()
        val command = listOf(
            executable,
            "--ignore-config",
            "--no-warnings",
            "--no-progress",
            "--skip-download",
            "--flat-playlist",
            "--dump-single-json",
            "--playlist-end",
            limit.coerceIn(1, 30).toString(),
            "--ignore-errors",
            "--socket-timeout",
            "10",
            "--retries",
            "1",
            "--extractor-retries",
            "1",
            target,
        )
        val output = runDiscoveryProcess(command)
        if (output.exitCode != 0) {
            throw IOException(
                output.stderr.ifBlank { "yt-dlp search failed." }.takeLast(MAX_ERROR_LENGTH),
            )
        }
        if (output.stdout.isBlank()) return emptyList()
        return parseDiscoveryJson(output.stdout, source).take(limit)
    }

    private fun resolveYtDlpExecutable(): String {
        val now = clock()
        synchronized(cacheLock) {
            val cached = cachedExecutable
            if (cached != null && now - executableCheckedAt < EXECUTABLE_CACHE_MS) {
                return cached
            }
        }

        val status = ytDlp.checkYtDlp()
        val executable = status.executable?.takeIf { status.available }
            ?: throw IllegalStateException(
                status.message.ifBlank {
                    "yt-dlp was not found. Add it to runtime/tools or set its path in Settings."
                },
            )
        synchronized(cacheLock) {
            cachedExecutable = executable
            executableCheckedAt = now
        }
        return executable
    }

    private suspend fun runDiscoveryProcess(command: List<String>): ProcessOutput =
        suspendCancellableCoroutine { continuation ->
            val process = try {
                ProcessBuilder(command).start()
            } catch (error: Exception) {
                continuation.resumeWithException(
                    IOException("Unable to start yt-dlp search: " + error.message, error),
                )
                return@suspendCancellableCoroutine
            }

            continuation.invokeOnCancellation { destroyProcessTree(process) }
            thread(isDaemon = true, name = "kirindl-search-process") {
                val stdoutBytes = AtomicReference<ByteArray?>()
                val stderrBytes = AtomicReference<ByteArray?>()
                val readFailure = AtomicReference<Throwable?>()
                val stdoutReader = thread(isDaemon = true, name = "kirindl-search-stdout") {
                    try {
                        stdoutBytes.set(readBounded(process.inputStream, MAX_STDOUT_BYTES))
                    } catch (error: Throwable) {
                        readFailure.compareAndSet(null, error)
                        destroyProcessTree(process)
                    }
                }
                val stderrReader = thread(isDaemon = true, name = "kirindl-search-stderr") {
                    try {
                        stderrBytes.set(readBounded(process.errorStream, MAX_STDERR_BYTES))
                    } catch (error: Throwable) {
                        readFailure.compareAndSet(null, error)
                        destroyProcessTree(process)
                    }
                }

                try {
                    if (!process.waitFor(SEARCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                        destroyProcessTree(process)
                        throw IOException("yt-dlp search timed out. Retry the search.")
                    }
                    stdoutReader.join(READER_JOIN_MILLIS)
                    stderrReader.join(READER_JOIN_MILLIS)
                    if (stdoutReader.isAlive || stderrReader.isAlive) {
                        destroyProcessTree(process)
                        throw IOException("yt-dlp search output did not close cleanly.")
                    }
                    readFailure.get()?.let { throw IOException(it.message ?: "Could not read search output.", it) }
                    val output = ProcessOutput(
                        exitCode = process.exitValue(),
                        stdout = String(stdoutBytes.get() ?: ByteArray(0), StandardCharsets.UTF_8),
                        stderr = String(stderrBytes.get() ?: ByteArray(0), StandardCharsets.UTF_8).trim(),
                    )
                    if (continuation.isActive) continuation.resume(output)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                } finally {
                    if (process.isAlive) destroyProcessTree(process)
                }
            }
        }

    private fun readBounded(input: java.io.InputStream, maximumBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        input.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size() + count > maximumBytes) {
                    throw IOException("yt-dlp search response exceeded the safe output limit.")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private fun destroyProcessTree(process: Process) {
        runCatching {
            process.toHandle().descendants().use { descendants ->
                descendants.forEach { child -> child.destroyForcibly() }
            }
        }
        if (process.isAlive) process.destroyForcibly()
    }

    private fun getCached(key: String): List<SearchResult>? = synchronized(cacheLock) {
        pruneCacheLocked()
        val entry = cache[key] ?: return@synchronized null
        if (clock() - entry.createdAt > CACHE_TTL_MS) {
            cache.remove(key)
            null
        } else {
            entry.items
        }
    }

    private fun putCached(key: String, items: List<SearchResult>) = synchronized(cacheLock) {
        pruneCacheLocked()
        cache[key] = CacheEntry(clock(), items)
        while (cache.size > MAX_CACHE_ENTRIES) {
            val oldestKey = cache.entries.firstOrNull()?.key ?: break
            cache.remove(oldestKey)
        }
    }

    private fun pruneCacheLocked() {
        val now = clock()
        val expired = cache.filterValues { now - it.createdAt > CACHE_TTL_MS }.keys.toList()
        expired.forEach(cache::remove)
    }

    private data class ProcessOutput(val exitCode: Int, val stdout: String, val stderr: String)

    companion object {
        private const val DEFAULT_LIMIT = 18
        private const val MAX_QUERY_LENGTH = 300
        private const val MAX_CACHE_ENTRIES = 8
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
        private const val EXECUTABLE_CACHE_MS = 30 * 1000L
        private const val SEARCH_TIMEOUT_SECONDS = 55L
        private const val READER_JOIN_MILLIS = 2_000L
        private const val MAX_STDOUT_BYTES = 4 * 1024 * 1024
        private const val MAX_STDERR_BYTES = 128 * 1024
        private const val MAX_ERROR_LENGTH = 1_200
        private val JSON = Json { ignoreUnknownKeys = true }

        internal fun parseDiscoveryJson(
            payload: String,
            source: SearchSource,
        ): List<SearchResult> {
            val root = JSON.parseToJsonElement(payload) as? JsonObject
                ?: throw IOException("yt-dlp returned an invalid search response.")
            val entries = root["entries"] as? JsonArray ?: JsonArray(listOf(root))
            return entries.mapNotNull { element ->
                val entry = element as? JsonObject ?: return@mapNotNull null
                parseEntry(entry, source)
            }.distinctBy(SearchResult::url)
        }

        internal fun isMusicResult(item: SearchResult): Boolean {
            val title = item.title.lowercase()
            val creator = item.creator.lowercase()
            return item.musicSongHint ||
                creator.contains("topic") ||
                title.contains("official audio") ||
                title.contains("original audio") ||
                title.contains("official song") ||
                title.contains("original song")
        }

        internal fun isOriginalAudioResult(item: SearchResult): Boolean {
            val title = item.title.lowercase()
            return title.contains("original audio") ||
                title.contains("original song") ||
                title.contains("audio only")
        }

        internal fun looksLikeDirectVideoUrl(text: String): Boolean {
            val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return false
            if (uri.scheme?.lowercase() !in setOf("http", "https")) return false
            if (!uri.userInfo.isNullOrBlank()) return false
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
            val path = uri.path.orEmpty().lowercase()
            return when {
                host == "youtu.be" -> path.trim('/').isNotBlank()
                host == "youtube.com" || host.endsWith(".youtube.com") ->
                    path == "/watch" || path.startsWith("/shorts/") || path.startsWith("/live/")
                host == "bilibili.com" || host.endsWith(".bilibili.com") ->
                    path.startsWith("/video/")
                else -> false
            }
        }

        private fun parseEntry(
            entry: JsonObject,
            source: SearchSource,
        ): SearchResult? {
            val id = entry.stringValue("id")
            val title = entry.stringValue("title").ifBlank {
                entry.stringValue("fulltitle")
            }
            val rawUrl = entry.stringValue("webpage_url").ifBlank {
                entry.stringValue("original_url").ifBlank { entry.stringValue("url") }
            }
            val url = normalizeUrl(rawUrl, id, source) ?: return null

            val artist = entry.stringValue("artist")
            val track = entry.stringValue("track")
            val album = entry.stringValue("album")
            val channel = entry.stringValue("channel")
            val uploader = entry.stringValue("uploader")
            val uploaderId = entry.stringValue("uploader_id")
            val creator = sequenceOf(artist, channel, uploader, uploaderId)
                .firstOrNull(String::isNotBlank)
                .orEmpty()
            val topicHint = isTopicChannelName(channel) || isTopicChannelName(uploader)

            val thumbnail = entry.stringValue("thumbnail").takeIf(::isHttpUrl)
                ?: (entry["thumbnails"] as? JsonArray)
                    ?.lastOrNull()
                    ?.let { (it as? JsonObject)?.stringValue("url") }
                ?: youtubeThumbnailFallback(id, source)

            val duration = entry.doubleValue("duration")
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.toInt()
            val extractor = entry.stringValue("extractor_key").ifBlank {
                entry.stringValue("extractor")
            }
            val viewCount = entry.longValue("view_count")?.takeIf { it >= 0L }
            val uploadTimestamp = entry.longValue("timestamp")?.takeIf { it > 0L }
                ?: parseUploadDate(entry.stringValue("upload_date"))

            return SearchResult(
                id = id.ifBlank { url },
                title = title.ifBlank { url },
                url = url,
                thumbnail = thumbnail?.takeIf(::isHttpUrl),
                creator = creator,
                durationSeconds = duration,
                source = source,
                extractor = extractor,
                musicSongHint = artist.isNotBlank() || track.isNotBlank() || album.isNotBlank(),
                topicChannelHint = topicHint,
                viewCount = viewCount,
                uploadTimestamp = uploadTimestamp,
            )
        }

        private fun normalizeUrl(rawUrl: String, id: String, source: SearchSource): String? {
            if (isHttpUrl(rawUrl)) {
                if (looksLikeDirectVideoUrl(rawUrl)) return rawUrl
                if (source == SearchSource.YOUTUBE && id.length in 8..15 &&
                    !id.startsWith("UC", ignoreCase = true)
                ) {
                    return "https://www.youtube.com/watch?v=" + id
                }
                return null
            }

            return when (source) {
                SearchSource.YOUTUBE -> id.takeIf {
                    it.length in 8..15 && !it.startsWith("UC", ignoreCase = true)
                }?.let { "https://www.youtube.com/watch?v=" + it }
                SearchSource.BILIBILI -> {
                    val candidate = rawUrl.ifBlank { id }
                    when {
                        candidate.startsWith("BV", ignoreCase = true) ->
                            "https://www.bilibili.com/video/" + candidate
                        candidate.startsWith("av", ignoreCase = true) ->
                            "https://www.bilibili.com/video/" + candidate
                        else -> null
                    }
                }
            }
        }

        private fun isHttpUrl(value: String): Boolean =
            value.startsWith("https://") || value.startsWith("http://")

        private fun youtubeThumbnailFallback(id: String, source: SearchSource): String? =
            if (id.isNotBlank() && source == SearchSource.YOUTUBE) {
                "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg"
            } else {
                null
            }

        private fun isTopicChannelName(value: String): Boolean {
            val name = value.trim().lowercase()
            return name == "topic" || name.endsWith(" - topic") || name.endsWith(" topic")
        }

        private fun isOriginalAudioCandidate(item: SearchResult): Boolean {
            if (item.topicChannelHint || isTopicChannelName(item.creator)) return false
            val title = item.title.lowercase()
            val blockers = listOf(
                "official video", "music video", "lyrics", "lyric video", " live", "live ",
                "cover", "reaction", "tutorial", "karaoke", "shorts", "performance",
                "visualizer", "teaser", "trailer",
            )
            if (blockers.any(title::contains)) return false
            if (title.contains("official audio")) return false
            return item.musicSongHint || title.contains("audio") || title.contains("song")
        }

        private fun originalAudioPriority(item: SearchResult): Int {
            val title = item.title.lowercase()
            var score = 0
            if (title.contains("original audio")) score += 120
            if (title.contains("original song") || title.contains("audio only")) score += 100
            if (title.contains("audio")) score += 25
            if (item.musicSongHint) score += 15
            if (item.durationSeconds != null) score += 5
            return score
        }

        private fun cleanBilibiliText(value: String): String = value
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()

        private fun parseBilibiliDuration(value: JsonElement?): Int? {
            val text = (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (text.isBlank()) return null
            text.toIntOrNull()?.let { return it.takeIf { seconds -> seconds >= 0 } }
            val parts = text.split(':').map { it.toIntOrNull() ?: return null }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).takeIf { it >= 0 }
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).takeIf { it >= 0 }
                else -> null
            }
        }

        private fun parseLongValue(value: JsonElement?): Long? {
            val raw = (value as? JsonPrimitive)?.contentOrNull ?: return null
            return raw.replace(",", "").toLongOrNull()?.takeIf { it >= 0L }
        }

        private fun parseUploadDate(value: String): Long? {
            if (value.length != 8) return null
            return runCatching {
                LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toEpochSecond()
            }.getOrNull()
        }

        private fun JsonObject.stringValue(key: String): String =
            this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

        private fun JsonObject.doubleValue(key: String): Double? =
            this[key]?.jsonPrimitive?.doubleOrNull

        private fun JsonObject.longValue(key: String): Long? =
            this[key]?.jsonPrimitive?.longOrNull
    }
}
