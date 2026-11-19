package com.example

import com.example.data.settings.DuplicateRulePreset
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.MemberUi
import com.example.ui.duplicates.DuplicatesViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateRulePresetTest {

    private fun makeAudio(path: String, bitrate: Int, size: Long, modified: Long) = MediaFile(
        path = path,
        name = path.substringAfterLast('/'),
        sizeBytes = size,
        modifiedMs = modified,
        category = MediaCategory.AUDIO,
        mime = "audio/mpeg",
        extension = path.substringAfterLast('.'),
        bitrateKbps = bitrate
    )

    @Test
    fun protectedFolderIsAlwaysMarkedKeepAcrossEveryPreset() {
        val protectedFile = makeAudio("/storage/emulated/0/Music/Archive/track.mp3", bitrate = 128, size = 2_000_000L, modified = 1000L)
        val downloadCopy = makeAudio("/storage/emulated/0/Download/track.mp3", bitrate = 320, size = 8_000_000L, modified = 9000L)

        val group = DuplicateGroupUi(
            id = 1L,
            category = MediaCategory.AUDIO,
            matchType = MatchType.EXACT_CONTENT,
            score = 1.0f,
            files = listOf(
                MemberUi(protectedFile, recommendedKeep = false, reason = null),
                MemberUi(downloadCopy, recommendedKeep = true, reason = null)
            ),
            reclaimableBytes = 2_000_000L
        )

        val protectedFolders = setOf("/storage/emulated/0/Music/Archive")
        for (preset in DuplicateRulePreset.entries) {
            val overrides = DuplicatesViewModel.computePresetKeepOverrides(listOf(group), preset, protectedFolders)
            assertTrue("Protected path must be kept for preset $preset", overrides[protectedFile.path] == true)
        }
    }

    @Test
    fun bestQualityAndSpaceSaverPickExpectedKeeperWhenUnprotected() {
        val highRes = makeAudio("/storage/emulated/0/Music/song_flac.flac", bitrate = 900, size = 25_000_000L, modified = 2000L)
        val compact = makeAudio("/storage/emulated/0/Download/song_mp3.mp3", bitrate = 128, size = 3_000_000L, modified = 5000L)

        val group = DuplicateGroupUi(
            id = 2L,
            category = MediaCategory.AUDIO,
            matchType = MatchType.SAME_AUDIO_TAGS,
            score = 0.88f,
            files = listOf(
                MemberUi(highRes, recommendedKeep = true, reason = null),
                MemberUi(compact, recommendedKeep = false, reason = null)
            ),
            reclaimableBytes = 3_000_000L
        )

        val bestQuality = DuplicatesViewModel.computePresetKeepOverrides(listOf(group), DuplicateRulePreset.BEST_QUALITY, emptySet())
        assertTrue(bestQuality[highRes.path] == true)
        assertFalse(bestQuality[compact.path] == true)

        val spaceSaver = DuplicatesViewModel.computePresetKeepOverrides(listOf(group), DuplicateRulePreset.SPACE_SAVER, emptySet())
        assertTrue(spaceSaver[compact.path] == true)
        assertFalse(spaceSaver[highRes.path] == true)

        val newest = DuplicatesViewModel.computePresetKeepOverrides(listOf(group), DuplicateRulePreset.NEWEST_KEEPER, emptySet())
        assertTrue(newest[compact.path] == true)
        assertEquals(false, newest[highRes.path])
    }

    @Test
    fun isPathProtectedMatchesSubdirectoriesCaseInsensitively() {
        val protected = setOf("/storage/emulated/0/DCIM/Camera/")
        assertTrue(DuplicatesViewModel.isPathProtected("/storage/emulated/0/dcim/camera/IMG_01.jpg", protected))
        assertTrue(DuplicatesViewModel.isPathProtected("/storage/emulated/0/DCIM/Camera/Sub/IMG_02.jpg", protected))
        assertFalse(DuplicatesViewModel.isPathProtected("/storage/emulated/0/Download/IMG_01.jpg", protected))
    }
}
