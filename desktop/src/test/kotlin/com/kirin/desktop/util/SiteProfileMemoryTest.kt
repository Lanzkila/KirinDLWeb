package com.kirin.desktop.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SiteProfileMemoryTest {
    @Test
    fun detectsAndroidEquivalentSiteProfiles() {
        assertEquals(
            DesktopSiteProfile("youtube", "YouTube"),
            SiteProfileMemory.detect("https://www.youtube.com/watch?v=sample"),
        )
        assertEquals(
            DesktopSiteProfile("bilibili", "Bilibili"),
            SiteProfileMemory.detect("https://b23.tv/abc123"),
        )
        assertEquals(
            DesktopSiteProfile("x", "X / Twitter"),
            SiteProfileMemory.detect("https://mobile.twitter.com/example/status/1"),
        )
    }

    @Test
    fun detectsOtherValidHostsWithoutTreatingThemAsUnsafe() {
        assertEquals(
            DesktopSiteProfile("host_example_com", "example.com"),
            SiteProfileMemory.detect("https://example.com/watch?v=1"),
        )
    }

    @Test
    fun rejectsNonHttpAndCredentialBearingUrls() {
        assertNull(SiteProfileMemory.detect("javascript:alert(1)"))
        assertNull(SiteProfileMemory.detect("file:///C:/video.mp4"))
        assertNull(SiteProfileMemory.detect("https://user:password@example.com/video"))
        assertNull(SiteProfileMemory.detect("not a URL"))
    }

    @Test
    fun extractsFirstHttpUrlFromSharedClipboardText() {
        assertEquals(
            "https://youtu.be/abcdefghijk?si=share",
            SiteProfileMemory.firstHttpUrl(
                "Shared from app\nWatch this: https://youtu.be/abcdefghijk?si=share\nThanks",
            ),
        )
        assertNull(SiteProfileMemory.firstHttpUrl("no media URL here"))
        assertNull(SiteProfileMemory.firstHttpUrl("javascript:alert(1)"))
    }
}
