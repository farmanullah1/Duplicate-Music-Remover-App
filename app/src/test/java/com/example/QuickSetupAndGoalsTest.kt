package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.settings.AccentPalette
import com.example.data.settings.AmbientBackgroundStyle
import com.example.data.settings.AppSettings
import com.example.data.settings.CleanViewMode
import com.example.data.settings.FontStylePreset
import com.example.data.settings.NavBarStyle
import com.example.data.settings.QuickSetupDefaults
import com.example.data.settings.StarterProfile
import com.example.data.settings.StarterProfileId
import com.example.data.settings.ThemeMode
import com.example.ui.components.CleanupGoalPresetsRow
import com.example.ui.settings.QuickSetupWizardDialog
import com.example.ui.theme.SafaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class QuickSetupAndGoalsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun applyStarterProfile_configuresExpectedSettingsForAllProfiles() {
        val base = AppSettings(vaultPinHash = "KEEP_PIN")

        val balanced = QuickSetupDefaults.applyStarterProfile(
            base = base,
            profile = QuickSetupDefaults.byId(StarterProfileId.BALANCED)
        )
        assertEquals(AccentPalette.HONEY, balanced.accentPalette)
        assertEquals(4, balanced.pinnedNavTabs.size)
        assertEquals("KEEP_PIN", balanced.vaultPinHash)

        val minimal = QuickSetupDefaults.applyStarterProfile(
            base = base,
            profile = QuickSetupDefaults.byId(StarterProfileId.MINIMAL_CALM),
            themeMode = ThemeMode.LIGHT
        )
        assertEquals(AmbientBackgroundStyle.SOLID_CLEAN, minimal.ambientBackgroundStyle)
        assertEquals(3, minimal.pinnedNavTabs.size)
        assertFalse(minimal.showHomeStreakChip)
        assertFalse(minimal.showHomeTipsBanner)
        assertEquals(ThemeMode.LIGHT, minimal.themeMode)

        val gallery = QuickSetupDefaults.applyStarterProfile(
            base = base,
            profile = QuickSetupDefaults.byId(StarterProfileId.GALLERY_CURATOR)
        )
        assertEquals("clean", gallery.startTabRoute)
        assertEquals(CleanViewMode.GRID, gallery.cleanDefaultViewMode)

        val power = QuickSetupDefaults.applyStarterProfile(
            base = base,
            profile = QuickSetupDefaults.byId(StarterProfileId.POWER_USER),
            confirmExitOnBack = true,
            cleanupReminder = true
        )
        assertEquals(FontStylePreset.TECH_MONO, power.fontStylePreset)
        assertEquals(5, power.pinnedNavTabs.size)
        assertEquals(4, power.explorerGridColumns)
        assertTrue(power.explorerShowHidden)
        assertEquals(2, power.byteDecimals)
        assertTrue(power.confirmExitOnBack)
        assertTrue(power.cleanupReminder)
    }

    @Test
    fun quickSetupWizard_advancesThroughThreeStepsAndAppliesProfile() {
        var appliedSettings: AppSettings? = null
        var appliedProfile: StarterProfile? = null

        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                QuickSetupWizardDialog(
                    initialSettings = AppSettings(),
                    onApply = { s, p ->
                        appliedSettings = s
                        appliedProfile = p
                    },
                    onDismiss = {}
                )
            }
        }

        // Step 1: pick Power User
        composeRule.onNodeWithTag("qs_profile_power_user").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("qs_next_btn").performClick()

        // Step 2: choose Dark mode and Docked Bar
        composeRule.onNodeWithTag("qs_theme_dark").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("qs_nav_docked_bar").performClick()
        composeRule.onNodeWithTag("qs_next_btn").performClick()

        // Step 3: enable confirm exit and apply
        composeRule.onNodeWithTag("qs_toggle_confirm_exit").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("qs_apply_btn").performClick()

        assertNotNull(appliedSettings)
        assertEquals(StarterProfileId.POWER_USER, appliedProfile?.id)
        assertEquals(ThemeMode.DARK, appliedSettings?.themeMode)
        assertEquals(NavBarStyle.DOCKED_BAR, appliedSettings?.navBarStyle)
        assertTrue(appliedSettings?.confirmExitOnBack == true)
    }

    @Test
    fun cleanupGoalPresetsRow_invokesAllFourGoalCallbacks() {
        var fastCount = 0
        var galleryCount = 0
        var socialCount = 0
        var safeCount = 0

        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                CleanupGoalPresetsRow(
                    onFreeSpaceFast = { fastCount++ },
                    onCleanGallery = { galleryCount++ },
                    onSocialSlim = { socialCount++ },
                    onSafeTidy = { safeCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("goal_preset_free_space_fast").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("goal_preset_clean_gallery").performClick()
        composeRule.onNodeWithTag("goal_preset_social_slim").performClick()
        composeRule.onNodeWithTag("goal_preset_safe_tidy").performClick()

        assertEquals(1, fastCount)
        assertEquals(1, galleryCount)
        assertEquals(1, socialCount)
        assertEquals(1, safeCount)
    }
}
