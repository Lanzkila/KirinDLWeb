package com.kirin.desktop.ui.locale

import java.util.Locale

object DesktopLocale {
    const val TRANSLATION_URL = "https://hosted.weblate.org/engage/seal/"

    private val systemFormatLocale = Locale.getDefault(Locale.Category.FORMAT)

    val supportedLanguageTags: List<String> = listOf(
        "ar", "az", "eu", "be", "bn", "ca", "zh-Hans", "zh-Hant",
        "hr", "cs", "da", "nl", "en-US", "fil", "fr", "de",
        "el", "he", "hi", "hu", "id", "it", "ja", "kn",
        "km", "ko", "ms", "ml", "mn", "nb", "nn", "fa",
        "pl", "pt", "pt-PT", "pt-BR", "pa", "ru", "sr", "si",
        "es", "sv", "ta", "th", "tr", "uk", "vi",
    )

    val supportedLocales: List<Locale> =
        supportedLanguageTags.map(Locale::forLanguageTag)

    fun systemLocale(): Locale = systemFormatLocale

    fun resolve(tag: String, systemLocale: Locale = systemFormatLocale): Locale {
        if (tag.isBlank()) return systemLocale
        val selected = Locale.forLanguageTag(tag)
        return selected.takeIf { it.language.isNotBlank() && it.language != "und" } ?: systemLocale
    }

    fun tag(locale: Locale): String = locale.toLanguageTag()

    fun displayName(locale: Locale): String =
        locale.getDisplayName(locale).ifBlank { locale.toLanguageTag() }

    fun preferenceLabel(tag: String): String =
        if (tag.isBlank()) "Follow Windows / system" else displayName(resolve(tag))

    fun suggestedLocales(
        systemLocales: List<Locale> = listOf(systemFormatLocale),
    ): List<Locale> = supportedLocales.filter { candidate ->
        systemLocales.any { system -> matchesLanguageAndScript(candidate, system) }
    }

    fun otherLocales(suggested: List<Locale>): List<Locale> =
        supportedLocales.filterNot { it in suggested }

    private fun matchesLanguageAndScript(candidate: Locale, desired: Locale): Boolean {
        if (candidate.language.isBlank() || candidate.language != desired.language) return false

        val candidateScript = likelyScript(candidate)
        val desiredScript = likelyScript(desired)
        return candidateScript.isBlank() || desiredScript.isBlank() ||
            candidateScript.equals(desiredScript, ignoreCase = true)
    }

    private fun likelyScript(locale: Locale): String {
        if (locale.script.isNotBlank()) return locale.script
        if (locale.language != "zh") return ""
        return when (locale.country.uppercase(Locale.ROOT)) {
            "TW", "HK", "MO" -> "Hant"
            "CN", "SG" -> "Hans"
            else -> ""
        }
    }

    fun apply(tag: String) {
        Locale.setDefault(Locale.Category.FORMAT, resolve(tag))
    }
}
