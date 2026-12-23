package com.kirin.desktop.cookies

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NetscapeCookieParserTest {
    @Test
    fun parsesHttpOnlySessionAndPersistentCookies() {
        val content = """
            # Netscape HTTP Cookie File
            .youtube.com	TRUE	/	TRUE	0	SESSION_ID	session-value
            #HttpOnly_.youtube.com	TRUE	/	TRUE	4102444800	SAPISID	persistent-value
        """.trimIndent()
        val result = NetscapeCookieParser.parse(content, nowMillis = 1_700_000_000_000L)
        assertEquals(2, result.cookies.size)
        assertEquals(1, result.domainCount)
        assertEquals(0, result.expiredCookieCount)
        assertTrue(result.cookies.last().httpOnly)
        assertTrue(result.normalizedContent.startsWith("# Netscape HTTP Cookie File"))
        assertEquals(1, result.normalizedContent.lineSequence().count { it == "# Netscape HTTP Cookie File" })
    }

    @Test
    fun rejectsMalformedRowsAndUnsafeDomains() {
        assertFailsWith<IllegalArgumentException> {
            NetscapeCookieParser.parse("# Netscape HTTP Cookie File\nbad row")
        }
        assertFailsWith<IllegalArgumentException> {
            NetscapeCookieParser.parse(".bad domain\tTRUE\t/\tTRUE\t0\tname\tvalue")
        }
        assertFailsWith<IllegalArgumentException> {
            NetscapeCookieParser.parse(".example.com\tMAYBE\t/\tTRUE\t0\tname\tvalue")
        }
    }

    @Test
    fun deduplicatesAndCountsExpiredCookies() {
        val row = ".example.com\tTRUE\t/\tFALSE\t1\tname\tvalue"
        val parsed = NetscapeCookieParser.parse("$row\n$row", nowMillis = 2_000L)
        assertEquals(1, parsed.cookies.size)
        assertEquals(1, parsed.expiredCookieCount)
    }
}
