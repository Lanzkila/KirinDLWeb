package com.kirin.desktop.engine

import com.kirin.desktop.data.MediaMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstagramMediaRoutingTest {
    @Test
    fun routesReelLiveAndTheirShareVariantsToYtDlp() {
        val urls = listOf(
            "https://www.instagram.com/reel/ABC123/",
            "https://www.instagram.com/reels/ABC123/",
            "https://www.instagram.com/tv/ABC123/",
            "https://www.instagram.com/live/ABC123/",
            "https://www.instagram.com/share/reel/ABC123/",
            "https://www.instagram.com/someuser/live/ABC123/",
        )
        urls.forEach { assertEquals(InstagramMediaRouting.Route.YTDLP, InstagramMediaRouting.routeFor(it), it) }
    }

    @Test
    fun probesAmbiguousPostsAndDefersGalleryOnlyRoutes() {
        assertEquals(
            InstagramMediaRouting.Route.PROBE_WITH_YTDLP,
            InstagramMediaRouting.routeFor("https://www.instagram.com/p/ABC123/"),
        )
        assertEquals(
            InstagramMediaRouting.Route.DEFERRED_GALLERY_ROUTE,
            InstagramMediaRouting.routeFor("https://www.instagram.com/someuser/"),
        )
        assertEquals(
            InstagramMediaRouting.Route.DEFERRED_GALLERY_ROUTE,
            InstagramMediaRouting.routeFor("https://www.instagram.com/stories/someuser/123/"),
        )
    }

    @Test
    fun rejectsNonVideoAmbiguousPostAndUnsupportedPhotoRouteClearly() {
        val noVideo = MediaMetadata(
            title = "Instagram photo",
            originalUrl = "https://www.instagram.com/p/ABC123/",
            formats = emptyList(),
        )
        val error = assertFailsWith<IllegalArgumentException> {
            InstagramMediaRouting.validateVideoRoute(noVideo.originalUrl, noVideo)
        }
        assertTrue(error.message.orEmpty().contains("Photo and carousel downloads are deferred"))

        val photoUrl = "https://www.instagram.com/someuser/"
        assertFailsWith<IllegalArgumentException> {
            InstagramMediaRouting.validateVideoRoute(
                photoUrl,
                MediaMetadata(title = "Photo", originalUrl = photoUrl),
            )
        }
    }

    @Test
    fun allowsAmbiguousPostOnceVideoStreamIsAvailable() {
        val url = "https://www.instagram.com/p/ABC123/"
        val metadata = MediaMetadata(
            title = "Video post",
            originalUrl = url,
            formats = listOf(
                com.kirin.desktop.data.MediaFormat(
                    formatId = "video-1",
                    videoCodec = "h264",
                    audioCodec = "none",
                ),
            ),
        )
        InstagramMediaRouting.validateVideoRoute(url, metadata)
    }

    @Test
    fun doesNotClassifyLookalikeHostsAsInstagram() {
        assertEquals(
            InstagramMediaRouting.Route.NOT_INSTAGRAM,
            InstagramMediaRouting.routeFor("https://instagram.com.example.org/reel/123"),
        )
        assertEquals(
            InstagramMediaRouting.Route.NOT_INSTAGRAM,
            InstagramMediaRouting.routeFor("file:///instagram.com/reel/123"),
        )
    }
}
