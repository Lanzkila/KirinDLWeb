package com.kirin.desktop.engine

import com.kirin.desktop.data.DesktopSettings
import com.kirin.desktop.data.DesktopStore
import com.kirin.desktop.data.DownloadItem
import com.kirin.desktop.data.DownloadStatus
import com.kirin.desktop.data.DownloadProfiles
import com.kirin.desktop.data.MediaKind
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YtDlpEngineTest {
    private fun engine() = YtDlpEngine(DesktopStore(Files.createTempDirectory("kirindl-test")))

    @Test
    fun parsesVideoMetadataAndFormats() {
        val json = """{
            "id":"sample-1",
            "title":"Sample video",
            "uploader":"Uploader",
            "extractor_key":"Example",
            "webpage_url":"https://example.com/watch/1",
            "duration":125,
            "formats":[
                {
                    "format_id":"18","ext":"mp4","height":720,
                    "vcodec":"avc1","acodec":"mp4a","filesize":1048576
                }
            ]
        }"""
        val info = engine().parseMetadata(json, "https://example.com/watch/1")
        assertEquals("sample-1", info.id)
        assertEquals("Sample video", info.title)
        assertEquals("Uploader", info.uploader)
        assertEquals("Example", info.extractor)
        assertEquals(1, info.formats.size)
        assertEquals("720p", info.formats.first().resolutionLabel)
        assertTrue(info.formats.first().hasVideo)
        assertTrue(info.formats.first().hasAudio)
    }

    @Test
    fun rejectsNonHttpMediaUrls() {
        assertFailsWith<IllegalArgumentException> { validateMediaUrl("file:///C:/video.mp4") }
        assertFailsWith<IllegalArgumentException> { validateMediaUrl("javascript:alert(1)") }
        assertEquals("https://example.com/video", validateMediaUrl(" https://example.com/video "))
    }

    @Test
    fun downloadArgumentsUseSeparateSafeProcessArguments() {
        val item = DownloadItem(
            id = "test",
            url = "https://example.com/video",
            title = "Video",
            kind = MediaKind.VIDEO,
            status = DownloadStatus.QUEUED,
            formatId = "best",
        )
        val args = engine().buildDownloadArguments(
            executable = "C:/tools/yt-dlp.exe",
            item = item,
            settings = DesktopSettings(),
            outputDirectory = "C:/Users/Test/Downloads/KirinDL",
            ffmpegExecutable = "C:/tools/ffmpeg.exe",
        )
        assertEquals("C:/tools/yt-dlp.exe", args.first())
        assertTrue(args.contains("--format"))
        assertTrue(args.contains("--continue"))
        assertTrue(args.contains("--no-overwrites"))
        assertTrue(args.contains("--part"))
        assertTrue(args.contains("best"))
        assertTrue(args.contains("C:/Users/Test/Downloads/KirinDL"))
        assertFalse(args.any { it.contains("&&") })
    }
    @Test
    fun customCommandArgumentsKeepConfigAndUrlsAsSeparateArguments() {
        val urls = listOf(
            "https://example.com/video%20one",
            "https://example.com/playlist?id=42",
        )
        val args = engine().buildCustomCommandArguments(
            executable = "C:/Tools/yt-dlp.exe",
            urls = urls,
            templateFile = "C:/Users/Test/AppData/Local/KirinDL/commands/template file.conf",
            outputDirectory = "C:/Users/Test/Downloads/Kirin DL",
            settings = DesktopSettings(),
        )

        assertEquals("C:/Tools/yt-dlp.exe", args.first())
        assertTrue(args.contains("--config-locations"))
        assertTrue(args.contains("C:/Users/Test/AppData/Local/KirinDL/commands/template file.conf"))
        assertTrue(args.contains("--paths"))
        assertTrue(args.contains("C:/Users/Test/Downloads/Kirin DL"))
        assertEquals(urls, args.takeLast(2))
        assertFalse(args.any { it.contains("&&") })
    }

    @Test
    fun customCommandArgumentsRejectInvalidUrls() {
        assertFailsWith<IllegalArgumentException> {
            engine().buildCustomCommandArguments(
                executable = "yt-dlp.exe",
                urls = listOf("file:///C:/private.txt"),
                templateFile = "C:/config.conf",
                outputDirectory = "C:/Downloads",
                settings = DesktopSettings(),
            )
        }
    }
    @Test
    fun parsesManualAndAutomaticSubtitleLanguages() {
        val parsed = engine().parseSubtitleLanguages(
            """{
                "subtitles":{"ja":[{}],"en":[{}]},
                "automatic_captions":{"en":[{}],"fr":[{}]}
            }""",
        )

        assertEquals(listOf("en", "ja"), parsed.manual)
        assertEquals(listOf("en", "fr"), parsed.automatic)
        assertEquals(listOf("en", "fr", "ja"), parsed.all)
    }

    @Test
    fun subtitleArgumentsRespectManualAutoAndOutputFormatOptions() {
        val args = engine().buildSubtitleArguments(
            executable = "C:/Tools/yt-dlp.exe",
            url = "https://example.com/watch/1",
            outputDirectory = "C:/Users/Test/Downloads/KirinDL/Subtitles",
            language = "en.*",
            includeManual = true,
            includeAutomatic = false,
            outputFormat = "srt",
        )

        assertTrue(args.contains("--skip-download"))
        assertTrue(args.contains("--write-subs"))
        assertFalse(args.contains("--write-auto-subs"))
        assertTrue(args.contains("--sub-langs"))
        assertTrue(args.contains("en.*"))
        assertTrue(args.contains("--convert-subs"))
        assertTrue(args.contains("srt"))
        assertEquals("https://example.com/watch/1", args.last())
        assertFalse(args.any { it.contains("&&") })
    }

    @Test
    fun subtitleArgumentsRejectNoSourceOrUnsupportedFormat() {
        assertFailsWith<IllegalArgumentException> {
            engine().buildSubtitleArguments(
                executable = "yt-dlp.exe",
                url = "https://example.com/watch/1",
                outputDirectory = "C:/Downloads/Subtitles",
                language = "en",
                includeManual = false,
                includeAutomatic = false,
                outputFormat = "srt",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            engine().buildSubtitleArguments(
                executable = "yt-dlp.exe",
                url = "https://example.com/watch/1",
                outputDirectory = "C:/Downloads/Subtitles",
                language = "en",
                includeManual = true,
                includeAutomatic = false,
                outputFormat = "txt",
            )
        }
    }

    @Test
    fun bestVideoProfileUsesQualitySortAndKeepsChapters() {
        val item = DownloadItem(
            id = "best-video",
            url = "https://example.com/video",
            title = "Best video",
            kind = MediaKind.VIDEO,
            profileId = DownloadProfiles.VIDEO_BEST,
        )
        val args = engine().buildDownloadArguments(
            executable = "C:/tools/yt-dlp.exe",
            item = item,
            settings = DesktopSettings(),
            outputDirectory = "C:/Downloads/KirinDL",
            ffmpegExecutable = "C:/tools/ffmpeg.exe",
        )
        val formatIndex = args.indexOf("--format")
        assertTrue(formatIndex >= 0)
        assertEquals("bv*+ba/best", args[formatIndex + 1])
        assertTrue(args.contains("-S"))
        assertTrue(args.contains("res,fps,vcodec,channels,acodec,br"))
        assertTrue(args.contains("--embed-metadata"))
        assertTrue(args.contains("--embed-chapters"))
    }

    @Test
    fun balancedAndSmallVideoProfilesUseTheirResolutionCapsAndMp4Container() {
        val profiles = listOf(
            DownloadProfiles.VIDEO_BALANCED to "1080",
            DownloadProfiles.VIDEO_SMALL to "720",
        )
        profiles.forEach { (profileId, maximumHeight) ->
            val item = DownloadItem(
                id = profileId,
                url = "https://example.com/video",
                title = profileId,
                kind = MediaKind.VIDEO,
                profileId = profileId,
            )
            val args = engine().buildDownloadArguments(
                executable = "yt-dlp.exe",
                item = item,
                settings = DesktopSettings(),
                outputDirectory = "C:/Downloads/KirinDL",
                ffmpegExecutable = "ffmpeg.exe",
            )
            val formatIndex = args.indexOf("--format")
            assertTrue(formatIndex >= 0)
            assertTrue(args[formatIndex + 1].contains("height<=$maximumHeight"))
            assertTrue(args[formatIndex + 1].contains("vcodec^=avc1"))
            assertTrue(args.contains("--merge-output-format"))
            assertEquals("mp4", args[args.indexOf("--merge-output-format") + 1])
        }
    }

    @Test
    fun audioOriginalDoesNotForceConversion() {
        val item = DownloadItem(
            id = "original-audio",
            url = "https://example.com/audio",
            title = "Original audio",
            kind = MediaKind.AUDIO,
            profileId = DownloadProfiles.AUDIO_ORIGINAL,
        )
        val args = engine().buildDownloadArguments(
            executable = "yt-dlp.exe",
            item = item,
            settings = DesktopSettings(),
            outputDirectory = "C:/Downloads/KirinDL",
            ffmpegExecutable = null,
        )
        assertEquals("ba/b", args[args.indexOf("--format") + 1])
        assertFalse(args.contains("--extract-audio"))
        assertFalse(args.contains("--audio-format"))
    }

    @Test
    fun audioQualityProfilesUseConfiguredFormatAndBitrate() {
        val cases = listOf(
            DownloadProfiles.AUDIO_BALANCED to ("m4a" to "192K"),
            DownloadProfiles.AUDIO_HQ to ("m4a" to "320K"),
            DownloadProfiles.AUDIO_DATA_SAVER to ("opus" to "96K"),
            DownloadProfiles.AUDIO_LOSSLESS to ("flac" to "0"),
        )
        cases.forEach { (profileId, expected) ->
            val item = DownloadItem(
                id = profileId,
                url = "https://example.com/audio",
                title = profileId,
                kind = MediaKind.AUDIO,
                profileId = profileId,
            )
            val args = engine().buildDownloadArguments(
                executable = "yt-dlp.exe",
                item = item,
                settings = DesktopSettings(),
                outputDirectory = "C:/Downloads/KirinDL",
                ffmpegExecutable = "ffmpeg.exe",
            )
            assertTrue(args.contains("--extract-audio"))
            assertEquals(expected.first, args[args.indexOf("--audio-format") + 1])
            assertEquals(expected.second, args[args.indexOf("--audio-quality") + 1])
        }
    }

    @Test
    fun audioConversionProfilesRequireFfmpegInsteadOfSilentlySkippingConversion() {
        val item = DownloadItem(
            id = "audio-hq",
            url = "https://example.com/audio",
            title = "Audio HQ",
            kind = MediaKind.AUDIO,
            profileId = DownloadProfiles.AUDIO_HQ,
        )
        assertFailsWith<IllegalStateException> {
            engine().buildDownloadArguments(
                executable = "yt-dlp.exe",
                item = item,
                settings = DesktopSettings(),
                outputDirectory = "C:/Downloads/KirinDL",
                ffmpegExecutable = null,
            )
        }
    }

    @Test
    fun manuallySelectedFormatOverridesProfileSelectorAndSorting() {
        val item = DownloadItem(
            id = "manual-format",
            url = "https://example.com/video",
            title = "Manual",
            kind = MediaKind.VIDEO,
            formatId = "137+bestaudio",
            profileId = DownloadProfiles.VIDEO_BALANCED,
        )
        val args = engine().buildDownloadArguments(
            executable = "yt-dlp.exe",
            item = item,
            settings = DesktopSettings(),
            outputDirectory = "C:/Downloads/KirinDL",
            ffmpegExecutable = "ffmpeg.exe",
        )
        assertEquals("137+bestaudio", args[args.indexOf("--format") + 1])
        assertFalse(args.contains("-S"))
    }

}

