package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.report.MonthlyReportCardRenderer
import com.example.data.report.MonthlyReportCardStats
import com.example.data.report.MonthlyToolShare
import com.example.data.settings.AccentPalette
import com.example.data.settings.AmbientBackgroundStyle
import com.example.data.settings.AppSettings
import com.example.data.settings.CardBorderStyle
import com.example.data.settings.CornerStylePreset
import com.example.data.settings.FontStylePreset
import com.example.data.settings.GlassSurfacePreset
import com.example.data.settings.GlassTintLevel
import com.example.data.settings.HeroDoubleTapAction
import com.example.data.settings.HomeHeroStyle
import com.example.data.settings.HomeQuickActionId
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ListDensityPreset
import com.example.data.settings.NavBarStyle
import com.example.data.settings.NavLabelMode
import com.example.data.settings.ReportCardTemplate
import com.example.data.settings.SavedThemeProfile
import com.example.data.settings.SettingsBackupJsonCodec
import com.example.data.settings.SettingsBackupParseResult
import com.example.data.settings.SettingsRepository
import com.example.data.settings.StudioCustomizationDefaults
import com.example.data.settings.SwipeDirectionMapping
import com.example.data.settings.ThemeMode
import com.example.data.settings.ThumbnailSizePreset
import com.example.data.settings.UiSoundStyle
import com.example.data.settings.WidgetThemePreset
import com.example.ui.settings.SettingsCustomizationStudioCard
import com.example.ui.theme.SafaiSoundFx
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
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Wave24CustomizationsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun savedThemeProfile_roundTripCapAndApplyToWork() {
        val custom = AppSettings(
            themeMode = ThemeMode.DARK,
            lightSurfaceStyle = LightSurfaceStyle.WARM_PAPER,
            accentPalette = AccentPalette.TEAL,
            customAccentHex = 0xFF00BFA5L,
            amoledBlack = true,
            dynamicColor = false,
            glassSurfacePreset = GlassSurfacePreset.FROSTED,
            cornerStylePreset = CornerStylePreset.SOFT,
            listDensityPreset = ListDensityPreset.COMPACT,
            fontStylePreset = FontStylePreset.EDITORIAL,
            ambientBackgroundStyle = AmbientBackgroundStyle.AURORA_MESH,
            glassTintLevel = GlassTintLevel.RICH,
            cardBorderStyle = CardBorderStyle.CRISP,
            navBarStyle = NavBarStyle.COMPACT_CAPSULE,
            navLabelMode = NavLabelMode.ACTIVE_ONLY,
            homeHeroStyle = HomeHeroStyle.SPLIT_METRIC,
            reportCardTemplate = ReportCardTemplate.MIDNIGHT_SLATE,
            widgetThemePreset = WidgetThemePreset.MIDNIGHT_DARK
        )

        val profile = SavedThemeProfile.fromSettings("  My Teal Setup  ", custom, id = "p_1")
        assertEquals("My Teal Setup", profile.name)
        assertFalse(profile.isBuiltIn)

        val applied = profile.applyTo(AppSettings())
        assertEquals(FontStylePreset.EDITORIAL, applied.fontStylePreset)
        assertEquals(AmbientBackgroundStyle.AURORA_MESH, applied.ambientBackgroundStyle)
        assertEquals(NavBarStyle.COMPACT_CAPSULE, applied.navBarStyle)
        assertEquals(ReportCardTemplate.MIDNIGHT_SLATE, applied.reportCardTemplate)
        assertEquals(WidgetThemePreset.MIDNIGHT_DARK, applied.widgetThemePreset)

        // Built-in profiles should be filtered out and custom list capped at MAX_SAVED_PROFILES
        val many = listOf(StudioCustomizationDefaults.BUILT_IN_THEME_PACKS.first()) +
            (0 until 18).map { i -> SavedThemeProfile.fromSettings("Profile $i", custom, id = "id_$i") }
        val encoded = SavedThemeProfile.encodeList(many)
        val decoded = SavedThemeProfile.decodeList(encoded)
        assertEquals(SavedThemeProfile.MAX_SAVED_PROFILES, decoded.size)
        assertEquals("id_0", decoded.first().id)
        assertEquals(0xFF00BFA5L, decoded.first().customAccentHex)
        assertTrue(SavedThemeProfile.decodeList("not-json").isEmpty())
    }

    @Test
    fun builtInPacksAndNormalizers_areValidAndDistinct() {
        val packs = StudioCustomizationDefaults.BUILT_IN_THEME_PACKS
        assertEquals(5, packs.size)
        assertEquals(5, packs.map { it.id }.toSet().size)
        assertTrue(packs.all { it.isBuiltIn && it.name.isNotBlank() })

        packs.forEach { pack ->
            val applied = pack.applyTo(AppSettings())
            assertEquals(pack.fontStylePreset, applied.fontStylePreset)
            assertEquals(pack.homeHeroStyle, applied.homeHeroStyle)
            assertEquals(pack.widgetThemePreset, applied.widgetThemePreset)
        }

        val normalizedTabs = StudioCustomizationDefaults.normalizeNavTabOrder(
            listOf("tools", "unknown", "tools", "home")
        )
        assertEquals(listOf("tools", "home", "clean", "storage"), normalizedTabs)

        val normalizedActions = StudioCustomizationDefaults.normalizeQuickActions(
            listOf(
                HomeQuickActionId.VAULT,
                HomeQuickActionId.VAULT,
                HomeQuickActionId.JUNK,
                HomeQuickActionId.DUPLICATES,
                HomeQuickActionId.COMPRESSOR,
                HomeQuickActionId.ANALYZER,
                HomeQuickActionId.SCREENSHOTS,
                HomeQuickActionId.SPOTLIGHT
            )
        )
        assertEquals(
            listOf(
                HomeQuickActionId.VAULT,
                HomeQuickActionId.JUNK,
                HomeQuickActionId.DUPLICATES,
                HomeQuickActionId.COMPRESSOR,
                HomeQuickActionId.ANALYZER,
                HomeQuickActionId.SCREENSHOTS
            ),
            normalizedActions
        )
        assertEquals(
            StudioCustomizationDefaults.DEFAULT_QUICK_ACTIONS,
            StudioCustomizationDefaults.normalizeQuickActions(emptyList())
        )
    }

    @Test
    fun settingsEncodeDecodeAndBackup_roundTripAllWave24FieldsAndPreserveSecrets() {
        val savedProfiles = listOf(
            SavedThemeProfile(
                id = "custom_1",
                name = "Desk Amber",
                accentPalette = AccentPalette.AMBER,
                fontStylePreset = FontStylePreset.TECH_MONO,
                widgetThemePreset = WidgetThemePreset.HONEY_GLASS
            )
        )
        val original = AppSettings(
            fontStylePreset = FontStylePreset.ROUNDED,
            ambientBackgroundStyle = AmbientBackgroundStyle.SUBTLE_GRID,
            glassTintLevel = GlassTintLevel.RICH,
            cardBorderStyle = CardBorderStyle.NONE,
            navBarStyle = NavBarStyle.DOCKED_BAR,
            navLabelMode = NavLabelMode.ICONS_ONLY,
            navTabOrder = listOf("clean", "home", "tools", "storage"),
            homeHeroStyle = HomeHeroStyle.COMPACT_BAR,
            homeQuickActions = listOf(
                HomeQuickActionId.SPOTLIGHT,
                HomeQuickActionId.ANALYZER,
                HomeQuickActionId.VAULT,
                HomeQuickActionId.JUNK
            ),
            customGreetingName = "Alex",
            swipeDirectionMapping = SwipeDirectionMapping.INVERTED,
            swipeUpVaultEnabled = false,
            uiSoundStyle = UiSoundStyle.WARM_CHIME,
            heroDoubleTapAction = HeroDoubleTapAction.SPOTLIGHT,
            thumbnailSizePreset = ThumbnailSizePreset.LARGE,
            reportCardTemplate = ReportCardTemplate.MINIMAL_OUTLINE,
            reportCardDisplayName = "Alex S.",
            reportCardShowStreaks = false,
            reportCardShowTopTools = false,
            widgetThemePreset = WidgetThemePreset.TRANSPARENT,
            savedThemeProfiles = savedProfiles,
            vaultPinHash = "should_not_export",
            vaultPinSalt = "salt_secret"
        )

        val decoded = SettingsRepository.decode(SettingsRepository.encode(original))
        assertEquals(original.fontStylePreset, decoded.fontStylePreset)
        assertEquals(original.ambientBackgroundStyle, decoded.ambientBackgroundStyle)
        assertEquals(original.glassTintLevel, decoded.glassTintLevel)
        assertEquals(original.cardBorderStyle, decoded.cardBorderStyle)
        assertEquals(original.navBarStyle, decoded.navBarStyle)
        assertEquals(original.navLabelMode, decoded.navLabelMode)
        assertEquals(original.navTabOrder, decoded.navTabOrder)
        assertEquals(original.homeHeroStyle, decoded.homeHeroStyle)
        assertEquals(original.homeQuickActions, decoded.homeQuickActions)
        assertEquals(original.customGreetingName, decoded.customGreetingName)
        assertEquals(original.swipeDirectionMapping, decoded.swipeDirectionMapping)
        assertEquals(original.swipeUpVaultEnabled, decoded.swipeUpVaultEnabled)
        assertEquals(original.uiSoundStyle, decoded.uiSoundStyle)
        assertEquals(original.heroDoubleTapAction, decoded.heroDoubleTapAction)
        assertEquals(original.thumbnailSizePreset, decoded.thumbnailSizePreset)
        assertEquals(original.reportCardTemplate, decoded.reportCardTemplate)
        assertEquals(original.reportCardDisplayName, decoded.reportCardDisplayName)
        assertEquals(original.reportCardShowStreaks, decoded.reportCardShowStreaks)
        assertEquals(original.reportCardShowTopTools, decoded.reportCardShowTopTools)
        assertEquals(original.widgetThemePreset, decoded.widgetThemePreset)
        assertEquals(1, decoded.savedThemeProfiles.size)
        assertEquals("Desk Amber", decoded.savedThemeProfiles.first().name)

        // Verify JSON backup includes Wave 24 settings and preserves device secrets
        val backupJson = SettingsBackupJsonCodec.exportJson(original, emptyList(), exportedAtMs = 1234L)
        assertFalse(backupJson.contains("should_not_export"))
        val deviceBase = AppSettings(vaultPinHash = "device_hash", vaultPinSalt = "device_salt")
        val parsed = SettingsBackupJsonCodec.parseBackup(backupJson, deviceBase)
        assertTrue(parsed is SettingsBackupParseResult.Valid)
        val restored = (parsed as SettingsBackupParseResult.Valid).bundle.settings
        assertEquals(FontStylePreset.ROUNDED, restored.fontStylePreset)
        assertEquals("Alex", restored.customGreetingName)
        assertEquals(1, restored.savedThemeProfiles.size)
        assertEquals("device_hash", restored.vaultPinHash)
        assertEquals("device_salt", restored.vaultPinSalt)
    }

    @Test
    fun safaiSoundFx_synthesizesExpectedPcmBuffers() {
        assertEquals(0, SafaiSoundFx.synthesizePcm(UiSoundStyle.OFF).size)

        val click = SafaiSoundFx.synthesizePcm(UiSoundStyle.SOFT_CLICK, accent = false)
        val chime = SafaiSoundFx.synthesizePcm(UiSoundStyle.WARM_CHIME, accent = true)
        assertTrue(click.size in 400..1_200)
        assertTrue(chime.size > click.size)
        assertTrue(click.any { it != 0.toShort() })
        assertTrue(chime.any { it != 0.toShort() })
        assertTrue(click.all { it in -12_000..12_000 })
        assertTrue(chime.all { it in -12_000..12_000 })
    }

    @Test
    fun monthlyReportCardRenderer_rendersAllTemplatesAndToggles() {
        val stats = MonthlyReportCardStats(
            yearMonth = YearMonth.of(2026, 12),
            monthTitle = "December 2026",
            bytesFreed = 2_400_000_000L,
            runCount = 8,
            activeDays = 6,
            healthScore = 91,
            streakWeeks = 4,
            bestStreakWeeks = 6,
            lifetimeFreedBytes = 9_500_000_000L,
            topTools = listOf(
                MonthlyToolShare("Duplicates", 1_400_000_000L, 0.58f),
                MonthlyToolShare("Screenshots", 1_000_000_000L, 0.42f)
            )
        )

        ReportCardTemplate.entries.forEach { tpl ->
            val bitmap = MonthlyReportCardRenderer.renderBitmap(
                stats = stats,
                template = tpl,
                displayName = "Alex",
                showStreaks = tpl != ReportCardTemplate.MINIMAL_OUTLINE,
                showTopTools = tpl != ReportCardTemplate.EDITORIAL_CREAM
            )
            assertNotNull(bitmap)
            assertEquals(MonthlyReportCardRenderer.CARD_WIDTH, bitmap.width)
            assertEquals(MonthlyReportCardRenderer.CARD_HEIGHT, bitmap.height)
            bitmap.recycle()
        }
    }

    @Test
    fun settingsCustomizationStudioCard_rendersPreviewAndAppliesThemePack() {
        var appliedPack: SavedThemeProfile? = null
        val settings = AppSettings(customGreetingName = "Farma")
        composeRule.setContent {
            SafaiTheme(settings = settings) {
                SettingsCustomizationStudioCard(
                    settings = settings,
                    onApplyProfile = { appliedPack = it },
                    onSaveProfile = {},
                    onDeleteProfile = {},
                    onResetStudio = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_live_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_pack_pack_midnight_oled").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertNotNull(appliedPack)
        assertEquals("pack_midnight_oled", appliedPack?.id)
        assertEquals(HomeHeroStyle.SPLIT_METRIC, appliedPack?.homeHeroStyle)
    }
}
