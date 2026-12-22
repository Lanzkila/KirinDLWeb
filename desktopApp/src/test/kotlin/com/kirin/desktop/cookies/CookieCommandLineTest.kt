package com.kirin.desktop.cookies

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class CookieCommandLineTest {
    @Test
    fun addsActiveCookieFileImmediatelyAfterExecutable() {
        val command = listOf("yt-dlp.exe", "--dump-single-json", "https://youtube.com/watch?v=abcdefghijk")
        val cookieFile = Path.of("cookie jar.txt").toAbsolutePath().normalize()
        val result = CookieCommandLine.withCookieFile(command, Path.of("cookie jar.txt"))
        assertEquals(
            listOf(
                "yt-dlp.exe", "--cookies", cookieFile.toString(),
                "--dump-single-json", "https://youtube.com/watch?v=abcdefghijk",
            ),
            result,
        )
    }

    @Test
    fun explicitCookieArgumentTakesPrecedence() {
        val command = listOf("yt-dlp.exe", "--cookies", "manual.txt", "https://example.com")
        assertEquals(command, CookieCommandLine.withCookieFile(command, Path.of("active.txt")))
    }

    @Test
    fun noActiveProfileLeavesCommandUnchanged() {
        val command = listOf("yt-dlp.exe", "--dump-single-json", "https://example.com")
        assertEquals(command, CookieCommandLine.withCookieFile(command, null))
    }
}
