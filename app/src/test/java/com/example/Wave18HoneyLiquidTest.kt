package com.example

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.CustomizationDefaults
import com.example.data.settings.LightSurfaceStyle
import com.example.ui.components.GlassNavigationBar
import com.example.ui.nav.TOP_LEVEL_DESTINATIONS
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.SafaiTheme
import com.example.ui.theme.buildDarkScheme
import com.example.ui.theme.buildLightScheme
import com.example.ui.theme.liquidAmbientBackdrop
import com.example.ui.theme.primaryButtonContentColorFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave18HoneyLiquidTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun freshDefaults_useHoneyObsidianAndMinimalHomeCards() {
        val defaults = AppSettings()
        assertEquals(AccentPalette.HONEY, defaults.accentPalette)
        assertFalse("Default dark mode should use deep obsidian, not flat AMOLED black", defaults.amoledBlack)
        assertEquals(
            setOf(CustomizationDefaults.CARD_CATEGORIES, CustomizationDefaults.CARD_INSIGHTS),
            defaults.hiddenHomeCards
        )

        val light = buildLightScheme(AccentPalette.HONEY, highContrast = false, lightSurfaceStyle = LightSurfaceStyle.CRISP_WHITE)
        assertEquals(Color(0xFFFFFFFF), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)

        val dark = buildDarkScheme(AccentPalette.HONEY, amoledBlack = false, highContrast = false)
        assertEquals(Color(0xFF0D0D0F), dark.background)

        // Button ink on soft honey fills must be dark warm espresso ink, not white
        assertTrue(primaryButtonContentColorFor(AccentPalette.HONEY, dark = true) != Color.White)
        assertTrue(primaryButtonContentColorFor(AccentPalette.HONEY, dark = false) != Color.White)
    }

    @Test
    fun liquidGlassCornerRadii_areGenerousAndFloatingCapsuleRenders() {
        assertTrue(GlassTokens.CardCornerRadius.value >= 24f)
        assertTrue(GlassTokens.ChromeCornerRadius.value >= 28f)
        assertTrue(GlassTokens.PillCornerRadius.value >= 999f)

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                Box(modifier = Modifier.fillMaxSize().liquidAmbientBackdrop()) {
                    GlassNavigationBar(
                        destinations = TOP_LEVEL_DESTINATIONS,
                        currentRoute = "home",
                        onNavigateToDestination = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("glass_floating_nav_capsule").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_clean").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_storage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()
    }

    @Test
    fun liquidAmbientBackdrop_rendersInHighContrastFallback() {
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(highContrastMode = true)) {
                Box(modifier = Modifier.fillMaxSize().liquidAmbientBackdrop()) {
                    Text("High contrast safe")
                }
            }
        }

        composeTestRule.onNodeWithText("High contrast safe").assertIsDisplayed()
    }

    @Test
    fun optimizedHoneyDrawables_decodeCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val ids = listOf(
            R.drawable.img_hero_scan,
            R.drawable.img_clean_hero_minimal,
            R.drawable.img_tools_hero_minimal,
            R.drawable.img_smart_clean_banner,
            R.drawable.img_onboarding_welcome,
            R.drawable.img_onboarding_privacy,
            R.drawable.img_photo_audit,
            R.drawable.img_sound_studio,
            R.drawable.img_vault_shield,
            R.drawable.img_empty_duplicates,
            R.drawable.img_empty_history,
            R.drawable.img_empty_junk,
            R.drawable.img_empty_recycle
        )
        ids.forEach { resId ->
            val bmp = BitmapFactory.decodeResource(ctx.resources, resId)
            assertNotNull("Expected drawable $resId to decode", bmp)
            assertTrue("Expected positive size for $resId", bmp.width > 0 && bmp.height > 0)
        }
    }
}
