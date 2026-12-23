package com.kirin.desktop.ui.locale

import java.util.Locale

object DesktopLocale {
    private val systemFormatLocale = Locale.getDefault(Locale.Category.FORMAT)

    fun resolve(tag: String, systemLocale: Locale = systemFormatLocale): Locale {
        if (tag.isBlank()) return systemLocale
        val selected = Locale.forLanguageTag(tag)
        return selected.takeIf { it.language.isNotBlank() && it.language != "und" } ?: systemLocale
    }

    fun apply(tag: String) {
        Locale.setDefault(Locale.Category.FORMAT, resolve(tag))
    }
}
