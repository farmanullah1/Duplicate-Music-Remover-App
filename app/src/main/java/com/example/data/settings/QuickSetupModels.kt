package com.example.data.settings

import com.example.R

enum class StarterProfileId(val id: String) {
    BALANCED("balanced"),
    MINIMAL_CALM("minimal_calm"),
    GALLERY_CURATOR("gallery_curator"),
    POWER_USER("power_user")
}

data class StarterProfile(
    val id: StarterProfileId,
    val titleRes: Int,
    val descRes: Int,
    val accentPalette: AccentPalette,
    val fontStylePreset: FontStylePreset,
    val ambientBackgroundStyle: AmbientBackgroundStyle,
    val homeHeroStyle: HomeHeroStyle,
    val navIconStyle: NavIconStyle,
    val navBarStyle: NavBarStyle,
    val pinnedNavTabs: List<String>,
    val startTabRoute: String,
    val homeQuickActions: List<HomeQuickActionId>,
    val cleanDefaultViewMode: CleanViewMode,
    val thumbnailSizePreset: ThumbnailSizePreset,
    val listDensityPreset: ListDensityPreset,
    val spacingScaleOverride: Float,
    val showHomeStreakChip: Boolean,
    val showHomeTipsBanner: Boolean,
    val explorerGridColumns: Int,
    val explorerShowHidden: Boolean,
    val byteDecimals: Int,
    val animationSpeedScale: Float
)

enum class CleanupGoalPresetId(val id: String) {
    FREE_SPACE_FAST("free_space_fast"),
    CLEAN_GALLERY("clean_gallery"),
    SOCIAL_SLIM("social_slim"),
    SAFE_TIDY("safe_tidy")
}

object QuickSetupDefaults {
    val PROFILES: List<StarterProfile> = listOf(
        StarterProfile(
            id = StarterProfileId.BALANCED,
            titleRes = R.string.qs_profile_balanced_name,
            descRes = R.string.qs_profile_balanced_desc,
            accentPalette = AccentPalette.HONEY,
            fontStylePreset = FontStylePreset.SIGNATURE,
            ambientBackgroundStyle = AmbientBackgroundStyle.HONEY_GLOW,
            homeHeroStyle = HomeHeroStyle.FULL_GAUGE,
            navIconStyle = NavIconStyle.FILLED,
            navBarStyle = NavBarStyle.FLOATING_PILL,
            pinnedNavTabs = listOf("home", "clean", "storage", "tools"),
            startTabRoute = "home",
            homeQuickActions = listOf(
                HomeQuickActionId.SMART_CLEAN,
                HomeQuickActionId.DUPLICATES,
                HomeQuickActionId.SCREENSHOTS,
                HomeQuickActionId.ANALYZER
            ),
            cleanDefaultViewMode = CleanViewMode.DECK,
            thumbnailSizePreset = ThumbnailSizePreset.STANDARD,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            spacingScaleOverride = 1.0f,
            showHomeStreakChip = true,
            showHomeTipsBanner = true,
            explorerGridColumns = 3,
            explorerShowHidden = false,
            byteDecimals = 1,
            animationSpeedScale = 1.0f
        ),
        StarterProfile(
            id = StarterProfileId.MINIMAL_CALM,
            titleRes = R.string.qs_profile_minimal_name,
            descRes = R.string.qs_profile_minimal_desc,
            accentPalette = AccentPalette.MONOCHROME,
            fontStylePreset = FontStylePreset.ROUNDED,
            ambientBackgroundStyle = AmbientBackgroundStyle.SOLID_CLEAN,
            homeHeroStyle = HomeHeroStyle.COMPACT_BAR,
            navIconStyle = NavIconStyle.MINIMAL,
            navBarStyle = NavBarStyle.DOCKED_BAR,
            pinnedNavTabs = listOf("home", "clean", "storage"),
            startTabRoute = "home",
            homeQuickActions = listOf(
                HomeQuickActionId.SMART_CLEAN,
                HomeQuickActionId.DUPLICATES,
                HomeQuickActionId.JUNK
            ),
            cleanDefaultViewMode = CleanViewMode.LIST,
            thumbnailSizePreset = ThumbnailSizePreset.STANDARD,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            spacingScaleOverride = 1.15f,
            showHomeStreakChip = false,
            showHomeTipsBanner = false,
            explorerGridColumns = 2,
            explorerShowHidden = false,
            byteDecimals = 1,
            animationSpeedScale = 0.85f
        ),
        StarterProfile(
            id = StarterProfileId.GALLERY_CURATOR,
            titleRes = R.string.qs_profile_gallery_name,
            descRes = R.string.qs_profile_gallery_desc,
            accentPalette = AccentPalette.AMBER,
            fontStylePreset = FontStylePreset.EDITORIAL,
            ambientBackgroundStyle = AmbientBackgroundStyle.WARM_GRAIN,
            homeHeroStyle = HomeHeroStyle.SPLIT_METRIC,
            navIconStyle = NavIconStyle.FILLED,
            navBarStyle = NavBarStyle.FLOATING_PILL,
            pinnedNavTabs = listOf("home", "clean", "duplicates", "screenshots"),
            startTabRoute = "clean",
            homeQuickActions = listOf(
                HomeQuickActionId.DUPLICATES,
                HomeQuickActionId.SCREENSHOTS,
                HomeQuickActionId.COMPRESSOR,
                HomeQuickActionId.SPOTLIGHT
            ),
            cleanDefaultViewMode = CleanViewMode.GRID,
            thumbnailSizePreset = ThumbnailSizePreset.LARGE,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            spacingScaleOverride = 1.05f,
            showHomeStreakChip = true,
            showHomeTipsBanner = true,
            explorerGridColumns = 3,
            explorerShowHidden = false,
            byteDecimals = 1,
            animationSpeedScale = 1.0f
        ),
        StarterProfile(
            id = StarterProfileId.POWER_USER,
            titleRes = R.string.qs_profile_power_name,
            descRes = R.string.qs_profile_power_desc,
            accentPalette = AccentPalette.TEAL,
            fontStylePreset = FontStylePreset.TECH_MONO,
            ambientBackgroundStyle = AmbientBackgroundStyle.SUBTLE_GRID,
            homeHeroStyle = HomeHeroStyle.COMPACT_BAR,
            navIconStyle = NavIconStyle.OUTLINED,
            navBarStyle = NavBarStyle.COMPACT_CAPSULE,
            pinnedNavTabs = listOf("home", "clean", "storage", "tools", "duplicates"),
            startTabRoute = "home",
            homeQuickActions = listOf(
                HomeQuickActionId.SPOTLIGHT,
                HomeQuickActionId.ANALYZER,
                HomeQuickActionId.COMPRESSOR,
                HomeQuickActionId.VAULT,
                HomeQuickActionId.DUPLICATES
            ),
            cleanDefaultViewMode = CleanViewMode.LIST,
            thumbnailSizePreset = ThumbnailSizePreset.COMPACT,
            listDensityPreset = ListDensityPreset.COMPACT,
            spacingScaleOverride = 0.88f,
            showHomeStreakChip = true,
            showHomeTipsBanner = false,
            explorerGridColumns = 4,
            explorerShowHidden = true,
            byteDecimals = 2,
            animationSpeedScale = 1.5f
        )
    )

