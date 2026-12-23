package com.kirin.desktop.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KirinSearchEngineTest {
    @Test
    fun parsesYoutubeFlatSearchEntriesAndMetadata() {
        val payload = """
            {
              "entries": [
                {
                  "id": "abcdefghijk",
                  "title": "Original Audio - Example",
                  "url": "abcdefghijk",
                  "channel": "Example Artist",
                  "artist": "Example Artist",
                  "duration": 184,
                  "view_count": 1200,
                  "timestamp": 1700000000,
                  "extractor_key": "Youtube",
                  "thumbnails": [{"url":"https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg"}]
                },
                {
                  "id": "lmnopqrstuv",
                  "title": "A normal video",
                  "webpage_url": "https://www.youtube.com/watch?v=lmnopqrstuv",
                  "uploader": "Example Channel",
                  "duration": 65,
                  "upload_date": "20241205"
                }
              ]
            }
        """.trimIndent()

        val results = KirinSearchEngine.parseDiscoveryJson(payload, SearchSource.YOUTUBE)
        assertEquals(2, results.size)
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", results[0].url)
        assertEquals("Example Artist", results[0].creator)
        assertEquals(184, results[0].durationSeconds)
        assertEquals(1200L, results[0].viewCount)
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg", results[0].thumbnail)
        assertTrue(KirinSearchEngine.isMusicResult(results[0]))
        assertTrue(KirinSearchEngine.isOriginalAudioResult(results[0]))
        assertEquals("https://www.youtube.com/watch?v=lmnopqrstuv", results[1].url)
        assertEquals("Example Channel", results[1].creator)
        assertTrue((results[1].uploadTimestamp ?: 0L) > 0L)
        assertFalse(KirinSearchEngine.isMusicResult(results[1]))
    }

    @Test
    fun rejectsMalformedEntriesAndUnsafeResultUrls() {
        val payload = """
            {
              "entries": [
                {"id":"abcdefghijk","title":"Bad domain","webpage_url":"https://evil-example.com/video"},
                {"id":"UCabcdefghijk","title":"Channel not a video"},
                {"id":"lmnopqrstuv","title":"Valid","webpage_url":"https://youtu.be/lmnopqrstuv"}
              ]
            }
        """.trimIndent()

        val results = KirinSearchEngine.parseDiscoveryJson(payload, SearchSource.YOUTUBE)
        assertEquals(1, results.size)
        assertEquals("https://youtu.be/lmnopqrstuv", results.single().url)
    }

    @Test
    fun parsesBilibiliFlatSearchIdentifiers() {
        val payload = """
            {
              "entries": [
                {"id":"BV1xx411c7mD","title":"Bilibili clip","url":"BV1xx411c7mD","extractor":"BiliBili"}
              ]
            }
        """.trimIndent()

        val results = KirinSearchEngine.parseDiscoveryJson(payload, SearchSource.BILIBILI)
        assertEquals(1, results.size)
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD", results.single().url)
    }

    @Test
    fun directVideoUrlDetectionRequiresSupportedHostAndPath() {
        assertTrue(KirinSearchEngine.looksLikeDirectVideoUrl("https://youtu.be/abcdefghijk"))
        assertTrue(KirinSearchEngine.looksLikeDirectVideoUrl("https://www.youtube.com/watch?v=abcdefghijk"))
        assertTrue(KirinSearchEngine.looksLikeDirectVideoUrl("https://www.bilibili.com/video/BV1xx411c7mD"))
        assertFalse(KirinSearchEngine.looksLikeDirectVideoUrl("https://notyoutube.com/watch?v=abcdefghijk"))
        assertFalse(KirinSearchEngine.looksLikeDirectVideoUrl("https://www.youtube.com/channel/UC123"))
        assertFalse(KirinSearchEngine.looksLikeDirectVideoUrl("file:///C:/video.mp4"))
    }
}
