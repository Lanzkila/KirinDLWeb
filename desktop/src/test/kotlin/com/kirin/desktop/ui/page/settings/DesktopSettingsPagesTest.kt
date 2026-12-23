package com.kirin.desktop.settings

import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopAccentPreset
import com.kirin.desktop.diagnostics.DesktopDiagnostics
import com.kirin.desktop.engine.EngineStatus
import com.kirin.desktop.security.DesktopSecurityController
import com.kirin.desktop.security.DesktopSecuritySettings
import com.kirin.desktop.security.DesktopSecurityStore
import com.kirin.desktop.ui.locale.DesktopLocale
import com.kirin.desktop.ui.theme.DesktopKirinPalette
import java.nio.file.Files
import java.util.Locale
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSettingsPagesTest {

    @Test
    fun downloadTypePreferenceDefaultsForLegacySettingsAndRoundTrips() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        val legacySettings = json.decodeFromString<DesktopSettings>("{}")
        assertTrue(legacySettings.rememberPreviousMediaKind)
        assertFalse(legacySettings.highContrastEnabled)

        val noDefault = legacySettings.copy(rememberPreviousMediaKind = false)
        val restored = json.decodeFromString<DesktopSettings>(json.encodeToString(noDefault))
        assertFalse(restored.rememberPreviousMediaKind)
    }

    @Test
    fun kirinPaletteMatchesAndroidPresetStructureAndValidatesCustomHex() {
        assertEquals(23, DesktopKirinPalette.presetOrder.size)
        assertEquals("Follow theme", DesktopKirinPalette.label(DesktopAccentPreset.FOLLOW_THEME))
        assertEquals("Custom Light / Dark", DesktopKirinPalette.label(DesktopAccentPreset.CUSTOM))
        assertTrue(DesktopKirinPalette.isValidHexColor("#18BFEA"))
        assertTrue(DesktopKirinPalette.isValidHexColor("#FF18BFEA"))
        assertFalse(DesktopKirinPalette.isValidHexColor("#12FG00"))
        assertFalse(DesktopKirinPalette.isValidHexColor("#12345"))
    }

    @Test
    fun saltedPinIsVerifiedAndCorruptRecordCannotLockTheApp() {
        val directory = Files.createTempDirectory("kirin-security-pages")
        try {
            val store = DesktopSecurityStore(directory)
            val protected = store.withPin(DesktopSecuritySettings(), "0042")
                .copy(securityEnabled = true, lastAuthenticatedAt = 100_000L)
            store.save(protected)
            val restored = DesktopSecurityStore(directory).load()
            assertTrue(restored.securityEnabled)
            assertTrue(store.verifyPin(restored, "0042"))
            assertFalse(store.verifyPin(restored, "0043"))

            Files.writeString(
                directory.resolve("security.json"),
                """{"securityEnabled":true,"pinSalt":"","pinHash":""}""",
            )
            assertFalse(DesktopSecurityStore(directory).load().securityEnabled)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun securityControllerHonorsPinAndLaunchTimeout() {
        val directory = Files.createTempDirectory("kirin-security-controller")
        try {
            var now = 100_000L
            val controller = DesktopSecurityController(DesktopSecurityStore(directory)) { now }
            assertTrue(controller.enableWithPin("1234", "1234"))
            assertTrue(controller.isUnlocked)

            now += 5 * 60_000L
            val reopened = DesktopSecurityController(DesktopSecurityStore(directory)) { now }
            assertFalse(reopened.isUnlocked)
            assertFalse(reopened.unlock("0000"))
            assertTrue(reopened.unlock("1234"))
            assertTrue(reopened.isUnlocked)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun diagnosticsExcludePrivatePathsAndPinMaterial() {
        val report = DesktopDiagnostics.createReport(
            settings = DesktopSettings(
                outputDirectory = "C:/Users/private-user/Downloads/Secret",
                ytDlpExecutable = "C:/Users/private-user/tools/yt-dlp.exe",
            ),
            ytDlp = EngineStatus(true, "C:/Users/private-user/tools/yt-dlp.exe", "2026.12.01", "ready"),
            ffmpeg = EngineStatus(false, message = "not found"),
            aria2 = EngineStatus(false, message = "not found"),
            security = DesktopSecuritySettings(securityEnabled = true, pinSalt = "private-salt", pinHash = "private-hash"),
            osName = "Test OS",
            osVersion = "1.0",
            osArchitecture = "x64",
            javaVersion = "21",
            localeTag = "ms-MY",
            timeZone = "Asia/Kuala_Lumpur",
        )
        assertTrue(report.contains("yt-dlp: available (2026.12.01)"))
        assertTrue(report.contains("App lock enabled: true"))
        assertTrue(report.contains("Time zone: Asia/Kuala_Lumpur"))
        assertFalse(report.contains("private-user"))
        assertFalse(report.contains("Secret"))
        assertFalse(report.contains("private-salt"))
        assertFalse(report.contains("private-hash"))
    }

    @Test
    fun desktopLanguageChoicesMatchAndroidSupportedLocaleList() {
        assertEquals(47, DesktopLocale.supportedLocales.size)
        assertEquals(47, DesktopLocale.supportedLanguageTags.toSet().size)

        val englishSuggestions = DesktopLocale.suggestedLocales(
            listOf(Locale.forLanguageTag("en-AU")),
        ).map(DesktopLocale::tag)
        assertEquals(listOf("en-US"), englishSuggestions)

        val traditionalChineseSuggestions = DesktopLocale.suggestedLocales(
            listOf(Locale.forLanguageTag("zh-TW")),
        ).map(DesktopLocale::tag)
        assertEquals(listOf("zh-Hant"), traditionalChineseSuggestions)

        val remaining = DesktopLocale.otherLocales(
            DesktopLocale.suggestedLocales(listOf(Locale.forLanguageTag("en-AU"))),
        )
        assertEquals(46, remaining.size)
        assertEquals("Follow Windows / system", DesktopLocale.preferenceLabel(""))
    }

    @Test
    fun localeResolutionFallsBackToSystemWhenUnsetOrInvalid() {
        val system = Locale.forLanguageTag("en-GB")
        assertEquals(system, DesktopLocale.resolve("", system))
        assertEquals(Locale.forLanguageTag("ms-MY"), DesktopLocale.resolve("ms-MY", system))
        assertEquals(Locale.forLanguageTag("id-ID"), DesktopLocale.resolve("id-ID", system))
        assertEquals(system, DesktopLocale.resolve("%%%", system))
    }
}
