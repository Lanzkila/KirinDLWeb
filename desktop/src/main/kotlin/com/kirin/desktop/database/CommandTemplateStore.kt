package com.kirin.desktop.data

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CommandTemplateStore(
    private val file: Path = AppPaths.dataDirectory().resolve("commands").resolve("templates.json"),
) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): List<CommandTemplate> = synchronized(lock) {
        if (!Files.isRegularFile(file)) return@synchronized emptyList()
        val templates = json.decodeFromString<List<CommandTemplate>>(Files.readString(file))
        validate(templates)
        templates.sortedBy { it.name.lowercase() }
    }

    fun save(templates: List<CommandTemplate>) = synchronized(lock) {
        validate(templates)
        val parent = file.toAbsolutePath().normalize().parent
            ?: throw IllegalStateException("Command template folder is invalid.")
        Files.createDirectories(parent)
        val temporary = Files.createTempFile(parent, "templates-", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(templates))
            try {
                Files.move(
                    temporary,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun validate(templates: List<CommandTemplate>) {
        require(templates.size <= MAX_TEMPLATES) {
            "A maximum of $MAX_TEMPLATES command templates is allowed."
        }
        require(templates.all { it.id > 0 }) { "Command template IDs must be positive." }
        require(templates.map(CommandTemplate::id).distinct().size == templates.size) {
            "Command template IDs must be unique."
        }
        require(templates.all { it.name.isNotBlank() && it.name.length <= MAX_NAME_LENGTH }) {
            "Command template names must contain 1 to $MAX_NAME_LENGTH characters."
        }
        require(templates.map { it.name.trim().lowercase() }.distinct().size == templates.size) {
            "Command template names must be unique."
        }
        require(templates.all { it.template.length <= MAX_TEMPLATE_LENGTH }) {
            "Command template content exceeds the 32 KiB limit."
        }
    }

    companion object {
        const val MAX_TEMPLATES = 200
        const val MAX_NAME_LENGTH = 100
        const val MAX_TEMPLATE_LENGTH = 32 * 1024
    }
}
