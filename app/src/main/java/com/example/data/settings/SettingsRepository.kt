package com.example.data.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK, SCHEDULE }

enum class LightSurfaceStyle(val label: String) {
    CRISP_WHITE("Crisp White"),
    WARM_PAPER("Warm Paper")
}

enum class FontScalePreset(val label: String, val scale: Float) {
    COMPACT("Compact", 0.92f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.12f)
}

enum class AccentPalette(
    val label: String,
    val darkPrimaryHex: Long,
    val lightPrimaryHex: Long,
    val darkSecondaryHex: Long,
    val lightSecondaryHex: Long
) {
    HONEY("Honey", 0xFFF1CA62, 0xFF8A6300, 0xFFC4B7A4, 0xFF685F52),
    MONOCHROME("Mono", 0xFFF8FAFC, 0xFF111827, 0xFFCBD5E1, 0xFF475569),
    TEAL("Teal", 0xFF2DD4BF, 0xFF0F766E, 0xFF818CF8, 0xFF4338CA),
    INDIGO("Indigo", 0xFF818CF8, 0xFF4338CA, 0xFF38BDF8, 0xFF0369A1),
    AMBER("Amber", 0xFFFBBF24, 0xFFB45309, 0xFF2DD4BF, 0xFF0F766E),
    ROSE("Rose", 0xFFFB7185, 0xFFBE123C, 0xFFA78BFA, 0xFF6D28D9)
}

enum class DuplicateRulePreset(val label: String, val summary: String) {
    BALANCED("Balanced", "Respects quality, tags, and priority folders"),
    BEST_QUALITY("Best Quality", "Keeps sharpest photos and highest audio bitrate"),
    NEWEST_KEEPER("Keep Newest", "Retains most recently saved file and trashes older copies"),
    SPACE_SAVER("Space Saver", "Targets highest reclaimable bloat while preserving oldest original")
}

val DEFAULT_HOME_TOOL_ORDER: List<String> = listOf(
    "duplicates",
    "photo_audit",
    "junk",
    "smart_rules",
    "apk_inspector",
    "social_cleaner",
    "compressor",
    "storage",
    "recycle_bin",
    "quick_folders",
    "file_explorer"
)

fun isNightScheduleActive(hourOfDay: Int, startHour: Int, endHour: Int): Boolean {
    val h = ((hourOfDay % 24) + 24) % 24
    val s = ((startHour % 24) + 24) % 24
    val e = ((endHour % 24) + 24) % 24
    return when {
        s == e -> false
        s > e -> h >= s || h < e
        else -> h in s until e
    }
}

data class AppSettings(
    // Scanning
    val scanAudio: Boolean = true,
    val scanImages: Boolean = true,
    val scanVideos: Boolean = true,
    val scanDocuments: Boolean = true,
    val scanArchivesApks: Boolean = true,
    val minFileSizeKb: Int = 10,
    val minAudioDurationSec: Int = 10,
    val excludedFolders: Set<String> = emptySet(),
    val skipHiddenFolders: Boolean = true,
    val detectExactContent: Boolean = true,
    val detectSimilarImages: Boolean = true,
    val imageSimilarity: Int = 90,
    val detectNameVariations: Boolean = true,
    val detectAudioTags: Boolean = true,
    val lowPowerMode: Boolean = false,
    val autoScanWeekly: Boolean = false,
    val autoCleanWeekly: Boolean = false,
    val autoCleanTempLogs: Boolean = true,
    val autoCleanThumbnails: Boolean = true,
    val autoCleanEmptyItems: Boolean = true,
    val autoCleanOldApks: Boolean = false,
    val weeklyDigestEnabled: Boolean = true,
    val autoCleanOldApksDays: Int = 30,
    val autoCleanQuickFoldersDays: Int = 60,
    val lastAutoCleanAtMs: Long = 0L,
    val lastAutoCleanBytes: Long = 0L,
    val autoCleanRequireRuleApproval: Boolean = true,
    val pendingRuleDigestId: Long = 0L,
    val pendingRuleDigestAtMs: Long = 0L,
    val pendingRuleDigestRuleCount: Int = 0,
    val pendingRuleDigestSafeCount: Int = 0,
    val pendingRuleDigestSafeBytes: Long = 0L,
    val pendingRuleDigestPermanentCount: Int = 0,
    val pendingRuleDigestPermanentBytes: Long = 0L,

    // Goals & Streaks
    val storageSavingsGoalBytes: Long = 2_000_000_000L,
    val weeklyGoalProgressBytes: Long = 0L,
    val weeklyGoalWeekIndex: Long = 0L,
    val cleanupStreakWeeks: Int = 0,
    val bestStreakWeeks: Int = 0,
    val lastDigestWeekIndex: Long = 0L,

    // Cleaning
    val trashRetentionDays: Int = 30,
    val confirmBatchDeletes: Boolean = true,
    val autoRecommendBitrateToleranceKbps: Int = 8,
    val largeFileThresholdMb: Int = 100,
    val priorityFolders: Set<String> = emptySet(),
    val protectedFolders: Set<String> = emptySet(),
    val duplicateRulePreset: DuplicateRulePreset = DuplicateRulePreset.BALANCED,
    val blurThreshold: Int = 60,
    val darkBrightnessThreshold: Int = 25,
    val oldDownloadsDays: Int = 90,
    val screenshotsDays: Int = 30,
    val cleanupReminder: Boolean = false,
    val lastReminderMs: Long = 0L,

    // Vault Disguise Security
    val vaultDisguiseEnabled: Boolean = false,
    val vaultPinHash: String? = null,
    val vaultPinSalt: String? = null,
    val vaultDecoyPinHash: String? = null,
    val vaultDecoyPinSalt: String? = null,
    val lastVaultBackupAtMs: Long = 0L,
    val lastVaultItemAddedAtMs: Long = 0L,
    val vaultBackupReminderDays: Int = 30,
    val vaultBackupBannerDismissedAtMs: Long = 0L,
    val lastVaultBackupReminderNotifiedAtMs: Long = 0L,

    // Appearance
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lightSurfaceStyle: LightSurfaceStyle = LightSurfaceStyle.CRISP_WHITE,
    val accentPalette: AccentPalette = AccentPalette.HONEY,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = false,
    val autoDarkOnBatterySaver: Boolean = true,
    val nightStartHour: Int = 20,
    val nightEndHour: Int = 7,
    val fontScalePreset: FontScalePreset = FontScalePreset.STANDARD,
    val highContrastMode: Boolean = false,
    val haptics: Boolean = true,
    val reduceMotion: Boolean = false,
    val onboardingDone: Boolean = false,
    val dismissedTips: Set<String> = emptySet(),
    val unlockedMilestones: Set<String> = emptySet(),
    val homeToolOrder: List<String> = DEFAULT_HOME_TOOL_ORDER,
    val hiddenHomeTools: Set<String> = emptySet(),
    val lowSpaceAlertThresholdPercent: Int = 10,
    val lowSpaceAlertDismissedUntilMs: Long = 0L,
    val deltaSyncEnabled: Boolean = true,
    val mediaStoreDeltaWatermarkSec: Long = 0L,
    val safetyTourCompleted: Boolean = false,
    val bloatAnomalyAlertsEnabled: Boolean = true,
    val bloatSpikeThresholdMb: Int = 500,
    val videoSimilarityEnabled: Boolean = true,

    // Cloud AI Explicit Opt-In
    val cloudAiEnabled: Boolean = false,
    val cloudAiConsentGrantedAtMs: Long = 0L,

    // Permission-Upgrade Rescan Tracking
    val lastScanAccessMode: String? = null,
    val dismissedUpgradePromptScanAtMs: Long = 0L,

    // Wave 6: Visual & Layout Customizations
    val glassSurfacePreset: GlassSurfacePreset = GlassSurfacePreset.BALANCED,
    val cornerStylePreset: CornerStylePreset = CornerStylePreset.STANDARD,
    val listDensityPreset: ListDensityPreset = ListDensityPreset.COMFORTABLE,
    val customAccentHex: Long? = null,
    val startTabRoute: String = "home",
    val homeCardOrder: List<String> = CustomizationDefaults.DEFAULT_HOME_CARD_ORDER,
    val hiddenHomeCards: Set<String> = CustomizationDefaults.DEFAULT_HIDDEN_HOME_CARDS,

    // Wave 6: Quiet Hours, Per-Alert Toggles & Vault Auto-Lock
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = CustomizationDefaults.DEFAULT_QUIET_START_HOUR,
    val quietEndHour: Int = CustomizationDefaults.DEFAULT_QUIET_END_HOUR,
    val alertLowSpaceEnabled: Boolean = true,
    val alertBloatSpikeEnabled: Boolean = true,
    val alertVaultBackupEnabled: Boolean = true,
    val vaultAutoLockSeconds: Int = 120,

    // Wave 6: Byte Units & Haptic Strength
    val useBinaryByteUnits: Boolean = false,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,

    // Wave 11: Pinned folders, saved scan presets & per-screen sort/view memory
    val pinnedFolders: List<PinnedFolder> = emptyList(),
    val scanPresets: List<ScanPreset> = emptyList(),
    val screenSortMemory: ScreenSortMemory = ScreenSortMemory(),

    // Wave 12: Custom saved media compression presets
    val compressionPresets: List<CompressionPreset> = emptyList(),

    // Wave 14: Pinned Tools Hub favorites
    val favoriteToolIds: Set<String> = emptySet(),

    // Wave 22: Smart Rules charging guard & Private Vault grid/list view mode
    val smartCleanRequiresCharging: Boolean = true,
    val vaultGridView: Boolean = true,

    // Wave 23: Persisted Global Spotlight Search recent queries (capped at 6)
    val recentSpotlightQueries: List<String> = emptyList(),

    // Wave 24: Ultimate Customization Suite
    val fontStylePreset: FontStylePreset = FontStylePreset.SIGNATURE,
    val ambientBackgroundStyle: AmbientBackgroundStyle = AmbientBackgroundStyle.HONEY_GLOW,
    val glassTintLevel: GlassTintLevel = GlassTintLevel.BALANCED,
    val cardBorderStyle: CardBorderStyle = CardBorderStyle.HAIRLINE,
    val navBarStyle: NavBarStyle = NavBarStyle.FLOATING_PILL,
    val navLabelMode: NavLabelMode = NavLabelMode.ALWAYS,
    val navTabOrder: List<String> = StudioCustomizationDefaults.DEFAULT_NAV_TAB_ORDER,
    val homeHeroStyle: HomeHeroStyle = HomeHeroStyle.FULL_GAUGE,
    val customGreetingName: String = "",
    val homeQuickActions: List<HomeQuickActionId> = StudioCustomizationDefaults.DEFAULT_QUICK_ACTIONS,
    val swipeDirectionMapping: SwipeDirectionMapping = SwipeDirectionMapping.STANDARD,
    val swipeUpVaultEnabled: Boolean = true,
    val uiSoundStyle: UiSoundStyle = UiSoundStyle.OFF,
    val heroDoubleTapAction: HeroDoubleTapAction = HeroDoubleTapAction.SMART_CLEAN,
    val thumbnailSizePreset: ThumbnailSizePreset = ThumbnailSizePreset.STANDARD,
    val reportCardTemplate: ReportCardTemplate = ReportCardTemplate.HONEY_DARK,
    val reportCardDisplayName: String = "",
    val reportCardShowStreaks: Boolean = true,
    val reportCardShowTopTools: Boolean = true,
    val widgetThemePreset: WidgetThemePreset = WidgetThemePreset.MATCH_APP,
    val savedThemeProfiles: List<SavedThemeProfile> = emptyList(),

    // Hyper-Customization Studio: Colors, Sliders, Tabs, Per-Screen Layouts & Formatting
    val lightThemeOverride: ColorThemeOverride = ColorThemeOverride(),
    val darkThemeOverride: ColorThemeOverride = ColorThemeOverride(),
    val semanticStatusColors: SemanticStatusColors = SemanticStatusColors(),
    val glassOpacityScale: Float = 0.80f,
    val glassBlurScale: Float = 1.0f,
    val cornerRadiusOverrideDp: Float = 26f,
    val spacingScaleOverride: Float = 1.0f,
    val elevationScale: Float = 1.0f,
    val animationSpeedScale: Float = 1.0f,
    val pinnedNavTabs: List<String> = HyperCustomizationDefaults.DEFAULT_PINNED_TABS,
    val navIconStyle: NavIconStyle = NavIconStyle.FILLED,
    val fabPosition: FabPosition = FabPosition.END,
    val showHomeGreeting: Boolean = true,
    val showHomeDate: Boolean = true,
    val showHomeStorageBar: Boolean = true,
    val showHomeStreakChip: Boolean = true,
    val showHomeTipsBanner: Boolean = true,
    val showHomeLowSpaceAlert: Boolean = true,
    val toolsLayoutMode: ToolsLayoutMode = ToolsLayoutMode.GRID_2,
    val toolsShowCategories: Boolean = true,
    val toolsCustomOrder: List<String> = emptyList(),
    val hiddenToolsHubIds: Set<String> = emptySet(),
    val cleanDefaultViewMode: CleanViewMode = CleanViewMode.DECK,
    val cleanShowPath: Boolean = true,
    val cleanShowDimensions: Boolean = true,
    val cleanShowDate: Boolean = true,
    val cleanShowBitrate: Boolean = true,
    val cleanBadgeStyle: CleanBadgeStyle = CleanBadgeStyle.PILL,
    val storageChartStyle: StorageChartStyle = StorageChartStyle.DONUT,
    val explorerGridColumns: Int = 3,
    val explorerShowExtensions: Boolean = true,
    val explorerShowHidden: Boolean = false,
    val explorerShowFolderSizes: Boolean = true,
    val dateFormatPreset: DateFormatPreset = DateFormatPreset.DMY,
    val byteDecimals: Int = 1,
    val confirmExitOnBack: Boolean = false,
    val pullToRefreshEnabled: Boolean = true
) {
    val hasPendingRuleDigest: Boolean
        get() = pendingRuleDigestId > 0L && (pendingRuleDigestSafeCount + pendingRuleDigestPermanentCount) > 0

    val pendingRuleDigestTotalCount: Int
        get() = (pendingRuleDigestSafeCount + pendingRuleDigestPermanentCount).coerceAtLeast(0)

    val pendingRuleDigestTotalBytes: Long
        get() = (pendingRuleDigestSafeBytes + pendingRuleDigestPermanentBytes).coerceAtLeast(0L)

    fun clearedRuleDigest(): AppSettings = copy(
        pendingRuleDigestId = 0L,
        pendingRuleDigestAtMs = 0L,
        pendingRuleDigestRuleCount = 0,
        pendingRuleDigestSafeCount = 0,
        pendingRuleDigestSafeBytes = 0L,
        pendingRuleDigestPermanentCount = 0,
        pendingRuleDigestPermanentBytes = 0L
    )

    fun clearedSafeRuleDigest(remainingPermanentRuleCount: Int = if (pendingRuleDigestPermanentCount > 0) 1 else 0): AppSettings =
        if (pendingRuleDigestPermanentCount <= 0) {
            clearedRuleDigest()
        } else {
            copy(
                pendingRuleDigestRuleCount = remainingPermanentRuleCount.coerceAtLeast(1),
                pendingRuleDigestSafeCount = 0,
                pendingRuleDigestSafeBytes = 0L
            )
        }

    fun isVaultBackupOverdue(nowMs: Long): Boolean {
        if (vaultBackupReminderDays <= 0) return false
        if (lastVaultBackupAtMs <= 0L) return true
        return (nowMs - lastVaultBackupAtMs) >= vaultBackupReminderDays.toLong() * 86_400_000L
    }

    fun isVaultBackupBannerSnoozed(nowMs: Long): Boolean =
        vaultBackupBannerDismissedAtMs > 0L && (nowMs - vaultBackupBannerDismissedAtMs) in 0 until SettingsRepository.VAULT_BACKUP_SNOOZE_MS

    val hasNewVaultItemsSinceBackup: Boolean
        get() = lastVaultBackupAtMs > 0L && lastVaultItemAddedAtMs > lastVaultBackupAtMs
}

