package com.kirin.desktop.engine

import com.kirin.desktop.data.DesktopStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class YtDlpCollectionArgumentsTest {
    private fun engine() = YtDlpEngine(DesktopStore(Files.createTempDirectory("kirindl-collection-args")))

    @Test
    fun usesBoundedFlatPlaylistDiscoveryWithoutDownloading() {
        val args = engine().buildCollectionArguments(
            "C:/tools/yt-dlp.exe",
            "https://www.youtube.com/playlist?list=PL123456",
            40,
        )
        assertEquals("C:/tools/yt-dlp.exe", args.first())
        assertTrue(args.contains("--flat-playlist"))
        assertTrue(args.contains("--dump-single-json"))
        assertTrue(args.contains("--playlist-end"))
        assertTrue(args.contains("40"))
        assertTrue(args.contains("--ignore-errors"))
        assertEquals("https://www.youtube.com/playlist?list=PL123456", args.last())
    }

    @Test
    fun rejectsInvalidCollectionLimitsAndSchemes() {
        assertFailsWith<IllegalArgumentException> {
            engine().buildCollectionArguments("yt-dlp", "https://example.com/list", 0)
        }
        assertFailsWith<IllegalArgumentException> {
            engine().buildCollectionArguments("yt-dlp", "https://example.com/list", 51)
        }
        assertFailsWith<IllegalArgumentException> {
            engine().buildCollectionArguments("yt-dlp", "file:///C:/list", 40)
        }
    }
}
