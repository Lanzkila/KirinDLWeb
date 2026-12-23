package com.kirin.desktop.ui.page.command

import com.kirin.desktop.data.CommandTemplate
import com.kirin.desktop.engine.validateMediaUrl

enum class CommandTaskStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELED,
}

data class CommandTask(
    val id: String,
    val urls: List<String>,
    val template: CommandTemplate,
    val status: CommandTaskStatus = CommandTaskStatus.QUEUED,
    val progress: Float? = null,
    val currentLine: String = "Queued",
    val output: String = "",
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val urlSummary: String
        get() = urls.joinToString(separator = "\n")
}

internal fun parseCommandUrls(input: String): List<String> {
    val extracted = URL_PATTERN.findAll(input)
        .map { match -> match.value.trimEnd(',', ';', '.', ')', ']', '}') }
        .filter(String::isNotBlank)
        .map(::validateMediaUrl)
        .distinct()
        .toList()
    require(extracted.isNotEmpty()) { "Paste or enter at least one http or https URL." }
    require(extracted.size <= MAX_URLS) { "A custom task can process up to $MAX_URLS URLs." }
    return extracted
}

private val URL_PATTERN = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
private const val MAX_URLS = 100
