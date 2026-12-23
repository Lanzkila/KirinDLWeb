package com.kirin.desktop.engine

import com.kirin.desktop.data.DesktopSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YtDlpNetworkArgumentsTest {
    private val command = listOf("yt-dlp.exe", "--no-playlist", "https://example.com/video")

    @Test
    fun defaultsLeaveCommandUnchanged() {
        assertEquals(command, YtDlpNetworkArguments.applyGeneral(command, DesktopSettings()))
        assertEquals(command, YtDlpNetworkArguments.applyDownload(command, DesktopSettings(), null))
    }

    @Test
    fun generalOptionsGoBeforeUrl() {
        val result = YtDlpNetworkArguments.applyGeneral(command,
            DesktopSettings(forceIpv4 = true, disableCertificateCheck = true))
        val urlIndex = result.indexOf("https://example.com/video")
        assertTrue(result.indexOf("-4") in 0 until urlIndex)
        assertTrue(result.indexOf("--no-check-certificate") in 0 until urlIndex)
    }

    @Test
    fun explicitIpv6TakesPrecedence() {
        val source = listOf("yt-dlp.exe", "-6", "https://example.com/video")
        val result = YtDlpNetworkArguments.applyGeneral(source, DesktopSettings(forceIpv4 = true))
        assertTrue(result.contains("-6"))
        assertFalse(result.contains("-4"))
    }

    @Test
    fun downloadSpeedFragmentsAndAria2UseSeparateArguments() {
        val settings = DesktopSettings(rateLimitEnabled = true, maxDownloadRateKbps = 512,
            concurrentFragments = 12, aria2Enabled = true, aria2Connections = 8)
        val result = YtDlpNetworkArguments.applyDownload(command, settings, "C:/Kirin Tools/aria2c.exe")
        assertTrue(result.containsAll(listOf("--limit-rate", "512K")))
        assertTrue(result.containsAll(listOf("--concurrent-fragments", "12")))
        assertTrue(result.containsAll(listOf("--downloader", "http,https,ftp,ftps:C:/Kirin Tools/aria2c.exe")))
        assertTrue(result.contains("--external-downloader-args"))
        assertTrue(result.any { it.startsWith("aria2c:-x 8 -s 8") })
        assertFalse(result.any { it.contains('"') })
    }

    @Test
    fun aria2RequiresAnExecutable() {
        assertFailsWith<IllegalArgumentException> {
            YtDlpNetworkArguments.applyDownload(command, DesktopSettings(aria2Enabled = true), null)
        }
    }
}
