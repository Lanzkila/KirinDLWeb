package com.kirin.desktop.engine

import com.kirin.desktop.data.AppPaths
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Installs KirinDL's Bilibili yt-dlp extractor plugin into the user's local application data.
 *
 * The plugin directory is outside the application installation so updates do not overwrite it.
 */
internal class BilibiliPlugin(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
    private val resourceLoader: (String) -> InputStream? = {
        BilibiliPlugin::class.java.classLoader.getResourceAsStream(RESOURCE_PATH)
    },
) {
    @Synchronized
    fun install(): String {
        val source = resourceLoader(RESOURCE_PATH)
            ?: throw IllegalStateException("The bundled KirinDL Bilibili extractor plugin is missing.")

        val content = source.use { readBounded(it, MAX_PLUGIN_BYTES) }
        if (content.isEmpty()) {
            throw IllegalStateException("The bundled KirinDL Bilibili extractor plugin is empty.")
        }

        val pluginRoot = dataDirectory
            .resolve("plugins")
            .resolve("bilibili")
            .toAbsolutePath()
            .normalize()
        val target = pluginRoot
            .resolve("kirin")
            .resolve("yt_dlp_plugins")
            .resolve("extractor")
            .resolve("kirin_bilibili.py")

        Files.createDirectories(target.parent)

        val currentMatches = runCatching {
            Files.isRegularFile(target) &&
                Files.size(target) == content.size.toLong() &&
                Files.readAllBytes(target).contentEquals(content)
        }.getOrDefault(false)

        if (!currentMatches) writeAtomically(target, content)
        return pluginRoot.toString()
    }

    private fun readBounded(input: InputStream, maximumBytes: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maximumBytes) {
                throw IOException("The bundled Bilibili extractor plugin exceeded its size limit.")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun writeAtomically(target: Path, content: ByteArray) {
        val temporary = Files.createTempFile(target.parent, "kirin-bili-", ".tmp")
        try {
            Files.write(
                temporary,
                content,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE,
            )
            try {
                Files.move(
                    temporary,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private companion object {
        const val RESOURCE_PATH =
            "python/plugins/kirin/yt_dlp_plugins/extractor/kirin_bilibili.py"
        const val MAX_PLUGIN_BYTES = 256 * 1024
    }
}
