package com.kirin.desktop.engine

import java.util.concurrent.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BilibiliRequestRecoveryTest {
    private data class FakeResult(val exitCode: Int, val output: String)

    private val sourceUrl = "https://www.bilibili.com/video/BV1Eepu6nEog?p=1"

    @Test
    fun recognizesOnlySupportedBilibiliHosts() {
        assertTrue(BilibiliRequestRecovery.handles("https://www.bilibili.com/video/BV1abc"))
        assertTrue(BilibiliRequestRecovery.handles("https://space.bilibili.com/12345"))
        assertTrue(BilibiliRequestRecovery.handles("https://b23.tv/short-link"))
        assertTrue(BilibiliRequestRecovery.handles("https://www.b23.tv/short-link"))

        assertFalse(BilibiliRequestRecovery.handles("https://www.bilibili.tv/video/test"))
        assertFalse(BilibiliRequestRecovery.handles("https://notbilibili.com.example.org/video/test"))
        assertFalse(BilibiliRequestRecovery.handles("https://bilibili.com.example.org/video/test"))
        assertFalse(BilibiliRequestRecovery.handles("https://youtu.be/example"))
    }

    @Test
    fun mirrorRetryPreservesFormatDownloaderCookiesAndExtractorOptions() = runBlocking {
        val original = listOf(
            "yt-dlp.exe",
            "--format", "100026+30280",
            "--downloader", "aria2c",
            "--cookies", "C:/private/cookies.txt",
            "--extractor-args", "bilibili:prefer_multi_flv=true",
            sourceUrl,
        )
        val attempts = mutableListOf<List<String>>()
        val retryMessages = mutableListOf<String>()

        val result = BilibiliRequestRecovery.execute(
            url = sourceUrl,
            command = original,
            pluginDirectory = "C:/Users/Test/AppData/Local/KirinDL/plugins/bilibili",
            succeeded = { it.exitCode == 0 },
            diagnostic = { it.output },
            onRetry = retryMessages::add,
        ) { args, observe ->
            attempts += args
            observe("[BiliBili] [KirinBilibili] backups=2 attempt=0 switched=0")
            if (attempts.size == 1) {
                observe("Got EOF from the server.")
                FakeResult(1, "Got EOF from the server.")
            } else {
                FakeResult(0, "download complete")
            }
        }

        assertEquals(0, result.exitCode)
        assertEquals(2, attempts.size)
        assertTrue(attempts.all { it.contains("--format") && it.contains("100026+30280") })
        assertTrue(attempts.all { it.contains("--downloader") && it.contains("aria2c") })
        assertTrue(attempts.all { it.contains("--cookies") && it.contains("C:/private/cookies.txt") })
        assertTrue(attempts.all { it.contains("--plugin-dirs") })
        assertTrue(attempts.all { it.contains("C:/Users/Test/AppData/Local/KirinDL/plugins/bilibili") })
        assertTrue(attempts.all { it.contains("--retries") && it.contains("2") })
        assertTrue(attempts.all { it.contains("--fragment-retries") && it.contains("2") })
        assertTrue(attempts.all { it.contains("--socket-timeout") && it.contains("20") })
        assertTrue(attempts.all { extractorArguments(it).contains("prefer_multi_flv=true") })
        assertTrue(extractorArguments(attempts.first()).contains("kirin_cdn_attempt=0"))
        assertTrue(extractorArguments(attempts.last()).contains("kirin_cdn_attempt=1"))
        assertEquals(1, retryMessages.size)
        assertTrue(retryMessages.single().contains("backup server 1/2"))
    }

    @Test
    fun failedTransfersAreBoundedToThreeExtractionsWhenTwoBackupsExist() = runBlocking {
        var calls = 0

        val error = assertFailsWith<BilibiliRecoveryException> {
            BilibiliRequestRecovery.execute(
                url = sourceUrl,
                command = listOf("yt-dlp.exe", sourceUrl),
                pluginDirectory = "C:/plugins",
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
            ) { _, observe ->
                calls++
                observe("[KirinBilibili] backups=2 attempt=" + (calls - 1))
                observe("Got EOF from the server.")
                FakeResult(1, "Got EOF from the server.")
            }
        }

        assertEquals(3, calls)
        assertEquals(3, error.attempts)
        assertTrue(error.message.orEmpty().contains("Got EOF"))
    }

    @Test
    fun missingBackupsAllowOneFreshExtractionOnly() = runBlocking {
        var calls = 0

        val error = assertFailsWith<BilibiliRecoveryException> {
            BilibiliRequestRecovery.execute(
                url = sourceUrl,
                command = listOf("yt-dlp.exe", sourceUrl),
                pluginDirectory = "C:/plugins",
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
            ) { _, observe ->
                calls++
                observe("[KirinBilibili] backups=0 attempt=" + (calls - 1))
                observe("Remote end closed connection without response")
                FakeResult(1, "Remote end closed connection without response")
            }
        }

        assertEquals(2, calls)
        assertEquals(2, error.attempts)
    }

    @Test
    fun nonRetryableFailuresDoNotTriggerAnotherExtraction() = runBlocking {
        val messages = listOf(
            "ERROR: HTTP Error 429: Too Many Requests",
            "Permission denied",
            "No space left on device",
            "Requested format is not available",
        )

        messages.forEach { message ->
            var calls = 0
            val result = BilibiliRequestRecovery.execute(
                url = sourceUrl,
                command = listOf("yt-dlp.exe", sourceUrl),
                pluginDirectory = "C:/plugins",
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
            ) { _, observe ->
                calls++
                observe("[KirinBilibili] backups=2 attempt=0")
                observe(message)
                FakeResult(1, message)
            }

            assertEquals(1, calls, message)
            assertEquals(1, result.exitCode, message)
        }
    }

    @Test
    fun transferFailureWithoutCurrentExtractionMarkerDoesNotRetry() = runBlocking {
        var calls = 0
        val result = BilibiliRequestRecovery.execute(
            url = sourceUrl,
            command = listOf("yt-dlp.exe", sourceUrl),
            pluginDirectory = "C:/plugins",
            succeeded = { it.exitCode == 0 },
            diagnostic = { it.output },
        ) { _, _ ->
            calls++
            FakeResult(1, "Got EOF from the server.")
        }

        assertEquals(1, calls)
        assertEquals(1, result.exitCode)
    }

    @Test
    fun aFailedRefreshCannotReuseThePreviousAttemptsMarker() = runBlocking {
        var calls = 0
        val error = assertFailsWith<IllegalStateException> {
            BilibiliRequestRecovery.execute(
                url = sourceUrl,
                command = listOf("yt-dlp.exe", sourceUrl),
                pluginDirectory = "C:/plugins",
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
            ) { _, observe ->
                calls++
                if (calls == 1) {
                    observe("[KirinBilibili] backups=2 attempt=0")
                    observe("Got EOF from the server.")
                    FakeResult(1, "Got EOF from the server.")
                } else {
                    FakeResult(1, "Unable to download JSON: HTTP Error 403")
                }
            }
        }

        assertEquals(2, calls)
        assertFalse(error is BilibiliRecoveryException)
        assertTrue(error.message.orEmpty().contains("HTTP Error 403"))
    }

    @Test
    fun cancellationIsNeverRetried() = runBlocking {
        var calls = 0
        val cancellation = CancellationException("task cancelled")

        val caught = assertFailsWith<CancellationException> {
            BilibiliRequestRecovery.execute<FakeResult>(
                url = sourceUrl,
                command = listOf("yt-dlp.exe", sourceUrl),
                pluginDirectory = "C:/plugins",
                succeeded = { it.exitCode == 0 },
                diagnostic = { it.output },
            ) { _, observe ->
                calls++
                observe("[KirinBilibili] backups=2 attempt=0")
                observe("Got EOF from the server.")
                throw cancellation
            }
        }

        assertSame(cancellation, caught)
        assertEquals(1, calls)
    }

    @Test
    fun unrelatedSitesAreExecutedWithoutBilibiliOptions() = runBlocking {
        val command = listOf("yt-dlp.exe", "--format", "best", "https://youtu.be/example")
        var calls = 0

        BilibiliRequestRecovery.execute(
            url = "https://youtu.be/example",
            command = command,
            pluginDirectory = "C:/plugins",
            succeeded = { it.exitCode == 0 },
            diagnostic = { it.output },
        ) { args, _ ->
            calls++
            assertEquals(command, args)
            FakeResult(0, "complete")
        }

        assertEquals(1, calls)
    }

    private fun extractorArguments(command: List<String>): String =
        command.indices.mapNotNull { index ->
            when {
                command[index] == "--extractor-args" && index + 1 < command.size ->
                    command[index + 1]
                command[index].startsWith("--extractor-args=") ->
                    command[index].substringAfter('=')
                else -> null
            }
        }.joinToString(";")
}
