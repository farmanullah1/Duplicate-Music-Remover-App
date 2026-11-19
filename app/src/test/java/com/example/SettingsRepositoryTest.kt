package com.example

import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.FontScalePreset
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.SettingsRepository
import com.example.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRepositoryTest {

    @Test
    fun testSettingsEncodeDecodeRoundTripForAllFields() {
        val original = AppSettings(
            scanAudio = false,
            scanImages = false,
            scanVideos = false,
            scanDocuments = false,
            scanArchivesApks = false,
            minFileSizeKb = 50,
            minAudioDurationSec = 30,
            excludedFolders = setOf("/storage/emulated/0/Excluded", "/storage/emulated/0/Test"),
            skipHiddenFolders = false,
            detectExactContent = false,
            detectSimilarImages = false,
            imageSimilarity = 85,
            detectNameVariations = false,
            detectAudioTags = false,
            lowPowerMode = true,
            autoScanWeekly = true,
            autoCleanWeekly = true,
            autoCleanTempLogs = false,
            autoCleanThumbnails = false,
            autoCleanEmptyItems = false,
            autoCleanOldApks = true,
            weeklyDigestEnabled = false,
            lastAutoCleanAtMs = 1712345678901L,
            lastAutoCleanBytes = 42_000_000L,

            trashRetentionDays = 14,
            confirmBatchDeletes = false,
            autoRecommendBitrateToleranceKbps = 16,
            largeFileThresholdMb = 200,
            priorityFolders = setOf("/storage/emulated/0/DCIM/Camera", "/storage/emulated/0/Music"),
            protectedFolders = setOf("/storage/emulated/0/DCIM/Camera", "/storage/emulated/0/Work"),
            duplicateRulePreset = DuplicateRulePreset.BEST_QUALITY,
            blurThreshold = 45,
            darkBrightnessThreshold = 15,
            oldDownloadsDays = 60,
            screenshotsDays = 15,
            cleanupReminder = true,
            lastReminderMs = 1700000000000L,

            themeMode = ThemeMode.SCHEDULE,
            lightSurfaceStyle = LightSurfaceStyle.WARM_PAPER,
            accentPalette = AccentPalette.MONOCHROME,
            amoledBlack = false,
            dynamicColor = true,
            autoDarkOnBatterySaver = false,
            nightStartHour = 21,
            nightEndHour = 6,
            fontScalePreset = FontScalePreset.LARGE,
            highContrastMode = true,
            haptics = false,
            reduceMotion = true,
            onboardingDone = true,
            dismissedTips = setOf("tip_home_sharpest", "tip_recycle_zip"),
            unlockedMilestones = setOf("spark_100mb", "saver_1gb")
        )

        val encodedJson = SettingsRepository.encode(original)
        val decoded = SettingsRepository.decode(encodedJson)

        assertEquals(original, decoded)
    }
}
