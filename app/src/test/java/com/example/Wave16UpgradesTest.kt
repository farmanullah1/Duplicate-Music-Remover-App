package com.example

import com.example.data.cleaner.QuickFolderItem
import com.example.data.cleaner.QuickFolderSource
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.folders.QuickFolderAgeFilter
import com.example.ui.folders.QuickFolderSort
import com.example.ui.folders.QuickFolderSourceFilter
import com.example.ui.folders.filterAndSortQuickFolderItems
import com.example.ui.settings.PrivacyCheckId
import com.example.ui.settings.applyPrivacyHealthFix
import com.example.ui.settings.evaluatePrivacyHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave16UpgradesTest {

    @Test
    fun quickFolderSearchAndSortFilterProperly() {
        val sample = listOf(
            QuickFolderItem(
                file = MediaFile(
                    path = "/storage/emulated/0/Download/report_2025.pdf",
                    name = "report_2025.pdf",
                    sizeBytes = 500L,
                    modifiedMs = 3_000L,
                    category = MediaCategory.DOCUMENT,
                    mime = "application/pdf",
                    extension = "pdf"
                ),
                source = QuickFolderSource.DOWNLOADS,
                relativeFolder = "Download",
                ageDays = 40
            ),
            QuickFolderItem(
                file = MediaFile(
                    path = "/storage/emulated/0/Download/alpha_big.zip",
                    name = "alpha_big.zip",
                    sizeBytes = 9_000L,
                    modifiedMs = 1_000L,
                    category = MediaCategory.ARCHIVE,
                    mime = "application/zip",
                    extension = "zip"
                ),
                source = QuickFolderSource.DOWNLOADS,
                relativeFolder = "Download",
                ageDays = 100
            ),
            QuickFolderItem(
                file = MediaFile(
                    path = "/storage/emulated/0/Pictures/Screenshots/shot_alpha.png",
                    name = "shot_alpha.png",
                    sizeBytes = 1_500L,
                    modifiedMs = 5_000L,
                    category = MediaCategory.IMAGE,
                    mime = "image/png",
                    extension = "png"
                ),
                source = QuickFolderSource.SCREENSHOTS,
                relativeFolder = "Pictures/Screenshots",
                ageDays = 10
            )
        )

        // Default LARGEST
        val largest = filterAndSortQuickFolderItems(
            sample,
            QuickFolderSourceFilter.ALL,
            QuickFolderAgeFilter.ALL,
            "",
            QuickFolderSort.LARGEST
        )
        assertEquals(listOf("alpha_big.zip", "shot_alpha.png", "report_2025.pdf"), largest.map { it.file.name })

        // Search query + NAME sort
        val alpha = filterAndSortQuickFolderItems(
            sample,
            QuickFolderSourceFilter.ALL,
            QuickFolderAgeFilter.ALL,
            "ALPHA",
            QuickFolderSort.NAME
        )
        assertEquals(listOf("alpha_big.zip", "shot_alpha.png"), alpha.map { it.file.name })

        // OLDEST & NEWEST
        val oldest = filterAndSortQuickFolderItems(
            sample,
            QuickFolderSourceFilter.ALL,
            QuickFolderAgeFilter.OLDER_30D,
            "",
            QuickFolderSort.OLDEST
        )
        assertEquals(listOf("alpha_big.zip", "report_2025.pdf"), oldest.map { it.file.name })

        val newest = filterAndSortQuickFolderItems(
            sample,
            QuickFolderSourceFilter.ALL,
            QuickFolderAgeFilter.ALL,
            "",
            QuickFolderSort.NEWEST
        )
        assertEquals("shot_alpha.png", newest.first().file.name)
    }

    @Test
    fun privacyHealthFixResolvesEachSettingSafely() {
        val risky = AppSettings(
            cloudAiEnabled = true,
            cloudAiConsentGrantedAtMs = 12345L,
            trashRetentionDays = 7,
            vaultAutoLockSeconds = 0,
            confirmBatchDeletes = false
        )
        assertEquals(0, evaluatePrivacyHealth(risky).passedCount)

        val fixedOffline = applyPrivacyHealthFix(risky, PrivacyCheckId.OFFLINE_MODE)
        assertEquals(false, fixedOffline.cloudAiEnabled)
        assertEquals(0L, fixedOffline.cloudAiConsentGrantedAtMs)

        val fixedRetention = applyPrivacyHealthFix(fixedOffline, PrivacyCheckId.RECYCLE_RETENTION)
        assertTrue(fixedRetention.trashRetentionDays >= 30)

        val fixedLock = applyPrivacyHealthFix(fixedRetention, PrivacyCheckId.VAULT_AUTO_LOCK)
        assertEquals(120, fixedLock.vaultAutoLockSeconds)

        val fixedConfirm = applyPrivacyHealthFix(fixedLock, PrivacyCheckId.CONFIRM_BATCH_DELETE)
        assertTrue(fixedConfirm.confirmBatchDeletes)
        assertEquals(4, evaluatePrivacyHealth(fixedConfirm).passedCount)
    }
}
