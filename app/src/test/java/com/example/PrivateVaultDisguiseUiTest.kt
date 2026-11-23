package com.example

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.data.settings.AppSettings
import com.example.ui.theme.SafaiTheme
import com.example.ui.vault.DisguisedCalculatorKeypad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PrivateVaultDisguiseUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun calculatorEvaluatesMathUnlocksOnPinAndLongPressesEqualsForBiometric() {
        var lastSubmittedCode: String? = null
        var biometricTriggered = false

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                DisguisedCalculatorKeypad(
                    onSubmitCode = { code ->
                        lastSubmittedCode = code
                        code == "2468"
                    },
                    onBiometricFallback = {
                        biometricTriggered = true
                    }
                )
            }
        }

        // Real arithmetic: 7 + 8 = 15
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_key_7").performClick()
        composeTestRule.onNodeWithTag("calc_key_+").performClick()
        composeTestRule.onNodeWithTag("calc_key_8").performClick()
        composeTestRule.onNodeWithTag("calc_key_=").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("15").assertExists()

        // Clear and enter Vault PIN 2468
        composeTestRule.onNodeWithTag("calc_key_C").performClick()
        composeTestRule.onNodeWithTag("calc_key_2").performClick()
        composeTestRule.onNodeWithTag("calc_key_4").performClick()
        composeTestRule.onNodeWithTag("calc_key_6").performClick()
        composeTestRule.onNodeWithTag("calc_key_8").performClick()
        composeTestRule.onNodeWithTag("calc_key_=").performClick()
        composeTestRule.waitForIdle()
        assertEquals("2468", lastSubmittedCode)

        // Long-press '=' triggers biometric prompt
        composeTestRule.onNodeWithTag("calc_key_=").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertTrue(biometricTriggered)
    }
}
