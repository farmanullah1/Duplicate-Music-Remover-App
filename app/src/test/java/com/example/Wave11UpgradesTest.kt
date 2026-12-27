package com.example

import com.example.core.AppLanguage
import com.example.core.NaturalFileQueryParser
import com.example.data.settings.AppSettings
import com.example.data.settings.FolderColorTag
import com.example.data.settings.PinnedFolder
import com.example.data.settings.ScanPreset
import com.example.data.settings.ScreenSortMemory
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MediaCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave11UpgradesTest {

    @Test
    fun pinnedFoldersRoundTripAndMalformedJsonFallback() {
        val original = listOf(
            PinnedFolder("/storage/emulated/0/DCIM", "Camera", FolderColorTag.INDIGO.hex),
            PinnedFolder("/storage/emulated/0/Download", "Downloads", FolderColorTag.AMBER.hex),
            PinnedFolder("/storage/emulated/0/DCIM", "DuplicateIgnored", FolderColorTag.ROSE.hex)
        )
        val decoded = PinnedFolder.decodeList(PinnedFolder.encodeList(original))
        assertEquals(2, decoded.size)
        assertEquals("Camera", decoded[0].label)
        assertEquals(FolderColorTag.INDIGO.hex, decoded[0].colorHex)
        assertEquals("Downloads", decoded[1].label)

        assertTrue(PinnedFolder.decodeList("not valid json {{{").isEmpty())
        assertTrue(PinnedFolder.decodeList("").isEmpty())
    }

    @Test
    fun scanPresetsRoundTripApplyAndMalformedJsonFallback() {
        val preset = ScanPreset(
            id = "large_vids",
            name = "Large Videos",
            scanAudio = false,
            scanImages = false,
            scanVideos = true,
            scanDocuments = false,
            scanArchivesApks = false,
            minFileSizeKb = 50_000,
            lowPowerMode = true
        )
        val decoded = ScanPreset.decodeList(ScanPreset.encodeList(listOf(preset)))
        assertEquals(1, decoded.size)
        assertEquals(preset, decoded.first())

        val applied = decoded.first().applyTo(AppSettings())
        assertTrue(applied.scanVideos)
        assertFalse(applied.scanImages)
        assertFalse(applied.scanAudio)
        assertEquals(50_000, applied.minFileSizeKb)
        assertTrue(applied.lowPowerMode)
        assertTrue(decoded.first().scopeSummary().contains("Videos"))
        assertTrue(decoded.first().scopeSummary().contains("Eco"))

        assertTrue(ScanPreset.decodeList("corrupt").isEmpty())
    }

    @Test
    fun screenSortMemoryRoundTripAndFallback() {
        val mem = ScreenSortMemory(
            storageSort = "NAME",
            duplicatesSort = "MOST_FILES",
            duplicatesGroupByFolder = true,
            junkSort = "DATE",
            photoAuditGridMode = false
        )
        val decoded = ScreenSortMemory.decode(ScreenSortMemory.encode(mem))
        assertEquals(mem, decoded)
        assertEquals(ScreenSortMemory(), ScreenSortMemory.decode("{broken"))
    }

    @Test
    fun settingsBackupCodecPreservesWave11WorkflowState() {
        val settings = AppSettings(
            pinnedFolders = listOf(PinnedFolder("/tmp/a", "Alpha", FolderColorTag.EMERALD.hex)),
            scanPresets = listOf(ScanPreset(id = "p1", name = "Quick Eco", lowPowerMode = true)),
            screenSortMemory = ScreenSortMemory(storageSort = "DATE", duplicatesGroupByFolder = true)
        )
        val restored = SettingsRepository.decode(SettingsRepository.encode(settings))
        assertEquals(settings.pinnedFolders, restored.pinnedFolders)
        assertEquals(settings.scanPresets, restored.scanPresets)
        assertEquals(settings.screenSortMemory, restored.screenSortMemory)
    }

    @Test
    fun naturalFileQueryParserHandlesSizeAgeCategoryAndExtension() {
        val now = 1_700_000_000_000L
        val fortyDaysAgo = now - 40L * 86_400_000L
        val twoDaysAgo = now - 2L * 86_400_000L

        val videoQuery = NaturalFileQueryParser.parse("videos > 50mb")
        assertTrue(videoQuery.matches("clip.mp4", "/DCIM/clip.mp4", 80_000_000L, twoDaysAgo, now))
        assertFalse(videoQuery.matches("small.mp4", "/DCIM/small.mp4", 5_000_000L, twoDaysAgo, now))
        assertFalse(videoQuery.matches("huge.zip", "/Download/huge.zip", 120_000_000L, twoDaysAgo, now))
        assertTrue(videoQuery.chipLabels().contains("Video"))

        val pdfQuery = NaturalFileQueryParser.parse("pdf older than 30d")
        assertTrue(pdfQuery.matches("tax.pdf", "/Documents/tax.pdf", 400_000L, fortyDaysAgo, now))
        assertFalse(pdfQuery.matches("fresh.pdf", "/Documents/fresh.pdf", 400_000L, twoDaysAgo, now))
        assertFalse(pdfQuery.matches("old.jpg", "/DCIM/old.jpg", 400_000L, fortyDaysAgo, now))
        assertTrue(pdfQuery.chipLabels().contains(".PDF"))
        assertTrue(pdfQuery.chipLabels().contains("Older than 30d"))

        val ssQuery = NaturalFileQueryParser.parse("screenshots this week < 2mb")
        assertTrue(ssQuery.matches("shot1.png", "/Pictures/Screenshots/shot1.png", 900_000L, twoDaysAgo, now))
        assertFalse(ssQuery.matches("shot2.png", "/Pictures/Screenshots/shot2.png", 4_000_000L, twoDaysAgo, now))
        assertFalse(ssQuery.matches("shot3.png", "/Pictures/Screenshots/shot3.png", 900_000L, fortyDaysAgo, now))

        val gbQuery = NaturalFileQueryParser.parse("1gb+")
        assertTrue(gbQuery.matches("backup.tar", "/backup.tar", 1_500_000_000L, twoDaysAgo, now))
        assertFalse(gbQuery.matches("note.txt", "/note.txt", 1_000L, twoDaysAgo, now))

        val catQuery = NaturalFileQueryParser.parse("apk")
        assertEquals(setOf(MediaCategory.APK), catQuery.categories)
    }

    @Test
    fun appLanguageResolvesTagsSafely() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("ES"))
    }
}
