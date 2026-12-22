package com.kirin.desktop.batch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BatchUrlParserTest {
    @Test
    fun extractsUniqueHttpAndHttpsLinksInInputOrder() {
        val parsed = BatchUrlParser.extract(
            "Start https://youtube.com/watch?v=one and https://bilibili.com/video/BV123. " +
                "Again https://youtube.com/watch?v=one",
        )
        assertEquals(
            listOf(
                "https://youtube.com/watch?v=one",
                "https://bilibili.com/video/BV123",
            ),
            parsed.urls,
        )
    }

    @Test
    fun preservesQueryStringsAndFragments() {
        val url = "https://example.com/video?id=12&quality=1080#player"
        assertEquals(listOf(url), BatchUrlParser.extract("Link: " + url).urls)
    }

    @Test
    fun ignoresInvalidSchemesAndStripsZeroWidthCharacters() {
        val parsed = BatchUrlParser.extract(
            "file:///C:/video.mp4 https://example.com/watch?id=4\u200B",
        )
        assertEquals(listOf("https://example.com/watch?id=4"), parsed.urls)
    }

    @Test
    fun rejectsOverLimitInputAndTooManyUniqueUrls() {
        assertFailsWith<IllegalArgumentException> {
            BatchUrlParser.extract("x".repeat(BatchUrlParser.MAX_INPUT_LENGTH + 1))
        }
        val input = (1..(BatchUrlParser.MAX_URLS + 1))
            .joinToString(" ") { "https://example.com/video/" + it }
        assertFailsWith<IllegalArgumentException> {
            BatchUrlParser.extract(input)
        }
    }
}
