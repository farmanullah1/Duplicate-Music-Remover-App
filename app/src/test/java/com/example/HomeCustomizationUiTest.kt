package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.settings.AppSettings
import com.example.data.settings.DEFAULT_HOME_TOOL_ORDER
import com.example.ui.home.HomeToolCustomizerSheet
import com.example.ui.home.WeeklySavingsGoalCard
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
class HomeCustomizationUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun weeklySavingsGoalCardDisplaysCurrentAndBestStreak() {
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                WeeklySavingsGoalCard(
                    settings = AppSettings(
                        storageSavingsGoalBytes = 2_000_000_000L,
                        weeklyGoalProgressBytes = 1_000_000_000L,
                        cleanupStreakWeeks = 3,
                        bestStreakWeeks = 7
                    ),
                    onSelectGoalBytes = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_streak_card").assertExists()
        composeTestRule.onNodeWithText("3w · Best 7w").assertExists()
    }

    @Test
    fun customizerSheetReordersHidesAndResetsTools() {
        var order by mutableStateOf(DEFAULT_HOME_TOOL_ORDER)
        var hidden by mutableStateOf(emptySet<String>())
        var resetCalled = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                HomeToolCustomizerSheet(
                    order = order,
                    hiddenTools = hidden,
                    onUpdateTools = { nextOrder, nextHidden ->
                        order = nextOrder
                        hidden = nextHidden
                    },
                    onResetDefaults = {
                        resetCalled = true
                        order = DEFAULT_HOME_TOOL_ORDER
                        hidden = emptySet()
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("customize_tools_sheet").assertExists()

        // Toggle Duplicates visibility off
        composeTestRule.onNodeWithTag("tool_visibility_switch_duplicates").performClick()
        composeTestRule.waitForIdle()
        assertTrue("duplicates" in hidden)

        // Move Duplicates down one slot
        composeTestRule.onNodeWithTag("tool_move_down_duplicates").performClick()
        composeTestRule.waitForIdle()
        assertEquals("photo_audit", order[0])
        assertEquals("duplicates", order[1])

        // Reset defaults
        composeTestRule.onNodeWithTag("customize_tools_reset_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(resetCalled)
        assertEquals(DEFAULT_HOME_TOOL_ORDER, order)
        assertTrue(hidden.isEmpty())
    }
}
