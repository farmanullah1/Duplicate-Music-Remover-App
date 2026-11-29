package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import com.example.data.quality.BurstShotCluster
import com.example.data.quality.BurstShotMember
import com.example.data.scan.FileStub
import com.example.data.settings.AppSettings
import com.example.data.storage.StorageIndex
import com.example.data.storage.StorageNode
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.BloatAnomaly
import com.example.domain.usecase.CategoryGrowthDelta
import com.example.domain.usecase.FolderGrowthDelta
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.audit.BurstShotPickerDialog
import com.example.ui.components.AppStorageFootprintCard
import com.example.ui.components.FilePreviewContent
import com.example.ui.components.InstalledAppItem
import com.example.ui.components.SafetyTourSheet
import com.example.ui.components.TreemapStorageHeatmap
import com.example.ui.components.WeeklyGrowthInsightsCard
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.SafaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class SafaiV9UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun weeklyGrowthInsightsCardShowsAnomalyAndRoutesInspectAndClean() {
        val diff = StorageGrowthDiff(
            currentScanId = 2L,
            previousScanId = 1L,
            previousScanTimeMs = 1_730_000_000_000L,
            currentScanTimeMs = 1_730_600_000_000L,
            netBytesDelta = 620L * 1024L * 1024L,
            netFilesDelta = 18,
            topGrowingFolders = listOf(
                FolderGrowthDelta(
                    folderPath = "/storage/emulated/0/Download",
                    displayName = "Download",
                    previousBytes = 300L * 1024L * 1024L,
                    currentBytes = 920L * 1024L * 1024L,
                    deltaBytes = 620L * 1024L * 1024L,
                    fileCountDelta = 18
                )
            ),
            categoryDeltas = listOf(CategoryGrowthDelta("VIDEO", 900L, 300L, 600L))
        )
        val anomaly = BloatAnomaly(
            folderPath = "/storage/emulated/0/Download",
            displayName = "Download",
            deltaBytes = 620L * 1024L * 1024L,
            growthPercent = 206,
            currentBytes = 920L * 1024L * 1024L
        )
        var inspected = false
        var cleaned = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                WeeklyGrowthInsightsCard(
                    diff = diff,
                    anomalies = listOf(anomaly),
                    onInspectStorage = { inspected = true },
                    onCleanQuickFolders = { cleaned = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("weekly_growth_insights_card").assertExists()
        composeTestRule.onNodeWithText("Bloat Spike Detected").assertIsDisplayed()
        composeTestRule.onNodeWithText("Download surged", substring = true).assertExists()

        composeTestRule.onNodeWithTag("weekly_insights_inspect_btn").performClick()
        composeTestRule.onNodeWithTag("weekly_insights_clean_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue(inspected)
        assertTrue(cleaned)
    }

    @Test
    fun appStorageFootprintCardShowsUsageAccessBannerFiltersAndSorts() {
        val sampleApps = listOf(
            InstalledAppItem("com.alpha.chat", "Alpha Chat", 180_000_000L, false, 90_000_000L, 40_000_000L, 50_000_000L, false),
            InstalledAppItem("com.zeta.video", "Zeta Player", 520_000_000L, false, 200_000_000L, 120_000_000L, 200_000_000L, false)
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                AppStorageFootprintCard(
                    initialApps = sampleApps,
                    initialHasUsageAccess = false
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_storage_footprint_card").assertExists()
        composeTestRule.onNodeWithTag("app_usage_access_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_row_com.alpha.chat").assertExists()
        composeTestRule.onNodeWithTag("app_row_com.zeta.video").assertExists()

        composeTestRule.onNodeWithTag("app_sort_name").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_footprint_search").performTextInput("Zeta")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_row_com.zeta.video").assertExists()
        composeTestRule.onNodeWithTag("app_row_com.alpha.chat").assertDoesNotExist()
    }

    @Test
    fun treemapStorageHeatmapFiltersCategoriesByExtension() {
        val root = "/storage/emulated/0"
        val dcim = "$root/DCIM"
        val movies = "$root/Movies"
        val index = StorageIndex(
            roots = listOf(root),
            dirBytes = mapOf(
                root to 60_000_000L,
                dcim to 15_000_000L,
                movies to 45_000_000L
            ),
            dirFileCount = mapOf(
                root to 2,
                dcim to 1,
                movies to 1
            ),
            childDirs = mapOf(root to listOf(dcim, movies)),
            filesIn = mapOf(
                dcim to listOf(FileStub("$dcim/sunset.jpg", 15_000_000L, 1_730_000_000L)),
                movies to listOf(FileStub("$movies/trip.mp4", 45_000_000L, 1_730_000_000L))
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                TreemapStorageHeatmap(
                    index = index,
                    onOpenFile = {},
                    onDeleteFile = {},
                    onArchiveFolder = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("treemap_storage_heatmap").assertExists()
        composeTestRule.onNodeWithTag("treemap_filter_photos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("treemap_tile_DCIM").assertExists()
        composeTestRule.onNodeWithTag("treemap_tile_Movies").assertDoesNotExist()

        composeTestRule.onNodeWithTag("treemap_filter_apps").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No apps & zip files found in this folder.", substring = true).assertExists()
    }

    @Test
    fun safetyTourSheetStepsThroughAllFourStepsAndFinishes() {
        var finished = false
        var skipped = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                SafetyTourSheet(
                    onFinish = { finished = true },
                    onDismiss = { skipped = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("safety_tour_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Protected Folder Allowlist").assertIsDisplayed()

        // Step 1 -> 2 -> 3 -> 4 -> Finish
        composeTestRule.onNodeWithTag("safety_tour_next_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("30-Day Recycle Bin & Undo").assertIsDisplayed()

        // Step back works
        composeTestRule.onNodeWithTag("safety_tour_prev_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Protected Folder Allowlist").assertIsDisplayed()

        composeTestRule.onNodeWithTag("safety_tour_next_btn").performClick()
        composeTestRule.onNodeWithTag("safety_tour_next_btn").performClick()
        composeTestRule.onNodeWithTag("safety_tour_next_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("AES-256 Vault & Secure Shredder").assertIsDisplayed()
        composeTestRule.onNodeWithText("Finish Tour").assertIsDisplayed()

        composeTestRule.onNodeWithTag("safety_tour_next_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue(finished)
        assertFalse(skipped)
    }

    @Test
    fun burstShotPickerTriggersKeepBestAndTrashRest() {
        val best = MediaFile("/DCIM/IMG_A.jpg", "IMG_A.jpg", 4_000_000L, 1_000L, MediaCategory.IMAGE, "image/jpeg", "jpg")
        val extra = MediaFile("/DCIM/IMG_B.jpg", "IMG_B.jpg", 2_500_000L, 1_500L, MediaCategory.IMAGE, "image/jpeg", "jpg")
        val cluster = BurstShotCluster(
            burstGroupKey = "burst_1",
            folderName = "Camera",
            bestShot = BurstShotMember(best, 94, 96, true, "Best Shot · Crisp (94/100)"),
            candidatesToTrash = listOf(BurstShotMember(extra, 60, 58, false, "Fair (60/100)")),
            totalReclaimableBytes = extra.sizeBytes
        )
        var cleanedClusterKey: String? = null

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                BurstShotPickerDialog(
                    clusters = listOf(cluster),
                    isBusy = false,
                    onDismiss = {},
                    onKeepBestAndTrashRest = { cleanedClusterKey = it.burstGroupKey }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("burst_picker_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("burst_clean_btn_burst_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("burst_1", cleanedClusterKey)
    }

    @Test
    fun filePreviewShredRequiresConfirmationBeforeTriggering() {
        val sample = MediaFile("/DCIM/IMG_B.jpg", "IMG_B.jpg", 2_500_000L, 1_500L, MediaCategory.IMAGE, "image/jpeg", "jpg")
        var shreddedFile = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                FilePreviewContent(
                    file = sample,
                    onOpen = {},
                    onShare = {},
                    onSecureShred = { shreddedFile = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("preview_shred_btn").performClick()
        composeTestRule.waitForIdle()
        assertFalse(shreddedFile)
        composeTestRule.onNodeWithTag("confirm_shred_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(shreddedFile)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keyboardShortcutsRespectActiveTextInputGuard() {
        var findCount = 0
        var selectAllCount = 0
        var deleteCount = 0
        var escapeCount = 0
        var isEditing by mutableStateOf(false)

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Box(
                    modifier = Modifier
                        .size(300.dp)
                        .safaiKeyboardShortcuts(
                            onFind = { findCount++ },
                            onSelectAll = { selectAllCount++ },
                            onDeleteSelection = { deleteCount++ },
                            onEscape = { escapeCount++ },
                            isTextInputActive = { isEditing }
                        )
                ) {
                    OutlinedTextField(
                        value = "query",
                        onValueChange = {},
                        modifier = Modifier.testTag("shortcut_input")
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shortcut_input").performClick()
        composeTestRule.waitForIdle()

        // When NOT marked as text input active, Delete & Ctrl+A fire
        composeTestRule.onNodeWithTag("shortcut_input").performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.A) }
            pressKey(Key.Delete)
            withKeyDown(Key.CtrlLeft) { pressKey(Key.F) }
            pressKey(Key.Escape)
        }
        assertEquals(1, selectAllCount)
        assertEquals(1, deleteCount)
        assertEquals(1, findCount)
        assertEquals(1, escapeCount)

        // When text input IS active, Backspace/Delete and Ctrl+A are passed through (not intercepted)
        isEditing = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shortcut_input").performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.A) }
            pressKey(Key.Backspace)
            pressKey(Key.Delete)
            withKeyDown(Key.CtrlLeft) { pressKey(Key.F) }
            pressKey(Key.Escape)
        }
        assertEquals(1, selectAllCount)
        assertEquals(1, deleteCount)
        assertEquals(2, findCount)
        assertEquals(2, escapeCount)
    }
}
