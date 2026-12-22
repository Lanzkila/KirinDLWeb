package com.kirin.desktop.engine

import com.kirin.desktop.data.DesktopStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class YtDlpCommentArgumentsTest {
    private fun engine() = YtDlpEngine(DesktopStore(Files.createTempDirectory("kirindl-comment-args")))

    @Test
    fun usesAndroidCommentOptionsAndTopSortMode() {
        val args = engine().buildCommentArguments(
            executable = "C:/tools/yt-dlp.exe",
            url = "https://www.youtube.com/watch?v=abcdefghijk",
            maxComments = 500,
            sortByTop = true,
        )
        assertEquals("C:/tools/yt-dlp.exe", args.first())
        assertTrue(args.contains("--skip-download"))
        assertTrue(args.contains("--write-comments"))
        assertTrue(args.contains("--dump-single-json"))
        assertTrue(args.contains("youtube:max_comments=500,all,all,all;comment_sort=top"))
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", args.last())
    }

    @Test
    fun newestModeOmitsTopSortOverrideAndRejectsInvalidLimits() {
        val args = YtDlpEngine.buildCommentArguments(
            executable = "yt-dlp",
            url = "https://youtu.be/abcdefghijk",
            maxComments = Int.MAX_VALUE,
            sortByTop = false,
        )
        assertTrue(args.contains("youtube:max_comments=2147483647,all,all,all"))
        assertFailsWith<IllegalArgumentException> {
            YtDlpEngine.buildCommentArguments("yt-dlp","https://youtu.be/abcdefghijk",0,true)
        }
    }
}
