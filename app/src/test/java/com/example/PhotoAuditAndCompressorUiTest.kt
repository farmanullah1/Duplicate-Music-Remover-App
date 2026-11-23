package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.compress.VideoCompressionPreset
import com.example.data.settings.AppSettings
import com.example.ui.audit.AuditFilter
import com.example.ui.audit.PhotoAuditFilterAndStageBar
import com.example.ui.compress.MediaCompressorPresetCard
import com.example.ui.theme.SafaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhotoAuditAndCompressorUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun photoAuditFilterAndStageAllFlaggedTriggersCallbacks() {
        var selectedFilter by mutableStateOf(AuditFilter.FLAGGED)
        var stageFlaggedClicked = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                PhotoAuditFilterAndStageBar(
                    filter = selectedFilter,
                    deckCount = 5,
                    onSelectFilter = { selectedFilter = it },
                    onResetFilter = { selectedFilter = AuditFilter.FLAGGED },
                    onStageAllFlagged = { stageFlaggedClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Receipts & Docs").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AuditFilter.RECEIPTS_AND_DOCS, selectedFilter)

        composeTestRule.onNodeWithTag("audit_stage_flagged_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(stageFlaggedClicked)
    }

    @Test
    fun mediaCompressorPresetSelectorSwitchesImageQualityAndHevcVideoPresets() {
        var imageQuality by mutableIntStateOf(75)
        var videoPreset by mutableStateOf(VideoCompressionPreset.HEVC_1080P)

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                MediaCompressorPresetCard(
                    imageQuality = imageQuality,
                    videoPreset = videoPreset,
                    onSelectImageQuality = { imageQuality = it },
                    onSelectVideoPreset = { videoPreset = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("photo_preset_60").performClick()
        composeTestRule.onNodeWithTag("video_preset_HEVC_720P").performClick()
        composeTestRule.waitForIdle()

        assertEquals(60, imageQuality)
        assertEquals(VideoCompressionPreset.HEVC_720P, videoPreset)
    }
}
