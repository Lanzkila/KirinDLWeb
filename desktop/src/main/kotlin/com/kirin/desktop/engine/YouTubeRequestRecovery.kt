package com.kirin.desktop.engine

import java.net.URI
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Bounded YouTube-only recovery. User formats, playlist and cookie choices are retained. */
internal object YouTubeRequestRecovery {
    private const val FALLBACK_CLIENTS = "default,web_safari,web_embedded"
    private val ipOptions = listOf("-4", "--force-ipv4", "-6", "--force-ipv6")

    suspend fun <T> execute(
        url: String?,
        command: List<String>,
        succeeded: (T) -> Boolean,
        diagnostic: (T) -> String,
        runRequest: suspend (List<String>) -> T,
    ): T {
        val first = runRequest(command)
        if (succeeded(first) || !isYouTubeUrl(url.orEmpty())) return first
        val firstMessage = diagnostic(first)
        if (!isRecoverable(firstMessage)) return first

        currentCoroutineContext().ensureActive()
        val explicitClient = hasPlayerClient(command)
        val addIpv4 = isBotChallenge(firstMessage) && !hasAnyOption(command, ipOptions)
        val retry = command.toMutableList()
        if (!explicitClient) {
            val merged = mergeFallbackClient(retry)
            retry.clear()
            retry.addAll(merged)
        }
        if (addIpv4 && !hasAnyOption(retry, ipOptions)) insertBeforeUrl(retry, listOf("-4"))

        var last = first
        if (!explicitClient || addIpv4) {
            currentCoroutineContext().ensureActive()
            last = runRequest(retry)
            if (succeeded(last)) return last
            if (addIpv4 && isNetworkFailure(diagnostic(last))) return first
        }

        if (hasCookieFile(retry) &&
            isBotChallenge(diagnostic(last)) &&
            isDirectVideo(url.orEmpty(), hasNoPlaylist(retry))
        ) {
            currentCoroutineContext().ensureActive()
            val guest = retry.toMutableList()
            if (!hasOption(guest, "--no-cookies")) insertBeforeUrl(guest, listOf("--no-cookies"))
            last = runRequest(guest)
        }
        return last
    }

    fun isYouTubeUrl(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
    }

    fun verificationGuidance(url: String, error: String, cookieProfilesEnabled: Boolean): String? {
        if (!isYouTubeUrl(url) || !isBotChallenge(error)) return null
        return if (cookieProfilesEnabled) {
            "YouTube requires session verification. Open Cookie Profiles, activate a valid YouTube Netscape cookie profile, and retry. Check that the saved session has not expired."
        } else {
            "YouTube requires session verification. Enable Use saved cookie profile in Settings > Network, activate a valid YouTube Netscape cookie profile, and retry."
        }
    }

    private fun isBotChallenge(message: String) =
        message.contains("sign in to confirm", true) && message.contains("bot", true)
    private fun isRecoverable(message: String) =
        isBotChallenge(message) || message.contains("HTTP Error 403", true) ||
            message.contains("The page needs to be reloaded", true) ||
            message.contains("Requested format is not available", true)
    private fun isNetworkFailure(message: String): Boolean {
        val value = message.lowercase(Locale.ROOT)
        return listOf("timed out", "unable to connect", "connection reset", "network is unreachable",
            "failed to establish", "http error 5").any(value::contains)
    }

    private fun hasPlayerClient(command: List<String>) = extractorArguments(command).any { argument ->
        val colon = argument.indexOf(':')
        colon > 0 && argument.substring(0, colon).trim().equals("youtube", true) &&
            argument.substring(colon + 1).split(';').any {
                normalizeKey(it.substringBefore('=')) == "player_client"
            }
    }

    private fun mergeFallbackClient(command: List<String>): List<String> {
        if (hasPlayerClient(command)) return command
        val retained = mutableListOf<String>()
        val raw = mutableListOf<String>()
        var index = 0
        while (index < command.size) {
            val current = command[index]
            when {
                current == "--extractor-args" && index + 1 < command.size -> {
                    raw += command[index + 1]
                    index += 2
                }
                current.startsWith("--extractor-args=") -> {
                    raw += current.substringAfter('=')
                    index++
                }
                else -> {
                    retained += current
                    index++
                }
            }
        }
        val grouped = linkedMapOf<String, LinkedHashMap<String, String>>()
        val passthrough = mutableListOf<String>()
        raw.forEach { argument ->
            val colon = argument.indexOf(':')
            if (colon <= 0) passthrough += argument
            else {
                val extractor = argument.substring(0, colon).trim().lowercase(Locale.ROOT)
                val options = grouped.getOrPut(extractor) { linkedMapOf() }
                argument.substring(colon + 1).split(';').filter(String::isNotBlank).forEach { option ->
                    options[normalizeKey(option.substringBefore('='))] = option.trim()
                }
            }
        }
        grouped.getOrPut("youtube") { linkedMapOf() }["player_client"] = "player_client=$FALLBACK_CLIENTS"
        val merged = buildList {
            grouped.forEach { (extractor, options) ->
                if (options.isNotEmpty()) {
                    add("--extractor-args")
                    add(extractor + ":" + options.values.joinToString(";"))
                }
            }
            passthrough.forEach {
                add("--extractor-args")
                add(it)
            }
        }
        insertBeforeUrl(retained, merged)
        return retained
    }

    private fun extractorArguments(command: List<String>): List<String> {
        val result = mutableListOf<String>()
        var index = 0
        while (index < command.size) {
            when {
                command[index] == "--extractor-args" && index + 1 < command.size -> {
                    result += command[index + 1]
                    index += 2
                }
                command[index].startsWith("--extractor-args=") -> {
                    result += command[index].substringAfter('=')
                    index++
                }
                else -> index++
            }
        }
        return result
    }

    private fun hasCookieFile(command: List<String>) = command.indices.any { index ->
        (command[index] == "--cookies" && index + 1 < command.size && command[index + 1].isNotBlank()) ||
            (command[index].startsWith("--cookies=") && command[index].substringAfter('=').isNotBlank())
    }
    private fun hasNoPlaylist(command: List<String>) = hasOption(command, "--no-playlist")
    private fun isDirectVideo(url: String, noPlaylist: Boolean): Boolean = runCatching {
        val uri = URI(url.trim())
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        val query = uri.rawQuery.orEmpty().split('&')
        if (!noPlaylist && query.any { it.substringBefore('=') == "list" }) return@runCatching false
        val path = uri.path.orEmpty().trim('/').split('/')
        val id = when {
            host == "youtu.be" && path.size == 1 -> path[0]
            (host == "youtube.com" || host.endsWith(".youtube.com")) && path == listOf("watch") ->
                query.firstOrNull { it.startsWith("v=") }?.substringAfter('=')
            (host == "youtube.com" || host.endsWith(".youtube.com")) &&
                path.size == 2 && path[0] in listOf("shorts", "embed", "live", "v") -> path[1]
            else -> null
        }
        id != null && id.length == 11 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }.getOrDefault(false)
    private fun normalizeKey(key: String) = key.trim().lowercase(Locale.ROOT).replace('-', '_')
    private fun hasAnyOption(command: List<String>, options: List<String>) = options.any { hasOption(command, it) }
    private fun hasOption(command: List<String>, option: String) =
        command.any { it == option || it.startsWith("$option=") }
    private fun insertBeforeUrl(command: MutableList<String>, values: List<String>) {
        val position = command.indexOfLast { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .let { if (it < 0) command.size else it }
        command.addAll(position, values)
    }
}
