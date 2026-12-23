package com.kirin.desktop.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DownloadProfilesTest {
    @Test
    fun videoAndAudioProfilesAreGroupedByTheirMediaKind() {
        val video = DownloadProfiles.forKind(MediaKind.VIDEO)
        val audio = DownloadProfiles.forKind(MediaKind.AUDIO)

        assertEquals(
            listOf(
                DownloadProfiles.MANUAL,
                DownloadProfiles.VIDEO_BEST,
                DownloadProfiles.VIDEO_BALANCED,
                DownloadProfiles.VIDEO_SMALL,
            ),
            video.map { it.id },
        )
        assertEquals(
            listOf(
                DownloadProfiles.MANUAL,
                DownloadProfiles.AUDIO_ORIGINAL,
                DownloadProfiles.AUDIO_BALANCED,
                DownloadProfiles.AUDIO_HQ,
                DownloadProfiles.AUDIO_DATA_SAVER,
                DownloadProfiles.AUDIO_LOSSLESS,
            ),
            audio.map { it.id },
        )
        assertTrue(video.all { it.kind == MediaKind.VIDEO })
        assertTrue(audio.all { it.kind == MediaKind.AUDIO })
    }

    @Test
    fun defaultProfileAndKindMismatchResolutionAreSafe() {
        assertEquals(
            DownloadProfiles.MANUAL,
            DownloadProfiles.resolve(null, MediaKind.VIDEO).id,
        )
        assertEquals(
            DownloadProfiles.MANUAL,
            DownloadProfiles.resolve(null, MediaKind.AUDIO).id,
        )
        assertEquals(
            DownloadProfiles.MANUAL,
            DownloadProfiles.resolve(DownloadProfiles.AUDIO_HQ, MediaKind.VIDEO).id,
        )
        assertEquals(
            DownloadProfiles.AUDIO_ORIGINAL,
            DownloadProfiles.resolve("not-a-profile", MediaKind.AUDIO).id,
        )
    }

    @Test
    fun customProfileSnapshotsPersistAndResolveOnlyForTheirSavedKind() {
        val original = DownloadProfiles.resolve(DownloadProfiles.VIDEO_BALANCED, MediaKind.VIDEO)
        val saved = DownloadProfiles.saveToCustomSlot(
            DownloadProfiles.CUSTOM_2,
            original,
            emptyMap(),
        )
        val custom = DownloadProfiles.resolve(
            DownloadProfiles.CUSTOM_2,
            MediaKind.VIDEO,
            saved,
        )

        assertEquals("Custom Slot 2", custom.name)
        assertEquals(original.kind, custom.kind)
        assertEquals(original.formatSelector, custom.formatSelector)
        assertEquals(
            DownloadProfiles.MANUAL,
            DownloadProfiles.resolve(DownloadProfiles.CUSTOM_2, MediaKind.AUDIO, saved).id,
        )
        assertEquals("Custom Slot 2", DownloadProfiles.customSlotLabel(DownloadProfiles.CUSTOM_2))
    }

}
