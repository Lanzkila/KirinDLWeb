package com.kirin.desktop.cookies

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CookieProfilesStoreTest {
    private val content = """
        # Netscape HTTP Cookie File
        .youtube.com	TRUE	/	TRUE	4102444800	SESSION_ID	session-value
    """.trimIndent()

    @Test
    fun importsActivatesRenamesExportsAndDeletes() {
        val store = CookieProfilesStore(Files.createTempDirectory("kirin-cookie-profiles"))
        val profile = store.importProfile("Main account", content)
        assertEquals(profile.id, store.getActiveProfile()?.id)
        assertTrue(store.getActiveCookieFile()?.let { Files.isRegularFile(it) } == true)
        assertEquals(1, store.loadProfiles().single().cookieCount)
        val profileIndex = directory.resolve("cookie-profiles/profiles.json")
        assertTrue(Files.readString(profileIndex).contains(profile.id))
        assertTrue(!Files.readString(profileIndex).contains("session-value"))

        store.renameProfile(profile.id, "Personal")
        assertEquals("Personal", store.loadProfiles().single().name)

        val export = Files.createTempDirectory("kirin-cookie-export").resolve("cookies.txt")
        store.exportProfile(profile.id, export)
        assertTrue(Files.readString(export).contains("SESSION_ID"))

        store.deleteProfile(profile.id)
        assertNull(store.getActiveProfile())
        assertTrue(store.loadProfiles().isEmpty())
    }

    @Test
    fun deletingActiveProfileSelectsAnotherRemainingProfile() {
        val store = CookieProfilesStore(Files.createTempDirectory("kirin-cookie-next"))
        val first = store.importProfile("First", content)
        val second = store.importProfile("Second", content)
        store.setActiveProfile(second.id)
        store.deleteProfile(second.id)
        assertEquals(first.id, store.getActiveProfile()?.id)
    }
}
