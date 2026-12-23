package com.kirin.desktop.ui.page.tools.mangaconverter

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.apache.pdfbox.Loader

class MangaConverterEngineTest {
    private val engine = MangaConverterEngine()

    @Test
    fun zipToCbzNaturalSortRemovesJunkAndWritesComicInfo() {
        val root = Files.createTempDirectory("kirindl-manga-cbz")
        try {
            val input = root.resolve("chapter.zip")
            val output = root.resolve("output")
            createArchive(
                input,
                listOf(
                    "chapter/Page10.png" to pngBytes(),
                    "chapter/Page2.png" to pngBytes(),
                    "__MACOSX/._Page2.png" to pngBytes(),
                    "Thumbs.db" to byteArrayOf(1, 2, 3),
                ),
            )
            val result = kotlinx.coroutines.runBlocking {
                engine.convert(
                    input,
                    MangaConverterSettings(
                        mode = MangaConversionMode.ZIP_TO_CBZ,
                        includeComicInfo = true,
                        title = "My <Manga>",
                        author = "Writer & Artist",
                    ),
                    output,
                )
            }
            assertEquals(2, result.pageCount)
            ZipFile(result.outputPath).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                assertEquals(listOf("chapter/Page2.png", "chapter/Page10.png", "ComicInfo.xml"), names)
                val info = zip.getInputStream(zip.getEntry("ComicInfo.xml")).bufferedReader().use { it.readText() }
                assertContains(info, "My &lt;Manga&gt;")
                assertContains(info, "Writer &amp; Artist")
                assertFalse(names.any { it.contains("__MACOSX") || it.endsWith("Thumbs.db") })
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun cbzToPdfCreatesOnePagePerImage() {
        val root = Files.createTempDirectory("kirindl-manga-pdf")
        try {
            val input = root.resolve("chapter.cbz")
            val output = root.resolve("output")
            createArchive(
                input,
                listOf(
                    "Page1.png" to pngBytes(),
                    "Page2.png" to pngBytes(),
                    "notes.txt" to "ignored".toByteArray(),
                ),
            )
            val result = kotlinx.coroutines.runBlocking {
                engine.convert(input, MangaConverterSettings(mode = MangaConversionMode.CBZ_TO_PDF), output)
            }
            assertEquals(2, result.pageCount)
            Loader.loadPDF(java.io.File(result.outputPath)).use { document ->
                assertEquals(2, document.numberOfPages)
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun unsafeArchivePathsAreNotCopied() {
        val root = Files.createTempDirectory("kirindl-manga-safe")
        try {
            val input = root.resolve("chapter.zip")
            val output = root.resolve("output")
            createArchive(
                input,
                listOf(
                    "../outside.txt" to byteArrayOf(1),
                    "/absolute.txt" to byteArrayOf(2),
                    "chapter/page.png" to pngBytes(),
                ),
            )
            kotlinx.coroutines.runBlocking {
                engine.convert(input, MangaConverterSettings(), output)
            }
            ZipFile(output.resolve("chapter.cbz").toFile()).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                assertEquals(listOf("chapter/page.png"), names)
                assertTrue(names.none { it.startsWith("/") || it.contains("..") })
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun naturalComparatorUsesNumericPageOrder() {
        val comparator = MangaConverterUtils.naturalComparator()
        assertTrue(comparator.compare("Page2.jpg", "Page10.jpg") < 0)
        assertTrue(comparator.compare("Page10.jpg", "Page2.jpg") > 0)
    }

    @Test
    fun outputNamesAreUniqueAndWindowsSafe() {
        val root = Files.createTempDirectory("kirindl-manga-names")
        try {
            Files.createFile(root.resolve("_CON.cbz"))
            val path = MangaConverterUtils.uniqueOutputPath(root, "CON.zip", "cbz")
            assertEquals("_CON (1).cbz", path.fileName.toString())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun createArchive(path: java.nio.file.Path, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun pngBytes(): ByteArray {
        val image = BufferedImage(64, 96, BufferedImage.TYPE_INT_RGB)
        try {
            val bytes = ByteArrayOutputStream()
            ImageIO.write(image, "png", bytes)
            return bytes.toByteArray()
        } finally {
            image.flush()
        }
    }
}
