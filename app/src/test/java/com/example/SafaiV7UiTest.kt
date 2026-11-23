package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryTotal
import com.example.data.db.CleanupHistoryEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.quality.OcrIndexProgress
import com.example.data.repository.HomeStats
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.SmartSimulationBucket
import com.example.domain.usecase.SmartSimulationReport
import com.example.ui.audit.AuditFilter
import com.example.ui.audit.PhotoAuditFilterAndStageBar
import com.example.ui.components.CelebrationBurstOverlay
import com.example.ui.components.FilePreviewContent
import com.example.ui.components.HealthScoreCard
import com.example.ui.history.CleanupHistoryContent
import com.example.ui.history.HistoryToolFilter
import com.example.ui.home.SmartSimulationSheet
import com.example.ui.theme.SafaiTheme
import com.example.ui.vault.VaultPassphraseFormContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class SafaiV7UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun healthScoreCardRendersTrendSparklineAndDeltaBadge() {
        val now = 1_730_000_000_000L
        val stats = HomeStats(
            totalBytes = 128_000_000_000L,
            freeBytes = 52_000_000_000L,
            categoryTotals = mapOf(
                MediaCategory.IMAGE to CategoryTotal(MediaCategory.IMAGE.name, 40, 180_000_000L)
            ),
            openGroups = 2,
            reclaimableBytes = 420_000_000L,
            trashCount = 1,
            trashBytes = 12_000_000L,
            lastScanAt = now,
            totalFreedBytes = 1_500_000_000L
        )
        val history = listOf(
            ScanSessionEntity(
                id = 1L,
                startedAt = now - 86_400_000L,
                finishedAt = now - 86_390_000L,
                filesScanned = 300,
                groupsFound = 5,
                reclaimableBytes = 900_000_000L,
                unreadableFiles = 0,
                healthScore = 68,
                freeBytesSnapshot = 48_000_000_000L
            ),
            ScanSessionEntity(
                id = 2L,
                startedAt = now,
                finishedAt = now + 5_000L,
                filesScanned = 310,
                groupsFound = 2,
                reclaimableBytes = 420_000_000L,
                unreadableFiles = 0,
                healthScore = 84,
                freeBytesSnapshot = 52_000_000_000L
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                HealthScoreCard(
                    stats = stats,
                    history = history,
                    onNavigateRoute = {},
                    onExploreStorage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("health_score_card").assertExists()
        composeTestRule.onNodeWithTag("health_sparkline_canvas").assertExists()
        composeTestRule.onNodeWithTag("health_delta_badge").assertExists()
        composeTestRule.onNodeWithText("+16 pts").assertExists()
    }

    @Test
    fun smartSimulationSheetDisplaysBreakdownAndConfirms() {
        var confirmed = false
        val report = SmartSimulationReport(
            totalItems = 14,
            totalBytesToReclaim = 385_000_000L,
            recoverableBytes = 310_000_000L,
            permanentJunkBytes = 75_000_000L,
            projectedFreeBytesAfter = 42_385_000_000L,
            totalDeviceBytes = 128_000_000_000L,
            skippedProtectedCount = 2,
            buckets = listOf(
                SmartSimulationBucket(
                    id = "exact",
                    label = "Exact Duplicate Copies",
                    itemCount = 8,
                    bytes = 310_000_000L,
                    recoverableViaTrash = true,
                    sampleNames = listOf("IMG_102.jpg", "IMG_103.jpg")
                ),
                SmartSimulationBucket(
                    id = "junk",
                    label = "Temp & Log Cache",
                    itemCount = 6,
                    bytes = 75_000_000L,
                    recoverableViaTrash = false,
                    sampleNames = listOf("app_cache.tmp")
                )
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                SmartSimulationSheet(
                    report = report,
                    onConfirmExecute = { confirmed = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("smart_simulation_sheet").assertExists()
        composeTestRule.onNodeWithText("Exact Duplicate Copies").assertExists()
        composeTestRule.onNodeWithText("Temp & Log Cache").assertExists()
        composeTestRule.onNodeWithText("2 protected item(s) safely shielded.").assertExists()
        composeTestRule.onNodeWithTag("simulation_confirm_clean_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(confirmed)
    }

    @Test
    fun filePreviewContentDisplaysOcrTagsCorruptAndExifBadges() {
        val sampleFile = MediaFile(
            path = "/storage/emulated/0/Pictures/Screenshots/receipt_tax_2026.png",
            name = "receipt_tax_2026.png",
            sizeBytes = 245_000L,
            modifiedMs = 1_730_000_000_000L,
            category = MediaCategory.IMAGE,
            mime = "image/png",
            extension = "png"
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                FilePreviewContent(
                    file = sampleFile,
                    onOpen = {},
                    onShare = {},
                    ocrTextSnippet = "Invoice #9821 Total $42.90 Paid",
                    ocrTags = listOf("Receipt", "Invoice"),
                    corruptReason = "Unreadable image header",
                    hasExifGps = true
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("preview_corrupt_badge").assertExists()
        composeTestRule.onNodeWithTag("preview_exif_gps_badge").assertExists()
        composeTestRule.onNodeWithTag("preview_ocr_card").assertExists()
        composeTestRule.onNodeWithText("Invoice #9821 Total $42.90 Paid").assertExists()
    }

    @Test
    fun cleanupHistoryContentTriggersRollbackCallbackAndFilters() {
        var selectedFilter by mutableStateOf(HistoryToolFilter.ALL)
        var rolledBackEntryId: Long? = null
        val entries = listOf(
            CleanupHistoryEntity(
                id = 11L,
                timestampMs = 1_730_000_000_000L,
                toolSource = "SMART_CLEAN",
                summaryTitle = "Smart Clean Sweep",
                itemCount = 6,
                bytesFreed = 180_000_000L,
                trashIdsCsv = "1,2,3",
                sampleNames = "copy1.jpg, copy2.jpg",
                rolledBack = false
            ),
            CleanupHistoryEntity(
                id = 12L,
                timestampMs = 1_729_900_000_000L,
                toolSource = "DOWNLOADS_ORGANIZER",
                summaryTitle = "Stale Downloads Cleanup",
                itemCount = 3,
                bytesFreed = 64_000_000L,
                trashIdsCsv = "",
                sampleNames = "installer_v1.apk",
                rolledBack = false
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                CleanupHistoryContent(
                    entries = entries,
                    netFreedBytes = 244_000_000L,
                    selectedFilter = selectedFilter,
                    rollingBackId = null,
                    onSelectFilter = { selectedFilter = it },
                    onRollbackRun = { rolledBackEntryId = it.id },
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_summary_card").assertExists()
        composeTestRule.onNodeWithTag("history_entry_11").assertExists()
        composeTestRule.onNodeWithTag("history_entry_12").assertExists()

        composeTestRule.onNodeWithTag("history_rollback_11").performClick()
        composeTestRule.waitForIdle()
        assertEquals(11L, rolledBackEntryId)

        composeTestRule.onNodeWithText("Downloads (1)").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_entry_11").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_entry_12").assertExists()
    }

    @Test
    fun photoAuditBarSupportsCorruptFilterAndOcrSearch() {
        var filter by mutableStateOf(AuditFilter.FLAGGED)
        var query by mutableStateOf("")

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                androidx.compose.foundation.layout.Column {
                    PhotoAuditFilterAndStageBar(
                        filter = filter,
                        deckCount = 4,
                        indexedOcrCount = 12,
                        ocrProgress = OcrIndexProgress(indexedNow = 3, totalPending = 10, totalIndexedInDb = 12),
                        showOcrSearch = true,
                        ocrSearchQuery = query,
                        onOcrSearchChange = { query = it },
                        onSelectFilter = { filter = it },
                        onResetFilter = {
                            filter = AuditFilter.FLAGGED
                            query = ""
                        },
                        onStageAllFlagged = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audit_ocr_search_input").performTextInput("invoice")
        composeTestRule.waitForIdle()
        assertEquals("invoice", query)

        composeTestRule.onNodeWithText("Corrupt / 0-Byte").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AuditFilter.CORRUPT_MEDIA, filter)
    }

    @Test
    fun vaultPassphraseFormEnforcesConfirmationMatchAndRespectsReduceMotion() {
        var confirmedPassphrase: String? = null

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Box(Modifier.fillMaxSize()) {
                    CelebrationBurstOverlay(
                        visible = true,
                        triggerKey = 1,
                        modifier = Modifier.size(120.dp)
                    )
                    VaultPassphraseFormContent(
                        subtitle = "Create a strong passphrase.",
                        confirmLabel = "Export",
                        requireConfirmation = true,
                        onConfirm = { confirmedPassphrase = it },
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // When reduceMotion = true, CelebrationBurstOverlay skips rendering its confetti canvas
        composeTestRule.onNodeWithTag("celebration_burst_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("vault_passphrase_confirm_btn").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("vault_passphrase_input").performTextInput("Safai!Strong99")
        composeTestRule.onNodeWithTag("vault_passphrase_confirm_input").performTextInput("Mismatch123")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Passphrases do not match").assertExists()
        composeTestRule.onNodeWithText("Strong").assertExists()
        composeTestRule.onNodeWithTag("vault_passphrase_confirm_btn").assertIsNotEnabled()
    }

    @Test
    fun vaultPassphraseFormConfirmsWhenPassphrasesMatch() {
        var confirmedPassphrase: String? = null

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                VaultPassphraseFormContent(
                    subtitle = "Create a strong passphrase.",
                    confirmLabel = "Export",
                    requireConfirmation = true,
                    onConfirm = { confirmedPassphrase = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vault_passphrase_input").performTextInput("Safai!Strong99")
        composeTestRule.onNodeWithTag("vault_passphrase_confirm_input").performTextInput("Safai!Strong99")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vault_passphrase_confirm_btn").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals("Safai!Strong99", confirmedPassphrase)
    }
}
