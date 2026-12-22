package com.kirin.desktop.sources

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedSourcesEngineTest {
    private val engine = SavedSourcesEngine()

    @Test
    fun classifiesSupportedYoutubeAndBilibiliCollectionUrls() {
        assertEquals(
            SavedSourceKind.YOUTUBE_PLAYLIST,
            engine.classifySourceUrl("https://www.youtube.com/playlist?list=PL123456"),
        )
        assertEquals(
            SavedSourceKind.YOUTUBE_CHANNEL,
            engine.classifySourceUrl("https://www.youtube.com/@creator"),
        )
        assertEquals(
            SavedSourceKind.YOUTUBE_MUSIC_COLLECTION,
            engine.classifySourceUrl("https://music.youtube.com/playlist?list=PL123456"),
        )
        assertEquals(
            SavedSourceKind.BILIBILI_SPACE,
            engine.classifySourceUrl("https://space.bilibili.com/123456"),
        )
        assertEquals(
            SavedSourceKind.BILIBILI_COLLECTION,
            engine.classifySourceUrl("https://space.bilibili.com/123456/lists/456"),
        )
        assertNull(engine.classifySourceUrl("https://www.youtube.com/watch?v=abcdefghijk"))
    }

    @Test
    fun classifiesHentaiCollectionFiltersAndGenericCollections() {
        assertEquals(
            SavedSourceKind.HENTAI_MANGA_ARTIST,
            engine.classifySourceUrl("https://nhentai.net/artists/example"),
        )
        assertEquals(
            SavedSourceKind.HENTAI_MANGA_TAG,
            engine.classifySourceUrl("https://nhentai.net/search/?q=tag:example"),
        )
        assertEquals(
            SavedSourceKind.GENERIC_COLLECTION,
            engine.classifySourceUrl("https://example.org/gallery/author/example"),
        )
    }

    @Test
    fun rejectsUnsafeAndUnsupportedUrls() {
        assertNull(engine.classifySourceUrl("javascript:alert(1)"))
        assertNull(engine.classifySourceUrl("file:///C:/video.mp4"))
        assertNull(engine.classifySourceUrl("https://user@example.org/collection"))
        assertNull(engine.classifySourceUrl("https://youtube.com/shorts/abcdefghijk"))
    }

    @Test
    fun parsesFlatYtDlpCollectionItems() {
        val source = SavedSource(
            id = "eb98b4c2-f1a0-4601-a52b-e44a3a4c33e2",
            url = "https://www.youtube.com/playlist?list=PL123456",
            kind = SavedSourceKind.YOUTUBE_PLAYLIST,
            createdAt = 1L,
        )
        val json = """
            {
              "title":"Example playlist",
              "channel":"Example channel",
              "entries":[
                {
                  "id":"abcdefghijk",
                  "title":"Example video",
                  "url":"abcdefghijk",
                  "duration":120,
                  "uploader":"Uploader"
                },
                {
                  "id":"abcdefghijk",
                  "title":"Duplicate video",
                  "url":"abcdefghijk"
                }
              ]
            }
        """.trimIndent()
        val parsed = SavedSourcesEngine.parseForTest(json, source)
        assertEquals("Example playlist", parsed.title)
        assertEquals(1, parsed.items.size)
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", parsed.items.single().url)
        assertEquals(120, parsed.items.single().durationSeconds)
    }
}
