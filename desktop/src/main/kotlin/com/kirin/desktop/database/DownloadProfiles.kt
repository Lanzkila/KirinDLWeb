package com.kirin.desktop.data

import kotlinx.serialization.Serializable

@Serializable
data class DownloadProfilePreset(
    val id: String,
    val name: String,
    val description: String,
    val kind: MediaKind,
    val formatSelector: String,
    val formatSort: String? = null,
    val audioFormat: String? = null,
    val audioQualityKbps: Int? = null,
    val outputContainer: String? = null,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = false,
    val embedChapters: Boolean = true,
)

object DownloadProfiles {
    const val MANUAL = "MANUAL"
    const val VIDEO_BEST = "VIDEO_BEST"
    const val VIDEO_BALANCED = "VIDEO_BALANCED"
    const val VIDEO_SMALL = "VIDEO_SMALL"
    const val AUDIO_ORIGINAL = "AUDIO_ORIGINAL"
    const val AUDIO_BALANCED = "AUDIO_BALANCED"
    const val AUDIO_HQ = "AUDIO_HQ"
    const val AUDIO_DATA_SAVER = "AUDIO_DATA_SAVER"
    const val AUDIO_LOSSLESS = "AUDIO_LOSSLESS"

    const val CUSTOM_1 = "CUSTOM_1"
    const val CUSTOM_2 = "CUSTOM_2"
    const val CUSTOM_3 = "CUSTOM_3"
    val customSlotIds = listOf(CUSTOM_1, CUSTOM_2, CUSTOM_3)

    private val builtIns = listOf(
        DownloadProfilePreset(
            id = MANUAL,
            name = "Manual / current",
            description = "Keep the current manual format and legacy output settings.",
            kind = MediaKind.VIDEO,
            formatSelector = "bv*+ba/best",
            outputContainer = "mp4",
            embedMetadata = false,
            embedChapters = false,
        ),
        DownloadProfilePreset(
            id = MANUAL,
            name = "Manual / current",
            description = "Keep the current audio format setting without a profile conversion.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            embedMetadata = false,
            embedThumbnail = false,
            embedChapters = false,
        ),
        DownloadProfilePreset(
            id = VIDEO_BEST,
            name = "Video Best",
            description = "Prioritise resolution, frame rate and video codec.",
            kind = MediaKind.VIDEO,
            formatSelector = "bv*+ba/best",
            formatSort = "res,fps,vcodec,channels,acodec,br",
        ),
        DownloadProfilePreset(
            id = VIDEO_BALANCED,
            name = "Video Balanced",
            description = "1080p maximum · H.264 · MP4.",
            kind = MediaKind.VIDEO,
            formatSelector = "bv*[height<=1080][vcodec^=avc1]+ba/b[height<=1080][ext=mp4]/best[height<=1080]",
            outputContainer = "mp4",
        ),
        DownloadProfilePreset(
            id = VIDEO_SMALL,
            name = "Video Small",
            description = "720p maximum · H.264 · MP4.",
            kind = MediaKind.VIDEO,
            formatSelector = "bv*[height<=720][vcodec^=avc1]+ba/b[height<=720][ext=mp4]/best[height<=720]",
            outputContainer = "mp4",
        ),
        DownloadProfilePreset(
            id = AUDIO_ORIGINAL,
            name = "Audio Original",
            description = "Download the best source audio without forcing a re-encode.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            embedThumbnail = true,
        ),
        DownloadProfilePreset(
            id = AUDIO_BALANCED,
            name = "Audio Balanced",
            description = "M4A/AAC · 192 Kbps.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            audioFormat = "m4a",
            audioQualityKbps = 192,
            embedThumbnail = true,
        ),
        DownloadProfilePreset(
            id = AUDIO_HQ,
            name = "Audio HQ",
            description = "M4A/AAC · 320 Kbps.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            audioFormat = "m4a",
            audioQualityKbps = 320,
            embedThumbnail = true,
        ),
        DownloadProfilePreset(
            id = AUDIO_DATA_SAVER,
            name = "Audio Data Saver",
            description = "Opus · 96 Kbps.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            audioFormat = "opus",
            audioQualityKbps = 96,
        ),
        DownloadProfilePreset(
            id = AUDIO_LOSSLESS,
            name = "Audio Lossless",
            description = "FLAC output. Does not restore quality from a lossy source.",
            kind = MediaKind.AUDIO,
            formatSelector = "ba/b",
            audioFormat = "flac",
            audioQualityKbps = 0,
            embedThumbnail = true,
        ),
    )

    fun forKind(
        kind: MediaKind,
        customProfiles: Map<String, DownloadProfilePreset> = emptyMap(),
    ): List<DownloadProfilePreset> = buildList {
        addAll(builtIns.filter { it.kind == kind })
        customSlotIds.mapNotNull { customProfiles[it] }
            .filter { it.kind == kind }
            .forEach(::add)
    }

    fun defaultFor(kind: MediaKind): DownloadProfilePreset =
        builtIns.first { it.id == MANUAL && it.kind == kind }

    fun customSlotLabel(slotId: String): String {
        val index = customSlotIds.indexOf(slotId)
        require(index >= 0) { "Unknown custom profile slot." }
        return "Custom Slot " + (index + 1)
    }

    fun resolve(
        profileId: String?,
        kind: MediaKind,
        customProfiles: Map<String, DownloadProfilePreset> = emptyMap(),
    ): DownloadProfilePreset {
        val custom = profileId?.let(customProfiles::get)
        if (custom != null && custom.id in customSlotIds && custom.kind == kind) return custom
        return builtIns.firstOrNull { it.id == profileId && it.kind == kind } ?: defaultFor(kind)
    }

    fun saveToCustomSlot(
        slotId: String,
        source: DownloadProfilePreset,
        customProfiles: Map<String, DownloadProfilePreset>,
    ): Map<String, DownloadProfilePreset> {
        require(slotId in customSlotIds) { "Choose one of the three custom profile slots." }
        val slotNumber = customSlotIds.indexOf(slotId) + 1
        val saved = source.copy(
            id = slotId,
            name = "Custom Slot " + slotNumber,
            description = "Saved copy of " + source.name + ".",
        )
        return customProfiles + (slotId to saved)
    }
}
