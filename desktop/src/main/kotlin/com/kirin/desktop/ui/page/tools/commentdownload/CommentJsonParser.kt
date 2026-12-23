package com.kirin.desktop.comments

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object CommentJsonParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(payload: String, requestedUrl: String): CommentDownloadSnapshot {
        val root = try {
            json.parseToJsonElement(payload).jsonObject
        } catch (error: Exception) {
            throw IOException("yt-dlp returned invalid comment JSON.", error)
        }
        val comments = (root["comments"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull(::parseComment)

        return CommentDownloadSnapshot(
            videoTitle = root.stringValue("title").ifBlank { "Untitled video" },
            uploader = root.stringValue("uploader").ifBlank { root.stringValue("channel") },
            videoUrl = root.stringValue("webpage_url")
                .ifBlank { root.stringValue("original_url") }
                .ifBlank { requestedUrl },
            thumbnailUrl = root.stringValue("thumbnail"),
            comments = comments,
        )
    }

    private fun parseComment(value: JsonElement): DownloadedComment? {
        val item = value as? JsonObject ?: return null
        val timestamp = item.longValue("timestamp")?.takeIf { it >= 0L }
        return DownloadedComment(
            id = item.stringValue("id").take(MAX_FIELD_LENGTH),
            text = item.stringValue("text").take(MAX_COMMENT_TEXT_LENGTH),
            author = item.stringValue("author").take(MAX_AUTHOR_LENGTH),
            authorId = item.stringValue("author_id").takeIf(String::isNotBlank)?.take(MAX_FIELD_LENGTH),
            authorThumbnail = item.stringValue("author_thumbnail")
                .takeIf(String::isNotBlank)?.take(MAX_URL_LENGTH),
            authorIsUploader = item.booleanValue("author_is_uploader") ?: false,
            authorIsVerified = item.booleanValue("author_is_verified") ?: false,
            parent = item.stringValue("parent").ifBlank { "root" }.take(MAX_FIELD_LENGTH),
            likeCount = item.longValue("like_count")?.takeIf { it >= 0L },
            timestamp = timestamp,
            isFavorited = item.booleanValue("is_favorited"),
            isPinned = item.booleanValue("is_pinned"),
        )
    }

    private fun JsonObject.stringValue(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.longValue(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.booleanValue(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    private const val MAX_FIELD_LENGTH = 500
    private const val MAX_AUTHOR_LENGTH = 300
    private const val MAX_URL_LENGTH = 2_048
    private const val MAX_COMMENT_TEXT_LENGTH = 12_000
}