    fun byId(id: StarterProfileId): StarterProfile =
        PROFILES.firstOrNull { it.id == id } ?: PROFILES.first()

    fun applyStarterProfile(
        base: AppSettings,
        profile: StarterProfile,
        themeMode: ThemeMode? = null,
        spacingScaleOverride: Float? = null,
        navBarStyle: NavBarStyle? = null,
        confirmExitOnBack: Boolean = base.confirmExitOnBack,
        showHomeLowSpaceAlert: Boolean = base.showHomeLowSpaceAlert,
        cleanupReminder: Boolean = base.cleanupReminder
    ): AppSettings = base.copy(
        themeMode = themeMode ?: base.themeMode,
        accentPalette = profile.accentPalette,
        customAccentHex = null,
        dynamicColor = false,
        fontStylePreset = profile.fontStylePreset,
        ambientBackgroundStyle = profile.ambientBackgroundStyle,
        homeHeroStyle = profile.homeHeroStyle,
        navIconStyle = profile.navIconStyle,
        navBarStyle = navBarStyle ?: profile.navBarStyle,
        pinnedNavTabs = HyperCustomizationDefaults.normalizePinnedTabs(profile.pinnedNavTabs),
        startTabRoute = profile.startTabRoute,
        homeQuickActions = StudioCustomizationDefaults.normalizeQuickActions(profile.homeQuickActions),
        cleanDefaultViewMode = profile.cleanDefaultViewMode,
        thumbnailSizePreset = profile.thumbnailSizePreset,
        listDensityPreset = profile.listDensityPreset,
        spacingScaleOverride = HyperCustomizationDefaults.clampSpacing(
            spacingScaleOverride ?: profile.spacingScaleOverride
        ),
        showHomeStreakChip = profile.showHomeStreakChip,
        showHomeTipsBanner = profile.showHomeTipsBanner,
        explorerGridColumns = HyperCustomizationDefaults.clampExplorerColumns(profile.explorerGridColumns),
        explorerShowHidden = profile.explorerShowHidden,
        byteDecimals = HyperCustomizationDefaults.clampByteDecimals(profile.byteDecimals),
        animationSpeedScale = HyperCustomizationDefaults.clampAnimationSpeed(profile.animationSpeedScale),
        confirmExitOnBack = confirmExitOnBack,
        showHomeLowSpaceAlert = showHomeLowSpaceAlert,
        cleanupReminder = cleanupReminder
    )
}
