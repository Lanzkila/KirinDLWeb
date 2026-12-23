package com.kirin.desktop.engine

import java.io.ByteArrayInputStream
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BilibiliPluginTest {
    @Test
    fun installsPluginIntoDesktopUserDataAndReplacesOutdatedCopyAtomically() {
        val directory = Files.createTempDirectory("kirindl-bilibili-plugin")
        val source = "class KirinPlugin:\n    pass\n".toByteArray()

        try {
            val installer = BilibiliPlugin(directory) { ByteArrayInputStream(source) }
            val installedRoot = installer.install()
            val root = directory.resolve("plugins").resolve("bilibili").toAbsolutePath().normalize()
            val target = root.resolve("kirin/yt_dlp_plugins/extractor/kirin_bilibili.py")

            assertEquals(root.toString(), installedRoot)
            assertTrue(Files.isRegularFile(target))
            assertTrue(Files.readAllBytes(target).contentEquals(source))

            Files.writeString(target, "old plugin")
            assertEquals(root.toString(), installer.install())
            assertTrue(Files.readAllBytes(target).contentEquals(source))

            Files.list(target.parent).use { files ->
                assertFalse(files.anyMatch { it.fileName.toString().endsWith(".tmp") })
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun missingBundledResourceFailsWithClearError() {
        val directory = Files.createTempDirectory("kirindl-bilibili-missing")
        try {
            val installer = BilibiliPlugin(directory) { null }
            val error = runCatching { installer.install() }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertTrue(error?.message.orEmpty().contains("plugin is missing"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
