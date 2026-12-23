package com.kirin.desktop.engine

import com.kirin.desktop.data.MediaMetadata
import java.net.URI
import java.util.Locale

/**
 * Routes Instagram links that can be handled by the desktop video engine.
 *
 * Photo/profile/story routes require Gallery-DL and remain explicitly unsupported while that
 * module is deferred. Ambiguous /p/ posts are inspected with yt-dlp and must expose video.
 */
object InstagramMediaRouting {
    enum class Route {
        NOT_INSTAGRAM,
        YTDLP,
        PROBE_WITH_YTDLP,
        DEFERRED_GALLERY_ROUTE,
    }

    private val videoRoutes = setOf("reel", "reels", "tv", "live")

    fun isInstagramUrl(raw: String): Boolean = routeFor(raw) != Route.NOT_INSTAGRAM

    fun routeFor(raw: String): Route {
        val uri = parse(raw) ?: return Route.NOT_INSTAGRAM
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        if (host != "instagram.com" && !host.endsWith(".instagram.com")) {
            return Route.NOT_INSTAGRAM
        }

        val segments = uri.path.orEmpty()
            .split('/')
            .filter(String::isNotBlank)
            .map { it.lowercase(Locale.ROOT) }

        val first = segments.getOrNull(0).orEmpty()
        val second = segments.getOrNull(1).orEmpty()

        return when {
            first in videoRoutes -> Route.YTDLP
            first == "share" && second in videoRoutes -> Route.YTDLP
            second in videoRoutes -> Route.YTDLP
            first == "p" -> Route.PROBE_WITH_YTDLP
            else -> Route.DEFERRED_GALLERY_ROUTE
        }
    }

    fun validateVideoRoute(url: String, metadata: MediaMetadata) {
        when (routeFor(url)) {
            Route.DEFERRED_GALLERY_ROUTE -> throw IllegalArgumentException(
                "This Instagram link is a photo, profile or story route. Gallery-DL fallback is deferred; " +
                    "only Reel and Live video links are currently supported.",
            )
            Route.PROBE_WITH_YTDLP -> {
                if (metadata.formats.none { it.hasVideo }) {
                    throw IllegalArgumentException(
                        "This Instagram /p/ post did not expose a video stream to yt-dlp. " +
                            "Photo and carousel downloads are deferred with Gallery-DL.",
                    )
                }
            }
            Route.NOT_INSTAGRAM, Route.YTDLP -> Unit
        }
    }

    private fun parse(raw: String): URI? = runCatching { URI(raw.trim()) }
        .getOrNull()
        ?.takeIf { it.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") }
}
