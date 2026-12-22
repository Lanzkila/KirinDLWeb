package com.kirin.desktop.comments

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentJsonParserTest {
    @Test
    fun parsesVideoMetadataTopLevelCommentsAndReplies() {
        val payload = """
            {
              "title":"Example video",
              "uploader":"Example channel",
              "thumbnail":"https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
              "webpage_url":"https://www.youtube.com/watch?v=abcdefghijk",
              "comments":[
                {
                  "id":"top-1","text":"A top comment","author":"Creator",
                  "author_is_uploader":true,"author_is_verified":true,
                  "parent":"root","like_count":12,"timestamp":1700000000,"is_pinned":true
                },
                {
                  "id":"reply-1","text":"Reply body","author":"Viewer",
                  "parent":"top-1","like_count":2,"timestamp":1700000050
                }
              ]
            }
        """.trimIndent()

        val parsed = CommentJsonParser.parse(payload, "https://youtu.be/abcdefghijk")
        assertEquals("Example video", parsed.videoTitle)
        assertEquals("Example channel", parsed.uploader)
        assertEquals(2, parsed.comments.size)
        assertEquals(1, parsed.topLevelCount)
        assertEquals(1, parsed.replyCount)
        assertTrue(parsed.comments.first().authorIsUploader)
        assertTrue(parsed.comments.first().authorIsVerified)
        assertFalse(parsed.comments.first().isReply)
        assertTrue(parsed.comments.last().isReply)
        assertEquals("top-1", parsed.comments.last().parent)
        assertEquals(12L, parsed.comments.first().likeCount)
    }

    @Test
    fun missingCommentArrayProducesEmptyResultAndUsesRequestedUrl() {
        val result = CommentJsonParser.parse("""{"title":"No comments"}""", "https://youtu.be/abcdefghijk")
        assertEquals("No comments", result.videoTitle)
        assertEquals(0, result.comments.size)
        assertEquals("https://youtu.be/abcdefghijk", result.videoUrl)
    }
}
