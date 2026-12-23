package com.kirin.desktop.sources

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedSourcesEngineTest {
    private val engine = SavedSourcesEngine()

    @Test
    fun classifiesYoutubeAndBilibiliSourceProfiles() {
        val cases = listOf(
            "https://www.youtube.com/playlist?list=PL123456" to SavedSourceKind.YOUTUBE_PLAYLIST,
            "https://www.youtube.com/@creator" to SavedSourceKind.YOUTUBE_CHANNEL,
            "https://www.youtube.com/c/creator" to SavedSourceKind.YOUTUBE_CHANNEL,
            "https://www.youtube.com/user/creator" to SavedSourceKind.YOUTUBE_CHANNEL,
            "https://music.youtube.com/playlist?list=PL123456" to SavedSourceKind.YOUTUBE_MUSIC_COLLECTION,
            "https://music.youtube.com/browse/MPREb_Example" to SavedSourceKind.YOUTUBE_MUSIC_COLLECTION,
            "https://space.bilibili.com/123456" to SavedSourceKind.BILIBILI_SPACE,
            "https://space.bilibili.com/123456/lists/456" to SavedSourceKind.BILIBILI_COLLECTION,
            "https://space.bilibili.com/123456/favlist?fid=456" to SavedSourceKind.BILIBILI_COLLECTION,
            "https://www.bilibili.com/medialist/detail/ml123456" to SavedSourceKind.BILIBILI_COLLECTION,
            "https://www.bilibili.com/list/ml123456" to SavedSourceKind.BILIBILI_COLLECTION,
            "https://www.bilibili.com/favlist?fid=456" to SavedSourceKind.BILIBILI_COLLECTION,
        )
        cases.forEach { (url, kind) -> assertEquals(kind, engine.classifySourceUrl(url), url) }
        assertNull(engine.classifySourceUrl("https://www.youtube.com/watch?v=abcdefghijk"))
    }

    @Test
    fun classifiesAllNineHentaiCollectionProfilesAndAliases() {
        val cases = listOf(
            "https://nhentai.net/artists/example" to SavedSourceKind.HENTAI_MANGA_ARTIST,
            "https://nhentai.net/publishers/example" to SavedSourceKind.HENTAI_MANGA_PUBLISHER,
            "https://nhentai.net/groups/example" to SavedSourceKind.HENTAI_MANGA_GROUP,
            "https://nhentai.net/magazines/example" to SavedSourceKind.HENTAI_MANGA_MAGAZINE,
            "https://nhentai.net/series/example" to SavedSourceKind.HENTAI_MANGA_SERIES,
            "https://nhentai.net/characters/example" to SavedSourceKind.HENTAI_MANGA_CHARACTER,
            "https://nhentai.net/tags/example" to SavedSourceKind.HENTAI_MANGA_TAG,
            "https://nhentai.net/languages/example" to SavedSourceKind.HENTAI_MANGA_LANGUAGE,
            "https://nhentai.net/categories/example" to SavedSourceKind.HENTAI_MANGA_CATEGORY,
            "https://nhentai.net/search/?q=creator%3Aexample" to SavedSourceKind.HENTAI_MANGA_ARTIST,
            "https://nhentai.net/search/?q=circle%3Aexample" to SavedSourceKind.HENTAI_MANGA_GROUP,
            "https://nhentai.net/search/?q=parody%3Aexample" to SavedSourceKind.HENTAI_MANGA_SERIES,
            "https://nhentai.net/search/?q=genre%3Aexample" to SavedSourceKind.HENTAI_MANGA_CATEGORY,
        )
        cases.forEach { (url, kind) -> assertEquals(kind, engine.classifySourceUrl(url), url) }
        assertEquals(9, SavedSourceKind.values().count { SavedSourcesEngine.isHentaiMangaCollectionKind(it) })
        assertFalse(SavedSourcesEngine.isHentaiMangaCollectionKind(SavedSourceKind.GENERIC_COLLECTION))
    }

    @Test
    fun genericCollectionsRemainSeparateFromHentaiProfiles() {
        assertEquals(
            SavedSourceKind.GENERIC_COLLECTION,
            engine.classifySourceUrl("https://example.org/gallery/author/example"),
        )
        assertEquals(
            SavedSourceKind.GENERIC_COLLECTION,
            engine.classifySourceUrl("https://example.org/search/?q=tag:example"),
        )
    }

    @Test
    fun rejectsUnsafeAndUnsupportedCollectionUrls() {
        assertNull(engine.classifySourceUrl(""))
        assertNull(engine.classifySourceUrl("javascript:alert(1)"))
        assertNull(engine.classifySourceUrl("file:///C:/video.mp4"))
        assertNull(engine.classifySourceUrl("ftp://example.org/collection"))
        assertNull(engine.classifySourceUrl("https://user@example.org/collection"))
        assertNull(engine.classifySourceUrl("https://youtube.com/shorts/abcdefghijk"))
        assertEquals(SavedSourceKind.GENERIC_COLLECTION, engine.classifySourceUrl("https://youtube.com.example.org/@creator"))
    }

    @Test
    fun parsesYoutubeCollectionMetadataAndThumbnailFallbacks() {
        val source = SavedSource(
            id = "eb98b4c2-f1a0-4601-a52b-e44a3a4c33e2",
            url = "https://www.youtube.com/playlist?list=PL123456",
            kind = SavedSourceKind.YOUTUBE_PLAYLIST,
            createdAt = 1L,
        )
        val payload = """
            {
              "playlist_title":"Example playlist",
              "artist":"Collection artist",
              "thumbnails":[
                {"url":"https://img.example/low.jpg"},
                {"url":"https://img.example/high.jpg"}
              ],
              "entries":[
                {
                  "id":"abcdefghijk",
                  "fulltitle":"Example full title",
                  "url":"abcdefghijk",
                  "duration":120.8,
                  "uploader":"Uploader",
                  "extractor_key":"Youtube",
                  "thumbnails":[{"url":"https://img.example/item.jpg"}]
                },
                {"id":"lmnopqrstuv","title":"Video without thumbnail","url":"lmnopqrstuv"},
                {"id":"not a valid video id","title":"Invalid ID","url":"not a valid video id"}
              ]
            }
        """.trimIndent()

        val parsed = engine.parseForTest(payload, source)
        assertEquals("Example playlist", parsed.title)
        assertEquals("Collection artist", parsed.creator)
        assertEquals("https://img.example/high.jpg", parsed.thumbnail)
        assertEquals(2, parsed.items.size)

        val first = parsed.items[0]
        assertEquals("Example full title", first.title)
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", first.url)
        assertEquals("Uploader", first.creator)
        assertEquals(120, first.durationSeconds)
        assertEquals("Youtube", first.extractor)
        assertEquals("https://img.example/item.jpg", first.thumbnail)
        assertEquals(
            "https://i.ytimg.com/vi/lmnopqrstuv/hqdefault.jpg",
            parsed.items[1].thumbnail,
        )
    }

    @Test
    fun parsesBilibiliIdentifiersAndCollectionMetadata() {
        val source = SavedSource(
            id = "7fdbd210-79b3-4f5d-a4ac-1eb5c10cf432",
            url = "https://space.bilibili.com/123456/lists/789",
            kind = SavedSourceKind.BILIBILI_COLLECTION,
            createdAt = 1L,
        )
        val payload = """
            {
              "title":"Bilibili collection",
              "uploader":"Bilibili creator",
              "thumbnail":"https://img.example/collection.jpg",
              "entries":[
                {
                  "id":"BV1Q541167Qg",
                  "url":"BV1Q541167Qg",
                  "fulltitle":"Bilibili BV item",
                  "artist":"Original creator",
                  "duration":93.9,
                  "extractor_key":"BiliBili",
                  "thumbnail":"https://img.example/bv.jpg"
                },
                {"id":"av12345","url":"av12345","title":"Bilibili AV item","duration":-1},
                {"id":"invalid","url":"invalid","title":"Invalid identifier"}
              ]
            }
        """.trimIndent()

        val parsed = engine.parseForTest(payload, source)
        assertEquals("Bilibili collection", parsed.title)
        assertEquals("Bilibili creator", parsed.creator)
        assertEquals("https://img.example/collection.jpg", parsed.thumbnail)
        assertEquals(2, parsed.items.size)

        val bv = parsed.items[0]
        assertEquals("https://www.bilibili.com/video/BV1Q541167Qg", bv.url)
        assertEquals("Bilibili BV item", bv.title)
        assertEquals("Original creator", bv.creator)
        assertEquals(93, bv.durationSeconds)
        assertEquals("BiliBili", bv.extractor)
        assertEquals("https://img.example/bv.jpg", bv.thumbnail)

        val av = parsed.items[1]
        assertEquals("https://www.bilibili.com/video/av12345", av.url)
        assertNull(av.durationSeconds)
    }

    @Test
    fun rejectsUnsafeItemAndThumbnailUrls() {
        val source = SavedSource(
            id = "c0ee50e8-34e5-4f2e-a3de-21715ce5fe80",
            url = "https://example.org/gallery",
            kind = SavedSourceKind.GENERIC_COLLECTION,
            createdAt = 1L,
        )
        val payload = """
            {
              "title":"Gallery",
              "entries":[
                {
                  "id":"one","title":"Safe","webpage_url":"https://example.org/items/one",
                  "thumbnail":"https://user@img.example/item.jpg"
                },
                {"id":"two","title":"Unsafe","webpage_url":"https://user@example.org/items/two"},
                {"id":"three","title":"File URL","webpage_url":"file:///tmp/item"}
              ]
            }
        """.trimIndent()

        val parsed = engine.parseForTest(payload, source)
        assertEquals(1, parsed.items.size)
        assertEquals("https://example.org/items/one", parsed.items.single().url)
        assertNull(parsed.items.single().thumbnail)
    }
}
