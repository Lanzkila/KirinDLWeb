package com.kirin.desktop.ui.page.settings.command

import com.kirin.desktop.data.CommandTemplate

enum class KirinCommandCategory(val label: String) {
    MEDIA("Media"),
    AUDIO("Audio"),
    SUBTITLE("Subtitle"),
    METADATA("Metadata"),
    PLAYLIST("Playlist"),
    LIVE("Live"),
    TOOLS("Tools"),
}

data class KirinCommandPreset(
    val name: String,
    val description: String,
    val category: KirinCommandCategory,
    val command: String,
) {
    fun asTemplate(id: Int = 0) = CommandTemplate(id = id, name = name, template = command)
}

object KirinCommandPresets {
    val all: List<KirinCommandPreset> = listOf(
        KirinCommandPreset(
            "Thumbnail Only",
            "Save the best available thumbnail without downloading the media.",
            KirinCommandCategory.MEDIA,
            "--skip-download\n--write-thumbnail",
        ),
        KirinCommandPreset(
            "Split Chapters",
            "Download normally, then split the output into chapter files with FFmpeg.",
            KirinCommandCategory.MEDIA,
            "--split-chapters",
        ),
        KirinCommandPreset(
            "Remove Sponsor Segments",
            "Remove sponsor segments when the extractor and SponsorBlock support them.",
            KirinCommandCategory.MEDIA,
            "--sponsorblock-remove sponsor",
        ),
        KirinCommandPreset(
            "Best Compatibility MP4",
            "Prefer H.264/AAC and MP4/M4A for devices that require broad codec compatibility.",
            KirinCommandCategory.MEDIA,
            "-S vcodec:h264,acodec:aac,ext:mp4:m4a\n--merge-output-format mp4",
        ),
        KirinCommandPreset(
            "Audio Original",
            "Download the best original audio stream without forcing conversion.",
            KirinCommandCategory.AUDIO,
            "-f bestaudio/best",
        ),
        KirinCommandPreset(
            "Subtitle Only",
            "Save manual and automatic subtitles without downloading the media.",
            KirinCommandCategory.SUBTITLE,
            "--skip-download\n--write-subs\n--write-auto-subs\n--sub-langs all,-live_chat",
        ),
        KirinCommandPreset(
            "Metadata Pack",
            "Save info JSON, description and thumbnail without downloading media.",
            KirinCommandCategory.METADATA,
            "--skip-download\n--write-info-json\n--write-description\n--write-thumbnail",
        ),
        KirinCommandPreset(
            "Playlist First 10",
            "Limit playlist or collection processing to the first 10 entries.",
            KirinCommandCategory.PLAYLIST,
            "--playlist-end 10",
        ),
        KirinCommandPreset(
            "Playlist First 25",
            "Limit playlist or collection processing to the first 25 entries.",
            KirinCommandCategory.PLAYLIST,
            "--playlist-end 25",
        ),
        KirinCommandPreset(
            "Playlist First 50",
            "Limit playlist or collection processing to the first 50 entries.",
            KirinCommandCategory.PLAYLIST,
            "--playlist-end 50",
        ),
        KirinCommandPreset(
            "Live From Start",
            "For supported live streams, ask yt-dlp to download from the beginning.",
            KirinCommandCategory.LIVE,
            "--live-from-start",
        ),
        KirinCommandPreset(
            "Diagnostics / Simulate",
            "Resolve the URL and print detailed JSON/debug output without downloading.",
            KirinCommandCategory.TOOLS,
            "--simulate\n--dump-json\n--verbose",
        ),
    )

    fun isInstalled(preset: KirinCommandPreset, templates: List<CommandTemplate>): Boolean =
        templates.any { it.name == preset.name && it.template.trim() == preset.command.trim() }
}