private val Context.dataStore by preferencesDataStore(
    name = "safai_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class SettingsRepository(
    private val context: Context
) {
    private object Keys {
        val SCAN_AUDIO = booleanPreferencesKey("scan_audio")
        val SCAN_IMAGES = booleanPreferencesKey("scan_images")
        val SCAN_VIDEOS = booleanPreferencesKey("scan_videos")
        val SCAN_DOCUMENTS = booleanPreferencesKey("scan_documents")
        val SCAN_ARCHIVES_APKS = booleanPreferencesKey("scan_archives_apks")
        val MIN_FILE_SIZE_KB = intPreferencesKey("min_file_size_kb")
        val MIN_AUDIO_DURATION_SEC = intPreferencesKey("min_audio_duration_sec")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val SKIP_HIDDEN_FOLDERS = booleanPreferencesKey("skip_hidden_folders")
        val DETECT_EXACT_CONTENT = booleanPreferencesKey("detect_exact_content")
        val DETECT_SIMILAR_IMAGES = booleanPreferencesKey("detect_similar_images")
        val IMAGE_SIMILARITY = intPreferencesKey("image_similarity")
        val DETECT_NAME_VARIATIONS = booleanPreferencesKey("detect_name_variations")
        val DETECT_AUDIO_TAGS = booleanPreferencesKey("detect_audio_tags")
        val LOW_POWER_MODE = booleanPreferencesKey("low_power_mode")
        val AUTO_SCAN_WEEKLY = booleanPreferencesKey("auto_scan_weekly")
        val AUTO_CLEAN_WEEKLY = booleanPreferencesKey("auto_clean_weekly")
        val AUTO_CLEAN_TEMP_LOGS = booleanPreferencesKey("auto_clean_temp_logs")
        val AUTO_CLEAN_THUMBNAILS = booleanPreferencesKey("auto_clean_thumbnails")
        val AUTO_CLEAN_EMPTY_ITEMS = booleanPreferencesKey("auto_clean_empty_items")
        val AUTO_CLEAN_OLD_APKS = booleanPreferencesKey("auto_clean_old_apks")
        val WEEKLY_DIGEST_ENABLED = booleanPreferencesKey("weekly_digest_enabled")
        val AUTO_CLEAN_OLD_APKS_DAYS = intPreferencesKey("auto_clean_old_apks_days")
        val AUTO_CLEAN_QUICK_FOLDERS_DAYS = intPreferencesKey("auto_clean_quick_folders_days")
        val LAST_AUTO_CLEAN_AT_MS = longPreferencesKey("last_auto_clean_at_ms")
        val LAST_AUTO_CLEAN_BYTES = longPreferencesKey("last_auto_clean_bytes")
        val AUTO_CLEAN_REQUIRE_RULE_APPROVAL = booleanPreferencesKey("auto_clean_require_rule_approval")
        val PENDING_RULE_DIGEST_ID = longPreferencesKey("pending_rule_digest_id")
        val PENDING_RULE_DIGEST_AT_MS = longPreferencesKey("pending_rule_digest_at_ms")
        val PENDING_RULE_DIGEST_RULE_COUNT = intPreferencesKey("pending_rule_digest_rule_count")
        val PENDING_RULE_DIGEST_SAFE_COUNT = intPreferencesKey("pending_rule_digest_safe_count")
        val PENDING_RULE_DIGEST_SAFE_BYTES = longPreferencesKey("pending_rule_digest_safe_bytes")
        val PENDING_RULE_DIGEST_PERM_COUNT = intPreferencesKey("pending_rule_digest_perm_count")
        val PENDING_RULE_DIGEST_PERM_BYTES = longPreferencesKey("pending_rule_digest_perm_bytes")

        val STORAGE_SAVINGS_GOAL_BYTES = longPreferencesKey("storage_savings_goal_bytes")
        val WEEKLY_GOAL_PROGRESS_BYTES = longPreferencesKey("weekly_goal_progress_bytes")
        val WEEKLY_GOAL_WEEK_INDEX = longPreferencesKey("weekly_goal_week_index")
        val CLEANUP_STREAK_WEEKS = intPreferencesKey("cleanup_streak_weeks")
        val BEST_STREAK_WEEKS = intPreferencesKey("best_streak_weeks")
        val LAST_DIGEST_WEEK_INDEX = longPreferencesKey("last_digest_week_index")

        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val CONFIRM_BATCH_DELETES = booleanPreferencesKey("confirm_batch_deletes")
        val BITRATE_TOLERANCE = intPreferencesKey("bitrate_tolerance")
        val LARGE_FILE_THRESHOLD_MB = intPreferencesKey("large_file_threshold_mb")
        val PRIORITY_FOLDERS = stringSetPreferencesKey("priority_folders")
        val PROTECTED_FOLDERS = stringSetPreferencesKey("protected_folders")
        val DUPLICATE_RULE_PRESET = stringPreferencesKey("duplicate_rule_preset")
        val BLUR_THRESHOLD = intPreferencesKey("blur_threshold")
        val DARK_BRIGHTNESS_THRESHOLD = intPreferencesKey("dark_brightness_threshold")
        val OLD_DOWNLOADS_DAYS = intPreferencesKey("old_downloads_days")
        val SCREENSHOTS_DAYS = intPreferencesKey("screenshots_days")
        val CLEANUP_REMINDER = booleanPreferencesKey("cleanup_reminder")
        val LAST_REMINDER_MS = longPreferencesKey("last_reminder_ms")

        val VAULT_DISGUISE_ENABLED = booleanPreferencesKey("vault_disguise_enabled")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val VAULT_DECOY_PIN_HASH = stringPreferencesKey("vault_decoy_pin_hash")
        val VAULT_DECOY_PIN_SALT = stringPreferencesKey("vault_decoy_pin_salt")
        val LAST_VAULT_BACKUP_AT_MS = longPreferencesKey("last_vault_backup_at_ms")
        val LAST_VAULT_ITEM_ADDED_AT_MS = longPreferencesKey("last_vault_item_added_at_ms")
        val VAULT_BACKUP_REMINDER_DAYS = intPreferencesKey("vault_backup_reminder_days")
        val VAULT_BACKUP_BANNER_DISMISSED_AT_MS = longPreferencesKey("vault_backup_banner_dismissed_at_ms")
        val LAST_VAULT_BACKUP_NOTIFIED_AT_MS = longPreferencesKey("last_vault_backup_notified_at_ms")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LIGHT_SURFACE_STYLE = stringPreferencesKey("light_surface_style")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_DARK_BATTERY_SAVER = booleanPreferencesKey("auto_dark_battery_saver")
        val NIGHT_START_HOUR = intPreferencesKey("night_start_hour")
        val NIGHT_END_HOUR = intPreferencesKey("night_end_hour")
        val FONT_SCALE_PRESET = stringPreferencesKey("font_scale_preset")
        val HIGH_CONTRAST_MODE = booleanPreferencesKey("high_contrast_mode")
        val HAPTICS = booleanPreferencesKey("haptics")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val DISMISSED_TIPS = stringSetPreferencesKey("dismissed_tips")
        val UNLOCKED_MILESTONES = stringSetPreferencesKey("unlocked_milestones")
        val HOME_TOOL_ORDER = stringPreferencesKey("home_tool_order")
        val HIDDEN_HOME_TOOLS = stringSetPreferencesKey("hidden_home_tools")
        val LOW_SPACE_ALERT_THRESHOLD_PERCENT = intPreferencesKey("low_space_alert_threshold_percent")
        val LOW_SPACE_ALERT_DISMISSED_UNTIL_MS = longPreferencesKey("low_space_alert_dismissed_until_ms")
        val DELTA_SYNC_ENABLED = booleanPreferencesKey("delta_sync_enabled")
        val MEDIASTORE_DELTA_WATERMARK_SEC = longPreferencesKey("mediastore_delta_watermark_sec")
        val SAFETY_TOUR_COMPLETED = booleanPreferencesKey("safety_tour_completed")
        val BLOAT_ANOMALY_ALERTS_ENABLED = booleanPreferencesKey("bloat_anomaly_alerts_enabled")
        val BLOAT_SPIKE_THRESHOLD_MB = intPreferencesKey("bloat_spike_threshold_mb")
        val VIDEO_SIMILARITY_ENABLED = booleanPreferencesKey("video_similarity_enabled")
        val CLOUD_AI_ENABLED = booleanPreferencesKey("cloud_ai_enabled")
        val CLOUD_AI_CONSENT_GRANTED_AT_MS = longPreferencesKey("cloud_ai_consent_granted_at_ms")
        val LAST_SCAN_ACCESS_MODE = stringPreferencesKey("last_scan_access_mode")
        val DISMISSED_UPGRADE_PROMPT_SCAN_AT_MS = longPreferencesKey("dismissed_upgrade_prompt_scan_at_ms")

        val GLASS_SURFACE_PRESET = stringPreferencesKey("glass_surface_preset")
        val CORNER_STYLE_PRESET = stringPreferencesKey("corner_style_preset")
        val LIST_DENSITY_PRESET = stringPreferencesKey("list_density_preset")
        val CUSTOM_ACCENT_HEX = longPreferencesKey("custom_accent_hex")
        val START_TAB_ROUTE = stringPreferencesKey("start_tab_route")
        val HOME_CARD_ORDER = stringPreferencesKey("home_card_order")
        val HIDDEN_HOME_CARDS = stringSetPreferencesKey("hidden_home_cards")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val ALERT_LOW_SPACE_ENABLED = booleanPreferencesKey("alert_low_space_enabled")
        val ALERT_BLOAT_SPIKE_ENABLED = booleanPreferencesKey("alert_bloat_spike_enabled")
        val ALERT_VAULT_BACKUP_ENABLED = booleanPreferencesKey("alert_vault_backup_enabled")
        val VAULT_AUTO_LOCK_SECONDS = intPreferencesKey("vault_auto_lock_seconds")
        val USE_BINARY_BYTE_UNITS = booleanPreferencesKey("use_binary_byte_units")
        val HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
        val PINNED_FOLDERS = stringPreferencesKey("pinned_folders_json")
        val SCAN_PRESETS = stringPreferencesKey("scan_presets_json")
        val SCREEN_SORT_MEMORY = stringPreferencesKey("screen_sort_memory_json")
        val COMPRESSION_PRESETS = stringPreferencesKey("compression_presets_json")
        val FAVORITE_TOOL_IDS = stringSetPreferencesKey("favorite_tool_ids")
        val SMART_CLEAN_REQUIRES_CHARGING = booleanPreferencesKey("smart_clean_requires_charging")
        val VAULT_GRID_VIEW = booleanPreferencesKey("vault_grid_view")
        val RECENT_SPOTLIGHT_QUERIES = stringPreferencesKey("recent_spotlight_queries_json")
        val FONT_STYLE_PRESET = stringPreferencesKey("font_style_preset")
        val AMBIENT_BG_STYLE = stringPreferencesKey("ambient_bg_style")
        val GLASS_TINT_LEVEL = stringPreferencesKey("glass_tint_level")
        val CARD_BORDER_STYLE = stringPreferencesKey("card_border_style")
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")
        val NAV_LABEL_MODE = stringPreferencesKey("nav_label_mode")
        val NAV_TAB_ORDER = stringPreferencesKey("nav_tab_order_json")
        val HOME_HERO_STYLE = stringPreferencesKey("home_hero_style")
        val CUSTOM_GREETING_NAME = stringPreferencesKey("custom_greeting_name")
        val HOME_QUICK_ACTIONS = stringPreferencesKey("home_quick_actions_json")
        val SWIPE_DIRECTION_MAPPING = stringPreferencesKey("swipe_direction_mapping")
        val SWIPE_UP_VAULT_ENABLED = booleanPreferencesKey("swipe_up_vault_enabled")
        val UI_SOUND_STYLE = stringPreferencesKey("ui_sound_style")
        val HERO_DOUBLE_TAP_ACTION = stringPreferencesKey("hero_double_tap_action")
        val THUMBNAIL_SIZE_PRESET = stringPreferencesKey("thumbnail_size_preset")
        val REPORT_CARD_TEMPLATE = stringPreferencesKey("report_card_template")
        val REPORT_CARD_DISPLAY_NAME = stringPreferencesKey("report_card_display_name")
        val REPORT_CARD_SHOW_STREAKS = booleanPreferencesKey("report_card_show_streaks")
        val REPORT_CARD_SHOW_TOP_TOOLS = booleanPreferencesKey("report_card_show_top_tools")
        val WIDGET_THEME_PRESET = stringPreferencesKey("widget_theme_preset")
        val SAVED_THEME_PROFILES = stringPreferencesKey("saved_theme_profiles_json")

        val LIGHT_THEME_OVERRIDE = stringPreferencesKey("light_theme_override_json")
        val DARK_THEME_OVERRIDE = stringPreferencesKey("dark_theme_override_json")
        val SEMANTIC_STATUS_COLORS = stringPreferencesKey("semantic_status_colors_json")
        val GLASS_OPACITY_SCALE = androidx.datastore.preferences.core.floatPreferencesKey("glass_opacity_scale")
        val GLASS_BLUR_SCALE = androidx.datastore.preferences.core.floatPreferencesKey("glass_blur_scale")
        val CORNER_RADIUS_OVERRIDE_DP = androidx.datastore.preferences.core.floatPreferencesKey("corner_radius_override_dp")
        val SPACING_SCALE_OVERRIDE = androidx.datastore.preferences.core.floatPreferencesKey("spacing_scale_override")
        val ELEVATION_SCALE = androidx.datastore.preferences.core.floatPreferencesKey("elevation_scale")
        val ANIMATION_SPEED_SCALE = androidx.datastore.preferences.core.floatPreferencesKey("animation_speed_scale")
        val PINNED_NAV_TABS = stringPreferencesKey("pinned_nav_tabs_json")
        val NAV_ICON_STYLE = stringPreferencesKey("nav_icon_style")
        val FAB_POSITION = stringPreferencesKey("fab_position")
        val SHOW_HOME_GREETING = booleanPreferencesKey("show_home_greeting")
        val SHOW_HOME_DATE = booleanPreferencesKey("show_home_date")
        val SHOW_HOME_STORAGE_BAR = booleanPreferencesKey("show_home_storage_bar")
        val SHOW_HOME_STREAK_CHIP = booleanPreferencesKey("show_home_streak_chip")
        val SHOW_HOME_TIPS_BANNER = booleanPreferencesKey("show_home_tips_banner")
        val SHOW_HOME_LOW_SPACE_ALERT = booleanPreferencesKey("show_home_low_space_alert")
        val TOOLS_LAYOUT_MODE = stringPreferencesKey("tools_layout_mode")
        val TOOLS_SHOW_CATEGORIES = booleanPreferencesKey("tools_show_categories")
        val TOOLS_CUSTOM_ORDER = stringPreferencesKey("tools_custom_order_json")
        val HIDDEN_TOOLS_HUB_IDS = stringSetPreferencesKey("hidden_tools_hub_ids")
        val CLEAN_DEFAULT_VIEW_MODE = stringPreferencesKey("clean_default_view_mode")
        val CLEAN_SHOW_PATH = booleanPreferencesKey("clean_show_path")
        val CLEAN_SHOW_DIMENSIONS = booleanPreferencesKey("clean_show_dimensions")
        val CLEAN_SHOW_DATE = booleanPreferencesKey("clean_show_date")
        val CLEAN_SHOW_BITRATE = booleanPreferencesKey("clean_show_bitrate")
        val CLEAN_BADGE_STYLE = stringPreferencesKey("clean_badge_style")
        val STORAGE_CHART_STYLE = stringPreferencesKey("storage_chart_style")
        val EXPLORER_GRID_COLUMNS = intPreferencesKey("explorer_grid_columns")
        val EXPLORER_SHOW_EXTENSIONS = booleanPreferencesKey("explorer_show_extensions")
        val EXPLORER_SHOW_HIDDEN = booleanPreferencesKey("explorer_show_hidden")
        val EXPLORER_SHOW_FOLDER_SIZES = booleanPreferencesKey("explorer_show_folder_sizes")
        val DATE_FORMAT_PRESET = stringPreferencesKey("date_format_preset")
        val BYTE_DECIMALS = intPreferencesKey("byte_decimals")
        val CONFIRM_EXIT_ON_BACK = booleanPreferencesKey("confirm_exit_on_back")
        val PULL_TO_REFRESH_ENABLED = booleanPreferencesKey("pull_to_refresh_enabled")
    }

    val flow: Flow<AppSettings> = context.dataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map(::mapPreferences)
        .distinctUntilChanged()

    private fun mapPreferences(prefs: Preferences): AppSettings =
        AppSettings(
            scanAudio = prefs[Keys.SCAN_AUDIO] ?: true,
            scanImages = prefs[Keys.SCAN_IMAGES] ?: true,
            scanVideos = prefs[Keys.SCAN_VIDEOS] ?: true,
            scanDocuments = prefs[Keys.SCAN_DOCUMENTS] ?: true,
            scanArchivesApks = prefs[Keys.SCAN_ARCHIVES_APKS] ?: true,
            minFileSizeKb = prefs[Keys.MIN_FILE_SIZE_KB] ?: 10,
            minAudioDurationSec = prefs[Keys.MIN_AUDIO_DURATION_SEC] ?: 10,
            excludedFolders = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet(),
            skipHiddenFolders = prefs[Keys.SKIP_HIDDEN_FOLDERS] ?: true,
            detectExactContent = prefs[Keys.DETECT_EXACT_CONTENT] ?: true,
            detectSimilarImages = prefs[Keys.DETECT_SIMILAR_IMAGES] ?: true,
            imageSimilarity = prefs[Keys.IMAGE_SIMILARITY] ?: 90,
            detectNameVariations = prefs[Keys.DETECT_NAME_VARIATIONS] ?: true,
            detectAudioTags = prefs[Keys.DETECT_AUDIO_TAGS] ?: true,
            lowPowerMode = prefs[Keys.LOW_POWER_MODE] ?: false,
            autoScanWeekly = prefs[Keys.AUTO_SCAN_WEEKLY] ?: false,
            autoCleanWeekly = prefs[Keys.AUTO_CLEAN_WEEKLY] ?: false,
            autoCleanTempLogs = prefs[Keys.AUTO_CLEAN_TEMP_LOGS] ?: true,
            autoCleanThumbnails = prefs[Keys.AUTO_CLEAN_THUMBNAILS] ?: true,
            autoCleanEmptyItems = prefs[Keys.AUTO_CLEAN_EMPTY_ITEMS] ?: true,
            autoCleanOldApks = prefs[Keys.AUTO_CLEAN_OLD_APKS] ?: false,
            weeklyDigestEnabled = prefs[Keys.WEEKLY_DIGEST_ENABLED] ?: true,
            autoCleanOldApksDays = prefs[Keys.AUTO_CLEAN_OLD_APKS_DAYS] ?: 30,
            autoCleanQuickFoldersDays = prefs[Keys.AUTO_CLEAN_QUICK_FOLDERS_DAYS] ?: 60,
            lastAutoCleanAtMs = prefs[Keys.LAST_AUTO_CLEAN_AT_MS] ?: 0L,
            lastAutoCleanBytes = prefs[Keys.LAST_AUTO_CLEAN_BYTES] ?: 0L,
            autoCleanRequireRuleApproval = prefs[Keys.AUTO_CLEAN_REQUIRE_RULE_APPROVAL] ?: true,
            pendingRuleDigestId = (prefs[Keys.PENDING_RULE_DIGEST_ID] ?: 0L).coerceAtLeast(0L),
            pendingRuleDigestAtMs = (prefs[Keys.PENDING_RULE_DIGEST_AT_MS] ?: 0L).coerceAtLeast(0L),
            pendingRuleDigestRuleCount = (prefs[Keys.PENDING_RULE_DIGEST_RULE_COUNT] ?: 0).coerceAtLeast(0),
            pendingRuleDigestSafeCount = (prefs[Keys.PENDING_RULE_DIGEST_SAFE_COUNT] ?: 0).coerceAtLeast(0),
            pendingRuleDigestSafeBytes = (prefs[Keys.PENDING_RULE_DIGEST_SAFE_BYTES] ?: 0L).coerceAtLeast(0L),
            pendingRuleDigestPermanentCount = (prefs[Keys.PENDING_RULE_DIGEST_PERM_COUNT] ?: 0).coerceAtLeast(0),
            pendingRuleDigestPermanentBytes = (prefs[Keys.PENDING_RULE_DIGEST_PERM_BYTES] ?: 0L).coerceAtLeast(0L),

            storageSavingsGoalBytes = prefs[Keys.STORAGE_SAVINGS_GOAL_BYTES] ?: 2_000_000_000L,
            weeklyGoalProgressBytes = prefs[Keys.WEEKLY_GOAL_PROGRESS_BYTES] ?: 0L,
            weeklyGoalWeekIndex = prefs[Keys.WEEKLY_GOAL_WEEK_INDEX] ?: 0L,
            cleanupStreakWeeks = prefs[Keys.CLEANUP_STREAK_WEEKS] ?: 0,
            bestStreakWeeks = prefs[Keys.BEST_STREAK_WEEKS] ?: (prefs[Keys.CLEANUP_STREAK_WEEKS] ?: 0),
            lastDigestWeekIndex = prefs[Keys.LAST_DIGEST_WEEK_INDEX] ?: 0L,

            trashRetentionDays = prefs[Keys.TRASH_RETENTION_DAYS] ?: 30,
            confirmBatchDeletes = prefs[Keys.CONFIRM_BATCH_DELETES] ?: true,
            autoRecommendBitrateToleranceKbps = prefs[Keys.BITRATE_TOLERANCE] ?: 8,
            largeFileThresholdMb = prefs[Keys.LARGE_FILE_THRESHOLD_MB] ?: 100,
            priorityFolders = prefs[Keys.PRIORITY_FOLDERS] ?: emptySet(),
            protectedFolders = prefs[Keys.PROTECTED_FOLDERS] ?: emptySet(),
            duplicateRulePreset = runCatching {
                DuplicateRulePreset.valueOf(prefs[Keys.DUPLICATE_RULE_PRESET] ?: DuplicateRulePreset.BALANCED.name)
            }.getOrDefault(DuplicateRulePreset.BALANCED),
            blurThreshold = prefs[Keys.BLUR_THRESHOLD] ?: 60,
            darkBrightnessThreshold = prefs[Keys.DARK_BRIGHTNESS_THRESHOLD] ?: 25,
            oldDownloadsDays = prefs[Keys.OLD_DOWNLOADS_DAYS] ?: 90,
            screenshotsDays = prefs[Keys.SCREENSHOTS_DAYS] ?: 30,
            cleanupReminder = prefs[Keys.CLEANUP_REMINDER] ?: false,
            lastReminderMs = prefs[Keys.LAST_REMINDER_MS] ?: 0L,

            vaultDisguiseEnabled = prefs[Keys.VAULT_DISGUISE_ENABLED] ?: false,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH],
            vaultPinSalt = prefs[Keys.VAULT_PIN_SALT],
            vaultDecoyPinHash = prefs[Keys.VAULT_DECOY_PIN_HASH],
            vaultDecoyPinSalt = prefs[Keys.VAULT_DECOY_PIN_SALT],
            lastVaultBackupAtMs = (prefs[Keys.LAST_VAULT_BACKUP_AT_MS] ?: 0L).coerceAtLeast(0L),
            lastVaultItemAddedAtMs = (prefs[Keys.LAST_VAULT_ITEM_ADDED_AT_MS] ?: 0L).coerceAtLeast(0L),
            vaultBackupReminderDays = normalizeVaultBackupDays(prefs[Keys.VAULT_BACKUP_REMINDER_DAYS] ?: 30),
            vaultBackupBannerDismissedAtMs = (prefs[Keys.VAULT_BACKUP_BANNER_DISMISSED_AT_MS] ?: 0L).coerceAtLeast(0L),
            lastVaultBackupReminderNotifiedAtMs = (prefs[Keys.LAST_VAULT_BACKUP_NOTIFIED_AT_MS] ?: 0L).coerceAtLeast(0L),

            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM),
            lightSurfaceStyle = runCatching { LightSurfaceStyle.valueOf(prefs[Keys.LIGHT_SURFACE_STYLE] ?: LightSurfaceStyle.CRISP_WHITE.name) }.getOrDefault(LightSurfaceStyle.CRISP_WHITE),
            accentPalette = runCatching { AccentPalette.valueOf(prefs[Keys.ACCENT_PALETTE] ?: AccentPalette.HONEY.name) }.getOrDefault(AccentPalette.HONEY),
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            autoDarkOnBatterySaver = prefs[Keys.AUTO_DARK_BATTERY_SAVER] ?: true,
            nightStartHour = prefs[Keys.NIGHT_START_HOUR] ?: 20,
            nightEndHour = prefs[Keys.NIGHT_END_HOUR] ?: 7,
            fontScalePreset = runCatching { FontScalePreset.valueOf(prefs[Keys.FONT_SCALE_PRESET] ?: FontScalePreset.STANDARD.name) }.getOrDefault(FontScalePreset.STANDARD),
            highContrastMode = prefs[Keys.HIGH_CONTRAST_MODE] ?: false,
            haptics = prefs[Keys.HAPTICS] ?: true,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
            dismissedTips = prefs[Keys.DISMISSED_TIPS] ?: emptySet(),
            unlockedMilestones = prefs[Keys.UNLOCKED_MILESTONES] ?: emptySet(),
            homeToolOrder = normalizeToolOrder(
                prefs[Keys.HOME_TOOL_ORDER]?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            ),
            hiddenHomeTools = prefs[Keys.HIDDEN_HOME_TOOLS] ?: emptySet(),
            lowSpaceAlertThresholdPercent = (prefs[Keys.LOW_SPACE_ALERT_THRESHOLD_PERCENT] ?: 10).coerceIn(3, 35),
            lowSpaceAlertDismissedUntilMs = prefs[Keys.LOW_SPACE_ALERT_DISMISSED_UNTIL_MS] ?: 0L,
            deltaSyncEnabled = prefs[Keys.DELTA_SYNC_ENABLED] ?: true,
            mediaStoreDeltaWatermarkSec = prefs[Keys.MEDIASTORE_DELTA_WATERMARK_SEC] ?: 0L,
            safetyTourCompleted = prefs[Keys.SAFETY_TOUR_COMPLETED] ?: false,
            bloatAnomalyAlertsEnabled = prefs[Keys.BLOAT_ANOMALY_ALERTS_ENABLED] ?: true,
            bloatSpikeThresholdMb = (prefs[Keys.BLOAT_SPIKE_THRESHOLD_MB] ?: 500).coerceIn(100, 5000),
            videoSimilarityEnabled = prefs[Keys.VIDEO_SIMILARITY_ENABLED] ?: true,
            cloudAiEnabled = prefs[Keys.CLOUD_AI_ENABLED] ?: false,
            cloudAiConsentGrantedAtMs = prefs[Keys.CLOUD_AI_CONSENT_GRANTED_AT_MS] ?: 0L,
            lastScanAccessMode = prefs[Keys.LAST_SCAN_ACCESS_MODE],
            dismissedUpgradePromptScanAtMs = prefs[Keys.DISMISSED_UPGRADE_PROMPT_SCAN_AT_MS] ?: 0L,
            glassSurfacePreset = runCatching {
                GlassSurfacePreset.valueOf(prefs[Keys.GLASS_SURFACE_PRESET] ?: GlassSurfacePreset.BALANCED.name)
            }.getOrDefault(GlassSurfacePreset.BALANCED),
            cornerStylePreset = runCatching {
                CornerStylePreset.valueOf(prefs[Keys.CORNER_STYLE_PRESET] ?: CornerStylePreset.STANDARD.name)
            }.getOrDefault(CornerStylePreset.STANDARD),
            listDensityPreset = runCatching {
                ListDensityPreset.valueOf(prefs[Keys.LIST_DENSITY_PRESET] ?: ListDensityPreset.COMFORTABLE.name)
            }.getOrDefault(ListDensityPreset.COMFORTABLE),
            customAccentHex = prefs[Keys.CUSTOM_ACCENT_HEX],
            startTabRoute = CustomizationDefaults.normalizeStartTabRoute(prefs[Keys.START_TAB_ROUTE]),
            homeCardOrder = CustomizationDefaults.normalizeHomeCardOrder(
                prefs[Keys.HOME_CARD_ORDER]?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            ),
            hiddenHomeCards = (prefs[Keys.HIDDEN_HOME_CARDS] ?: CustomizationDefaults.DEFAULT_HIDDEN_HOME_CARDS)
                .filter { it in CustomizationDefaults.DEFAULT_HOME_CARD_ORDER }.toSet(),
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = (prefs[Keys.QUIET_START_HOUR] ?: CustomizationDefaults.DEFAULT_QUIET_START_HOUR).coerceIn(0, 23),
            quietEndHour = (prefs[Keys.QUIET_END_HOUR] ?: CustomizationDefaults.DEFAULT_QUIET_END_HOUR).coerceIn(0, 23),
            alertLowSpaceEnabled = prefs[Keys.ALERT_LOW_SPACE_ENABLED] ?: true,
            alertBloatSpikeEnabled = prefs[Keys.ALERT_BLOAT_SPIKE_ENABLED] ?: true,
            alertVaultBackupEnabled = prefs[Keys.ALERT_VAULT_BACKUP_ENABLED] ?: true,
            vaultAutoLockSeconds = CustomizationDefaults.normalizeVaultAutoLockSeconds(
                prefs[Keys.VAULT_AUTO_LOCK_SECONDS] ?: 120
            ),
            useBinaryByteUnits = prefs[Keys.USE_BINARY_BYTE_UNITS] ?: false,
            hapticStrength = runCatching {
                val raw = prefs[Keys.HAPTIC_STRENGTH]
                if (raw != null) HapticStrength.valueOf(raw)
                else if (prefs[Keys.HAPTICS] == false) HapticStrength.OFF
                else HapticStrength.MEDIUM
            }.getOrDefault(HapticStrength.MEDIUM),
            pinnedFolders = PinnedFolder.decodeList(prefs[Keys.PINNED_FOLDERS]),
            scanPresets = ScanPreset.decodeList(prefs[Keys.SCAN_PRESETS]),
            screenSortMemory = ScreenSortMemory.decode(prefs[Keys.SCREEN_SORT_MEMORY]),
            compressionPresets = CompressionPreset.decodeList(prefs[Keys.COMPRESSION_PRESETS]),
            favoriteToolIds = prefs[Keys.FAVORITE_TOOL_IDS].orEmpty(),
            smartCleanRequiresCharging = prefs[Keys.SMART_CLEAN_REQUIRES_CHARGING] ?: true,
            vaultGridView = prefs[Keys.VAULT_GRID_VIEW] ?: true,
            recentSpotlightQueries = decodeStringList(prefs[Keys.RECENT_SPOTLIGHT_QUERIES]),
            fontStylePreset = runCatching {
                prefs[Keys.FONT_STYLE_PRESET]?.let(FontStylePreset::valueOf)
            }.getOrNull() ?: FontStylePreset.SIGNATURE,
            ambientBackgroundStyle = runCatching {
                prefs[Keys.AMBIENT_BG_STYLE]?.let(AmbientBackgroundStyle::valueOf)
            }.getOrNull() ?: AmbientBackgroundStyle.HONEY_GLOW,
            glassTintLevel = runCatching {
                prefs[Keys.GLASS_TINT_LEVEL]?.let(GlassTintLevel::valueOf)
            }.getOrNull() ?: GlassTintLevel.BALANCED,
            cardBorderStyle = runCatching {
                prefs[Keys.CARD_BORDER_STYLE]?.let(CardBorderStyle::valueOf)
            }.getOrNull() ?: CardBorderStyle.HAIRLINE,
            navBarStyle = runCatching {
                prefs[Keys.NAV_BAR_STYLE]?.let(NavBarStyle::valueOf)
            }.getOrNull() ?: NavBarStyle.FLOATING_PILL,
            navLabelMode = runCatching {
                prefs[Keys.NAV_LABEL_MODE]?.let(NavLabelMode::valueOf)
            }.getOrNull() ?: NavLabelMode.ALWAYS,
            navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(
                decodeStringList(prefs[Keys.NAV_TAB_ORDER])
            ),
            homeHeroStyle = runCatching {
                prefs[Keys.HOME_HERO_STYLE]?.let(HomeHeroStyle::valueOf)
            }.getOrNull() ?: HomeHeroStyle.FULL_GAUGE,
            customGreetingName = (prefs[Keys.CUSTOM_GREETING_NAME] ?: "").take(StudioCustomizationDefaults.MAX_GREETING_NAME_LEN),
            homeQuickActions = StudioCustomizationDefaults.normalizeQuickActions(
                decodeStringList(prefs[Keys.HOME_QUICK_ACTIONS]).mapNotNull { raw ->
                    runCatching { HomeQuickActionId.valueOf(raw) }.getOrNull()
                }
            ),
            swipeDirectionMapping = runCatching {
                prefs[Keys.SWIPE_DIRECTION_MAPPING]?.let(SwipeDirectionMapping::valueOf)
            }.getOrNull() ?: SwipeDirectionMapping.STANDARD,
            swipeUpVaultEnabled = prefs[Keys.SWIPE_UP_VAULT_ENABLED] ?: true,
            uiSoundStyle = runCatching {
                prefs[Keys.UI_SOUND_STYLE]?.let(UiSoundStyle::valueOf)
            }.getOrNull() ?: UiSoundStyle.OFF,
            heroDoubleTapAction = runCatching {
                prefs[Keys.HERO_DOUBLE_TAP_ACTION]?.let(HeroDoubleTapAction::valueOf)
            }.getOrNull() ?: HeroDoubleTapAction.SMART_CLEAN,
            thumbnailSizePreset = runCatching {
                prefs[Keys.THUMBNAIL_SIZE_PRESET]?.let(ThumbnailSizePreset::valueOf)
            }.getOrNull() ?: ThumbnailSizePreset.STANDARD,
            reportCardTemplate = runCatching {
                prefs[Keys.REPORT_CARD_TEMPLATE]?.let(ReportCardTemplate::valueOf)
            }.getOrNull() ?: ReportCardTemplate.HONEY_DARK,
            reportCardDisplayName = (prefs[Keys.REPORT_CARD_DISPLAY_NAME] ?: "").take(StudioCustomizationDefaults.MAX_REPORT_NAME_LEN),
            reportCardShowStreaks = prefs[Keys.REPORT_CARD_SHOW_STREAKS] ?: true,
            reportCardShowTopTools = prefs[Keys.REPORT_CARD_SHOW_TOP_TOOLS] ?: true,
            widgetThemePreset = runCatching {
                prefs[Keys.WIDGET_THEME_PRESET]?.let(WidgetThemePreset::valueOf)
            }.getOrNull() ?: WidgetThemePreset.MATCH_APP,
            savedThemeProfiles = SavedThemeProfile.decodeList(prefs[Keys.SAVED_THEME_PROFILES]),
            lightThemeOverride = ColorThemeOverride.decode(prefs[Keys.LIGHT_THEME_OVERRIDE]),
            darkThemeOverride = ColorThemeOverride.decode(prefs[Keys.DARK_THEME_OVERRIDE]),
            semanticStatusColors = SemanticStatusColors.decode(prefs[Keys.SEMANTIC_STATUS_COLORS]),
            glassOpacityScale = HyperCustomizationDefaults.clampOpacity(prefs[Keys.GLASS_OPACITY_SCALE] ?: 0.80f),
            glassBlurScale = HyperCustomizationDefaults.clampBlur(prefs[Keys.GLASS_BLUR_SCALE] ?: 1.0f),
            cornerRadiusOverrideDp = HyperCustomizationDefaults.clampCornerDp(prefs[Keys.CORNER_RADIUS_OVERRIDE_DP] ?: 26f),
            spacingScaleOverride = HyperCustomizationDefaults.clampSpacing(prefs[Keys.SPACING_SCALE_OVERRIDE] ?: 1.0f),
            elevationScale = HyperCustomizationDefaults.clampElevation(prefs[Keys.ELEVATION_SCALE] ?: 1.0f),
            animationSpeedScale = HyperCustomizationDefaults.clampAnimationSpeed(prefs[Keys.ANIMATION_SPEED_SCALE] ?: 1.0f),
            pinnedNavTabs = HyperCustomizationDefaults.normalizePinnedTabs(
                decodeUnboundedStringList(prefs[Keys.PINNED_NAV_TABS]).ifEmpty {
                    HyperCustomizationDefaults.DEFAULT_PINNED_TABS
                }
            ),
            navIconStyle = runCatching {
                prefs[Keys.NAV_ICON_STYLE]?.let(NavIconStyle::valueOf)
            }.getOrNull() ?: NavIconStyle.FILLED,
            fabPosition = runCatching {
                prefs[Keys.FAB_POSITION]?.let(FabPosition::valueOf)
            }.getOrNull() ?: FabPosition.END,
            showHomeGreeting = prefs[Keys.SHOW_HOME_GREETING] ?: true,
            showHomeDate = prefs[Keys.SHOW_HOME_DATE] ?: true,
            showHomeStorageBar = prefs[Keys.SHOW_HOME_STORAGE_BAR] ?: true,
            showHomeStreakChip = prefs[Keys.SHOW_HOME_STREAK_CHIP] ?: true,
            showHomeTipsBanner = prefs[Keys.SHOW_HOME_TIPS_BANNER] ?: true,
            showHomeLowSpaceAlert = prefs[Keys.SHOW_HOME_LOW_SPACE_ALERT] ?: true,
            toolsLayoutMode = runCatching {
                prefs[Keys.TOOLS_LAYOUT_MODE]?.let(ToolsLayoutMode::valueOf)
            }.getOrNull() ?: ToolsLayoutMode.GRID_2,
            toolsShowCategories = prefs[Keys.TOOLS_SHOW_CATEGORIES] ?: true,
            toolsCustomOrder = decodeUnboundedStringList(prefs[Keys.TOOLS_CUSTOM_ORDER]),
            hiddenToolsHubIds = prefs[Keys.HIDDEN_TOOLS_HUB_IDS].orEmpty(),
            cleanDefaultViewMode = runCatching {
                prefs[Keys.CLEAN_DEFAULT_VIEW_MODE]?.let(CleanViewMode::valueOf)
            }.getOrNull() ?: CleanViewMode.DECK,
            cleanShowPath = prefs[Keys.CLEAN_SHOW_PATH] ?: true,
            cleanShowDimensions = prefs[Keys.CLEAN_SHOW_DIMENSIONS] ?: true,
            cleanShowDate = prefs[Keys.CLEAN_SHOW_DATE] ?: true,
            cleanShowBitrate = prefs[Keys.CLEAN_SHOW_BITRATE] ?: true,
            cleanBadgeStyle = runCatching {
                prefs[Keys.CLEAN_BADGE_STYLE]?.let(CleanBadgeStyle::valueOf)
            }.getOrNull() ?: CleanBadgeStyle.PILL,
            storageChartStyle = runCatching {
                prefs[Keys.STORAGE_CHART_STYLE]?.let(StorageChartStyle::valueOf)
            }.getOrNull() ?: StorageChartStyle.DONUT,
            explorerGridColumns = HyperCustomizationDefaults.clampExplorerColumns(prefs[Keys.EXPLORER_GRID_COLUMNS] ?: 3),
            explorerShowExtensions = prefs[Keys.EXPLORER_SHOW_EXTENSIONS] ?: true,
            explorerShowHidden = prefs[Keys.EXPLORER_SHOW_HIDDEN] ?: false,
            explorerShowFolderSizes = prefs[Keys.EXPLORER_SHOW_FOLDER_SIZES] ?: true,
            dateFormatPreset = runCatching {
                prefs[Keys.DATE_FORMAT_PRESET]?.let(DateFormatPreset::valueOf)
            }.getOrNull() ?: DateFormatPreset.DMY,
            byteDecimals = HyperCustomizationDefaults.clampByteDecimals(prefs[Keys.BYTE_DECIMALS] ?: 1),
            confirmExitOnBack = prefs[Keys.CONFIRM_EXIT_ON_BACK] ?: false,
            pullToRefreshEnabled = prefs[Keys.PULL_TO_REFRESH_ENABLED] ?: true
        )

    suspend fun update(block: (AppSettings) -> AppSettings) {
        var previous: AppSettings? = null
        var updated: AppSettings? = null
        context.dataStore.edit { prefs ->
            val current = mapPreferences(prefs)
            val next = block(current)
            previous = current
            updated = next
            prefs[Keys.SCAN_AUDIO] = next.scanAudio
            prefs[Keys.SCAN_IMAGES] = next.scanImages
            prefs[Keys.SCAN_VIDEOS] = next.scanVideos
            prefs[Keys.SCAN_DOCUMENTS] = next.scanDocuments
            prefs[Keys.SCAN_ARCHIVES_APKS] = next.scanArchivesApks
            prefs[Keys.MIN_FILE_SIZE_KB] = next.minFileSizeKb
            prefs[Keys.MIN_AUDIO_DURATION_SEC] = next.minAudioDurationSec
            prefs[Keys.EXCLUDED_FOLDERS] = next.excludedFolders
            prefs[Keys.SKIP_HIDDEN_FOLDERS] = next.skipHiddenFolders
            prefs[Keys.DETECT_EXACT_CONTENT] = next.detectExactContent
            prefs[Keys.DETECT_SIMILAR_IMAGES] = next.detectSimilarImages
            prefs[Keys.IMAGE_SIMILARITY] = next.imageSimilarity
            prefs[Keys.DETECT_NAME_VARIATIONS] = next.detectNameVariations
            prefs[Keys.DETECT_AUDIO_TAGS] = next.detectAudioTags
            prefs[Keys.LOW_POWER_MODE] = next.lowPowerMode
            prefs[Keys.AUTO_SCAN_WEEKLY] = next.autoScanWeekly
            prefs[Keys.AUTO_CLEAN_WEEKLY] = next.autoCleanWeekly
            prefs[Keys.AUTO_CLEAN_TEMP_LOGS] = next.autoCleanTempLogs
            prefs[Keys.AUTO_CLEAN_THUMBNAILS] = next.autoCleanThumbnails
            prefs[Keys.AUTO_CLEAN_EMPTY_ITEMS] = next.autoCleanEmptyItems
            prefs[Keys.AUTO_CLEAN_OLD_APKS] = next.autoCleanOldApks
            prefs[Keys.WEEKLY_DIGEST_ENABLED] = next.weeklyDigestEnabled
            prefs[Keys.AUTO_CLEAN_OLD_APKS_DAYS] = next.autoCleanOldApksDays
            prefs[Keys.AUTO_CLEAN_QUICK_FOLDERS_DAYS] = next.autoCleanQuickFoldersDays
            prefs[Keys.LAST_AUTO_CLEAN_AT_MS] = next.lastAutoCleanAtMs
            prefs[Keys.LAST_AUTO_CLEAN_BYTES] = next.lastAutoCleanBytes
            prefs[Keys.AUTO_CLEAN_REQUIRE_RULE_APPROVAL] = next.autoCleanRequireRuleApproval
            prefs[Keys.PENDING_RULE_DIGEST_ID] = next.pendingRuleDigestId.coerceAtLeast(0L)
            prefs[Keys.PENDING_RULE_DIGEST_AT_MS] = next.pendingRuleDigestAtMs.coerceAtLeast(0L)
            prefs[Keys.PENDING_RULE_DIGEST_RULE_COUNT] = next.pendingRuleDigestRuleCount.coerceAtLeast(0)
            prefs[Keys.PENDING_RULE_DIGEST_SAFE_COUNT] = next.pendingRuleDigestSafeCount.coerceAtLeast(0)
            prefs[Keys.PENDING_RULE_DIGEST_SAFE_BYTES] = next.pendingRuleDigestSafeBytes.coerceAtLeast(0L)
            prefs[Keys.PENDING_RULE_DIGEST_PERM_COUNT] = next.pendingRuleDigestPermanentCount.coerceAtLeast(0)
            prefs[Keys.PENDING_RULE_DIGEST_PERM_BYTES] = next.pendingRuleDigestPermanentBytes.coerceAtLeast(0L)

            prefs[Keys.STORAGE_SAVINGS_GOAL_BYTES] = next.storageSavingsGoalBytes
            prefs[Keys.WEEKLY_GOAL_PROGRESS_BYTES] = next.weeklyGoalProgressBytes
            prefs[Keys.WEEKLY_GOAL_WEEK_INDEX] = next.weeklyGoalWeekIndex
            prefs[Keys.CLEANUP_STREAK_WEEKS] = next.cleanupStreakWeeks
            prefs[Keys.BEST_STREAK_WEEKS] = maxOf(next.bestStreakWeeks, next.cleanupStreakWeeks)
            prefs[Keys.LAST_DIGEST_WEEK_INDEX] = next.lastDigestWeekIndex

            prefs[Keys.TRASH_RETENTION_DAYS] = next.trashRetentionDays
            prefs[Keys.CONFIRM_BATCH_DELETES] = next.confirmBatchDeletes
            prefs[Keys.BITRATE_TOLERANCE] = next.autoRecommendBitrateToleranceKbps
            prefs[Keys.LARGE_FILE_THRESHOLD_MB] = next.largeFileThresholdMb
            prefs[Keys.PRIORITY_FOLDERS] = next.priorityFolders
            prefs[Keys.PROTECTED_FOLDERS] = next.protectedFolders
            prefs[Keys.DUPLICATE_RULE_PRESET] = next.duplicateRulePreset.name
            prefs[Keys.BLUR_THRESHOLD] = next.blurThreshold
            prefs[Keys.DARK_BRIGHTNESS_THRESHOLD] = next.darkBrightnessThreshold
            prefs[Keys.OLD_DOWNLOADS_DAYS] = next.oldDownloadsDays
            prefs[Keys.SCREENSHOTS_DAYS] = next.screenshotsDays
            prefs[Keys.CLEANUP_REMINDER] = next.cleanupReminder
            prefs[Keys.LAST_REMINDER_MS] = next.lastReminderMs

            prefs[Keys.VAULT_DISGUISE_ENABLED] = next.vaultDisguiseEnabled
            if (next.vaultPinHash != null) prefs[Keys.VAULT_PIN_HASH] = next.vaultPinHash else prefs.remove(Keys.VAULT_PIN_HASH)
            if (next.vaultPinSalt != null) prefs[Keys.VAULT_PIN_SALT] = next.vaultPinSalt else prefs.remove(Keys.VAULT_PIN_SALT)
            if (next.vaultDecoyPinHash != null) prefs[Keys.VAULT_DECOY_PIN_HASH] = next.vaultDecoyPinHash else prefs.remove(Keys.VAULT_DECOY_PIN_HASH)
            if (next.vaultDecoyPinSalt != null) prefs[Keys.VAULT_DECOY_PIN_SALT] = next.vaultDecoyPinSalt else prefs.remove(Keys.VAULT_DECOY_PIN_SALT)
            prefs[Keys.LAST_VAULT_BACKUP_AT_MS] = next.lastVaultBackupAtMs.coerceAtLeast(0L)
            prefs[Keys.LAST_VAULT_ITEM_ADDED_AT_MS] = next.lastVaultItemAddedAtMs.coerceAtLeast(0L)
            prefs[Keys.VAULT_BACKUP_REMINDER_DAYS] = normalizeVaultBackupDays(next.vaultBackupReminderDays)
            prefs[Keys.VAULT_BACKUP_BANNER_DISMISSED_AT_MS] = next.vaultBackupBannerDismissedAtMs.coerceAtLeast(0L)
            prefs[Keys.LAST_VAULT_BACKUP_NOTIFIED_AT_MS] = next.lastVaultBackupReminderNotifiedAtMs.coerceAtLeast(0L)

            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.LIGHT_SURFACE_STYLE] = next.lightSurfaceStyle.name
            prefs[Keys.ACCENT_PALETTE] = next.accentPalette.name
            prefs[Keys.AMOLED_BLACK] = next.amoledBlack
            prefs[Keys.DYNAMIC_COLOR] = next.dynamicColor
            prefs[Keys.AUTO_DARK_BATTERY_SAVER] = next.autoDarkOnBatterySaver
            prefs[Keys.NIGHT_START_HOUR] = next.nightStartHour
            prefs[Keys.NIGHT_END_HOUR] = next.nightEndHour
            prefs[Keys.FONT_SCALE_PRESET] = next.fontScalePreset.name
            prefs[Keys.HIGH_CONTRAST_MODE] = next.highContrastMode
            prefs[Keys.HAPTICS] = next.haptics
            prefs[Keys.REDUCE_MOTION] = next.reduceMotion
            prefs[Keys.ONBOARDING_DONE] = next.onboardingDone
            prefs[Keys.DISMISSED_TIPS] = next.dismissedTips
            prefs[Keys.UNLOCKED_MILESTONES] = next.unlockedMilestones
            prefs[Keys.HOME_TOOL_ORDER] = normalizeToolOrder(next.homeToolOrder).joinToString(",")
            prefs[Keys.HIDDEN_HOME_TOOLS] = next.hiddenHomeTools
            prefs[Keys.LOW_SPACE_ALERT_THRESHOLD_PERCENT] = next.lowSpaceAlertThresholdPercent.coerceIn(3, 35)
            prefs[Keys.LOW_SPACE_ALERT_DISMISSED_UNTIL_MS] = next.lowSpaceAlertDismissedUntilMs
            prefs[Keys.DELTA_SYNC_ENABLED] = next.deltaSyncEnabled
            prefs[Keys.MEDIASTORE_DELTA_WATERMARK_SEC] = next.mediaStoreDeltaWatermarkSec
            prefs[Keys.SAFETY_TOUR_COMPLETED] = next.safetyTourCompleted
            prefs[Keys.BLOAT_ANOMALY_ALERTS_ENABLED] = next.bloatAnomalyAlertsEnabled
            prefs[Keys.BLOAT_SPIKE_THRESHOLD_MB] = next.bloatSpikeThresholdMb.coerceIn(100, 5000)
            prefs[Keys.VIDEO_SIMILARITY_ENABLED] = next.videoSimilarityEnabled
            prefs[Keys.CLOUD_AI_ENABLED] = next.cloudAiEnabled
            prefs[Keys.CLOUD_AI_CONSENT_GRANTED_AT_MS] = next.cloudAiConsentGrantedAtMs
            if (next.lastScanAccessMode != null) {
                prefs[Keys.LAST_SCAN_ACCESS_MODE] = next.lastScanAccessMode
            } else {
                prefs.remove(Keys.LAST_SCAN_ACCESS_MODE)
            }
            prefs[Keys.DISMISSED_UPGRADE_PROMPT_SCAN_AT_MS] = next.dismissedUpgradePromptScanAtMs
            prefs[Keys.GLASS_SURFACE_PRESET] = next.glassSurfacePreset.name
            prefs[Keys.CORNER_STYLE_PRESET] = next.cornerStylePreset.name
            prefs[Keys.LIST_DENSITY_PRESET] = next.listDensityPreset.name
            if (next.customAccentHex != null) {
                prefs[Keys.CUSTOM_ACCENT_HEX] = next.customAccentHex
            } else {
                prefs.remove(Keys.CUSTOM_ACCENT_HEX)
            }
            prefs[Keys.START_TAB_ROUTE] = CustomizationDefaults.normalizeStartTabRoute(next.startTabRoute)
            prefs[Keys.HOME_CARD_ORDER] = CustomizationDefaults.normalizeHomeCardOrder(next.homeCardOrder).joinToString(",")
            prefs[Keys.HIDDEN_HOME_CARDS] = next.hiddenHomeCards
                .filter { it in CustomizationDefaults.DEFAULT_HOME_CARD_ORDER }.toSet()
            prefs[Keys.QUIET_HOURS_ENABLED] = next.quietHoursEnabled
            prefs[Keys.QUIET_START_HOUR] = next.quietStartHour.coerceIn(0, 23)
            prefs[Keys.QUIET_END_HOUR] = next.quietEndHour.coerceIn(0, 23)
            prefs[Keys.ALERT_LOW_SPACE_ENABLED] = next.alertLowSpaceEnabled
            prefs[Keys.ALERT_BLOAT_SPIKE_ENABLED] = next.alertBloatSpikeEnabled
            prefs[Keys.ALERT_VAULT_BACKUP_ENABLED] = next.alertVaultBackupEnabled
            prefs[Keys.VAULT_AUTO_LOCK_SECONDS] = CustomizationDefaults.normalizeVaultAutoLockSeconds(next.vaultAutoLockSeconds)
            prefs[Keys.USE_BINARY_BYTE_UNITS] = next.useBinaryByteUnits
            prefs[Keys.HAPTIC_STRENGTH] = next.hapticStrength.name
            prefs[Keys.HAPTICS] = next.hapticStrength != HapticStrength.OFF
            prefs[Keys.PINNED_FOLDERS] = PinnedFolder.encodeList(next.pinnedFolders)
            prefs[Keys.SCAN_PRESETS] = ScanPreset.encodeList(next.scanPresets)
            prefs[Keys.SCREEN_SORT_MEMORY] = ScreenSortMemory.encode(next.screenSortMemory)
            prefs[Keys.COMPRESSION_PRESETS] = CompressionPreset.encodeList(next.compressionPresets)
            prefs[Keys.FAVORITE_TOOL_IDS] = next.favoriteToolIds
            prefs[Keys.SMART_CLEAN_REQUIRES_CHARGING] = next.smartCleanRequiresCharging
            prefs[Keys.VAULT_GRID_VIEW] = next.vaultGridView
            prefs[Keys.RECENT_SPOTLIGHT_QUERIES] = encodeStringList(next.recentSpotlightQueries.take(6))
            prefs[Keys.FONT_STYLE_PRESET] = next.fontStylePreset.name
            prefs[Keys.AMBIENT_BG_STYLE] = next.ambientBackgroundStyle.name
            prefs[Keys.GLASS_TINT_LEVEL] = next.glassTintLevel.name
            prefs[Keys.CARD_BORDER_STYLE] = next.cardBorderStyle.name
            prefs[Keys.NAV_BAR_STYLE] = next.navBarStyle.name
            prefs[Keys.NAV_LABEL_MODE] = next.navLabelMode.name
            prefs[Keys.NAV_TAB_ORDER] = encodeStringList(StudioCustomizationDefaults.normalizeNavTabOrder(next.navTabOrder))
            prefs[Keys.HOME_HERO_STYLE] = next.homeHeroStyle.name
            prefs[Keys.CUSTOM_GREETING_NAME] = next.customGreetingName.trim().take(StudioCustomizationDefaults.MAX_GREETING_NAME_LEN)
            prefs[Keys.HOME_QUICK_ACTIONS] = encodeStringList(
                StudioCustomizationDefaults.normalizeQuickActions(next.homeQuickActions).map { it.name }
            )
            prefs[Keys.SWIPE_DIRECTION_MAPPING] = next.swipeDirectionMapping.name
            prefs[Keys.SWIPE_UP_VAULT_ENABLED] = next.swipeUpVaultEnabled
            prefs[Keys.UI_SOUND_STYLE] = next.uiSoundStyle.name
            prefs[Keys.HERO_DOUBLE_TAP_ACTION] = next.heroDoubleTapAction.name
            prefs[Keys.THUMBNAIL_SIZE_PRESET] = next.thumbnailSizePreset.name
            prefs[Keys.REPORT_CARD_TEMPLATE] = next.reportCardTemplate.name
            prefs[Keys.REPORT_CARD_DISPLAY_NAME] = next.reportCardDisplayName.trim().take(StudioCustomizationDefaults.MAX_REPORT_NAME_LEN)
            prefs[Keys.REPORT_CARD_SHOW_STREAKS] = next.reportCardShowStreaks
            prefs[Keys.REPORT_CARD_SHOW_TOP_TOOLS] = next.reportCardShowTopTools
            prefs[Keys.WIDGET_THEME_PRESET] = next.widgetThemePreset.name
            prefs[Keys.SAVED_THEME_PROFILES] = SavedThemeProfile.encodeList(next.savedThemeProfiles)

            prefs[Keys.LIGHT_THEME_OVERRIDE] = next.lightThemeOverride.encode()
            prefs[Keys.DARK_THEME_OVERRIDE] = next.darkThemeOverride.encode()
            prefs[Keys.SEMANTIC_STATUS_COLORS] = next.semanticStatusColors.encode()
            prefs[Keys.GLASS_OPACITY_SCALE] = HyperCustomizationDefaults.clampOpacity(next.glassOpacityScale)
            prefs[Keys.GLASS_BLUR_SCALE] = HyperCustomizationDefaults.clampBlur(next.glassBlurScale)
            prefs[Keys.CORNER_RADIUS_OVERRIDE_DP] = HyperCustomizationDefaults.clampCornerDp(next.cornerRadiusOverrideDp)
            prefs[Keys.SPACING_SCALE_OVERRIDE] = HyperCustomizationDefaults.clampSpacing(next.spacingScaleOverride)
            prefs[Keys.ELEVATION_SCALE] = HyperCustomizationDefaults.clampElevation(next.elevationScale)
            prefs[Keys.ANIMATION_SPEED_SCALE] = HyperCustomizationDefaults.clampAnimationSpeed(next.animationSpeedScale)
            prefs[Keys.PINNED_NAV_TABS] = encodeUnboundedStringList(HyperCustomizationDefaults.normalizePinnedTabs(next.pinnedNavTabs))
            prefs[Keys.NAV_ICON_STYLE] = next.navIconStyle.name
            prefs[Keys.FAB_POSITION] = next.fabPosition.name
            prefs[Keys.SHOW_HOME_GREETING] = next.showHomeGreeting
            prefs[Keys.SHOW_HOME_DATE] = next.showHomeDate
            prefs[Keys.SHOW_HOME_STORAGE_BAR] = next.showHomeStorageBar
            prefs[Keys.SHOW_HOME_STREAK_CHIP] = next.showHomeStreakChip
            prefs[Keys.SHOW_HOME_TIPS_BANNER] = next.showHomeTipsBanner
            prefs[Keys.SHOW_HOME_LOW_SPACE_ALERT] = next.showHomeLowSpaceAlert
            prefs[Keys.TOOLS_LAYOUT_MODE] = next.toolsLayoutMode.name
            prefs[Keys.TOOLS_SHOW_CATEGORIES] = next.toolsShowCategories
            prefs[Keys.TOOLS_CUSTOM_ORDER] = encodeUnboundedStringList(next.toolsCustomOrder)
            prefs[Keys.HIDDEN_TOOLS_HUB_IDS] = next.hiddenToolsHubIds
            prefs[Keys.CLEAN_DEFAULT_VIEW_MODE] = next.cleanDefaultViewMode.name
            prefs[Keys.CLEAN_SHOW_PATH] = next.cleanShowPath
            prefs[Keys.CLEAN_SHOW_DIMENSIONS] = next.cleanShowDimensions
            prefs[Keys.CLEAN_SHOW_DATE] = next.cleanShowDate
            prefs[Keys.CLEAN_SHOW_BITRATE] = next.cleanShowBitrate
            prefs[Keys.CLEAN_BADGE_STYLE] = next.cleanBadgeStyle.name
            prefs[Keys.STORAGE_CHART_STYLE] = next.storageChartStyle.name
            prefs[Keys.EXPLORER_GRID_COLUMNS] = HyperCustomizationDefaults.clampExplorerColumns(next.explorerGridColumns)
            prefs[Keys.EXPLORER_SHOW_EXTENSIONS] = next.explorerShowExtensions
            prefs[Keys.EXPLORER_SHOW_HIDDEN] = next.explorerShowHidden
            prefs[Keys.EXPLORER_SHOW_FOLDER_SIZES] = next.explorerShowFolderSizes
            prefs[Keys.DATE_FORMAT_PRESET] = next.dateFormatPreset.name
            prefs[Keys.BYTE_DECIMALS] = HyperCustomizationDefaults.clampByteDecimals(next.byteDecimals)
            prefs[Keys.CONFIRM_EXIT_ON_BACK] = next.confirmExitOnBack
            prefs[Keys.PULL_TO_REFRESH_ENABLED] = next.pullToRefreshEnabled
        }
        val current = previous ?: return
        val next = updated ?: return
        val widgetRelevantChanged = current.themeMode != next.themeMode ||
            current.lightSurfaceStyle != next.lightSurfaceStyle ||
            current.accentPalette != next.accentPalette ||
            current.customAccentHex != next.customAccentHex ||
            current.lightThemeOverride != next.lightThemeOverride ||
            current.darkThemeOverride != next.darkThemeOverride ||
            current.amoledBlack != next.amoledBlack ||
            current.widgetThemePreset != next.widgetThemePreset ||
            current.nightStartHour != next.nightStartHour ||
            current.nightEndHour != next.nightEndHour ||
            current.autoDarkOnBatterySaver != next.autoDarkOnBatterySaver ||
            current.storageSavingsGoalBytes != next.storageSavingsGoalBytes ||
            current.weeklyGoalProgressBytes != next.weeklyGoalProgressBytes ||
            current.cleanupStreakWeeks != next.cleanupStreakWeeks
        if (widgetRelevantChanged) {
            runCatching {
                com.example.widget.WidgetUpdater.updateAll(context)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                android.util.Log.w("SettingsRepository", "Widget refresh failed", err)
            }
        }
    }

    suspend fun recordFreedTowardGoal(freedBytes: Long) {
        if (freedBytes <= 0L) return
        val currentWeek = System.currentTimeMillis() / (7L * 24L * 3600L * 1000L)
        update { s ->
            val resetForNewWeek = s.weeklyGoalWeekIndex != currentWeek
            val previousProgress = if (resetForNewWeek) 0L else s.weeklyGoalProgressBytes
            val nextProgress = previousProgress + freedBytes
            val nextStreak = when {
                s.cleanupStreakWeeks == 0 -> 1
                resetForNewWeek && s.weeklyGoalWeekIndex == currentWeek - 1 -> s.cleanupStreakWeeks + 1
                resetForNewWeek -> 1
                else -> s.cleanupStreakWeeks
            }
            s.copy(
                weeklyGoalWeekIndex = currentWeek,
                weeklyGoalProgressBytes = nextProgress,
                cleanupStreakWeeks = nextStreak,
                bestStreakWeeks = maxOf(s.bestStreakWeeks, nextStreak)
            )
        }
    }

    suspend fun updateHomeTools(order: List<String>, hidden: Set<String>) {
        update { s ->
            s.copy(
                homeToolOrder = normalizeToolOrder(order),
                hiddenHomeTools = hidden.filter { it in DEFAULT_HOME_TOOL_ORDER }.toSet()
            )
        }
    }

    suspend fun togglePinnedFolder(
        path: String,
        label: String = path.substringAfterLast('/').ifBlank { "Folder" },
        colorHex: Long = FolderColorTag.TEAL.hex
    ) {
        val cleanPath = path.trim()
        if (cleanPath.isBlank()) return
        update { s ->
            val exists = s.pinnedFolders.any { it.path == cleanPath }
            val next = if (exists) {
                s.pinnedFolders.filterNot { it.path == cleanPath }
            } else {
                (s.pinnedFolders + PinnedFolder(
                    path = cleanPath,
                    label = label.trim().ifBlank { "Folder" }.take(40),
                    colorHex = colorHex
                )).take(PinnedFolder.MAX_PINNED_FOLDERS)
            }
            s.copy(pinnedFolders = next)
        }
    }

    suspend fun updatePinnedFolderColor(path: String, colorHex: Long) {
        update { s ->
            s.copy(
                pinnedFolders = s.pinnedFolders.map { folder ->
                    if (folder.path == path) folder.copy(colorHex = colorHex) else folder
                }
            )
        }
    }

    suspend fun saveScanPreset(preset: ScanPreset) {
        val cleanName = preset.name.trim().take(32)
        if (cleanName.isBlank()) return
        val normalized = preset.copy(name = cleanName)
        update { s ->
            val filtered = s.scanPresets.filterNot { it.id == normalized.id }
            s.copy(scanPresets = (filtered + normalized).take(ScanPreset.MAX_PRESETS))
        }
    }

    suspend fun deleteScanPreset(presetId: String) {
        update { s ->
            s.copy(scanPresets = s.scanPresets.filterNot { it.id == presetId })
        }
    }

    suspend fun updateScreenSortMemory(transform: (ScreenSortMemory) -> ScreenSortMemory) {
        update { s ->
            s.copy(screenSortMemory = transform(s.screenSortMemory))
        }
    }

    suspend fun saveCompressionPreset(preset: CompressionPreset) {
        val cleanName = preset.name.trim().take(28)
        if (cleanName.isBlank()) return
        val normalized = preset.copy(name = cleanName, isBuiltIn = false)
        update { s ->
            val filtered = s.compressionPresets.filterNot { it.id == normalized.id }
            s.copy(compressionPresets = (filtered + normalized).take(CompressionPreset.MAX_CUSTOM_PRESETS))
        }
    }

    suspend fun deleteCompressionPreset(presetId: String) {
        update { s ->
            s.copy(compressionPresets = s.compressionPresets.filterNot { it.id == presetId })
        }
    }

    suspend fun toggleFavoriteTool(toolId: String) {
        val cleanId = toolId.trim()
        if (cleanId.isEmpty()) return
        update { s ->
            val next = if (cleanId in s.favoriteToolIds) {
                s.favoriteToolIds - cleanId
            } else {
                s.favoriteToolIds + cleanId
            }
            s.copy(favoriteToolIds = next)
        }
    }

    companion object {
        val VAULT_BACKUP_CADENCE_OPTIONS: List<Int> = listOf(0, 14, 30, 60, 90)
        const val VAULT_BACKUP_SNOOZE_MS: Long = 7L * 24L * 3600L * 1000L

        fun normalizeVaultBackupDays(days: Int): Int =
            if (days in VAULT_BACKUP_CADENCE_OPTIONS) days else 30
        fun encode(s: AppSettings): String = org.json.JSONObject().apply {
            put("scanAudio", s.scanAudio)
            put("scanImages", s.scanImages)
            put("scanVideos", s.scanVideos)
            put("scanDocuments", s.scanDocuments)
            put("scanArchivesApks", s.scanArchivesApks)
            put("minFileSizeKb", s.minFileSizeKb)
            put("minAudioDurationSec", s.minAudioDurationSec)
            put("excludedFolders", org.json.JSONArray(s.excludedFolders.toList()))
            put("skipHiddenFolders", s.skipHiddenFolders)
            put("detectExactContent", s.detectExactContent)
            put("detectSimilarImages", s.detectSimilarImages)
            put("imageSimilarity", s.imageSimilarity)
            put("detectNameVariations", s.detectNameVariations)
            put("detectAudioTags", s.detectAudioTags)
            put("lowPowerMode", s.lowPowerMode)
            put("autoScanWeekly", s.autoScanWeekly)
            put("autoCleanWeekly", s.autoCleanWeekly)
            put("autoCleanTempLogs", s.autoCleanTempLogs)
            put("autoCleanThumbnails", s.autoCleanThumbnails)
            put("autoCleanEmptyItems", s.autoCleanEmptyItems)
            put("autoCleanOldApks", s.autoCleanOldApks)
            put("weeklyDigestEnabled", s.weeklyDigestEnabled)
            put("autoCleanOldApksDays", s.autoCleanOldApksDays)
            put("autoCleanQuickFoldersDays", s.autoCleanQuickFoldersDays)
            put("lastAutoCleanAtMs", s.lastAutoCleanAtMs)
            put("lastAutoCleanBytes", s.lastAutoCleanBytes)
            put("autoCleanRequireRuleApproval", s.autoCleanRequireRuleApproval)
            put("vaultBackupReminderDays", normalizeVaultBackupDays(s.vaultBackupReminderDays))

            put("storageSavingsGoalBytes", s.storageSavingsGoalBytes)
            put("weeklyGoalProgressBytes", s.weeklyGoalProgressBytes)
            put("weeklyGoalWeekIndex", s.weeklyGoalWeekIndex)
            put("cleanupStreakWeeks", s.cleanupStreakWeeks)
            put("bestStreakWeeks", s.bestStreakWeeks)
            put("lastDigestWeekIndex", s.lastDigestWeekIndex)

            put("trashRetentionDays", s.trashRetentionDays)
            put("confirmBatchDeletes", s.confirmBatchDeletes)
            put("autoRecommendBitrateToleranceKbps", s.autoRecommendBitrateToleranceKbps)
            put("largeFileThresholdMb", s.largeFileThresholdMb)
            put("priorityFolders", org.json.JSONArray(s.priorityFolders.toList()))
            put("protectedFolders", org.json.JSONArray(s.protectedFolders.toList()))
            put("duplicateRulePreset", s.duplicateRulePreset.name)
            put("blurThreshold", s.blurThreshold)
            put("darkBrightnessThreshold", s.darkBrightnessThreshold)
            put("oldDownloadsDays", s.oldDownloadsDays)
            put("screenshotsDays", s.screenshotsDays)
            put("cleanupReminder", s.cleanupReminder)
            put("lastReminderMs", s.lastReminderMs)

            put("themeMode", s.themeMode.name)
            put("lightSurfaceStyle", s.lightSurfaceStyle.name)
            put("accentPalette", s.accentPalette.name)
            put("amoledBlack", s.amoledBlack)
            put("dynamicColor", s.dynamicColor)
            put("autoDarkOnBatterySaver", s.autoDarkOnBatterySaver)
            put("nightStartHour", s.nightStartHour)
            put("nightEndHour", s.nightEndHour)
            put("fontScalePreset", s.fontScalePreset.name)
            put("highContrastMode", s.highContrastMode)
            put("haptics", s.haptics)
            put("reduceMotion", s.reduceMotion)
            put("onboardingDone", s.onboardingDone)
            put("dismissedTips", org.json.JSONArray(s.dismissedTips.toList()))
            put("unlockedMilestones", org.json.JSONArray(s.unlockedMilestones.toList()))
            put("homeToolOrder", org.json.JSONArray(normalizeToolOrder(s.homeToolOrder)))
            put("hiddenHomeTools", org.json.JSONArray(s.hiddenHomeTools.toList()))
            put("lowSpaceAlertThresholdPercent", s.lowSpaceAlertThresholdPercent)
            put("deltaSyncEnabled", s.deltaSyncEnabled)
            put("safetyTourCompleted", s.safetyTourCompleted)
            put("bloatAnomalyAlertsEnabled", s.bloatAnomalyAlertsEnabled)
            put("bloatSpikeThresholdMb", s.bloatSpikeThresholdMb)
            put("videoSimilarityEnabled", s.videoSimilarityEnabled)
            put("cloudAiEnabled", s.cloudAiEnabled)
            put("cloudAiConsentGrantedAtMs", s.cloudAiConsentGrantedAtMs)
            if (s.lastScanAccessMode != null) put("lastScanAccessMode", s.lastScanAccessMode)
            put("dismissedUpgradePromptScanAtMs", s.dismissedUpgradePromptScanAtMs)
            put("glassSurfacePreset", s.glassSurfacePreset.name)
            put("cornerStylePreset", s.cornerStylePreset.name)
            put("listDensityPreset", s.listDensityPreset.name)
            if (s.customAccentHex != null) put("customAccentHex", s.customAccentHex)
            put("startTabRoute", CustomizationDefaults.normalizeStartTabRoute(s.startTabRoute))
            put("homeCardOrder", org.json.JSONArray(CustomizationDefaults.normalizeHomeCardOrder(s.homeCardOrder)))
            put("hiddenHomeCards", org.json.JSONArray(s.hiddenHomeCards.toList()))
            put("quietHoursEnabled", s.quietHoursEnabled)
            put("quietStartHour", s.quietStartHour.coerceIn(0, 23))
            put("quietEndHour", s.quietEndHour.coerceIn(0, 23))
            put("alertLowSpaceEnabled", s.alertLowSpaceEnabled)
            put("alertBloatSpikeEnabled", s.alertBloatSpikeEnabled)
            put("alertVaultBackupEnabled", s.alertVaultBackupEnabled)
            put("vaultAutoLockSeconds", CustomizationDefaults.normalizeVaultAutoLockSeconds(s.vaultAutoLockSeconds))
            put("useBinaryByteUnits", s.useBinaryByteUnits)
            put("hapticStrength", s.hapticStrength.name)
            put("pinnedFolders", org.json.JSONArray(PinnedFolder.encodeList(s.pinnedFolders)))
            put("scanPresets", org.json.JSONArray(ScanPreset.encodeList(s.scanPresets)))
            put("screenSortMemory", org.json.JSONObject(ScreenSortMemory.encode(s.screenSortMemory)))
            put("compressionPresets", org.json.JSONArray(CompressionPreset.encodeList(s.compressionPresets)))
            put("favoriteToolIds", org.json.JSONArray(s.favoriteToolIds.toList()))
            put("smartCleanRequiresCharging", s.smartCleanRequiresCharging)
            put("vaultGridView", s.vaultGridView)
            put("recentSpotlightQueries", org.json.JSONArray(s.recentSpotlightQueries.take(6)))
            put("fontStylePreset", s.fontStylePreset.name)
            put("ambientBackgroundStyle", s.ambientBackgroundStyle.name)
            put("glassTintLevel", s.glassTintLevel.name)
            put("cardBorderStyle", s.cardBorderStyle.name)
            put("navBarStyle", s.navBarStyle.name)
            put("navLabelMode", s.navLabelMode.name)
            put("navTabOrder", org.json.JSONArray(StudioCustomizationDefaults.normalizeNavTabOrder(s.navTabOrder)))
            put("homeHeroStyle", s.homeHeroStyle.name)
            put("customGreetingName", s.customGreetingName.trim().take(StudioCustomizationDefaults.MAX_GREETING_NAME_LEN))
            put("homeQuickActions", org.json.JSONArray(StudioCustomizationDefaults.normalizeQuickActions(s.homeQuickActions).map { it.name }))
            put("swipeDirectionMapping", s.swipeDirectionMapping.name)
            put("swipeUpVaultEnabled", s.swipeUpVaultEnabled)
            put("uiSoundStyle", s.uiSoundStyle.name)
            put("heroDoubleTapAction", s.heroDoubleTapAction.name)
            put("thumbnailSizePreset", s.thumbnailSizePreset.name)
            put("reportCardTemplate", s.reportCardTemplate.name)
            put("reportCardDisplayName", s.reportCardDisplayName.trim().take(StudioCustomizationDefaults.MAX_REPORT_NAME_LEN))
            put("reportCardShowStreaks", s.reportCardShowStreaks)
            put("reportCardShowTopTools", s.reportCardShowTopTools)
            put("widgetThemePreset", s.widgetThemePreset.name)
            put("savedThemeProfiles", org.json.JSONArray(SavedThemeProfile.encodeList(s.savedThemeProfiles)))
            if (!s.lightThemeOverride.isEmpty) put("lightThemeOverride", s.lightThemeOverride.toJson())
            if (!s.darkThemeOverride.isEmpty) put("darkThemeOverride", s.darkThemeOverride.toJson())
            if (!s.semanticStatusColors.isEmpty) put("semanticStatusColors", s.semanticStatusColors.toJson())
            put("glassOpacityScale", s.glassOpacityScale.toDouble())
            put("glassBlurScale", s.glassBlurScale.toDouble())
            put("cornerRadiusOverrideDp", s.cornerRadiusOverrideDp.toDouble())
            put("spacingScaleOverride", s.spacingScaleOverride.toDouble())
            put("elevationScale", s.elevationScale.toDouble())
            put("animationSpeedScale", s.animationSpeedScale.toDouble())
            put("pinnedNavTabs", org.json.JSONArray(HyperCustomizationDefaults.normalizePinnedTabs(s.pinnedNavTabs)))
            put("navIconStyle", s.navIconStyle.name)
            put("fabPosition", s.fabPosition.name)
            put("showHomeGreeting", s.showHomeGreeting)
            put("showHomeDate", s.showHomeDate)
            put("showHomeStorageBar", s.showHomeStorageBar)
            put("showHomeStreakChip", s.showHomeStreakChip)
            put("showHomeTipsBanner", s.showHomeTipsBanner)
            put("showHomeLowSpaceAlert", s.showHomeLowSpaceAlert)
            put("toolsLayoutMode", s.toolsLayoutMode.name)
            put("toolsShowCategories", s.toolsShowCategories)
            put("toolsCustomOrder", org.json.JSONArray(s.toolsCustomOrder))
            put("hiddenToolsHubIds", org.json.JSONArray(s.hiddenToolsHubIds.toList()))
            put("cleanDefaultViewMode", s.cleanDefaultViewMode.name)
            put("cleanShowPath", s.cleanShowPath)
            put("cleanShowDimensions", s.cleanShowDimensions)
            put("cleanShowDate", s.cleanShowDate)
            put("cleanShowBitrate", s.cleanShowBitrate)
            put("cleanBadgeStyle", s.cleanBadgeStyle.name)
            put("storageChartStyle", s.storageChartStyle.name)
            put("explorerGridColumns", s.explorerGridColumns)
            put("explorerShowExtensions", s.explorerShowExtensions)
            put("explorerShowHidden", s.explorerShowHidden)
            put("explorerShowFolderSizes", s.explorerShowFolderSizes)
            put("dateFormatPreset", s.dateFormatPreset.name)
            put("byteDecimals", s.byteDecimals)
            put("confirmExitOnBack", s.confirmExitOnBack)
            put("pullToRefreshEnabled", s.pullToRefreshEnabled)
        }.toString()

        fun decode(s: String?): AppSettings {
            val d = AppSettings()
            if (s == null) return d
            return runCatching {
                val o = org.json.JSONObject(s)
                fun set(name: String, default: Set<String>) = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: default
                d.copy(
                    scanAudio = o.optBoolean("scanAudio", d.scanAudio),
                    scanImages = o.optBoolean("scanImages", d.scanImages),
                    scanVideos = o.optBoolean("scanVideos", d.scanVideos),
                    scanDocuments = o.optBoolean("scanDocuments", d.scanDocuments),
                    scanArchivesApks = o.optBoolean("scanArchivesApks", d.scanArchivesApks),
                    minFileSizeKb = o.optInt("minFileSizeKb", d.minFileSizeKb),
                    minAudioDurationSec = o.optInt("minAudioDurationSec", d.minAudioDurationSec),
                    excludedFolders = set("excludedFolders", d.excludedFolders),
                    skipHiddenFolders = o.optBoolean("skipHiddenFolders", d.skipHiddenFolders),
                    detectExactContent = o.optBoolean("detectExactContent", d.detectExactContent),
                    detectSimilarImages = o.optBoolean("detectSimilarImages", d.detectSimilarImages),
                    imageSimilarity = o.optInt("imageSimilarity", d.imageSimilarity),
                    detectNameVariations = o.optBoolean("detectNameVariations", d.detectNameVariations),
                    detectAudioTags = o.optBoolean("detectAudioTags", d.detectAudioTags),
                    lowPowerMode = o.optBoolean("lowPowerMode", d.lowPowerMode),
                    autoScanWeekly = o.optBoolean("autoScanWeekly", d.autoScanWeekly),
                    autoCleanWeekly = o.optBoolean("autoCleanWeekly", d.autoCleanWeekly),
                    autoCleanTempLogs = o.optBoolean("autoCleanTempLogs", d.autoCleanTempLogs),
                    autoCleanThumbnails = o.optBoolean("autoCleanThumbnails", d.autoCleanThumbnails),
                    autoCleanEmptyItems = o.optBoolean("autoCleanEmptyItems", d.autoCleanEmptyItems),
                    autoCleanOldApks = o.optBoolean("autoCleanOldApks", d.autoCleanOldApks),
                    weeklyDigestEnabled = o.optBoolean("weeklyDigestEnabled", d.weeklyDigestEnabled),
                    autoCleanOldApksDays = o.optInt("autoCleanOldApksDays", d.autoCleanOldApksDays),
                    autoCleanQuickFoldersDays = o.optInt("autoCleanQuickFoldersDays", d.autoCleanQuickFoldersDays),
                    lastAutoCleanAtMs = o.optLong("lastAutoCleanAtMs", d.lastAutoCleanAtMs),
                    lastAutoCleanBytes = o.optLong("lastAutoCleanBytes", d.lastAutoCleanBytes),
                    autoCleanRequireRuleApproval = o.optBoolean("autoCleanRequireRuleApproval", d.autoCleanRequireRuleApproval),
                    vaultBackupReminderDays = normalizeVaultBackupDays(o.optInt("vaultBackupReminderDays", d.vaultBackupReminderDays)),

                    storageSavingsGoalBytes = o.optLong("storageSavingsGoalBytes", d.storageSavingsGoalBytes),
                    weeklyGoalProgressBytes = o.optLong("weeklyGoalProgressBytes", d.weeklyGoalProgressBytes),
                    weeklyGoalWeekIndex = o.optLong("weeklyGoalWeekIndex", d.weeklyGoalWeekIndex),
                    cleanupStreakWeeks = o.optInt("cleanupStreakWeeks", d.cleanupStreakWeeks),
                    bestStreakWeeks = o.optInt("bestStreakWeeks", d.bestStreakWeeks),
                    lastDigestWeekIndex = o.optLong("lastDigestWeekIndex", d.lastDigestWeekIndex),

                    trashRetentionDays = o.optInt("trashRetentionDays", d.trashRetentionDays),
                    confirmBatchDeletes = o.optBoolean("confirmBatchDeletes", d.confirmBatchDeletes),
                    autoRecommendBitrateToleranceKbps = o.optInt("autoRecommendBitrateToleranceKbps", d.autoRecommendBitrateToleranceKbps),
                    largeFileThresholdMb = o.optInt("largeFileThresholdMb", d.largeFileThresholdMb),
                    priorityFolders = set("priorityFolders", d.priorityFolders),
                    protectedFolders = set("protectedFolders", d.protectedFolders),
                    duplicateRulePreset = runCatching {
                        DuplicateRulePreset.valueOf(o.optString("duplicateRulePreset", d.duplicateRulePreset.name))
                    }.getOrDefault(d.duplicateRulePreset),
                    blurThreshold = o.optInt("blurThreshold", d.blurThreshold),
                    darkBrightnessThreshold = o.optInt("darkBrightnessThreshold", d.darkBrightnessThreshold),
                    oldDownloadsDays = o.optInt("oldDownloadsDays", d.oldDownloadsDays),
                    screenshotsDays = o.optInt("screenshotsDays", d.screenshotsDays),
                    cleanupReminder = o.optBoolean("cleanupReminder", d.cleanupReminder),
                    lastReminderMs = o.optLong("lastReminderMs", d.lastReminderMs),

                    themeMode = runCatching { ThemeMode.valueOf(o.optString("themeMode", d.themeMode.name)) }.getOrDefault(d.themeMode),
                    lightSurfaceStyle = runCatching { LightSurfaceStyle.valueOf(o.optString("lightSurfaceStyle", d.lightSurfaceStyle.name)) }.getOrDefault(d.lightSurfaceStyle),
                    accentPalette = runCatching { AccentPalette.valueOf(o.optString("accentPalette", d.accentPalette.name)) }.getOrDefault(d.accentPalette),
                    amoledBlack = o.optBoolean("amoledBlack", d.amoledBlack),
                    dynamicColor = o.optBoolean("dynamicColor", d.dynamicColor),
                    autoDarkOnBatterySaver = o.optBoolean("autoDarkOnBatterySaver", d.autoDarkOnBatterySaver),
                    nightStartHour = o.optInt("nightStartHour", d.nightStartHour),
                    nightEndHour = o.optInt("nightEndHour", d.nightEndHour),
                    fontScalePreset = runCatching { FontScalePreset.valueOf(o.optString("fontScalePreset", d.fontScalePreset.name)) }.getOrDefault(d.fontScalePreset),
                    highContrastMode = o.optBoolean("highContrastMode", d.highContrastMode),
                    haptics = o.optBoolean("haptics", d.haptics),
                    reduceMotion = o.optBoolean("reduceMotion", d.reduceMotion),
                    onboardingDone = o.optBoolean("onboardingDone", d.onboardingDone),
                    dismissedTips = set("dismissedTips", d.dismissedTips),
                    unlockedMilestones = set("unlockedMilestones", d.unlockedMilestones),
                    homeToolOrder = normalizeToolOrder(
                        o.optJSONArray("homeToolOrder")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                    ),
                    hiddenHomeTools = set("hiddenHomeTools", d.hiddenHomeTools),
                    lowSpaceAlertThresholdPercent = o.optInt("lowSpaceAlertThresholdPercent", d.lowSpaceAlertThresholdPercent).coerceIn(3, 35),
                    deltaSyncEnabled = o.optBoolean("deltaSyncEnabled", d.deltaSyncEnabled),
                    safetyTourCompleted = o.optBoolean("safetyTourCompleted", d.safetyTourCompleted),
                    bloatAnomalyAlertsEnabled = o.optBoolean("bloatAnomalyAlertsEnabled", d.bloatAnomalyAlertsEnabled),
                    bloatSpikeThresholdMb = o.optInt("bloatSpikeThresholdMb", d.bloatSpikeThresholdMb).coerceIn(100, 5000),
                    videoSimilarityEnabled = o.optBoolean("videoSimilarityEnabled", d.videoSimilarityEnabled),
                    cloudAiEnabled = o.optBoolean("cloudAiEnabled", d.cloudAiEnabled),
                    cloudAiConsentGrantedAtMs = o.optLong("cloudAiConsentGrantedAtMs", d.cloudAiConsentGrantedAtMs),
                    lastScanAccessMode = if (o.has("lastScanAccessMode") && !o.isNull("lastScanAccessMode")) {
                        o.optString("lastScanAccessMode").takeIf { it.isNotBlank() }
                    } else d.lastScanAccessMode,
                    dismissedUpgradePromptScanAtMs = o.optLong("dismissedUpgradePromptScanAtMs", d.dismissedUpgradePromptScanAtMs),
                    glassSurfacePreset = runCatching {
                        GlassSurfacePreset.valueOf(o.optString("glassSurfacePreset", d.glassSurfacePreset.name))
                    }.getOrDefault(d.glassSurfacePreset),
                    cornerStylePreset = runCatching {
                        CornerStylePreset.valueOf(o.optString("cornerStylePreset", d.cornerStylePreset.name))
                    }.getOrDefault(d.cornerStylePreset),
                    listDensityPreset = runCatching {
                        ListDensityPreset.valueOf(o.optString("listDensityPreset", d.listDensityPreset.name))
                    }.getOrDefault(d.listDensityPreset),
                    customAccentHex = if (o.has("customAccentHex") && !o.isNull("customAccentHex")) {
                        o.optLong("customAccentHex")
                    } else d.customAccentHex,
                    startTabRoute = CustomizationDefaults.normalizeStartTabRoute(o.optString("startTabRoute", d.startTabRoute)),
                    homeCardOrder = CustomizationDefaults.normalizeHomeCardOrder(
                        o.optJSONArray("homeCardOrder")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                    ),
                    hiddenHomeCards = set("hiddenHomeCards", d.hiddenHomeCards)
                        .filter { it in CustomizationDefaults.DEFAULT_HOME_CARD_ORDER }.toSet(),
                    quietHoursEnabled = o.optBoolean("quietHoursEnabled", d.quietHoursEnabled),
                    quietStartHour = o.optInt("quietStartHour", d.quietStartHour).coerceIn(0, 23),
                    quietEndHour = o.optInt("quietEndHour", d.quietEndHour).coerceIn(0, 23),
                    alertLowSpaceEnabled = o.optBoolean("alertLowSpaceEnabled", d.alertLowSpaceEnabled),
                    alertBloatSpikeEnabled = o.optBoolean("alertBloatSpikeEnabled", d.alertBloatSpikeEnabled),
                    alertVaultBackupEnabled = o.optBoolean("alertVaultBackupEnabled", d.alertVaultBackupEnabled),
                    vaultAutoLockSeconds = CustomizationDefaults.normalizeVaultAutoLockSeconds(
                        o.optInt("vaultAutoLockSeconds", d.vaultAutoLockSeconds)
                    ),
                    useBinaryByteUnits = o.optBoolean("useBinaryByteUnits", d.useBinaryByteUnits),
                    hapticStrength = runCatching {
                        HapticStrength.valueOf(o.optString("hapticStrength", d.hapticStrength.name))
                    }.getOrDefault(d.hapticStrength),
                    pinnedFolders = o.optJSONArray("pinnedFolders")?.toString()?.let(PinnedFolder::decodeList) ?: d.pinnedFolders,
                    scanPresets = o.optJSONArray("scanPresets")?.toString()?.let(ScanPreset::decodeList) ?: d.scanPresets,
                    screenSortMemory = o.optJSONObject("screenSortMemory")?.toString()?.let(ScreenSortMemory::decode) ?: d.screenSortMemory,
                    compressionPresets = o.optJSONArray("compressionPresets")?.toString()?.let(CompressionPreset::decodeList) ?: d.compressionPresets,
                    favoriteToolIds = set("favoriteToolIds", d.favoriteToolIds),
                    smartCleanRequiresCharging = o.optBoolean("smartCleanRequiresCharging", d.smartCleanRequiresCharging),
                    vaultGridView = o.optBoolean("vaultGridView", d.vaultGridView),
                    recentSpotlightQueries = o.optJSONArray("recentSpotlightQueries")?.let { a ->
                        (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf(String::isNotBlank) }.take(6)
                    } ?: d.recentSpotlightQueries,
                    fontStylePreset = runCatching { FontStylePreset.valueOf(o.optString("fontStylePreset", d.fontStylePreset.name)) }.getOrDefault(d.fontStylePreset),
                    ambientBackgroundStyle = runCatching { AmbientBackgroundStyle.valueOf(o.optString("ambientBackgroundStyle", d.ambientBackgroundStyle.name)) }.getOrDefault(d.ambientBackgroundStyle),
                    glassTintLevel = runCatching { GlassTintLevel.valueOf(o.optString("glassTintLevel", d.glassTintLevel.name)) }.getOrDefault(d.glassTintLevel),
                    cardBorderStyle = runCatching { CardBorderStyle.valueOf(o.optString("cardBorderStyle", d.cardBorderStyle.name)) }.getOrDefault(d.cardBorderStyle),
                    navBarStyle = runCatching { NavBarStyle.valueOf(o.optString("navBarStyle", d.navBarStyle.name)) }.getOrDefault(d.navBarStyle),
                    navLabelMode = runCatching { NavLabelMode.valueOf(o.optString("navLabelMode", d.navLabelMode.name)) }.getOrDefault(d.navLabelMode),
                    navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(
                        o.optJSONArray("navTabOrder")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                    ),
                    homeHeroStyle = runCatching { HomeHeroStyle.valueOf(o.optString("homeHeroStyle", d.homeHeroStyle.name)) }.getOrDefault(d.homeHeroStyle),
                    customGreetingName = o.optString("customGreetingName", d.customGreetingName).trim().take(StudioCustomizationDefaults.MAX_GREETING_NAME_LEN),
                    homeQuickActions = StudioCustomizationDefaults.normalizeQuickActions(
                        o.optJSONArray("homeQuickActions")?.let { a ->
                            (0 until a.length()).mapNotNull { i ->
                                runCatching { HomeQuickActionId.valueOf(a.optString(i)) }.getOrNull()
                            }
                        }.orEmpty()
                    ),
                    swipeDirectionMapping = runCatching { SwipeDirectionMapping.valueOf(o.optString("swipeDirectionMapping", d.swipeDirectionMapping.name)) }.getOrDefault(d.swipeDirectionMapping),
                    swipeUpVaultEnabled = o.optBoolean("swipeUpVaultEnabled", d.swipeUpVaultEnabled),
                    uiSoundStyle = runCatching { UiSoundStyle.valueOf(o.optString("uiSoundStyle", d.uiSoundStyle.name)) }.getOrDefault(d.uiSoundStyle),
                    heroDoubleTapAction = runCatching { HeroDoubleTapAction.valueOf(o.optString("heroDoubleTapAction", d.heroDoubleTapAction.name)) }.getOrDefault(d.heroDoubleTapAction),
                    thumbnailSizePreset = runCatching { ThumbnailSizePreset.valueOf(o.optString("thumbnailSizePreset", d.thumbnailSizePreset.name)) }.getOrDefault(d.thumbnailSizePreset),
                    reportCardTemplate = runCatching { ReportCardTemplate.valueOf(o.optString("reportCardTemplate", d.reportCardTemplate.name)) }.getOrDefault(d.reportCardTemplate),
                    reportCardDisplayName = o.optString("reportCardDisplayName", d.reportCardDisplayName).trim().take(StudioCustomizationDefaults.MAX_REPORT_NAME_LEN),
                    reportCardShowStreaks = o.optBoolean("reportCardShowStreaks", d.reportCardShowStreaks),
                    reportCardShowTopTools = o.optBoolean("reportCardShowTopTools", d.reportCardShowTopTools),
                    widgetThemePreset = runCatching { WidgetThemePreset.valueOf(o.optString("widgetThemePreset", d.widgetThemePreset.name)) }.getOrDefault(d.widgetThemePreset),
                    savedThemeProfiles = o.optJSONArray("savedThemeProfiles")?.toString()?.let(SavedThemeProfile::decodeList) ?: d.savedThemeProfiles,
                    lightThemeOverride = ColorThemeOverride.fromJson(o.optJSONObject("lightThemeOverride")),
                    darkThemeOverride = ColorThemeOverride.fromJson(o.optJSONObject("darkThemeOverride")),
                    semanticStatusColors = SemanticStatusColors.fromJson(o.optJSONObject("semanticStatusColors")),
                    glassOpacityScale = HyperCustomizationDefaults.clampOpacity(o.optDouble("glassOpacityScale", d.glassOpacityScale.toDouble()).toFloat()),
                    glassBlurScale = HyperCustomizationDefaults.clampBlur(o.optDouble("glassBlurScale", d.glassBlurScale.toDouble()).toFloat()),
                    cornerRadiusOverrideDp = HyperCustomizationDefaults.clampCornerDp(o.optDouble("cornerRadiusOverrideDp", d.cornerRadiusOverrideDp.toDouble()).toFloat()),
                    spacingScaleOverride = HyperCustomizationDefaults.clampSpacing(o.optDouble("spacingScaleOverride", d.spacingScaleOverride.toDouble()).toFloat()),
                    elevationScale = HyperCustomizationDefaults.clampElevation(o.optDouble("elevationScale", d.elevationScale.toDouble()).toFloat()),
                    animationSpeedScale = HyperCustomizationDefaults.clampAnimationSpeed(o.optDouble("animationSpeedScale", d.animationSpeedScale.toDouble()).toFloat()),
                    pinnedNavTabs = HyperCustomizationDefaults.normalizePinnedTabs(
                        o.optJSONArray("pinnedNavTabs")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                            .ifEmpty { d.pinnedNavTabs }
                    ),
                    navIconStyle = runCatching { NavIconStyle.valueOf(o.optString("navIconStyle", d.navIconStyle.name)) }.getOrDefault(d.navIconStyle),
                    fabPosition = runCatching { FabPosition.valueOf(o.optString("fabPosition", d.fabPosition.name)) }.getOrDefault(d.fabPosition),
                    showHomeGreeting = o.optBoolean("showHomeGreeting", d.showHomeGreeting),
                    showHomeDate = o.optBoolean("showHomeDate", d.showHomeDate),
                    showHomeStorageBar = o.optBoolean("showHomeStorageBar", d.showHomeStorageBar),
                    showHomeStreakChip = o.optBoolean("showHomeStreakChip", d.showHomeStreakChip),
                    showHomeTipsBanner = o.optBoolean("showHomeTipsBanner", d.showHomeTipsBanner),
                    showHomeLowSpaceAlert = o.optBoolean("showHomeLowSpaceAlert", d.showHomeLowSpaceAlert),
                    toolsLayoutMode = runCatching { ToolsLayoutMode.valueOf(o.optString("toolsLayoutMode", d.toolsLayoutMode.name)) }.getOrDefault(d.toolsLayoutMode),
                    toolsShowCategories = o.optBoolean("toolsShowCategories", d.toolsShowCategories),
                    toolsCustomOrder = o.optJSONArray("toolsCustomOrder")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf(String::isNotBlank) }.distinct() } ?: d.toolsCustomOrder,
                    hiddenToolsHubIds = set("hiddenToolsHubIds", d.hiddenToolsHubIds),
                    cleanDefaultViewMode = runCatching { CleanViewMode.valueOf(o.optString("cleanDefaultViewMode", d.cleanDefaultViewMode.name)) }.getOrDefault(d.cleanDefaultViewMode),
                    cleanShowPath = o.optBoolean("cleanShowPath", d.cleanShowPath),
                    cleanShowDimensions = o.optBoolean("cleanShowDimensions", d.cleanShowDimensions),
                    cleanShowDate = o.optBoolean("cleanShowDate", d.cleanShowDate),
                    cleanShowBitrate = o.optBoolean("cleanShowBitrate", d.cleanShowBitrate),
                    cleanBadgeStyle = runCatching { CleanBadgeStyle.valueOf(o.optString("cleanBadgeStyle", d.cleanBadgeStyle.name)) }.getOrDefault(d.cleanBadgeStyle),
                    storageChartStyle = runCatching { StorageChartStyle.valueOf(o.optString("storageChartStyle", d.storageChartStyle.name)) }.getOrDefault(d.storageChartStyle),
                    explorerGridColumns = HyperCustomizationDefaults.clampExplorerColumns(o.optInt("explorerGridColumns", d.explorerGridColumns)),
                    explorerShowExtensions = o.optBoolean("explorerShowExtensions", d.explorerShowExtensions),
                    explorerShowHidden = o.optBoolean("explorerShowHidden", d.explorerShowHidden),
                    explorerShowFolderSizes = o.optBoolean("explorerShowFolderSizes", d.explorerShowFolderSizes),
                    dateFormatPreset = runCatching { DateFormatPreset.valueOf(o.optString("dateFormatPreset", d.dateFormatPreset.name)) }.getOrDefault(d.dateFormatPreset),
                    byteDecimals = HyperCustomizationDefaults.clampByteDecimals(o.optInt("byteDecimals", d.byteDecimals)),
                    confirmExitOnBack = o.optBoolean("confirmExitOnBack", d.confirmExitOnBack),
                    pullToRefreshEnabled = o.optBoolean("pullToRefreshEnabled", d.pullToRefreshEnabled)
                )
            }.getOrDefault(d)
        }

        fun encodeStringList(items: List<String>): String = org.json.JSONArray().apply {
            items.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6).forEach { put(it) }
        }.toString()

        fun decodeStringList(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf(String::isNotEmpty) }.distinct().take(6)
            }.getOrDefault(emptyList())
        }

        fun encodeUnboundedStringList(items: List<String>): String = org.json.JSONArray().apply {
            items.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(32).forEach { put(it) }
        }.toString()

        fun decodeUnboundedStringList(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf(String::isNotEmpty) }.distinct().take(32)
            }.getOrDefault(emptyList())
        }

        fun normalizeToolOrder(raw: List<String>): List<String> {
            val valid = raw.filter { it in DEFAULT_HOME_TOOL_ORDER }.distinct()
            val missing = DEFAULT_HOME_TOOL_ORDER.filter { it !in valid }
            return valid + missing
        }
    }
}
