package com.kirin.desktop.cookies

import java.nio.file.Path

internal object CookieCommandLine {
    fun withCookieFile(command: List<String>, cookieFile: Path?): List<String> {
        require(command.isNotEmpty()) { "yt-dlp command cannot be empty." }
        if (cookieFile == null || command.any { it == "--cookies" || it == "--cookies-from-browser" }) {
            return command
        }
        val absoluteCookieFile = cookieFile.toAbsolutePath().normalize().toString()
        return buildList(command.size + 2) {
            add(command.first())
            add("--cookies")
            add(absoluteCookieFile)
            addAll(command.drop(1))
        }
    }
}
