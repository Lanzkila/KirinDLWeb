package com.kirin.desktop.search

import kotlinx.serialization.Serializable

@Serializable
enum class SearchSource(val label: String) {
    YOUTUBE("YouTube"),
    BILIBILI("Bilibili"),
}

@Serializable
enum class YoutubeContent {
    ALL,
    VIDEO,
    ORIGINAL_AUDIO,
}

@Serializable
enum class SearchFilter(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    ORIGINAL_AUDIO("Original audio"),
}

@Serializable
enum class SearchSort(val label: String) {
    RELEVANCE("Relevance"),
    LATEST("Latest"),
    VIEWS("Views"),
}

@Serializable
data class SearchResult(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val creator: String = "",
    val durationSeconds: Int? = null,
    val source: SearchSource,
    val extractor: String = "",
    val musicSongHint: Boolean = false,
    val topicChannelHint: Boolean = false,
    val viewCount: Long? = null,
    val uploadTimestamp: Long? = null,
)

@Serializable
data class SearchRecord(
    val id: String,
    val query: String,
    val source: SearchSource,
    val favorite: Boolean = false,
    val updatedAt: Long,
)

@Serializable
data class SearchUiState(
    val query: String = "",
    val source: SearchSource = SearchSource.YOUTUBE,
    val contentFilter: SearchFilter = SearchFilter.ALL,
    val sort: SearchSort = SearchSort.RELEVANCE,
)
