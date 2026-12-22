package com.kirin.desktop.batch

import java.net.URI

data class BatchUrlParseResult(
    val urls: List<String>,
    val ignoredMatches: Int,
)

object BatchUrlParser {
    const val MAX_INPUT_LENGTH = 20_000
    const val MAX_URLS = 50

    private val urlPattern = Regex(
        "(http|https)://[\\w\\-_]+(\\.[\\w\\-_]+)+([\\w\\-.,@?^=%&:/~+#]*[\\w\\-@?^=%&/~+#])?",
        RegexOption.IGNORE_CASE,
    )

    private val zeroWidthCharacters = setOf('\u200B', '\u200C', '\u200D', '\u2060', '\uFEFF')

    fun extract(input: String): BatchUrlParseResult {
        require(input.length <= MAX_INPUT_LENGTH) {
            "Paste text is too long. Maximum is " + MAX_INPUT_LENGTH + " characters."
        }

        val sanitized = input.filterNot(zeroWidthCharacters::contains)
        val unique = LinkedHashSet<String>()
        var ignored = 0

        urlPattern.findAll(sanitized).forEach { match ->
            val candidate = match.value.trim().trimEnd('.', ',', ';', ':', ')', ']', '}')
            if (candidate.isBlank()) {
                ignored++
                return@forEach
            }
            val valid = isValidHttpUrl(candidate)
            if (!valid) {
                ignored++
                return@forEach
            }
            unique.add(candidate)
        }

        require(unique.size <= MAX_URLS) {
            "Maximum " + MAX_URLS + " unique URLs per batch. Split this list into smaller batches."
        }
        return BatchUrlParseResult(unique.toList(), ignored)
    }

    private fun isValidHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() in setOf("http", "https") &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo.isNullOrBlank()
    }
}
