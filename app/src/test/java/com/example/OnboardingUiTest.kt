package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.core.StorageAccess
import com.example.data.settings.AppSettings
import com.example.ui.onboarding.OnboardingPagerContent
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
@Config(sdk = [36], application = Application::class)
class OnboardingUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun fourPageInteractiveOnboardingStepsThroughDemoAndDigestOptIn() {
        var cleanupReminder by mutableStateOf(false)
        var weeklyDigest by mutableStateOf(true)
        var finishedScan: Boolean? = null

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                OnboardingPagerContent(
                    storageMode = StorageAccess.Mode.NONE,
                    cleanupReminder = cleanupReminder,
                    weeklyDigestEnabled = weeklyDigest,
                    onToggleReminder = { cleanupReminder = it },
                    onToggleWeeklyDigest = { weeklyDigest = it },
                    onFinish = { startScan -> finishedScan = startScan }
                )
            }
        }

        // Page 0: Welcome
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Step 1 of 4").assertExists()
        composeTestRule.onNodeWithTag("onboarding_next_btn").performClick()

        // Page 1: Interactive Smart Clean Demo
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Try Smart Clean Preview").assertExists()
        composeTestRule.onNodeWithTag("onboarding_demo_toggle_0").performClick()
        composeTestRule.onNodeWithTag("onboarding_preview_continue_btn").performClick()

        // Page 2: Permissions Health Check
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Storage Access").assertExists()
        composeTestRule.onNodeWithTag("onboarding_perms_continue_btn").performClick()

        // Page 3: Digest Opt-In + Finish
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Weekly Cleanup Digest").assertExists()
        composeTestRule.onNodeWithTag("onboarding_digest_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertFalse(weeklyDigest)

        composeTestRule.onNodeWithTag("onboarding_reminder_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(cleanupReminder)

        composeTestRule.onNodeWithTag("onboarding_finish_scan_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, finishedScan)
    }
}
