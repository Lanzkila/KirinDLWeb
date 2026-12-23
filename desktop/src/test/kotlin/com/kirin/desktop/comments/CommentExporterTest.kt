package com.kirin.desktop.comments

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommentExporterTest {
    private fun set() = SavedCommentSet(
        id = "set-1",
        videoTitle = "Video / title",
        uploader = "Example",
        videoUrl = "https://youtu.be/abcdefghijk",
        comments = listOf(
            DownloadedComment(
                id = "1",
                author = "A \"quoted\" name",
                text = "First line\nSecond line",
                likeCount = 12,
            ),
            DownloadedComment(
                id = "2",
                author = "Reply author",
                text = "Reply text",
                parent = "1",
                timestamp = 1_700_000_000L,
            ),
        ),
        savedAtMillis = 10L,
    )

    @Test
    fun textExportPreservesReplyIndentAndCreatorLabels() {
        val output = CommentExporter.buildText(set())
        assertTrue(output.contains("Reply author"))
        assertTrue(output.contains("↳"))
        assertTrue(output.contains("Total comments: 2"))
    }

    @Test
    fun csvEscapesQuotesAndSeparatesNewlines() {
        val rows = CommentExporter.buildCsv(set()).lines()
        assertEquals("author,is_reply,likes,timestamp,text", rows.first())
        assertTrue(rows[1].startsWith("\"A \"\"quoted\"\" name\",false,12,"))
        assertTrue(rows[1].endsWith("\"First line Second line\""))
        assertTrue(rows[2].startsWith("\"Reply author\",true,0,"))
    }

    @Test
    fun safeFileNameRemovesWindowsReservedCharacters() {
        assertEquals("Video _ title", CommentExporter.safeFileName("Video / title"))
    }
}
