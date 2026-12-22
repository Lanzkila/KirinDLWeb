package com.kirin.desktop.comments

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DownloadedComment(
    val id: String = "",
    val text: String = "",
    val author: String = "",
    @SerialName("author_id") val authorId: String? = null,
    @SerialName("author_thumbnail") val authorThumbnail: String? = null,
    @SerialName("author_is_uploader") val authorIsUploader: Boolean = false,
    @SerialName("author_is_verified") val authorIsVerified: Boolean = false,
    /** "root" for a top-level comment; replies store their parent comment ID. */
    val parent: String = "root",
    @SerialName("like_count") val likeCount: Long? = null,
    val timestamp: Long? = null,
    @SerialName("is_favorited") val isFavorited: Boolean? = null,
    @SerialName("is_pinned") val isPinned: Boolean? = null,
) {
    val isReply: Boolean get() = parent != "root"
}

@Serializable
data class SavedCommentSet(
    val id: String,
    val videoTitle: String,
    val uploader: String = "",
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val comments: List<DownloadedComment> = emptyList(),
    val commentCount: Int = comments.size,
    val savedAtMillis: Long,
)

@Serializable
data class CommentDownloadSnapshot(
    val videoTitle: String,
    val uploader: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    val comments: List<DownloadedComment>,
) {
    val topLevelCount: Int get() = comments.count { !it.isReply }
    val replyCount: Int get() = comments.count(DownloadedComment::isReply)
}

enum class CommentFetchLimit(val label: String, val count: Int) {
    SMALL("100", 100),
    MEDIUM("500", 500),
    LARGE("1,000", 1_000),
    ALL("All", Int.MAX_VALUE),
}

enum class CommentSortMode(val label: String) {
    TOP("Top"),
    NEWEST("Newest"),
}
