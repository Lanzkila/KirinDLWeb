package com.kirin.desktop.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CommandTemplateStoreTest {
    @Test
    fun templatesAreSavedAndRestoredFromLocalJson() {
        val directory = Files.createTempDirectory("kirindl-command-templates")
        try {
            val file = directory.resolve("commands").resolve("templates.json")
            val store = CommandTemplateStore(file)
            val expected = listOf(
                CommandTemplate(1, "Thumbnail Only", "--skip-download\n--write-thumbnail"),
                CommandTemplate(2, "Audio Original", "-f bestaudio/best"),
            )

            store.save(expected)

            assertEquals(expected, store.load())
            assertEquals(expected, CommandTemplateStore(file).load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun duplicateIdsAndNamesAreRejected() {
        val directory = Files.createTempDirectory("kirindl-command-template-validation")
        try {
            val store = CommandTemplateStore(directory.resolve("templates.json"))
            assertFailsWith<IllegalArgumentException> {
                store.save(
                    listOf(
                        CommandTemplate(1, "First", "--simulate"),
                        CommandTemplate(1, "Second", "--dump-json"),
                    ),
                )
            }
            assertFailsWith<IllegalArgumentException> {
                store.save(
                    listOf(
                        CommandTemplate(1, "Same", "--simulate"),
                        CommandTemplate(2, "same", "--dump-json"),
                    ),
                )
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
