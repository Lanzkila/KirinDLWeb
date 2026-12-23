package com.kirin.desktop.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class YouTubeRequestRecoveryTest {
    private data class FakeResult(val exitCode: Int, val message: String)
    private val url = "https://youtu.be/xcSURfABiUw"
    private fun challenge() = FakeResult(1, "ERROR: Sign in to confirm you are not a bot. Use --cookies")

    @Test
    fun successRunsOnlyOnce() = runBlocking {
        var calls = 0
        val result = YouTubeRequestRecovery.execute(
            url,
            listOf("yt-dlp.exe", "--format", "137+140", url),
            { it.exitCode == 0 },
            { it.message },
        ) {
            calls++
            FakeResult(0, "ok")
        }
        assertEquals("ok", result.message)
        assertEquals(1, calls)
    }

    @Test
    fun fallbackClientPreservesFormatAndOtherExtractorArguments() = runBlocking {
        val source = listOf(
            "yt-dlp.exe",
            "--format", "137+140",
            "--extractor-args", "youtube:max_comments=10,all,all,all;comment_sort=top",
            "--extractor-args", "twitter:api=syndication",
            url,
        )
        var calls = 0
        val result = YouTubeRequestRecovery.execute(
            url, source, { it.exitCode == 0 }, { it.message },
        ) { retry ->
            calls++
            if (calls == 1) return@execute challenge()
            assertTrue(retry.contains("-4"))
            assertTrue(retry.contains("--format"))
            assertTrue(retry.contains("137+140"))
            assertTrue(retry.any {
                it.startsWith("youtube:") &&
                    it.contains("max_comments=10,all,all,all") &&
                    it.contains("comment_sort=top") &&
                    it.contains("player_client=default,web_safari,web_embedded")
            })
            assertTrue(retry.contains("twitter:api=syndication"))
            FakeResult(0, "recovered")
        }
        assertEquals("recovered", result.message)
        assertEquals(2, calls)
    }

    @Test
    fun directVideoGuestRetryKeepsOriginalCookiePath() = runBlocking {
        val source = listOf("yt-dlp.exe", "--cookies", "C:/private/cookies.txt", "--no-playlist", url)
        var calls = 0
        val result = YouTubeRequestRecovery.execute(
            url, source, { it.exitCode == 0 }, { it.message },
        ) { retry ->
            calls++
            if (calls < 3) challenge()
            else {
                assertTrue(retry.contains("--cookies"))
                assertTrue(retry.contains("C:/private/cookies.txt"))
                assertTrue(retry.contains("--no-cookies"))
                FakeResult(0, "public video")
            }
        }
        assertEquals("public video", result.message)
        assertEquals(3, calls)
    }

    @Test
    fun playlistDoesNotRetryAsGuest() = runBlocking {
        val playlist = "https://www.youtube.com/playlist?list=private"
        var calls = 0
        val result = YouTubeRequestRecovery.execute(
            playlist,
            listOf("yt-dlp.exe", "--cookies", "C:/private/cookies.txt", playlist),
            { it.exitCode == 0 },
            { it.message },
        ) {
            calls++
            challenge()
        }
        assertEquals(2, calls)
        assertTrue(result.message.contains("bot"))
    }

    @Test
    fun deceptiveHostDoesNotTriggerRecovery() = runBlocking {
        val fake = "https://youtube.com.example.com/watch?v=xcSURfABiUw"
        var calls = 0
        YouTubeRequestRecovery.execute(
            fake, listOf("yt-dlp.exe", fake), { it.exitCode == 0 }, { it.message },
        ) {
            calls++
            challenge()
        }
        assertEquals(1, calls)
    }

    @Test
    fun explicitPlayerClientIsNotOverwritten() = runBlocking {
        val source = listOf("yt-dlp.exe", "--extractor-args", "youtube:player_client=tv", url)
        var calls = 0
        val result = YouTubeRequestRecovery.execute(
            url, source, { it.exitCode == 0 }, { it.message },
        ) { retry ->
            calls++
            if (calls == 1) return@execute challenge()
            assertTrue(retry.contains("-4"))
            assertTrue(retry.contains("youtube:player_client=tv"))
            assertFalse(retry.any { it.contains("player_client=default") })
            FakeResult(0, "success")
        }
        assertEquals("success", result.message)
        assertEquals(2, calls)
    }

    @Test
    fun cancellationIsPropagatedWithoutRetry() = runBlocking {
        val cancellation = CancellationException("cancelled")
        var calls = 0
        val failure = runCatching {
            YouTubeRequestRecovery.execute<FakeResult>(
                url,
                listOf("yt-dlp.exe", url),
                { it.exitCode == 0 },
                { it.message },
            ) {
                calls++
                throw cancellation
            }
        }.exceptionOrNull()
        assertSame(cancellation, failure)
        assertIs<CancellationException>(failure)
        assertEquals(1, calls)
    }
}
