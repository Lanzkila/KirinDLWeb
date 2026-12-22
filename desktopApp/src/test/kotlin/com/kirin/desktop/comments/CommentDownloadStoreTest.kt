package com.kirin.desktop.comments

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommentDownloadStoreTest {
    @Test
    fun savesNewestFirstAndDeletesRecords() {
        val store = CommentDownloadStore(Files.createTempDirectory("kirin-comments"))
        val snapshot = CommentDownloadSnapshot(
            videoTitle = "Example",
            uploader = "Channel",
            videoUrl = "https://youtu.be/abcdefghijk",
            thumbnailUrl = "",
            comments = listOf(DownloadedComment(id = "1", text = "Hello")),
        )
        val first = store.save(snapshot, now = 10L)
        val second = store.save(snapshot.copy(videoTitle = "Updated"), now = 20L)

        assertEquals(2, store.loadAll().size)
        assertEquals(second.id, store.loadAll().first().id)
        store.delete(first.id)
        assertEquals(listOf(second.id), store.loadAll().map(SavedCommentSet::id))
        store.clear()
        assertTrue(store.loadAll().isEmpty())
    }
}
