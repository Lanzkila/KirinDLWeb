package com.kirin.desktop.util

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object PlaylistUrlDetector {
    fun isCollectionUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return false
        if (uri.userInfo != null) return false

        val host = uri.host
            ?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")
            ?.takeIf(String::isNotBlank)
            ?: return false
        val path = uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/')

        return when {
            host == "youtube.com" || host.endsWith(".youtube.com") -> {
                val segments = path.split('/').filter(String::isNotBlank)
                when {
                    path == "/playlist" -> queryParameter(uri.rawQuery, "list").isNotBlank()
                    segments.size >= 2 && segments[0] == "channel" -> true
                    segments.size >= 2 && segments[0] == "user" -> true
                    segments.size >= 2 && segments[0] == "c" -> true
                    segments.size >= 2 && segments[0].startsWith("@") &&
                        segments[1] in setOf("videos", "streams", "shorts") -> true
                    else -> false
                }
            }
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") ->
                path.split('/').any { it == "sets" }
            host == "vimeo.com" || host.endsWith(".vimeo.com") ->
                path == "/showcase" || path.startsWith("/showcase/")
            host == "bilibili.com" || host.endsWith(".bilibili.com") ->
                path.startsWith("/medialist/play/") || path.startsWith("/medialist/detail/")
            else -> false
        }
    }

    private fun queryParameter(rawQuery: String?, requestedKey: String): String {
        if (rawQuery.isNullOrBlank()) return ""
        return rawQuery.split('&').firstNotNullOfOrNull { pair ->
            val key = pair.substringBefore('=')
            val value = pair.substringAfter('=', missingDelimiterValue = "")
            val decodedKey = runCatching {
                URLDecoder.decode(key, StandardCharsets.UTF_8)
            }.getOrDefault(key)
            if (decodedKey == requestedKey) {
                runCatching {
                    URLDecoder.decode(value, StandardCharsets.UTF_8)
                }.getOrDefault(value)
            } else {
                null
            }
        }.orEmpty()
    }
}
