package com.kirin.desktop.video

import com.kirin.desktop.data.MediaMetadata
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoInformationTest {
    @Test
    fun acceptsSupportedYoutubeVideoUrlsOnly() {
        assertTrue(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://www.youtube.com/watch?v=abcdefghijk",
        ))
        assertTrue(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://youtu.be/abcdefghijk",
        ))
        assertTrue(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://m.youtube.com/shorts/abcdefghijk",
        ))
        assertTrue(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://music.youtube.com/watch?v=abcdefghijk",
        ))
        assertFalse(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://www.youtube.com/playlist?list=PL123456",
        ))
        assertFalse(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://evil-example.com/watch?v=abcdefghijk",
        ))
        assertFalse(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "file:///C:/video.mp4",
        ))
        assertFalse(VideoInformationUrlValidator.isSupportedYouTubeVideoUrl(
            "https://user@youtube.com/watch?v=abcdefghijk",
        ))
    }

    @Test
    fun storeUpdatesAnExistingVideoAndSortsByNewest() {
        val store = VideoInformationStore(Files.createTempDirectory("kirin-video-info"))
        val original = store.save(metadata(), now = 10L)
        val updated = store.save(metadata().copy(title = "Updated title"), now = 20L)
        store.save(
            metadata().copy(id = "lmnopqrstuv", originalUrl = "https://youtu.be/lmnopqrstuv"),
            now = 15L,
        )

        assertEquals(original.id, updated.id)
        val records = store.loadAll()
        assertEquals(2, records.size)
        assertEquals("Updated title", records.first().metadata.title)
        assertEquals(20L, records.first().savedAtMillis)
    }

    @Test
    fun deleteAndCorruptStoreAreHandledSafely() {
        val directory = Files.createTempDirectory("kirin-video-info-delete")
        val store = VideoInformationStore(directory)
        val saved = store.save(metadata())
        store.delete(saved.id)
        assertTrue(store.loadAll().isEmpty())

        Files.writeString(directory.resolve("video-information.json"), "{broken")
        assertTrue(store.loadAll().isEmpty())
    }

    @Test
    fun jsonAndTextExportsContainMetadataAndSafeFilename() {
        val saved = SavedVideoInformation(
            id = "saved-1",
            metadata = metadata().copy(
                title = "A / title",
                description = "Description body",
                tags = listOf("tag one", "tag two"),
                viewCount = 1_234L,
                likeCount = 56L,
            ),
            savedAtMillis = 10L,
        )
        val json = Json.parseToJsonElement(VideoInformationExporter.buildJson(saved)).jsonObject
        assertEquals("A / title", json["title"]?.jsonPrimitive?.content)
        assertEquals(
            "https://www.youtube.com/watch?v=abcdefghijk",
            json["videoUrl"]?.jsonPrimitive?.content,
        )
        assertEquals(1_234L, json["viewCount"]?.jsonPrimitive?.content?.toLong())
        val text = VideoInformationExporter.buildText(saved)
        assertTrue(text.contains("Description body"))
        assertTrue(text.contains("tag one"))
        assertTrue(text.contains("Views:"))
        assertEquals("A _ title", VideoInformationExporter.safeFileName("A / title"))
    }

    private fun metadata() = MediaMetadata(
        id = "abcdefghijk",
        title = "Example video",
        uploader = "Example channel",
        extractor = "Youtube",
        thumbnail = "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
        originalUrl = "https://www.youtube.com/watch?v=abcdefghijk",
        durationSeconds = 82.0,
        description = "Description",
        tags = listOf("one", "two"),
        viewCount = 100L,
        likeCount = 20L,
        uploadDate = "20250101",
        durationString = "1:22",
    )
}
