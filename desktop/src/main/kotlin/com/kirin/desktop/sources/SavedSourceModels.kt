package com.kirin.desktop.sources

import kotlinx.serialization.Serializable

@Serializable
enum class SavedSourceKind(val label: String) {
    YOUTUBE_CHANNEL("YouTube Channel"),
    YOUTUBE_PLAYLIST("YouTube Playlist"),
    YOUTUBE_MUSIC_COLLECTION("YT Music Collection"),
    BILIBILI_SPACE("Bilibili Space"),
    BILIBILI_COLLECTION("Bilibili Collection"),
    HENTAI_MANGA_ARTIST("Hentai Artist"),
    HENTAI_MANGA_PUBLISHER("Hentai Publisher"),
    HENTAI_MANGA_GROUP("Hentai Group / Circle"),
    HENTAI_MANGA_MAGAZINE("Hentai Magazine"),
    HENTAI_MANGA_SERIES("Hentai Series / Parody"),
    HENTAI_MANGA_CHARACTER("Hentai Character"),
    HENTAI_MANGA_TAG("Hentai Tag"),
    HENTAI_MANGA_LANGUAGE("Hentai Language"),
    HENTAI_MANGA_CATEGORY("Hentai Category"),
    GENERIC_COLLECTION("Web Collection"),
}

@Serializable
enum class SavedSourceEngine(val label: String) {
    AUTO("Auto"),
    YT_DLP("yt-dlp"),
    GALLERY_DL("gallery-dl"),
}

@Serializable
data class SavedSource(
    val id: String,
    val url: String,
    val kind: SavedSourceKind,
    val engine: SavedSourceEngine = SavedSourceEngine.AUTO,
    val customName: String = "",
    val resolvedTitle: String = "",
    val thumbnail: String = "",
    val itemCount: Int = 0,
    val pinned: Boolean = false,
    val order: Int = 0,
    val createdAt: Long,
    val lastFetchedAt: Long = 0L,
) {
    val displayTitle: String
        get() = customName.ifBlank { resolvedTitle.ifBlank { kind.label } }
}

@Serializable
data class SavedSourceItem(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val creator: String = "",
    val durationSeconds: Int? = null,
    val extractor: String = "",
)

@Serializable
data class SavedSourceCache(
    val sourceId: String,
    val engine: SavedSourceEngine,
    val title: String,
    val thumbnail: String? = null,
    val creator: String = "",
    val fetchedAt: Long,
    val items: List<SavedSourceItem>,
)

data class SavedSourceBrowseResult(
    val sourceId: String,
    val engineUsed: SavedSourceEngine,
    val title: String,
    val thumbnail: String?,
    val creator: String,
    val fetchedAt: Long,
    val fromCache: Boolean,
    val cacheStale: Boolean = false,
    val items: List<SavedSourceItem>,
)
