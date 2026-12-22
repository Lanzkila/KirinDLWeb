package com.kirin.desktop.thumbnail

import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ThumbnailDownloaderTest {
    private val downloader = ThumbnailDownloader()

    @Test
    fun extractsVideoIdFromSupportedYouTubeUrlShapes() {
        assertEquals(
            "abcdefghijk",
            downloader.extractVideoId("https://www.youtube.com/watch?v=abcdefghijk"),
        )
        assertEquals(
            "abcdefghijk",
            downloader.extractVideoId("https://youtu.be/abcdefghijk?t=10"),
        )
        assertEquals(
            "abcdefghijk",
            downloader.extractVideoId("https://www.youtube.com/shorts/abcdefghijk"),
        )
        assertEquals(
            "abcdefghijk",
            downloader.extractVideoId("https://www.youtube-nocookie.com/embed/abcdefghijk"),
        )
        assertEquals(
            "abcdefghijk",
            downloader.extractVideoId("https://www.youtube.com/live/abcdefghijk"),
        )
    }

    @Test
    fun rejectsUntrustedHostsAndInvalidIds() {
        assertFailsWith<IllegalArgumentException> {
            downloader.extractVideoId("https://example.com/watch?v=abcdefghijk")
        }
        assertFailsWith<IllegalArgumentException> {
            downloader.extractVideoId("https://youtu.be/not-valid")
        }
        assertFailsWith<IllegalArgumentException> {
            downloader.extractVideoId("file:///C:/video.mp4")
        }
    }

    @Test
    fun sanitizesWindowsReservedCharactersAndNames() {
        assertEquals("my_video__name", ThumbnailDownloader.sanitizeFileName("my/video:*name"))
        assertEquals("thumbnail", ThumbnailDownloader.sanitizeFileName("   "))
        assertEquals("_CON", ThumbnailDownloader.sanitizeFileName("CON"))
    }

    @Test
    fun savesPngWithoutOverwritingExistingFile() {
        val directory = Files.createTempDirectory("kirindl-thumb-test")
        val image = BufferedImage(64, 36, BufferedImage.TYPE_INT_RGB)
        try {
            val preview = ThumbnailPreview(
                videoId = "abcdefghijk",
                sourceUrl = "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                imageBytes = byteArrayOf(1, 2, 3),
                image = image,
                width = image.width,
                height = image.height,
            )
            val first = downloader.save(
                preview,
                directory,
                "test-frame",
                ThumbnailFormat.PNG,
                ThumbnailQuality.ORIGINAL,
            )
            val second = downloader.save(
                preview,
                directory,
                "test-frame",
                ThumbnailFormat.PNG,
                ThumbnailQuality.ORIGINAL,
            )

            assertTrue(Files.isRegularFile(first.path))
            assertTrue(Files.isRegularFile(second.path))
            assertTrue(first.path != second.path)
            assertEquals(64, ImageIO.read(first.path.toFile()).width)
        } finally {
            image.flush()
            directory.toFile().deleteRecursively()
        }
    }
}
