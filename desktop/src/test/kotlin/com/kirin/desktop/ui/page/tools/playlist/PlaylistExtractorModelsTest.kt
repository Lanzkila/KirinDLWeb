package com.kirin.desktop.ui.page.tools.playlist

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlaylistExtractorModelsTest {
    @Test
    fun parserNormalizesYoutubeIdsFiltersInvalidEntriesAndDeduplicatesUrls() {
        val result = parsePlaylistCollection(
            """
            {
              "title": "Mixed Collection",
              "channel": "Creator",
              "entries": [
                {
                  "id": "dQw4w9WgXcQ",
                  "url": "dQw4w9WgXcQ",
                  "ie_key": "Youtube",
                  "title": "Video One",
                  "duration": 212,
                  "thumbnail": "https://img.example/video.jpg"
                },
                {
                  "id": "dQw4w9WgXcQ",
                  "url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                  "extractor_key": "Youtube",
                  "title": "Duplicate URL"
                },
                {
                  "id": "BV1xx411c7mD",
                  "url": "https://www.bilibili.com/video/BV1xx411c7mD",
                  "extractor_key": "BiliBili",
                  "title": "Video Two"
                },
                {
                  "id": "bad",
                  "url": "not-a-url",
                  "extractor_key": "generic",
                  "title": "Invalid"
                }
              ]
            }
            """.trimIndent(),
            "https://www.youtube.com/playlist?list=PL123",
        )

        assertEquals("Mixed Collection", result.title)
        assertEquals("Creator", result.creator)
        assertEquals(2, result.entries.size)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", result.entries[0].url)
        assertEquals(212, result.entries[0].durationSeconds)
        assertEquals("Creator", result.creator)
        assertTrue(result.entries.all { it.url.startsWith("https://") })
    }

    @Test
    fun parserRejectsSingleVideoPayloads() {
        assertFailsWith<IllegalArgumentException> {
            parsePlaylistCollection(
                """{"id":"dQw4w9WgXcQ","title":"Single video"}""",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            )
        }
    }

    @Test
    fun exportFormatsPreserveSelectedEntriesAndEscapeJson() {
        val collection = PlaylistExtractorResult(
            title = "Collection \"A\"",
            creator = "Creator",
            sourceUrl = "https://example.com/list",
            entries = listOf(
                PlaylistExtractorItem(
                    id = "one",
                    title = "First \"video\"",
                    url = "https://example.com/one",
                ),
                PlaylistExtractorItem(
                    id = "two",
                    title = "Second",
                    url = "https://example.com/two",
                ),
            ),
        )
        val selected = listOf(collection.entries.first())

        val txt = buildPlaylistExport(PlaylistExportFormat.TXT, collection, selected)
        val json = buildPlaylistExport(PlaylistExportFormat.JSON, collection, selected)
        val m3u = buildPlaylistExport(PlaylistExportFormat.M3U, collection, selected)

        assertContains(txt, "https://example.com/one")
        assertTrue("https://example.com/two" !in txt)
        assertContains(json, "\"title\": \"Collection \\\"A\\\"\"")
        assertContains(json, "First \\\"video\\\"")
        assertContains(m3u, "#EXTM3U")
        assertContains(m3u, "https://example.com/one")
        assertTrue("https://example.com/two" !in m3u)
    }
}
