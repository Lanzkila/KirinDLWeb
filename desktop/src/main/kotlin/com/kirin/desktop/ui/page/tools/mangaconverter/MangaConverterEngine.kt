package com.kirin.desktop.ui.page.tools.mangaconverter

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class MangaConverterEngine {
    suspend fun convert(
        input: Path,
        settings: MangaConverterSettings,
        outputDirectory: Path = defaultOutputDirectory(),
        onProgress: suspend (MangaConversionProgress) -> Unit = {},
    ): MangaConversionResult = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val source = input.toAbsolutePath().normalize()
        if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
            throw IOException("The selected archive does not exist or cannot be read.")
        }

        val extension = source.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in SUPPORTED_ARCHIVE_EXTENSIONS) {
            throw IOException("Only ZIP and CBZ input files are supported: ${source.fileName}")
        }
        if (extension != settings.mode.sourceExtension) {
            throw IOException(
                "${settings.mode.label} expects a .${settings.mode.sourceExtension.uppercase(Locale.ROOT)} input.",
            )
        }

        Files.createDirectories(outputDirectory)
        if (!Files.isDirectory(outputDirectory) || !Files.isWritable(outputDirectory)) {
            throw IOException("The manga output folder is not writable: $outputDirectory")
        }

        val output = MangaConverterUtils.uniqueOutputPath(
            outputDirectory,
            source.fileName.toString(),
            settings.mode.targetExtension,
        )
        val temporary = Files.createTempFile(outputDirectory, ".kirindl-manga-", ".tmp")
        try {
            onProgress(MangaConversionProgress("Preparing", 0, 1, source.fileName.toString()))
            val pages = when (settings.mode) {
                MangaConversionMode.ZIP_TO_CBZ,
                MangaConversionMode.CBZ_TO_ZIP -> repackArchive(source, temporary, settings, onProgress)
                MangaConversionMode.ZIP_TO_PDF,
                MangaConversionMode.CBZ_TO_PDF -> archiveToPdf(source, temporary, settings, onProgress)
            }
            coroutineContext.ensureActive()
            if (!Files.isRegularFile(temporary) || Files.size(temporary) <= 0L) {
                throw IOException("Conversion finished without creating a valid output file.")
            }
            try {
                Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, output)
            }
            onProgress(MangaConversionProgress("Done", 1, 1, output.fileName.toString()))
            MangaConversionResult(source.fileName.toString(), output.toString(), pages)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private suspend fun repackArchive(
        input: Path,
        output: Path,
        settings: MangaConverterSettings,
        onProgress: suspend (MangaConversionProgress) -> Unit,
    ): Int {
        ZipFile(input.toFile()).use { archive ->
            val entries = collectEntries(archive, settings)
            if (entries.isEmpty()) throw IOException("The archive contains no usable files.")
            val pageCount = entries.count { MangaConverterUtils.isImageEntry(it.name) }
            var totalBytes = 0L
            onProgress(MangaConversionProgress("Packing", 0, entries.size, ""))

            ZipOutputStream(Files.newOutputStream(output).buffered()).use { destination ->
                entries.forEachIndexed { index, entry ->
                    coroutineContext.ensureActive()
                    val target = ZipEntry(entry.name)
                    if (entry.source.time >= 0L) target.time = entry.source.time
                    destination.putNextEntry(target)
                    totalBytes += copyEntry(archive, entry.source, destination, MAX_ENTRY_BYTES, MAX_TOTAL_BYTES - totalBytes)
                    destination.closeEntry()
                    onProgress(
                        MangaConversionProgress("Packing", index + 1, entries.size, entry.name),
                    )
                }

                if (
                    settings.mode == MangaConversionMode.ZIP_TO_CBZ &&
                    settings.includeComicInfo &&
                    entries.none { it.name.equals("ComicInfo.xml", ignoreCase = true) }
                ) {
                    destination.putNextEntry(ZipEntry("ComicInfo.xml"))
                    destination.write(MangaConverterUtils.comicInfoXml(settings).toByteArray(Charsets.UTF_8))
                    destination.closeEntry()
                }
            }
            return pageCount
        }
    }

    private suspend fun archiveToPdf(
        input: Path,
        output: Path,
        settings: MangaConverterSettings,
        onProgress: suspend (MangaConversionProgress) -> Unit,
    ): Int {
        ZipFile(input.toFile()).use { archive ->
            val images = collectEntries(archive, settings)
                .filter { MangaConverterUtils.isImageEntry(it.name) }
            if (images.isEmpty()) throw IOException("No supported image pages were found in the archive.")
            if (images.size > MAX_PDF_PAGES) {
                throw IOException("This archive contains too many image pages (limit: $MAX_PDF_PAGES).")
            }

            PDDocument().use { document ->
                images.forEachIndexed { index, entry ->
                    coroutineContext.ensureActive()
                    val bytes = readEntry(archive, entry.source, MAX_PDF_IMAGE_BYTES)
                    val image = decodeSampledImage(bytes)
                    try {
                        appendPdfPage(document, image)
                    } finally {
                        image.flush()
                    }
                    onProgress(
                        MangaConversionProgress("Creating PDF", index + 1, images.size, entry.name),
                    )
                }
                document.save(output.toFile())
            }
            return images.size
        }
    }

    private fun appendPdfPage(document: PDDocument, image: BufferedImage) {
        val page = PDPage(PDRectangle.A4)
        document.addPage(page)
        val pageWidth = page.mediaBox.width.toDouble()
        val pageHeight = page.mediaBox.height.toDouble()
        val margin = 18.0
        val scale = minOf(
            (pageWidth - margin * 2.0) / image.width.toDouble(),
            (pageHeight - margin * 2.0) / image.height.toDouble(),
        )
        val width = image.width * scale
        val height = image.height * scale
        val x = (pageWidth - width) / 2.0
        val y = (pageHeight - height) / 2.0
        val pdfImage = LosslessFactory.createFromImage(document, image)
        PDPageContentStream(document, page).use { content ->
            content.drawImage(pdfImage, x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat())
        }
    }

    private fun decodeSampledImage(bytes: ByteArray): BufferedImage {
        val imageStream = ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
            ?: throw IOException("Unable to read an image stream.")
        imageStream.use { stream ->
            val readers = ImageIO.getImageReaders(stream)
            if (!readers.hasNext()) throw IOException("Unsupported image format in archive.")
            val reader = readers.next()
            try {
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                if (width <= 0 || height <= 0) throw IOException("The image has invalid dimensions.")
                val largestDimension = maxOf(width, height)
                val sample = ((largestDimension + MAX_PDF_IMAGE_DIMENSION - 1) / MAX_PDF_IMAGE_DIMENSION)
                    .coerceAtLeast(1)
                val parameters = reader.defaultReadParam
                parameters.setSourceSubsampling(sample, sample, 0, 0)
                return reader.read(0, parameters)
                    ?: throw IOException("Unable to decode an image page.")
            } finally {
                reader.dispose()
            }
        }
    }

    private fun collectEntries(
        archive: ZipFile,
        settings: MangaConverterSettings,
    ): List<ArchiveEntry> {
        val result = mutableListOf<ArchiveEntry>()
        val seenNames = mutableSetOf<String>()
        val enumeration = archive.entries()
        while (enumeration.hasMoreElements()) {
            val source = enumeration.nextElement()
            if (source.isDirectory) continue
            if (settings.removeJunkFiles && MangaConverterUtils.isJunkEntry(source.name)) continue
            val safeName = MangaConverterUtils.normalizeArchiveEntryName(source.name) ?: continue
            if (!seenNames.add(safeName.lowercase(Locale.ROOT))) {
                throw IOException("The archive contains duplicate file names: $safeName")
            }
            if (source.size > MAX_ENTRY_BYTES) {
                throw IOException("An archive entry exceeds the allowed size limit: $safeName")
            }
            result += ArchiveEntry(source, safeName)
            if (result.size > MAX_ARCHIVE_ENTRIES) {
                throw IOException("The archive contains too many files (limit: $MAX_ARCHIVE_ENTRIES).")
            }
        }
        if (settings.naturalSort) {
            result.sortWith { first, second ->
                MangaConverterUtils.naturalComparator().compare(first.name, second.name)
            }
        }
        return result
    }

    private suspend fun copyEntry(
        archive: ZipFile,
        entry: ZipEntry,
        destination: ZipOutputStream,
        maxEntryBytes: Long,
        maxRemainingBytes: Long,
    ): Long {
        var copied = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        archive.getInputStream(entry).buffered().use { input ->
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                copied += count
                if (copied > maxEntryBytes || copied > maxRemainingBytes) {
                    throw IOException("An archive expands beyond the safe conversion size limit.")
                }
                destination.write(buffer, 0, count)
            }
        }
        return copied
    }

    private suspend fun readEntry(archive: ZipFile, entry: ZipEntry, maxBytes: Long): ByteArray {
        if (entry.size > maxBytes) throw IOException("An image page exceeds the safe decoding size limit.")
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        archive.getInputStream(entry).buffered().use { input ->
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > maxBytes) {
                    throw IOException("An image page expands beyond the safe decoding size limit.")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    companion object {
        private val SUPPORTED_ARCHIVE_EXTENSIONS = setOf("zip", "cbz")
        private const val MAX_ARCHIVE_ENTRIES = 20_000
        private const val MAX_ENTRY_BYTES = 512L * 1024L * 1024L
        private const val MAX_TOTAL_BYTES = 4L * 1024L * 1024L * 1024L
        private const val MAX_PDF_IMAGE_BYTES = 96L * 1024L * 1024L
        private const val MAX_PDF_IMAGE_DIMENSION = 2_600
        private const val MAX_PDF_PAGES = 5_000

        fun defaultOutputDirectory(): Path =
            Path.of(System.getProperty("user.home"), "Downloads", "KirinDL", "Manga Converter")
    }

    private data class ArchiveEntry(
        val source: ZipEntry,
        val name: String,
    )
}
