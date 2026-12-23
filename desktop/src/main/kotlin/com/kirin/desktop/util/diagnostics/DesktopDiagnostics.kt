package com.kirin.desktop.diagnostics

import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.engine.EngineStatus
import com.kirin.desktop.security.DesktopSecuritySettings
import java.time.ZoneId
import java.util.Locale

object DesktopDiagnostics {
    const val APP_VERSION = "3.2.7"

    fun createReport(
        settings: DesktopSettings,
        ytDlp: EngineStatus,
        ffmpeg: EngineStatus,
        aria2: EngineStatus,
        security: DesktopSecuritySettings,
        osName: String = System.getProperty("os.name").orEmpty(),
        osVersion: String = System.getProperty("os.version").orEmpty(),
        osArchitecture: String = System.getProperty("os.arch").orEmpty(),
        javaVersion: String = System.getProperty("java.version").orEmpty(),
        localeTag: String = Locale.getDefault(Locale.Category.FORMAT).toLanguageTag(),
        timeZone: String = ZoneId.systemDefault().id,
    ): String = buildString {
        appendLine("KirinDL Desktop diagnostics")
        appendLine("Application version: $APP_VERSION")
        appendLine("Operating system: ${safeLine(osName)} ${safeLine(osVersion)}")
        appendLine("Architecture: ${safeLine(osArchitecture)}")
        appendLine("Java runtime: ${safeLine(javaVersion)}")
        appendLine("Formatting locale: ${safeLine(localeTag)}")
        appendLine("Time zone: ${safeLine(timeZone)}")
        appendLine()
        appendLine("Engines")
        appendLine("yt-dlp: ${engineSummary(ytDlp)}")
        appendLine("FFmpeg: ${engineSummary(ffmpeg)}")
        appendLine("aria2: ${engineSummary(aria2)}")
        appendLine()
        appendLine("Settings")
        appendLine("Download directory configured: ${settings.outputDirectory.isNotBlank()}")
        appendLine("Custom yt-dlp path configured: ${settings.ytDlpExecutable.isNotBlank()}")
        appendLine("Custom FFmpeg path configured: ${settings.ffmpegExecutable.isNotBlank()}")
        appendLine("Custom aria2 path configured: ${settings.aria2Executable.isNotBlank()}")
        appendLine("Aria2 enabled: ${settings.aria2Enabled}")
        appendLine("Force IPv4: ${settings.forceIpv4}")
        appendLine("TLS certificate checks disabled: ${settings.disableCertificateCheck}")
        appendLine("Saved cookie profiles enabled: ${settings.useCookieProfiles}")
        appendLine("App lock enabled: ${security.securityEnabled}")
        appendLine()
        appendLine("Privacy")
        appendLine("No cookie values, PIN material, download URLs, output paths or profile contents are included.")
    }

    private fun engineSummary(status: EngineStatus): String {
        val state = if (status.available) "available" else "not available"
        val version = status.version?.takeIf(String::isNotBlank)?.let { " (${safeLine(it)})" }.orEmpty()
        return state + version
    }

    private fun safeLine(value: String): String =
        value.replace('\r', ' ').replace('\n', ' ').take(180)
}
