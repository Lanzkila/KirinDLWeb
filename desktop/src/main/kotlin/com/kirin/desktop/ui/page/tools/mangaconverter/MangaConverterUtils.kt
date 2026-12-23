package com.kirin.desktop.ui.page.tools.mangaconverter

import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

object MangaConverterUtils {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
    private val junkNames = setOf(".ds_store", "thumbs.db", "desktop.ini", "__macosx")
    private val numericTokens = Regex("([0-9]+|[^0-9]+)")

    fun isImageEntry(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in imageExtensions

    fun isJunkEntry(name: String): Boolean {
        val lower = name.replace(92.toChar(), '/').lowercase(Locale.ROOT)
        return lower.split('/').any { it in junkNames }
    }

    fun normalizeArchiveEntryName(name: String): String? {
        if (name.isBlank() || name.indexOf(0.toChar()) >= 0) return null
        val normalized = name.replace(92.toChar(), '/')
        if (normalized.startsWith('/') || Regex("^[a-zA-Z]:").containsMatchIn(normalized)) return null
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    fun naturalComparator(): Comparator<String> = Comparator(::naturalCompare)

    private fun naturalCompare(first: String, second: String): Int {
        val left = numericTokens.findAll(first.lowercase(Locale.ROOT)).map { it.value }.toList()
        val right = numericTokens.findAll(second.lowercase(Locale.ROOT)).map { it.value }.toList()
        val count = minOf(left.size, right.size)
        for (index in 0 until count) {
            val a = left[index]
            val b = right[index]
            val aNumeric = a.all(Char::isDigit)
            val bNumeric = b.all(Char::isDigit)
            val comparison = if (aNumeric && bNumeric) compareNumericTokens(a, b) else a.compareTo(b)
            if (comparison != 0) return comparison
        }
        return left.size.compareTo(right.size)
    }

    private fun compareNumericTokens(first: String, second: String): Int {
        val a = first.trimStart('0').ifEmpty { "0" }
        val b = second.trimStart('0').ifEmpty { "0" }
        val magnitude = a.length.compareTo(b.length)
        if (magnitude != 0) return magnitude
        val value = a.compareTo(b)
        if (value != 0) return value
        return first.length.compareTo(second.length)
    }

    fun uniqueOutputPath(directory: Path, sourceName: String, extension: String): Path {
        val rawBase = sourceName.substringBeforeLast('.', sourceName)
        val safeBase = sanitizeFileName(rawBase).ifBlank { "KirinDL-manga" }
        var candidate = directory.resolve("$safeBase.$extension")
        var index = 1
        while (Files.exists(candidate)) {
            candidate = directory.resolve("$safeBase ($index).$extension")
            index++
        }
        return candidate
    }

    fun sanitizeFileName(value: String): String {
        val cleaned = buildString {
            value.forEach { character ->
                val invalid = character.code < 32 || character.code == 127 ||
                    character.code == 92 || character == 34.toChar() ||
                    character in "<>:/|?*"
                append(if (invalid) '_' else character)
            }
        }.trim().trimEnd('.').take(120)
        val reserved = setOf(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
        )
        return if (cleaned.uppercase(Locale.ROOT) in reserved) "_$cleaned" else cleaned
    }

    fun comicInfoXml(settings: MangaConverterSettings): String {
        val title = xmlEscape(settings.title.ifBlank { "KirinDL Manga" })
        val author = xmlEscape(settings.author)
        val newline = 10.toChar()
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>").append(newline)
            append("<ComicInfo>").append(newline)
            append("  <Title>").append(title).append("</Title>").append(newline)
            if (author.isNotBlank()) {
                append("  <Writer>").append(author).append("</Writer>").append(newline)
            }
            append("</ComicInfo>").append(newline)
        }
    }

    fun xmlEscape(value: String): String =
        value.filter { it == 9.toChar() || it == 10.toChar() || it == 13.toChar() || it.code >= 32 }
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
