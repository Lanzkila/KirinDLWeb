package com.kirin.desktop.converter

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaConverterEngineTest {
    private val engine = MediaConverterEngine()

    @Test
    fun smallSizePresetUsesH264720pAndReducedAudioBitrate() {
        val settings = MediaConverterPreset.SMALL_SIZE.applyTo(MediaConverterSettings())
        assertEquals(MediaOutputType.VIDEO, settings.outputType)
        assertEquals(VideoCodec.H264, settings.videoCodec)
        assertEquals(720, settings.resolutionHeight)
        assertEquals(28, settings.crf)
        assertEquals(128, settings.audioBitrateKbps)
    }

    @Test
    fun audioOnlyPresetSelectsMp3Output() {
        val settings = MediaConverterPreset.AUDIO_ONLY.applyTo(MediaConverterSettings())
        assertEquals(MediaOutputType.AUDIO, settings.outputType)
        assertEquals(AudioContainer.MP3, settings.audioContainer)
        assertEquals(AudioCodec.MP3, settings.audioCodec)
    }

    @Test
    fun fastRemuxCopiesVideoAndAudioStreams() {
        val settings = MediaConverterPreset.FAST_REMUX.applyTo(MediaConverterSettings())
        val command = engine.buildCommand(
            Path.of("C:/Media/input.mp4"),
            Path.of("C:/Media/output.mp4"),
            settings,
        )
        assertContains(command, "-c:v")
        assertContains(command, "copy")
        assertContains(command, "-c:a")
        assertContains(command, "copy")
        assertFalse(command.contains("-crf"))
    }

    @Test
    fun videoCommandKeepsPathsAsSingleArgumentsAndAppliesTrimAndScale() {
        val settings = MediaConverterSettings(
            trimStartSeconds = 2.5,
            trimEndSeconds = 14.0,
            resolutionHeight = 720,
            fps = 30,
        )
        val command = engine.buildCommand(
            Path.of("C:/Media/input clip.mp4"),
            Path.of("C:/Media/output clip.mp4"),
            settings,
        )
        assertContains(command, "-ss")
        assertContains(command, "2.500")
        assertContains(command, "-to")
        assertContains(command, "14.000")
        assertContains(command, "-vf")
        assertContains(command, "scale=-2:720")
        assertTrue(command.any { it.endsWith("input clip.mp4") })
        assertFalse(command.any { it.contains("&&") })
    }

    @Test
    fun audioOnlyCommandDoesNotIncludeVideoEncoder() {
        val settings = MediaConverterPreset.AUDIO_ONLY.applyTo(MediaConverterSettings())
        val command = engine.buildCommand(
            Path.of("C:/Media/input.mp4"),
            Path.of("C:/Media/output.mp3"),
            settings,
        )
        assertContains(command, "-vn")
        assertContains(command, "-c:a")
        assertContains(command, "libmp3lame")
        assertFalse(command.contains("-c:v"))
    }

    @Test
    fun profilePersistsSettingsPresetAndOutputDirectory() {
        val directory = Files.createTempDirectory("kirindl-converter-test")
        try {
            val settingsFile = directory.resolve("converter.json")
            val profile = MediaConverterProfile(
                outputDirectory = directory.resolve("output").toString(),
                settings = MediaConverterPreset.HIGH_QUALITY.applyTo(MediaConverterSettings()),
                preset = MediaConverterPreset.HIGH_QUALITY,
            )
            ConverterPreferences(settingsFile).save(profile)
            assertEquals(profile, ConverterPreferences(settingsFile).load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun windowsFileNameSanitizationHandlesReservedDeviceNames() {
        assertEquals("my_video_name", MediaConverterEngine.sanitizeFileName("my/video:name"))
        assertEquals("_CON", MediaConverterEngine.sanitizeFileName("CON"))
    }
}
