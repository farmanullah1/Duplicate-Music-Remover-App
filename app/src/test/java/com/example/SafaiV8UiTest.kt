package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.db.CleanupHistoryEntity
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRuleMatchResult
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.FilePreviewContent
import com.example.ui.components.ImageCurtainComparison
import com.example.ui.components.RangeSelectionBar
import com.example.ui.components.StickyFolderHeader
import com.example.ui.components.selectPathRange
import com.example.ui.history.MonthlyCleanupHeatmapCard
import com.example.ui.home.LowSpaceAlertBanner
import com.example.ui.home.ResumeScanBanner
import com.example.ui.rules.SmartRuleBuilderContent
import com.example.ui.theme.SafaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class SafaiV8UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun monthlyCleanupHeatmapCardAggregatesMonthAndRevealsDayDetail() {
        val month = YearMonth.of(2026, 5)
        val tsDay15 = month.atDay(15).atTime(10, 30)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val rolledBackTs = month.atDay(16).atTime(12, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val entries = listOf(
            CleanupHistoryEntity(
                id = 1L,
                timestampMs = tsDay15,
                toolSource = "SMART_CLEAN",
                summaryTitle = "Clean 1",
                itemCount = 4,
                bytesFreed = 2_000_000L,
                rolledBack = false
            ),
            CleanupHistoryEntity(
                id = 2L,
                timestampMs = rolledBackTs,
                toolSource = "DUPLICATES",
                summaryTitle = "Rolled back",
                itemCount = 2,
                bytesFreed = 1_000_000L,
                rolledBack = true
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                MonthlyCleanupHeatmapCard(
                    entries = entries,
                    initialMonth = month
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_heatmap_card").assertExists()
        composeTestRule.onNodeWithText("1 active day(s)", substring = true).assertExists()

        composeTestRule.onNodeWithTag("heatmap_day_15").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_heatmap_day_detail").assertIsDisplayed()
        composeTestRule.onNodeWithText("May 15: 1 run(s)", substring = true).assertExists()
    }

    @Test
    fun smartRuleBuilderDisplaysPreviewCountAndSavesRule() {
        var savedRule: SmartRuleEntity? = null
        val sampleMatch = MediaFile(
            path = "/storage/emulated/0/Download/old.apk",
            name = "old.apk",
            sizeBytes = 4_500_000L,
            modifiedMs = 1_700_000_000_000L,
            category = MediaCategory.OTHER,
            mime = "application/vnd.android.package-archive",
            extension = "apk"
        )
        val preview = SmartRuleMatchResult(
            ruleId = 0L,
            matchedFiles = listOf(sampleMatch),
            totalBytes = 4_500_000L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                SmartRuleBuilderContent(
                    initialRule = SmartRuleEntity(
                        name = "Old Downloads",
                        sourceType = RuleSourceType.DOWNLOADS.name,
                        minAgeDays = 30,
                        minSizeMb = 0,
                        actionType = RuleActionType.RECYCLE_BIN.name,
                        createdAtMs = 1_700_000_000_000L
                    ),
                    previewResult = preview,
                    onPreviewRequested = {},
                    onSave = { savedRule = it },
                    onCancel = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rule_preview_badge").assertExists()
        composeTestRule.onNodeWithText("Dry-run preview: Matches 1 file(s)", substring = true).assertExists()

        composeTestRule.onNodeWithTag("rule_save_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Old Downloads", savedRule?.name)
    }

    @Test
    fun filePreviewContentShowsInlineMediaPlayerForAudio() {
        val audioFile = MediaFile(
            path = "/storage/emulated/0/Recordings/interview.m4a",
            name = "interview.m4a",
            sizeBytes = 1_240_000L,
            modifiedMs = 1_730_000_000_000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mp4",
            extension = "m4a",
            durationMs = 45_000L,
            bitrateKbps = 128
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                FilePreviewContent(
                    file = audioFile,
                    onOpen = {},
                    onShare = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("preview_media_player_card").assertExists()
        composeTestRule.onNodeWithTag("preview_media_play_btn").assertExists()
    }

    @Test
    fun rangeSelectionHelperAndStickyFolderHeaderActionsWork() {
        val paths = listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg", "e.jpg")
        assertEquals(setOf("b.jpg", "c.jpg", "d.jpg"), selectPathRange(paths, "b.jpg", "d.jpg"))
        assertEquals(setOf("b.jpg", "c.jpg", "d.jpg"), selectPathRange(paths, "d.jpg", "b.jpg"))
        assertTrue(selectPathRange(paths, "b.jpg", "missing.jpg").isEmpty())

        var toggledFolder = false
        var filledRange = false
        var selectedAll = false
        var cleared = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Column {
                    StickyFolderHeader(
                        folderTitle = "Downloads",
                        itemCount = 5,
                        totalBytes = 10_000_000L,
                        selectedCount = 2,
                        onToggleSelectFolder = { toggledFolder = true }
                    )
                    RangeSelectionBar(
                        selectedCount = 2,
                        onSelectRange = { filledRange = true },
                        onSelectAll = { selectedAll = true },
                        onClear = { cleared = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sticky_folder_toggle_Downloads").performClick()
        composeTestRule.onNodeWithTag("range_select_fill_btn").performClick()
        composeTestRule.onNodeWithTag("range_select_all_btn").performClick()
        composeTestRule.onNodeWithTag("range_select_clear_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue(toggledFolder)
        assertTrue(filledRange)
        assertTrue(selectedAll)
        assertTrue(cleared)
    }

    @Test
    fun lowSpaceAlertAndResumeScanBannersTriggerAllActions() {
        var cleanClicked = false
        var rulesClicked = false
        var dismissClicked = false
        var resumeClicked = false
        var discardClicked = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Column {
                    LowSpaceAlertBanner(
                        freeBytes = 3_200_000_000L,
                        freePercent = 5,
                        onCleanNow = { cleanClicked = true },
                        onSmartRules = { rulesClicked = true },
                        onDismiss = { dismissClicked = true }
                    )
                    ResumeScanBanner(
                        processedCount = 180,
                        totalCandidates = 420,
                        phase = "HASHING",
                        onResume = { resumeClicked = true },
                        onDiscard = { discardClicked = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_low_space_banner").assertExists()
        composeTestRule.onNodeWithTag("home_resume_scan_card").assertExists()

        composeTestRule.onNodeWithTag("home_low_space_clean_btn").performClick()
        composeTestRule.onNodeWithTag("home_low_space_rules_btn").performClick()
        composeTestRule.onNodeWithTag("home_low_space_dismiss_btn").performClick()
        composeTestRule.onNodeWithTag("home_resume_scan_btn").performClick()
        composeTestRule.onNodeWithTag("home_discard_checkpoint_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue(cleanClicked)
        assertTrue(rulesClicked)
        assertTrue(dismissClicked)
        assertTrue(resumeClicked)
        assertTrue(discardClicked)
    }

    @Test
    fun imageCurtainComparisonLoupeToggleShowsMagnifierStrip() {
        val photoA = MediaFile(
            path = "/storage/emulated/0/DCIM/IMG_101.jpg",
            name = "IMG_101.jpg",
            sizeBytes = 3_100_000L,
            modifiedMs = 1_730_000_000_000L,
            category = MediaCategory.IMAGE,
            mime = "image/jpeg",
            extension = "jpg",
            width = 4000,
            height = 3000
        )
        val photoB = photoA.copy(
            path = "/storage/emulated/0/DCIM/IMG_102.jpg",
            name = "IMG_102.jpg",
            sizeBytes = 2_400_000L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                ImageCurtainComparison(
                    fileA = photoA,
                    fileB = photoB,
                    onOpenFile = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("compare_loupe_toggle").assertExists()
        composeTestRule.onNodeWithTag("compare_loupe_strip").assertDoesNotExist()

        composeTestRule.onNodeWithTag("compare_loupe_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("compare_loupe_strip").assertIsDisplayed()
    }
}
