package com.kirin.desktop.util

import java.net.URI
import java.util.Locale

data class DesktopSiteProfile(
    val key: String,
    val label: String,
)

object SiteProfileMemory {
    private val urlPattern = Regex("""(?i)https?://[^\s<>"']+""")

    fun detect(url: String): DesktopSiteProfile? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
        if (uri.userInfo != null) return null

        val host = uri.host
            ?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")
            ?.trimEnd('.')
            ?.takeIf(String::isNotBlank)
            ?: return null

        return when {
            host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ->
                DesktopSiteProfile("youtube", "YouTube")
            host == "b23.tv" || host == "bilibili.com" || host.endsWith(".bilibili.com") ||
                host == "bilibili.tv" || host.endsWith(".bilibili.tv") ->
                DesktopSiteProfile("bilibili", "Bilibili")
            host == "tiktok.com" || host.endsWith(".tiktok.com") ->
                DesktopSiteProfile("tiktok", "TikTok")
            host == "instagram.com" || host.endsWith(".instagram.com") ->
                DesktopSiteProfile("instagram", "Instagram")
            host == "x.com" || host.endsWith(".x.com") ||
                host == "twitter.com" || host.endsWith(".twitter.com") ->
                DesktopSiteProfile("x", "X / Twitter")
            host == "facebook.com" || host.endsWith(".facebook.com") || host == "fb.watch" ->
                DesktopSiteProfile("facebook", "Facebook")
            host == "reddit.com" || host.endsWith(".reddit.com") || host == "redd.it" ->
                DesktopSiteProfile("reddit", "Reddit")
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") ->
                DesktopSiteProfile("soundcloud", "SoundCloud")
            else -> DesktopSiteProfile("host_${host.replace('.', '_')}", host)
        }
    }

    fun firstHttpUrl(input: String): String? =
        urlPattern.findAll(input).firstNotNullOfOrNull { match ->
            val candidate = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            val uri = runCatching { URI(candidate) }.getOrNull() ?: return@firstNotNullOfOrNull null
            candidate.takeIf {
                uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
                    !uri.host.isNullOrBlank() &&
                    uri.userInfo == null
            }
        }
}
