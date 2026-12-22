package com.kirin.desktop.cookies

import java.net.IDN
import java.util.Locale

data class NetscapeCookie(
    val domain: String,
    val includeSubdomains: Boolean,
    val path: String,
    val secure: Boolean,
    val expiresAtSeconds: Long,
    val name: String,
    val value: String,
    val httpOnly: Boolean,
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtSeconds > 0L && expiresAtSeconds <= nowMillis / 1_000L
}

data class ParsedCookieFile(
    val cookies: List<NetscapeCookie>,
    val normalizedContent: String,
    val domainCount: Int,
    val expiredCookieCount: Int,
)

object NetscapeCookieParser {
    const val MAX_FILE_BYTES = 10 * 1024 * 1024
    const val MAX_COOKIE_COUNT = 20_000
    private const val HEADER = "# Netscape HTTP Cookie File"
    private const val HTTP_ONLY_PREFIX = "#HttpOnly_"

    fun parse(content: String, nowMillis: Long = System.currentTimeMillis()): ParsedCookieFile {
        require(content.isNotBlank()) { "The selected cookie file is empty." }
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_FILE_BYTES) {
            "Cookie file exceeds the 10 MiB size limit."
        }

        val unique = LinkedHashMap<String, NetscapeCookie>()
        val output = ArrayList<String>()
        var hasHeader = false

        content.lineSequence().forEachIndexed { index, original ->
            val line = original.removeSuffix("\r")
            if (line.isBlank()) return@forEachIndexed
            if (line.equals(HEADER, true) || line.equals("# HTTP Cookie File", true)) {
                if (!hasHeader) {
                    output += HEADER
                    hasHeader = true
                }
                return@forEachIndexed
            }

            val httpOnly = line.startsWith(HTTP_ONLY_PREFIX)
            if (line.startsWith("#") && !httpOnly) {
                output += line.take(MAX_COMMENT_LENGTH)
                return@forEachIndexed
            }

            val fields = line.split('\t', limit = 7)
            val lineNumber = index + 1
            require(fields.size == 7) {
                "Invalid Netscape cookie row at line $lineNumber (expected seven tab-separated fields)."
            }
            val domain = if (httpOnly) fields[0].removePrefix(HTTP_ONLY_PREFIX) else fields[0]
            require(validDomain(domain)) { "Invalid cookie domain at line $lineNumber." }
            val includeSubdomains = parseFlag(fields[1], lineNumber, "include-subdomains")
            val path = fields[2]
            require(path.startsWith("/") && path.none(Char::isISOControl)) {
                "Invalid cookie path at line $lineNumber."
            }
            val secure = parseFlag(fields[3], lineNumber, "secure")
            val expiry = fields[4].toLongOrNull()
            require(expiry != null && expiry >= 0L) { "Invalid cookie expiry at line $lineNumber." }
            val name = fields[5]
            val value = fields[6]
            require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH &&
                name.none { it.isWhitespace() || it.isISOControl() }
            ) { "Invalid cookie name at line $lineNumber." }
            require(value.length <= MAX_VALUE_LENGTH && value.none { it == '\t' || it == '\r' || it == '\n' }) {
                "Invalid cookie value at line $lineNumber."
            }

            val cookie = NetscapeCookie(
                domain = domain,
                includeSubdomains = includeSubdomains,
                path = path,
                secure = secure,
                expiresAtSeconds = expiry,
                name = name,
                value = value,
                httpOnly = httpOnly,
            )
            val key = listOf(domain.lowercase(Locale.ROOT), path, name, secure.toString()).joinToString("\u0000")
            unique.putIfAbsent(key, cookie)
            val prefix = if (httpOnly) HTTP_ONLY_PREFIX else ""
            output += listOf(
                prefix + domain,
                if (includeSubdomains) "TRUE" else "FALSE",
                path,
                if (secure) "TRUE" else "FALSE",
                expiry.toString(),
                name,
                value,
            ).joinToString("\t")
            require(unique.size <= MAX_COOKIE_COUNT) {
                "Cookie file exceeds the $MAX_COOKIE_COUNT cookie limit."
            }
        }

        require(unique.isNotEmpty()) { "No valid cookies were found. Import a Netscape-format cookie file." }
        val cookies = unique.values.toList()
        val normalized = buildString {
            appendLine(HEADER)
            output.distinct().forEach(::appendLine)
        }
        return ParsedCookieFile(
            cookies = cookies,
            normalizedContent = normalized,
            domainCount = cookies.map { it.domain.lowercase(Locale.ROOT) }.distinct().size,
            expiredCookieCount = cookies.count { it.isExpired(nowMillis) },
        )
    }

    private fun parseFlag(value: String, line: Int, field: String): Boolean = when {
        value.equals("TRUE", true) -> true
        value.equals("FALSE", true) -> false
        else -> throw IllegalArgumentException("Invalid $field flag at line $line.")
    }

    private fun validDomain(value: String): Boolean {
        if (value.isBlank() || value.length > 255) return false
        val host = value.removePrefix(".")
        if (host.isBlank() || host.startsWith(".") || host.endsWith(".")) return false
        if (host.any { it.isWhitespace() || it.isISOControl() || it == '/' || it == '\\' }) return false
        val ascii = runCatching { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) }.getOrNull() ?: return false
        return ascii.length <= 253 && ascii.split('.').all { label ->
            label.isNotBlank() && label.length <= 63 &&
                label.first().isLetterOrDigit() && label.last().isLetterOrDigit()
        }
    }

    private companion object {
        const val MAX_NAME_LENGTH = 4_096
        const val MAX_VALUE_LENGTH = 1_000_000
        const val MAX_COMMENT_LENGTH = 4_096
    }
}
