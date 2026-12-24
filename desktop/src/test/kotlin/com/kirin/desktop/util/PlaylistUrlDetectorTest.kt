package com.kirin.desktop.util

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistUrlDetectorTest {
    @Test
    fun detectsYoutubePlaylistAndChannelRoutes() {
        assertTrue(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/playlist?list=PL123456",
            ),
        )
        assertTrue(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/channel/UC123/videos",
            ),
        )
        assertTrue(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/@creator/videos",
            ),
        )
        assertTrue(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/@creator/streams",
            ),
        )
    }

    @Test
    fun detectsOtherSupportedCollectionRoutes() {
        assertTrue(PlaylistUrlDetector.isCollectionUrl("https://soundcloud.com/artist/sets/mixes"))
        assertTrue(PlaylistUrlDetector.isCollectionUrl("https://vimeo.com/showcase/123456"))
        assertTrue(PlaylistUrlDetector.isCollectionUrl("https://www.bilibili.com/medialist/play/123"))
    }

    @Test
    fun doesNotRouteSingleVideosOrUnrecognizedUrlsAsCollections() {
        assertFalse(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/watch?v=abcdefghijk",
            ),
        )
        assertFalse(
            PlaylistUrlDetector.isCollectionUrl(
                "https://www.youtube.com/watch?v=abcdefghijk&list=PL123",
            ),
        )
        assertFalse(PlaylistUrlDetector.isCollectionUrl("https://example.com/playlist?id=1"))
        assertFalse(PlaylistUrlDetector.isCollectionUrl("javascript:alert(1)"))
        assertFalse(PlaylistUrlDetector.isCollectionUrl("file:///C:/video.mp4"))
        assertFalse(
            PlaylistUrlDetector.isCollectionUrl(
                "https://user:password@youtube.com/playlist?list=PL123",
            ),
        )
    }
}
