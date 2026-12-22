package com.kirin.desktop.video

import com.kirin.desktop.data.MediaMetadata
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.serialization.Serializable

@Serializable
data class SavedVideoInformation(
    val id: String,
    val metadata: MediaMetadata,
    val savedAtMillis: Long,
)

object VideoInformationUrlValidator {
    private val videoIdPattern = Regex("^[A-Za-z0-9_-]{6,}$")

    fun isSupportedYouTubeVideoUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return false
        if (!uri.userInfo.isNullOrBlank()) return false
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        val pathSegments = uri.path.orEmpty().split('/').filter(String::isNotBlank)

        return when (host) {
            "youtu.be" -> pathSegments.firstOrNull()?.let(videoIdPattern::matches) == true
            "youtube.com", "m.youtube.com", "music.youtube.com" -> {
                when (pathSegments.firstOrNull()?.lowercase()) {
                    "watch" -> {
                        val encodedId = uri.rawQuery.orEmpty()
                            .split('&')
                            .firstOrNull { it.substringBefore('=') == "v" }
                            ?.substringAfter('=', "")
                        val videoId = encodedId?.let {
                            runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8) }.getOrNull()
                        }
                        videoId?.let(videoIdPattern::matches) == true
                    }
                    "shorts", "embed", "v", "live" ->
                        pathSegments.getOrNull(1)?.let(videoIdPattern::matches) == true
                    else -> false
                }
            }
            else -> false
        }
    }
}
