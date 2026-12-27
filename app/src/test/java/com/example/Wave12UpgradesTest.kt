package com.example

import com.example.data.db.ScanSessionEntity
import com.example.data.settings.AppSettings
import com.example.data.settings.CompressionPreset
import com.example.data.settings.SettingsRepository
import com.example.data.storage.ForecastConfidence
import com.example.data.storage.StorageForecastEngine
import com.example.data.storage.StorageHealthStatus
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultFolder
import com.example.data.vault.VaultNote
import com.example.data.vault.VaultWorkspaceData
import com.example.data.vault.VaultWorkspaceStore
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.CategoryGrowthDelta
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.compress.CompressionQueueEntry
import com.example.ui.compress.QueueItemStatus
import com.example.ui.duplicates.DuplicateDeckDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave12UpgradesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemoryTestVaultCryptoManager : VaultCryptoManager() {
        private val testKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateKey(): SecretKey = testKey
    }

    @Test
    fun storageForecastUsesMeasuredDiffAndProjectsFullDate() {
        val nowMs = 1_700_000_000_000L
        val tenDaysMs = 10L * 86_400_000L
        val diff = StorageGrowthDiff(
            currentScanId = 2L,
            previousScanId = 1L,
            previousScanTimeMs = nowMs - tenDaysMs,
            currentScanTimeMs = nowMs,
            netBytesDelta = 5_000_000_000L, // 500 MB/day
            netFilesDelta = 42,
            topGrowingFolders = emptyList(),
            categoryDeltas = listOf(
                CategoryGrowthDelta("VIDEO", 12_000_000_000L, 8_000_000_000L, 4_000_000_000L),
                CategoryGrowthDelta("IMAGE", 6_000_000_000L, 5_000_000_000L, 1_000_000_000L),
                CategoryGrowthDelta("AUDIO", 2_000_000_000L, 2_000_000_000L, 0L)
            )
        )

        val result = StorageForecastEngine.calculate(
            totalBytes = 100_000_000_000L,
            freeBytes = 10_000_000_000L, // 10% free, 20 days at 500 MB/day
            sessions = emptyList(),
            storageDiff = diff,
            nowMs = nowMs
        )

        assertEquals(ForecastConfidence.MEASURED_HIGH, result.confidence)
        assertTrue(result.isNetGrowing)
        assertEquals(500_000_000L, result.dailyRateBytes)
        assertEquals(20L, result.daysUntilFull)
        assertEquals(nowMs + 20L * 86_400_000L, result.projectedFullDateMs)
        assertEquals(StorageHealthStatus.WARNING, result.healthStatus)
        assertEquals("VIDEO", result.categoryTrends.first().category)
        assertEquals(1f, result.categoryTrends.first().shareOfMax, 0.001f)
    }

    @Test
    fun storageForecastHandlesShrinkingStorageAndSingleScanFallback() {
        val nowMs = 1_700_000_000_000L
        val shrinkingDiff = StorageGrowthDiff(
            currentScanId = 2L,
            previousScanId = 1L,
            previousScanTimeMs = nowMs - 4L * 86_400_000L,
            currentScanTimeMs = nowMs,
            netBytesDelta = -2_000_000_000L,
            netFilesDelta = -10,
            topGrowingFolders = emptyList(),
            categoryDeltas = emptyList()
        )
        val shrinking = StorageForecastEngine.calculate(
            totalBytes = 128_000_000_000L,
            freeBytes = 64_000_000_000L,
            sessions = emptyList(),
            storageDiff = shrinkingDiff,
            nowMs = nowMs
        )
        assertEquals(ForecastConfidence.MEASURED_SHORT_SPAN, shrinking.confidence)
        assertFalse(shrinking.isNetGrowing)
        assertNull(shrinking.daysUntilFull)
        assertNull(shrinking.projectedFullDateMs)
        assertEquals(StorageHealthStatus.EXCELLENT, shrinking.healthStatus)

        val singleScan = StorageForecastEngine.calculate(
            totalBytes = 64_000_000_000L,
            freeBytes = 32_000_000_000L,
            sessions = listOf(
                ScanSessionEntity(
                    id = 1L,
                    startedAt = nowMs - 1000L,
                    finishedAt = nowMs,
                    filesScanned = 120,
                    groupsFound = 5,
                    reclaimableBytes = 50_000_000L,
                    unreadableFiles = 0
                )
            ),
            storageDiff = null,
            categoryTotals = mapOf(
                MediaCategory.IMAGE to 8_000_000_000L,
                MediaCategory.VIDEO to 16_000_000_000L
            ),
            nowMs = nowMs
        )
        assertEquals(ForecastConfidence.ESTIMATE_SINGLE_SCAN, singleScan.confidence)
        assertNotNull(singleScan.projectedFullDateMs)
        assertEquals(2, singleScan.categoryTrends.size)
        assertEquals(MediaCategory.VIDEO.name, singleScan.categoryTrends.first().category)
    }

    @Test
    fun compressionPresetsRoundTripClampAndBackupInSettings() {
        val customPresets = listOf(
            CompressionPreset.BUILT_IN_PRESETS.first(), // filtered out on encode
            CompressionPreset(id = "c_low", name = "Tiny", imageQuality = 10, videoPresetName = "H264_480P"),
            CompressionPreset(id = "c_high", name = "Crisp", imageQuality = 99, videoPresetName = "HEVC_1080P")
        )
        val encoded = CompressionPreset.encodeList(customPresets)
        val decoded = CompressionPreset.decodeList(encoded)

        assertEquals(2, decoded.size)
        assertEquals("c_low", decoded[0].id)
        assertEquals(30, decoded[0].imageQuality)
        assertFalse(decoded[0].isBuiltIn)
        assertEquals("c_high", decoded[1].id)
        assertEquals(95, decoded[1].imageQuality)

        assertTrue(CompressionPreset.decodeList("{invalid json").isEmpty())

        val settings = AppSettings(compressionPresets = decoded)
        val restored = SettingsRepository.decode(SettingsRepository.encode(settings))
        assertEquals(decoded, restored.compressionPresets)
    }

    @Test
    fun vaultWorkspacePrunesDanglingFolderIdsAndEncryptsAtRest() {
        val folderA = VaultFolder(id = "f_tax", name = "Taxes 2026", colorHex = 0xFF4F46E5L)
        val noteSecret = VaultNote(
            id = "n_1",
            title = "SUPER_SECRET_TITLE_XYZ",
            body = "RECOVERY-CODE-99481-ALPHA",
            folderId = "f_tax"
        )
        val noteDangling = VaultNote(
            id = "n_2",
            title = "Orphan Note",
            body = "Should become unfiled",
            folderId = "deleted_folder"
        )
        val data = VaultWorkspaceData(
            folders = listOf(folderA),
            itemFolderMap = mapOf(101L to "f_tax", 202L to "deleted_folder"),
            notes = listOf(noteSecret, noteDangling)
        )

        val decoded = VaultWorkspaceData.decode(VaultWorkspaceData.encode(data))
        assertEquals(1, decoded.folders.size)
        assertEquals(mapOf(101L to "f_tax"), decoded.itemFolderMap)
        assertEquals("f_tax", decoded.notes.first { it.id == "n_1" }.folderId)
        assertNull(decoded.notes.first { it.id == "n_2" }.folderId)
        assertEquals(VaultWorkspaceData(), VaultWorkspaceData.decode("not json"))

        val file = tempFolder.newFile("vault_workspace.enc")
        val store = VaultWorkspaceStore(file, InMemoryTestVaultCryptoManager())
        assertTrue(store.save(data))
        assertTrue(file.exists() && file.length() > 0L)

        val rawBytesText = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(rawBytesText.contains("SUPER_SECRET_TITLE_XYZ"))
        assertFalse(rawBytesText.contains("RECOVERY-CODE-99481-ALPHA"))
        assertFalse(rawBytesText.contains("Taxes 2026"))

        val decrypted = store.load()
        assertEquals(1, decrypted.folders.size)
        assertEquals("Taxes 2026", decrypted.folders.first().name)
        assertEquals("RECOVERY-CODE-99481-ALPHA", decrypted.notes.first { it.id == "n_1" }.body)
        assertEquals(mapOf(101L to "f_tax"), decrypted.itemFolderMap)
    }

    @Test
    fun queueEntriesAndDuplicateDeckDecisionsAreConsistent() {
        val entry = CompressionQueueEntry(
            path = "/storage/emulated/0/DCIM/clip.mp4",
            fileName = "clip.mp4",
            originalBytes = 25_000_000L,
            savedBytes = 14_000_000L,
            status = QueueItemStatus.DONE,
            progress = 1f
        )
        assertEquals(QueueItemStatus.DONE, entry.status)
        assertEquals(14_000_000L, entry.savedBytes)
        assertEquals(3, DuplicateDeckDecision.entries.size)
        assertTrue(DuplicateDeckDecision.STAGE_EXTRAS in DuplicateDeckDecision.entries)
        assertTrue(DuplicateDeckDecision.SKIP_KEEP_ALL in DuplicateDeckDecision.entries)
        assertTrue(DuplicateDeckDecision.NOT_DUPLICATE in DuplicateDeckDecision.entries)
    }
}
