package com.kirin.desktop.ui.page.settings.command

import com.kirin.desktop.data.CommandTemplate
import com.kirin.desktop.data.CommandTemplateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CommandTemplateUiState(
    val templates: List<CommandTemplate> = emptyList(),
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

class CommandTemplateController(
    private val store: CommandTemplateStore = CommandTemplateStore(),
) : AutoCloseable {
    private val mutableState = MutableStateFlow(loadInitialState())
    val state = mutableState.asStateFlow()

    fun saveTemplate(name: String, content: String, editingId: Int? = null): Boolean {
        val safeName = name.trim()
        val safeContent = content.trim()
        val current = mutableState.value.templates
        val validationError = when {
            safeName.isBlank() -> "Template name cannot be empty."
            safeName.length > CommandTemplateStore.MAX_NAME_LENGTH -> "Template name is too long."
            safeContent.isBlank() -> "Template options cannot be empty."
            safeContent.length > CommandTemplateStore.MAX_TEMPLATE_LENGTH -> "Template content exceeds 32 KiB."
            current.any {
                it.id != editingId && it.name.equals(safeName, ignoreCase = true)
            } -> "A template with this name already exists."
            editingId != null && current.none { it.id == editingId } -> "The template no longer exists."
            editingId == null && current.size >= CommandTemplateStore.MAX_TEMPLATES -> "Template limit reached."
            else -> null
        }
        if (validationError != null) {
            mutableState.value = mutableState.value.copy(errorMessage = validationError, statusMessage = null)
            return false
        }

        return runCatching {
            val id = editingId ?: ((current.maxOfOrNull(CommandTemplate::id) ?: 0) + 1)
            val updatedTemplate = CommandTemplate(id = id, name = safeName, template = safeContent)
            val updated = if (editingId == null) {
                current + updatedTemplate
            } else {
                current.map { if (it.id == editingId) updatedTemplate else it }
            }.sortedBy { it.name.lowercase() }
            store.save(updated)
            mutableState.value = CommandTemplateUiState(
                templates = updated,
                statusMessage = if (editingId == null) "Template created." else "Template updated.",
            )
            true
        }.getOrElse { error ->
            mutableState.value = mutableState.value.copy(
                errorMessage = error.message ?: "Could not save command templates.",
                statusMessage = null,
            )
            false
        }
    }

    fun addPreset(preset: KirinCommandPreset): Boolean {
        if (KirinCommandPresets.isInstalled(preset, state.value.templates)) {
            mutableState.value = state.value.copy(
                errorMessage = "This preset is already installed.",
                statusMessage = null,
            )
            return false
        }
        return saveTemplate(preset.name, preset.command)
    }

    fun deleteTemplate(id: Int): Boolean {
        val updated = state.value.templates.filterNot { it.id == id }
        if (updated.size == state.value.templates.size) return false
        return runCatching {
            store.save(updated)
            mutableState.value = CommandTemplateUiState(
                templates = updated,
                statusMessage = "Template deleted.",
            )
            true
        }.getOrElse { error ->
            mutableState.value = state.value.copy(
                errorMessage = error.message ?: "Could not delete the command template.",
                statusMessage = null,
            )
            false
        }
    }

    fun clearMessages() {
        mutableState.value = state.value.copy(errorMessage = null, statusMessage = null)
    }

    private fun loadInitialState(): CommandTemplateUiState =
        runCatching { CommandTemplateUiState(templates = store.load()) }
            .getOrElse { error ->
                CommandTemplateUiState(
                    errorMessage = "Could not read command templates: " +
                        (error.message ?: error::class.java.simpleName),
                )
            }

    override fun close() = Unit
}
