package com.kirin.desktop.engine

import java.net.URI
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class BilibiliRecoveryException(
    val attempts: Int,
    cause: Throwable,
) : IllegalStateException(
    "Bilibili transfer failed after " + attempts + " attempts.\n" +
        (cause.message ?: "The transfer could not be completed."),
    cause,
)

/**
 * Bilibili-only alternate-stream recovery for normal media downloads.
 *
 * Each retry starts a fresh extraction so signed stream URLs are refreshed. Existing format,
 * downloader, cookie, output and extractor options are retained.
 */
internal object BilibiliRequestRecovery {
    private const val MAX_BACKUP_ATTEMPT = 2
    private const val MAX_DIAGNOSTIC_CHARS = 8_000
    private val mirrorMarker = Regex("\\[KirinBilibili] backups=(\\d+)")

    suspend fun <T> execute(
        url: String,
        command: List<String>,
        pluginDirectory: String,
        succeeded: (T) -> Boolean,
        diagnostic: (T) -> String,
        onRetry: (String) -> Unit = {},
        runRequest: suspend (List<String>, (String) -> Unit) -> T,
    ): T {
        if (!handles(url)) return runRequest(command) {}

        val baseCommand = prepareBaseCommand(command, pluginDirectory)
        var availableMirrors = -1
        var lastFailure: Throwable? = null

        for (attempt in 0..MAX_BACKUP_ATTEMPT) {
            currentCoroutineContext().ensureActive()

            var extractedThisAttempt = false
            var observedTransferFailure = false
            var observedNonRetryableFailure = false
            val attemptCommand = withAttempt(baseCommand, attempt)

            if (attempt > 0) {
                runCatching {
                    onRetry(
                        if (availableMirrors >= attempt) {
                            "Retrying Bilibili with backup server " + attempt + "/2..."
                        } else {
                            "Retrying Bilibili with a refreshed video URL..."
                        },
                    )
                }
            }

            try {
                val result = runRequest(attemptCommand) { line ->
                    mirrorMarker.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { count ->
                        extractedThisAttempt = true
                        availableMirrors = maxOf(availableMirrors, count.coerceIn(0, MAX_BACKUP_ATTEMPT))
                    }
                    observedTransferFailure = observedTransferFailure || isTransferFailure(line)
                    observedNonRetryableFailure = observedNonRetryableFailure || isNonRetryableFailure(line)
                }

                if (succeeded(result)) return result

                val message = diagnostic(result).takeLast(MAX_DIAGNOSTIC_CHARS)
                val nonRetryable = observedNonRetryableFailure || isNonRetryableFailure(message)
                val transferFailed = observedTransferFailure || isTransferFailure(message)

                // A retry is safe only when this exact extraction exposed the mirror metadata
                // and its failure is a transport failure rather than a format/storage error.
                if (!extractedThisAttempt || nonRetryable || !transferFailed) return result

                lastFailure = IllegalStateException(
                    message.ifBlank { "Bilibili stream transfer failed." },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (interrupted: InterruptedException) {
                throw interrupted
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                val message = error.message.orEmpty().takeLast(MAX_DIAGNOSTIC_CHARS)
                val nonRetryable = observedNonRetryableFailure || isNonRetryableFailure(message)
                val transferFailed = observedTransferFailure || isTransferFailure(message)

                if (!extractedThisAttempt || nonRetryable || !transferFailed) throw error
                lastFailure = error
            }

            if (attempt == MAX_BACKUP_ATTEMPT ||
                (attempt == 1 && availableMirrors < MAX_BACKUP_ATTEMPT)
            ) {
                throw BilibiliRecoveryException(attempt + 1, lastFailure ?: IllegalStateException(
                    "Bilibili transfer failed without a recoverable diagnostic.",
                ))
            }
        }

        throw IllegalStateException("Unreachable Bilibili recovery state.")
    }

    fun handles(url: String): Boolean {
        val host = runCatching {
            URI(url.trim()).host.orEmpty().lowercase(Locale.ROOT)
        }.getOrDefault("")

        // bilibili.tv uses a separate international extractor and is intentionally excluded.
        return host == "b23.tv" || host.endsWith(".b23.tv") ||
            host == "bilibili.com" || host.endsWith(".bilibili.com")
    }

    private fun prepareBaseCommand(command: List<String>, pluginDirectory: String): List<String> {
        require(pluginDirectory.isNotBlank()) { "Bilibili plugin directory is required." }
        val additions = mutableListOf<String>()

        if (!hasOptionValue(command, "--plugin-dirs", pluginDirectory)) {
            additions += listOf("--plugin-dirs", pluginDirectory)
        }
        if (!hasOption(command, "--retries")) additions += listOf("--retries", "2")
        if (!hasOption(command, "--fragment-retries")) additions += listOf("--fragment-retries", "2")
        if (!hasOption(command, "--socket-timeout")) additions += listOf("--socket-timeout", "20")

        val retrySleepValues = optionValues(command, "--retry-sleep")
        if (retrySleepValues.none { it.startsWith("http:", ignoreCase = true) }) {
            additions += listOf("--retry-sleep", "http:exp=1:4")
        }
        if (retrySleepValues.none { it.startsWith("fragment:", ignoreCase = true) }) {
            additions += listOf("--retry-sleep", "fragment:exp=1:4")
        }

        val prepared = command.toMutableList()
        insertBeforeUrl(prepared, additions)
        return prepared
    }

    private fun withAttempt(command: List<String>, attempt: Int): List<String> {
        val retained = mutableListOf<String>()
        val rawExtractorArguments = mutableListOf<String>()
        var index = 0

        while (index < command.size) {
            val current = command[index]
            when {
                current == "--extractor-args" && index + 1 < command.size -> {
                    rawExtractorArguments += command[index + 1]
                    index += 2
                }
                current.startsWith("--extractor-args=") -> {
                    rawExtractorArguments += current.substringAfter('=')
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

        rawExtractorArguments.forEach { argument ->
            val separator = argument.indexOf(':')
            if (separator <= 0) {
                passthrough += argument
            } else {
                val extractor = argument.substring(0, separator).trim().lowercase(Locale.ROOT)
                val options = grouped.getOrPut(extractor) { linkedMapOf() }
                argument.substring(separator + 1)
                    .split(';')
                    .filter(String::isNotBlank)
                    .forEach { option ->
                        options[normalizeKey(option.substringBefore('='))] = option.trim()
                    }
            }
        }

        grouped.getOrPut("bilibili") { linkedMapOf() }["kirin_cdn_attempt"] =
            "kirin_cdn_attempt=" + attempt

        val mergedArguments = buildList {
            grouped.forEach { (extractor, options) ->
                if (options.isNotEmpty()) {
                    add("--extractor-args")
                    add(extractor + ":" + options.values.joinToString(";"))
                }
            }
            passthrough.forEach { argument ->
                add("--extractor-args")
                add(argument)
            }
        }

        insertBeforeUrl(retained, mergedArguments)
        return retained
    }

    private fun optionValues(command: List<String>, option: String): List<String> {
        val values = mutableListOf<String>()
        var index = 0
        while (index < command.size) {
            when {
                command[index] == option && index + 1 < command.size -> {
                    values += command[index + 1]
                    index += 2
                }
                command[index].startsWith(option + "=") -> {
                    values += command[index].substringAfter('=')
                    index++
                }
                else -> index++
            }
        }
        return values
    }

    private fun hasOption(command: List<String>, option: String): Boolean =
        command.any { it == option || it.startsWith(option + "=") }

    private fun hasOptionValue(command: List<String>, option: String, value: String): Boolean =
        optionValues(command, option).any { it == value }

    private fun insertBeforeUrl(command: MutableList<String>, values: List<String>) {
        if (values.isEmpty()) return
        val position = command.indexOfLast {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        }.let { if (it < 0) command.size else it }
        command.addAll(position, values)
    }

    private fun normalizeKey(key: String): String =
        key.trim().lowercase(Locale.ROOT).replace('-', '_')

    private fun isNonRetryableFailure(message: String): Boolean {
        val value = message.lowercase(Locale.ROOT)
        return listOf(
            "no space left",
            "permission denied",
            "http error 429",
            "http error 451",
            "requested format is not available",
            "postprocessing:",
        ).any(value::contains)
    }

    private fun isTransferFailure(message: String): Boolean {
        val value = message.lowercase(Locale.ROOT)
        return listOf(
            "got eof from the server",
            "remote end closed connection",
            "remotedisconnected",
            "incompleteread",
            "more expected",
            "connection reset",
            "connection aborted",
            "timed out",
            "http error 403",
            "http error 410",
            "http error 5",
        ).any(value::contains)
    }
}
