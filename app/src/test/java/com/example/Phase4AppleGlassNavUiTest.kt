package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryTotal
import com.example.data.repository.HomeStats
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ThemeMode
import com.example.domain.model.MediaCategory
import com.example.ui.clean.CleanHubContent
import com.example.ui.components.*
import com.example.ui.nav.AdaptiveScaffold
import com.example.ui.nav.LocalWindowWidthSizeClass
import com.example.ui.tools.ToolsHubContent
import com.example.ui.theme.*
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
class Phase4AppleGlassNavUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun adaptiveScaffoldSwitchesBetweenFourTabsInCompactAndExpandedModes() {
        var currentRoute by mutableStateOf("home")
        var widthClass by mutableStateOf(WindowWidthSizeClass.Compact)

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                CompositionLocalProvider(LocalWindowWidthSizeClass provides widthClass) {
                    AdaptiveScaffold(
                        currentRoute = currentRoute,
                        onNavigateToDestination = { currentRoute = it },
                        snackbarHostState = remember { SnackbarHostState() }
                    ) {
                        Text("Route: $currentRoute")
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_home").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("nav_tab_clean").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("nav_tab_storage").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        composeTestRule.onNodeWithTag("nav_tab_clean").performClick()
        composeTestRule.waitForIdle()
        assertEquals("clean", currentRoute)

        widthClass = WindowWidthSizeClass.Medium
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_tools").performClick()
        composeTestRule.waitForIdle()
        assertEquals("tools", currentRoute)

        widthClass = WindowWidthSizeClass.Expanded
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_storage").performClick()
        composeTestRule.waitForIdle()
        assertEquals("storage", currentRoute)
    }

    @Test
    fun glassTopBarShowsPersistentSearchAndSettingsAndRespectsHideSettingsFlag() {
        var searchClicked = false
        var settingsClicked = false
        var quickActionsClicked = false
        var backClicked = false
        var showSettingsBtn by mutableStateOf(true)
        var consolidateToOverflow by mutableStateOf(true)

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                CompositionLocalProvider(
                    LocalOpenGlobalSearch provides { searchClicked = true },
                    LocalOpenSettings provides { settingsClicked = true },
                    LocalOpenQuickActions provides { quickActionsClicked = true }
                ) {
                    GlassTopBar(
                        title = "Safai",
                        subtitle = "42.0 GB free",
                        onNavigateBack = { backClicked = true },
                        showSettingsButton = showSettingsBtn,
                        consolidateGlobalActionsToOverflow = consolidateToOverflow
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_back").assertIsDisplayed().performClick()
        assertTrue(backClicked)

        // Default consolidated overflow menu holds Search, Quick Actions, and Settings
        composeTestRule.onNodeWithTag("top_bar_overflow_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_search_btn").assertIsDisplayed().performClick()

        composeTestRule.onNodeWithTag("top_bar_overflow_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_settings_btn").assertIsDisplayed().performClick()

        composeTestRule.onNodeWithTag("top_bar_overflow_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_quick_actions").assertIsDisplayed().performClick()

        assertTrue(searchClicked)
        assertTrue(settingsClicked)
        assertTrue(quickActionsClicked)

        showSettingsBtn = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_overflow_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_settings_btn").assertDoesNotExist()

        // Inline fallback when consolidateGlobalActionsToOverflow = false
        showSettingsBtn = true
        consolidateToOverflow = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_search_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_settings_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_quick_actions").assertIsDisplayed()
    }

    @Test
    fun cleanHubContentDisplaysMetricsAndInvokesCleanRoutes() {
        var clickedTarget = ""
        val stats = HomeStats(
            totalBytes = 64_000_000_000L,
            freeBytes = 20_000_000_000L,
            categoryTotals = mapOf(
                MediaCategory.IMAGE to CategoryTotal(MediaCategory.IMAGE.name, 240, 480_000_000L),
                MediaCategory.APK to CategoryTotal(MediaCategory.APK.name, 3, 95_000_000L)
            ),
            openGroups = 4,
            reclaimableBytes = 128_000_000L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = 1_700_000_000_000L,
            totalFreedBytes = 0L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                CleanHubContent(
                    stats = stats,
                    isScanning = false,
                    onSmartClean = { clickedTarget = "smart_clean" },
                    onNavigateToDuplicates = { clickedTarget = "duplicates" },
                    onNavigateToPhotoAudit = { clickedTarget = "photo_audit" },
                    onNavigateToJunk = { clickedTarget = "junk" },
                    onNavigateToQuickFolders = { clickedTarget = "quick_folders" },
                    onNavigateToSocialCleaner = { clickedTarget = "social" },
                    onNavigateToApkInspector = { clickedTarget = "apk" },
                    onNavigateToScan = { clickedTarget = "scan" }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clean_hub_smart_clean_btn").performClick()
        assertEquals("smart_clean", clickedTarget)

        val grid = composeTestRule.onNodeWithTag("clean_hub_grid")
        listOf(
            "clean_hub_duplicates_card" to "duplicates",
            "clean_hub_audit_card" to "photo_audit",
            "clean_hub_junk_card" to "junk",
            "clean_hub_folders_card" to "quick_folders",
            "clean_hub_social_card" to "social",
            "clean_hub_apk_card" to "apk"
        ).forEach { (tag, expected) ->
            grid.performScrollToNode(hasTestTag(tag))
            composeTestRule.onNodeWithTag(tag).performClick()
            assertEquals(expected, clickedTarget)
        }
    }

    @Test
    fun toolsHubContentDisplaysPrivacyBadgeAndInvokesUtilities() {
        var clickedTarget = ""
        val stats = HomeStats(
            totalBytes = 64_000_000_000L,
            freeBytes = 20_000_000_000L,
            categoryTotals = emptyMap(),
            openGroups = 0,
            reclaimableBytes = 0L,
            trashCount = 5,
            trashBytes = 12_000_000L,
            lastScanAt = 1_700_000_000_000L,
            totalFreedBytes = 900_000_000L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true, cloudAiEnabled = false)) {
                ToolsHubContent(
                    stats = stats,
                    settings = AppSettings(cloudAiEnabled = false),
                    vaultCount = 3,
                    activeRulesCount = 2,
                    onNavigateToPrivateVault = { clickedTarget = "vault" },
                    onNavigateToCompressor = { clickedTarget = "compressor" },
                    onNavigateToStudio = { clickedTarget = "studio" },
                    onNavigateToRecycleBin = { clickedTarget = "recycle" },
                    onNavigateToSmartRules = { clickedTarget = "rules" },
                    onNavigateToCleanupHistory = { clickedTarget = "history" },
                    onNavigateToSettings = { clickedTarget = "settings" }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Privacy Center · 100% Offline").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_hub_privacy_card").performClick()
        assertEquals("settings", clickedTarget)

        val grid = composeTestRule.onNodeWithTag("tools_hub_grid")
        listOf(
            "tools_hub_vault_card" to "vault",
            "tools_hub_compressor_card" to "compressor",
            "tools_hub_studio_card" to "studio",
            "tools_hub_recycle_card" to "recycle",
            "tools_hub_rules_card" to "rules",
            "tools_hub_history_card" to "history"
        ).forEach { (tag, expected) ->
            grid.performScrollToNode(hasTestTag(tag))
            composeTestRule.onNodeWithTag(tag).performClick()
            assertEquals(expected, clickedTarget)
        }
    }

    @Test
    fun glassTokensAndComponentsAdaptToThemeVariantsAndHighContrast() {
        lateinit var standardChrome: GlassStyleSpec
        lateinit var highContrastChrome: GlassStyleSpec

        composeTestRule.setContent {
            SafaiTheme(
                settings = AppSettings(
                    themeMode = ThemeMode.LIGHT,
                    lightSurfaceStyle = LightSurfaceStyle.WARM_PAPER,
                    accentPalette = AccentPalette.INDIGO,
                    highContrastMode = false,
                    reduceMotion = false
                )
            ) {
                standardChrome = GlassTokens.resolveStyle(GlassSurfaceLevel.Chrome, allowBlur = true)
            }

            SafaiTheme(
                settings = AppSettings(
                    themeMode = ThemeMode.DARK,
                    amoledBlack = true,
                    highContrastMode = true,
                    reduceMotion = true
                )
            ) {
                highContrastChrome = GlassTokens.resolveStyle(GlassSurfaceLevel.Chrome, allowBlur = true)
                Column {
                    GlassStatCard(
                        icon = Icons.Rounded.AutoAwesome,
                        value = "1.2 GB",
                        label = "Reclaimable"
                    )
                    GlassSegmentedControl(
                        options = listOf("a" to "Overview", "b" to "Explorer"),
                        selectedId = "a",
                        onSelect = {}
                    )
                    GlassProgressIndicator(
                        progress = 0.65f,
                        label = "Goal",
                        metricText = "65%"
                    )
                    GlassEmptyState(
                        icon = Icons.Rounded.CleaningServices,
                        title = "All Clear",
                        message = "Nothing to clean"
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertFalse(highContrastChrome.useBlur)
        assertTrue(highContrastChrome.containerColor.alpha >= 0.95f)
        assertTrue(highContrastChrome.borderWidth > standardChrome.borderWidth)
        composeTestRule.onNodeWithText("1.2 GB").assertIsDisplayed()
        composeTestRule.onNodeWithText("All Clear").assertIsDisplayed()
    }
}
