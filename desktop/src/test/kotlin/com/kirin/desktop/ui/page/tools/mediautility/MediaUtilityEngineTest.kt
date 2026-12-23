package com.kirin.desktop.ui.page.tools.mediautility

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaUtilityEngineTest {
    private val engine = MediaUtilityEngine()

    private fun normalizedPath(value: String): String =
        Path.of(value).toAbsolutePath().normalize().toString()

    @Test
    fun probeArgumentsUseJsonAndSeparateFilePathArgument() {
        val command = engine.buildProbeCommand("C:/tools/ffprobe.exe", Path.of("C:/Media/file with space.mp4"))
        assertEquals("C:/tools/ffprobe.exe", command.first())
        assertTrue(command.contains("-show_streams"))
        assertTrue(command.contains("-show_chapters"))
        assertTrue(command.contains("json"))
        assertEquals(normalizedPath("C:/Media/file with space.mp4"), command.last())
    }

    @Test
    fun parsesMediaFormatStreamsAndTrackDetails() {
        val parsed = engine.parseInspection(
            Path.of("C:/Media/sample.mp4"),
            """
                {
                  "format":{"duration":"95.25","size":"2048","bit_rate":"840000"},
                  "streams":[
                    {"codec_type":"video","codec_name":"h264","width":1920,"height":1080,
                     "avg_frame_rate":"30000/1001","bit_rate":"700000","profile":"High"},
                    {"codec_type":"audio","codec_name":"aac","sample_rate":"48000","channels":2,
                     "tags":{"language":"eng"}}
                  ]
                }
            """.trimIndent(),
        )
        assertEquals("sample.mp4", parsed.name)
        assertEquals(2048L, parsed.sizeBytes)
        assertEquals(95_250L, parsed.durationMs)
        assertEquals(1920, parsed.width)
        assertEquals(1080, parsed.height)
        assertEquals(840_000L, parsed.bitrate)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Video", parsed.tracks[0].type)
        assertTrue(parsed.tracks[0].detail.contains("29.97 fps"))
        assertTrue(parsed.tracks[1].detail.contains("48000 Hz"))
        assertTrue(parsed.tracks[1].detail.contains("eng"))
    }

    @Test
    fun parsesChapterStartEndTimesAndIgnoresMalformedEntries() {
        val chapters = engine.parseChapters(
            """
                {
                  "chapters":[
                    {"id":0,"start_time":"0.000","end_time":"12.5","tags":{"title":"Intro"}},
                    {"id":1,"start":12500,"end":30000,"time_base":"1/1000","tags":{"title":"Main"}},
                    {"id":2,"start_time":"20","end_time":"10","tags":{"title":"Invalid"}},
                    {"id":3,"start_time":"bad","end_time":"30"}
                  ]
                }
            """.trimIndent(),
        )
        assertEquals(2, chapters.size)
        assertEquals("Intro", chapters[0].title)
        assertEquals(0.0, chapters[0].startSeconds)
        assertEquals(12.5, chapters[0].endSeconds)
        assertEquals("Main", chapters[1].title)
        assertEquals(12.5, chapters[1].startSeconds)
        assertEquals(30.0, chapters[1].endSeconds)
    }

    @Test
    fun metadataCommandUsesStreamCopyAndPreservesExistingTagsByDefault() {
        val command = engine.buildMetadataCommand(
            "ffmpeg.exe",
            Path.of("C:/Media/input.mkv"),
            Path.of("C:/Media/output.mkv"),
            MetadataEdits(title = "A title", artist = "An artist", year = "2026"),
        )
        assertTrue(command.contains("-map"))
        assertTrue(command.contains("0"))
        assertTrue(command.contains("-c"))
        assertTrue(command.contains("copy"))
        assertTrue(command.contains("-map_metadata"))
        assertTrue(command.contains("title=A title"))
        assertTrue(command.contains("artist=An artist"))
        assertTrue(command.contains("date=2026"))
        assertFalse(command.contains("-1"))
    }

    @Test
    fun metadataCommandCanRemoveOldTagsAndReplaceAudioArtwork() {
        val command = engine.buildMetadataCommand(
            "ffmpeg.exe",
            Path.of("C:/Media/input.m4a"),
            Path.of("C:/Media/output.m4a"),
            MetadataEdits(removeExisting = true),
            Path.of("C:/Media/cover.jpg"),
        )
        assertTrue(command.contains(normalizedPath("C:/Media/cover.jpg")))
        assertTrue(command.contains("0:a?"))
        assertTrue(command.contains("1:v:0"))
        assertTrue(command.contains("attached_pic"))
        assertTrue(command.contains("-map_metadata"))
        assertTrue(command.contains("-1"))
    }

    @Test
    fun clipCommandUsesBoundedStreamCopyRange() {
        val command = engine.buildClipCommand(
            "ffmpeg.exe",
            Path.of("C:/Media/input.mkv"),
            Path.of("C:/Media/clip.mkv"),
            10.5,
            20.0,
        )
        assertTrue(command.contains("-ss"))
        assertTrue(command.contains("10.500"))
        assertTrue(command.contains("-t"))
        assertTrue(command.contains("9.500"))
        assertTrue(command.contains("-c"))
        assertTrue(command.contains("copy"))
        assertEquals(normalizedPath("C:/Media/clip.mkv"), command.last())
    }

    @Test
    fun invalidClipRangesAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            engine.buildClipCommand("ffmpeg.exe", Path.of("input.mp4"), Path.of("out.mp4"), -1.0, 4.0)
        }
        assertFailsWith<IllegalArgumentException> {
            engine.buildClipCommand("ffmpeg.exe", Path.of("input.mp4"), Path.of("out.mp4"), 8.0, 8.0)
        }
        assertFailsWith<IllegalArgumentException> {
            engine.buildClipCommand("ffmpeg.exe", Path.of("input.mp4"), Path.of("out.mp4"), Double.NaN, 10.0)
        }
    }
}
