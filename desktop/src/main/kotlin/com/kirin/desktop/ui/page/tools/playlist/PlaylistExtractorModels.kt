package com.kirin.desktop.ui.page.tools.playlist

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

import java.net.URI

data class PlaylistExtractorItem(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val creator: String = "",
    val durationSeconds: Int? = null,
    val extractor: String = "",
)

data class PlaylistExtractorResult(
    val title: String,
    val creator: String,
    val sourceUrl: String,
    val entries: List<PlaylistExtractorItem>,
)

private val playlistJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

enum class PlaylistExportFormat(val extension: String, val label: String) {
    TXT("txt", "TXT"),
    JSON("json", "JSON"),
    M3U("m3u", "M3U"),
}

internal fun parsePlaylistCollection(payload: String, sourceUrl: String): PlaylistExtractorResult {
    val root = playlistJson.parseToJsonElement(payload) as? kotlinx.serialization.json.JsonObject
        ?: throw IllegalArgumentException("yt-dlp returned an invalid collection response.")
    val rawEntries = root["entries"] as? kotlinx.serialization.json.JsonArray
        ?: throw IllegalArgumentException("This URL resolved to a single video, not a playlist or channel.")
    val entries = rawEntries.mapNotNull { element ->
        val item = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val id = item.stringValue("id")
        val rawUrl = sequenceOf(
            item.stringValue("webpage_url"),
            item.stringValue("original_url"),
            item.stringValue("url"),
        ).firstOrNull(String::isNotBlank).orEmpty()
        val extractor = item.stringValue("extractor_key")
            .ifBlank { item.stringValue("extractor") }
            .ifBlank { item.stringValue("ie_key") }
        val url = normalizePlaylistEntryUrl(rawUrl, id, extractor) ?: return@mapNotNull null
        val duration = item["duration"]?.let { value ->
            runCatching { value.jsonPrimitive.doubleOrNull }
                .getOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 && it <= Int.MAX_VALUE.toDouble() }
                ?.toInt()
        }
        val thumbnails = item["thumbnails"] as? kotlinx.serialization.json.JsonArray
        val thumbnail = sequenceOf(
            item.stringValue("thumbnail"),
            thumbnails?.asReversed()?.firstNotNullOfOrNull { thumb ->
                (thumb as? kotlinx.serialization.json.JsonObject)?.stringValue("url")
            }.orEmpty(),
        ).firstOrNull(::isHttpUrl)
        val creator = sequenceOf(
            item.stringValue("artist"),
            item.stringValue("channel"),
            item.stringValue("uploader"),
            item.stringValue("uploader_id"),
        ).firstOrNull(String::isNotBlank).orEmpty()

        PlaylistExtractorItem(
            id = id.ifBlank { url },
            title = item.stringValue("title")
                .ifBlank { item.stringValue("fulltitle") }
                .ifBlank { url }
                .take(500),
            url = url,
            thumbnail = thumbnail,
            creator = creator.take(250),
            durationSeconds = duration,
            extractor = extractor.take(120),
        )
    }.distinctBy(PlaylistExtractorItem::url)

    return PlaylistExtractorResult(
        title = sequenceOf(
            root.stringValue("title"),
            root.stringValue("playlist_title"),
            root.stringValue("channel"),
            root.stringValue("uploader"),
        ).firstOrNull(String::isNotBlank)?.take(500) ?: "Playlist / Channel",
        creator = sequenceOf(
            root.stringValue("channel"),
            root.stringValue("uploader"),
            root.stringValue("artist"),
        ).firstOrNull(String::isNotBlank)?.take(250).orEmpty(),
        sourceUrl = sourceUrl,
        entries = entries,
    )
}

private fun normalizePlaylistEntryUrl(rawUrl: String, id: String, extractor: String): String? {
    if (isHttpUrl(rawUrl)) return rawUrl
    val key = extractor.lowercase()
    val safeId = id.trim()
    return when {
        ("youtube" in key || "youtu.be" in key) && YOUTUBE_VIDEO_ID.matches(safeId) ->
            "https://www.youtube.com/watch?v=$safeId"
        "bilibili" in key && safeId.matches(Regex("BV[0-9A-Za-z]{10}")) ->
            "https://www.bilibili.com/video/$safeId"
        "bilibili" in key && safeId.matches(Regex("(?i)av[0-9]+")) ->
            "https://www.bilibili.com/video/$safeId"
        else -> null
    }
}

private fun isHttpUrl(value: String): Boolean {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
    return uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank() &&
        uri.userInfo == null
}

private fun kotlinx.serialization.json.JsonObject.stringValue(key: String): String =
    runCatching { this[key]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

fun buildPlaylistExport(
    format: PlaylistExportFormat,
    collection: PlaylistExtractorResult,
    selectedEntries: List<PlaylistExtractorItem>,
): String = when (format) {
    PlaylistExportFormat.TXT -> buildString {
        append(collection.title).append('\n')
        selectedEntries.forEach { append(it.url).append('\n') }
    }
    PlaylistExportFormat.JSON -> buildString {
        append("{\n  \"title\": \"").append(jsonEscape(collection.title)).append("\",\n")
        append("  \"source\": \"").append(jsonEscape(collection.sourceUrl)).append("\",\n")
        append("  \"entries\": [\n")
        selectedEntries.forEachIndexed { index, item ->
            append("    {\n")
            append("      \"id\": \"").append(jsonEscape(item.id)).append("\",\n")
            append("      \"title\": \"").append(jsonEscape(item.title)).append("\",\n")
            append("      \"url\": \"").append(jsonEscape(item.url)).append("\"\n")
            append("    }")
            if (index != selectedEntries.lastIndex) append(',')
            append('\n')
        }
        append("  ]\n}\n")
    }
    PlaylistExportFormat.M3U -> buildString {
        append("#EXTM3U\n")
        selectedEntries.forEach { item ->
            append("#EXTINF:-1,").append(item.title.replace('\n', ' ').replace('\r', ' ')).append('\n')
            append(item.url).append('\n')
        }
    }
}

private fun jsonEscape(value: String): String = buildString(value.length) {
    value.forEach { character ->
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (character.code >= 32) append(character)
        }
    }
}
