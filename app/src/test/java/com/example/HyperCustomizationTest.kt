package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.core.Formatters
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.CleanBadgeStyle
import com.example.data.settings.CleanViewMode
import com.example.data.settings.ColorThemeOverride
import com.example.data.settings.ContrastGrade
import com.example.data.settings.ContrastMath
import com.example.data.settings.DateFormatPreset
import com.example.data.settings.FabPosition
import com.example.data.settings.FontStylePreset
import com.example.data.settings.HyperCustomizationDefaults
import com.example.data.settings.NavIconStyle
import com.example.data.settings.SemanticStatusColors
import com.example.data.settings.SettingsRepository
import com.example.data.settings.StorageChartStyle
import com.example.data.settings.ThemeMode
import com.example.data.settings.ThemeShareCodec
import com.example.data.settings.ThemeShareParseResult
import com.example.data.settings.ToolsLayoutMode
import com.example.data.storage.StorageNode
import com.example.ui.settings.SettingsColorMixerCard
import com.example.ui.settings.SettingsFormatAndShareCard
import com.example.ui.storage.ExplorerQuickFilter
import com.example.ui.storage.filterExplorerNodes
import com.example.ui.storage.formatExplorerNodeName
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
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HyperCustomizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun contrastMath_computesGradesAndAutoFixesLowContrast() {
        val bwRatio = ContrastMath.contrastRatio(0xFF000000L, 0xFFFFFFFFL)
        assertTrue(bwRatio > 20.5)
        assertEquals(ContrastGrade.AAA, ContrastMath.grade(bwRatio))

        val lowFg = 0xFF999999L
        val darkBg = 0xFF888888L
        val lowRatio = ContrastMath.contrastRatio(lowFg, darkBg)
        assertEquals(ContrastGrade.LOW, ContrastMath.grade(lowRatio))

        val fixedOnWhite = ContrastMath.autoFixForeground(0xFFE5E7EBL, 0xFFFFFFFFL)
        assertTrue(ContrastMath.contrastRatio(fixedOnWhite, 0xFFFFFFFFL) >= 4.5)

        val fixedOnDark = ContrastMath.autoFixForeground(0xFF222222L, 0xFF0E1117L)
        assertTrue(ContrastMath.contrastRatio(fixedOnDark, 0xFF0E1117L) >= 4.5)

        assertEquals(0xFF2DD4BFL, ContrastMath.parseHexColor("#2dd4bf"))
        assertEquals("#2DD4BF", ContrastMath.formatHex(0xFF2DD4BFL))
    }

    @Test
    fun pinnedNavTabs_enforcesThreeToFiveBoundsAndFiltersInvalidRoutes() {
        val tooFew = HyperCustomizationDefaults.normalizePinnedTabs(listOf("vault"))
        assertEquals(3, tooFew.size)
        assertEquals("vault", tooFew.first())

        val tooMany = HyperCustomizationDefaults.normalizePinnedTabs(
            listOf("home", "clean", "storage", "tools", "vault", "history", "settings", "unknown")
        )
        assertEquals(5, tooMany.size)
        assertFalse(tooMany.contains("unknown"))
        assertEquals(5, tooMany.toSet().size)
    }

    @Test
    fun themeShareCodec_roundTripsSafelyAndStripsSecrets() {
        val source = AppSettings(
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.INDIGO,
            fontStylePreset = FontStylePreset.TECH_MONO,
            lightThemeOverride = ColorThemeOverride(primaryHex = 0xFF0F766EL, secondaryHex = 0xFF4338CAL),
            darkThemeOverride = ColorThemeOverride(primaryHex = 0xFF2DD4BFL, surfaceTintHex = 0xFF1E293BL),
            semanticStatusColors = SemanticStatusColors(keepHex = 0xFF22C55EL, trashHex = 0xFFEF4444L),
            glassOpacityScale = 0.72f,
            glassBlurScale = 1.35f,
            cornerRadiusOverrideDp = 18f,
            spacingScaleOverride = 0.92f,
            elevationScale = 1.4f,
            animationSpeedScale = 0.5f,
            pinnedNavTabs = listOf("home", "vault", "duplicates", "tools"),
            navIconStyle = NavIconStyle.OUTLINED,
            fabPosition = FabPosition.START,
            toolsLayoutMode = ToolsLayoutMode.GRID_3,
            cleanDefaultViewMode = CleanViewMode.GRID,
            storageChartStyle = StorageChartStyle.HORIZONTAL_BARS,
            explorerGridColumns = 4,
            dateFormatPreset = DateFormatPreset.ISO,
            byteDecimals = 2,
            vaultPinHash = "TOP_SECRET_HASH",
            customGreetingName = "PrivateUser"
        )

        val code = ThemeShareCodec.exportCode(source)
        assertTrue(code.startsWith(ThemeShareCodec.PREFIX))
        assertFalse(code.contains("TOP_SECRET_HASH"))
        assertFalse(code.contains("PrivateUser"))

        val base = AppSettings(vaultPinHash = "DEVICE_PIN", customGreetingName = "KeepName")
        val parsed = ThemeShareCodec.parseCode(code, base)
        assertTrue(parsed is ThemeShareParseResult.Valid)
        val restored = (parsed as ThemeShareParseResult.Valid).settings

        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertEquals(AccentPalette.INDIGO, restored.accentPalette)
        assertEquals(FontStylePreset.TECH_MONO, restored.fontStylePreset)
        assertEquals(0xFF2DD4BFL, restored.darkThemeOverride.primaryHex)
        assertEquals(0xFF22C55EL, restored.semanticStatusColors.keepHex)
        assertEquals(listOf("home", "vault", "duplicates", "tools"), restored.pinnedNavTabs)
        assertEquals(NavIconStyle.OUTLINED, restored.navIconStyle)
        assertEquals(FabPosition.START, restored.fabPosition)
        assertEquals(ToolsLayoutMode.GRID_3, restored.toolsLayoutMode)
        assertEquals(CleanViewMode.GRID, restored.cleanDefaultViewMode)
        assertEquals(StorageChartStyle.HORIZONTAL_BARS, restored.storageChartStyle)
        assertEquals(4, restored.explorerGridColumns)
        assertEquals(DateFormatPreset.ISO, restored.dateFormatPreset)
        assertEquals(2, restored.byteDecimals)
        // Secrets and personal fields remain untouched
        assertEquals("DEVICE_PIN", restored.vaultPinHash)
        assertEquals("KeepName", restored.customGreetingName)

        assertTrue(ThemeShareCodec.parseCode("bad-code", base) is ThemeShareParseResult.Invalid)
    }

    @Test
    fun settingsEncodeDecode_preservesAllHyperCustomizationFields() {
        val original = AppSettings(
            lightThemeOverride = ColorThemeOverride(primaryHex = 0xFF1D4ED8L),
            darkThemeOverride = ColorThemeOverride(surfaceTintHex = 0xFF111827L),
            semanticStatusColors = SemanticStatusColors(warningHex = 0xFFF97316L),
            glassOpacityScale = 0.65f,
            glassBlurScale = 1.25f,
            cornerRadiusOverrideDp = 12f,
            spacingScaleOverride = 1.15f,
            elevationScale = 0.6f,
            animationSpeedScale = 0.0f,
            pinnedNavTabs = listOf("home", "clean", "analyzer"),
            navIconStyle = NavIconStyle.MINIMAL,
            fabPosition = FabPosition.HIDDEN,
            showHomeGreeting = false,
            showHomeDate = false,
            showHomeLowSpaceAlert = false,
            toolsLayoutMode = ToolsLayoutMode.LIST,
            toolsShowCategories = false,
            toolsCustomOrder = listOf("vault", "compressor"),
            hiddenToolsHubIds = setOf("studio"),
            cleanDefaultViewMode = CleanViewMode.LIST,
            cleanShowPath = false,
            cleanBadgeStyle = CleanBadgeStyle.OUTLINE,
            storageChartStyle = StorageChartStyle.STACKED_BAR,
            explorerGridColumns = 2,
            explorerShowHidden = true,
            dateFormatPreset = DateFormatPreset.MDY,
            byteDecimals = 0,
            confirmExitOnBack = true,
            pullToRefreshEnabled = false
        )

        val decoded = SettingsRepository.decode(SettingsRepository.encode(original))
        assertEquals(original.lightThemeOverride, decoded.lightThemeOverride)
        assertEquals(original.darkThemeOverride, decoded.darkThemeOverride)
        assertEquals(original.semanticStatusColors, decoded.semanticStatusColors)
        assertEquals(original.glassOpacityScale, decoded.glassOpacityScale, 0.001f)
        assertEquals(original.cornerRadiusOverrideDp, decoded.cornerRadiusOverrideDp, 0.01f)
        assertEquals(original.pinnedNavTabs, decoded.pinnedNavTabs)
        assertEquals(original.navIconStyle, decoded.navIconStyle)
        assertEquals(original.fabPosition, decoded.fabPosition)
        assertEquals(original.showHomeGreeting, decoded.showHomeGreeting)
        assertEquals(original.showHomeDate, decoded.showHomeDate)
        assertEquals(original.showHomeLowSpaceAlert, decoded.showHomeLowSpaceAlert)
        assertEquals(original.toolsLayoutMode, decoded.toolsLayoutMode)
        assertEquals(original.toolsShowCategories, decoded.toolsShowCategories)
        assertEquals(original.toolsCustomOrder, decoded.toolsCustomOrder)
        assertEquals(original.hiddenToolsHubIds, decoded.hiddenToolsHubIds)
        assertEquals(original.cleanDefaultViewMode, decoded.cleanDefaultViewMode)
        assertEquals(original.cleanShowPath, decoded.cleanShowPath)
        assertEquals(original.cleanBadgeStyle, decoded.cleanBadgeStyle)
        assertEquals(original.storageChartStyle, decoded.storageChartStyle)
        assertEquals(original.explorerGridColumns, decoded.explorerGridColumns)
        assertEquals(original.explorerShowHidden, decoded.explorerShowHidden)
        assertEquals(original.dateFormatPreset, decoded.dateFormatPreset)
        assertEquals(original.byteDecimals, decoded.byteDecimals)
        assertEquals(original.confirmExitOnBack, decoded.confirmExitOnBack)
        assertEquals(original.pullToRefreshEnabled, decoded.pullToRefreshEnabled)
    }

    @Test
    fun formatters_respectDecimalsAndDatePresets() {
        assertEquals("2 GB", Formatters.formatBytes(1_540_000_000L, binary = false, decimals = 0))
        assertEquals("1.5 GB", Formatters.formatBytes(1_540_000_000L, binary = false, decimals = 1))
        assertEquals("1.54 GB", Formatters.formatBytes(1_540_000_000L, binary = false, decimals = 2))

        val now = 1_760_000_000_000L
        assertEquals("Just now", Formatters.formatDate(now - 5_000L, DateFormatPreset.RELATIVE, nowMs = now))
        assertEquals("Yesterday", Formatters.formatDate(now - 90_000_000L, DateFormatPreset.RELATIVE, nowMs = now))
        assertTrue(Formatters.formatDate(now, DateFormatPreset.ISO).matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }

    @Test
    fun colorMixerAndShareCodeCards_supportAutoFixAndImportPreview() {
        var current = AppSettings(customAccentHex = 0xFF151820L, themeMode = ThemeMode.DARK)
        val validCode = ThemeShareCodec.exportCode(AppSettings(accentPalette = AccentPalette.ROSE))

        composeRule.setContent {
            SafaiTheme(settings = current) {
                SettingsColorMixerCard(
                    settings = current,
                    expanded = true,
                    onToggleExpanded = {},
                    onUpdateSettings = { fn -> current = fn(current) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contrast_checker_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("contrast_autofix_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(ContrastMath.contrastRatio(current.customAccentHex ?: 0L, 0xFF0E1117L) >= 4.5)
    }

    @Test
    fun formatShareCard_validatesAndAppliesThemeCode() {
        var current = AppSettings(accentPalette = AccentPalette.HONEY)
        val targetCode = ThemeShareCodec.exportCode(AppSettings(accentPalette = AccentPalette.TEAL))
        composeRule.setContent {
            SafaiTheme(settings = current) {
                SettingsFormatAndShareCard(
                    settings = current,
                    expanded = true,
                    onToggleExpanded = {},
                    onUpdateSettings = { fn -> current = fn(current) },
                    onShowSnackbar = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paste_theme_code_input").performTextInput(targetCode)
        composeRule.onNodeWithTag("validate_theme_code_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apply_theme_code_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AccentPalette.TEAL, current.accentPalette)
    }

    @Test
    fun explorerHelpers_filterHiddenAndToggleExtensions() {
        val visible = StorageNode("/a/photo.jpg", "photo.jpg", 1024L, 1, false, 0L, 0.5f)
        val hidden = StorageNode("/a/.nomedia", ".nomedia", 0L, 1, false, 0L, 0f)
        val folder = StorageNode("/a/v1.2", "v1.2", 2048L, 3, true, 0L, 0.5f)

        val filteredOut = filterExplorerNodes(listOf(visible, hidden, folder), showHidden = false, ExplorerQuickFilter.ALL) { true }
        assertEquals(listOf(visible, folder), filteredOut)

        val filteredIn = filterExplorerNodes(listOf(visible, hidden, folder), showHidden = true, ExplorerQuickFilter.ALL) { true }
        assertEquals(3, filteredIn.size)

        assertEquals("photo.jpg", formatExplorerNodeName(visible, showExtensions = true))
        assertEquals("photo", formatExplorerNodeName(visible, showExtensions = false))
        assertEquals(".nomedia", formatExplorerNodeName(hidden, showExtensions = false))
        assertEquals("v1.2", formatExplorerNodeName(folder, showExtensions = false))
    }

    @Test
    fun safaiTheme_syncsByteDecimalsLive() {
        var observed: Int? = null
        composeRule.setContent {
            SafaiTheme(settings = AppSettings(byteDecimals = 2)) {
                observed = Formatters.byteDecimals
            }
        }
        composeRule.waitForIdle()
        assertEquals(2, observed)
        assertEquals("1.54 GB", Formatters.formatBytes(1_540_000_000L, binary = false))
    }

    @Test
    fun scaledDurationMs_respectsSpeedAndReduceMotion() {
        assertEquals(0, com.example.ui.theme.scaledDurationMs(300, speedScale = 1.0f, reduceMotion = true))
        assertEquals(0, com.example.ui.theme.scaledDurationMs(300, speedScale = 0f, reduceMotion = false))
        assertEquals(300, com.example.ui.theme.scaledDurationMs(300, speedScale = 1.0f, reduceMotion = false))
        assertEquals(150, com.example.ui.theme.scaledDurationMs(300, speedScale = 2.0f, reduceMotion = false))
        assertEquals(600, com.example.ui.theme.scaledDurationMs(300, speedScale = 0.5f, reduceMotion = false))
    }
}
