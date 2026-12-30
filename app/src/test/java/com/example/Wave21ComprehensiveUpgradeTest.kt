package com.example

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.core.DynamicShortcutsManager
import com.example.data.db.CleanupHistoryEntity
import com.example.data.repository.HomeStats
import com.example.data.settings.AppSettings
import com.example.data.storage.StorageNode
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.SmartPlan
import com.example.ui.history.CleanupHistoryAnalytics
import com.example.ui.history.CleanupImpactTimelineCard
import com.example.ui.history.HistoryToolFilter
import com.example.ui.home.SmartCleanPlanSheet
import com.example.ui.storage.ExplorerQuickFilter
import com.example.ui.storage.explorerNodeMatchesQuickFilter
import com.example.ui.theme.SafaiTheme
import com.example.widget.renderHealthGaugeBitmap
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
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave21ComprehensiveUpgradeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun storageExplorerQuickFilters_matchExpectedNodes() {
        val bigVideo = StorageNode("/x/movie.mp4", "movie.mp4", 150_000_000L, 1, false, 0L, 0.7f)
        val medPhoto = StorageNode("/x/shot.jpg", "shot.jpg", 12_000_000L, 1, false, 0L, 0.1f)
        val apk = StorageNode("/x/app.apk", "app.apk", 25_000_000L, 1, false, 0L, 0.1f)
        val folder = StorageNode("/x/DCIM", "DCIM", 200_000_000L, 50, true, 0L, 0.9f)

        assertTrue(explorerNodeMatchesQuickFilter(bigVideo, ExplorerQuickFilter.OVER_100_MB))
        assertFalse(explorerNodeMatchesQuickFilter(medPhoto, ExplorerQuickFilter.OVER_100_MB))
        assertTrue(explorerNodeMatchesQuickFilter(medPhoto, ExplorerQuickFilter.OVER_10_MB))
        assertTrue(explorerNodeMatchesQuickFilter(bigVideo, ExplorerQuickFilter.VIDEOS))
        assertFalse(explorerNodeMatchesQuickFilter(folder, ExplorerQuickFilter.VIDEOS))
        assertTrue(explorerNodeMatchesQuickFilter(medPhoto, ExplorerQuickFilter.PHOTOS))
        assertTrue(explorerNodeMatchesQuickFilter(apk, ExplorerQuickFilter.APKS))
        assertFalse(explorerNodeMatchesQuickFilter(apk, ExplorerQuickFilter.PHOTOS))
    }

    @Test
    fun cleanupHistoryAnalytics_biggestCumulativeAndWeekFilter() {
        val now = 1_750_000_000_000L
        val weekMs = 7L * 86_400_000L
        val entries = listOf(
            CleanupHistoryEntity(id = 1, timestampMs = now - 1_000L, toolSource = "SMART_CLEAN", summaryTitle = "Today Clean", itemCount = 5, bytesFreed = 400_000_000L),
            CleanupHistoryEntity(id = 2, timestampMs = now - (2 * weekMs), toolSource = "DUPLICATES", summaryTitle = "Big Dup Sweep", itemCount = 12, bytesFreed = 1_200_000_000L),
            CleanupHistoryEntity(id = 3, timestampMs = now - (2 * weekMs), toolSource = "JUNK_CLEANER", summaryTitle = "Rolled Back", itemCount = 3, bytesFreed = 5_000_000_000L, rolledBack = true)
        )

        val biggest = CleanupHistoryAnalytics.biggestSession(entries)
        assertNotNull(biggest)
        assertEquals(2L, biggest?.id)

        val buckets = CleanupHistoryAnalytics.buildWeeklyTimeline(entries, weeksCount = 6, nowMs = now)
        val cumulative = CleanupHistoryAnalytics.buildCumulativeSeries(buckets)
        assertEquals(6, cumulative.size)
        assertEquals(1_600_000_000L, cumulative.last())

        val onlyTwoWeeksAgo = CleanupHistoryAnalytics.filterEntries(
            entries = entries,
            selectedFilter = HistoryToolFilter.ALL,
            query = "",
            weekOffsetFilter = -2,
            nowMs = now
        )
        assertEquals(2, onlyTwoWeeksAgo.size)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun cleanupImpactTimelineCard_togglesWeekFilterBar() {
        val now = System.currentTimeMillis()
        val entries = listOf(
            CleanupHistoryEntity(id = 1, timestampMs = now - 1_000L, toolSource = "SMART_CLEAN", summaryTitle = "Morning Sweep", itemCount = 4, bytesFreed = 350_000_000L)
        )
        var picked: Int? = -99

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                CleanupImpactTimelineCard(
                    entries = entries,
                    selectedWeekOffset = null,
                    onSelectWeekOffset = { picked = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("history_biggest_session_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_cumulative_sparkline").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_week_bar_0").performClick()
        assertEquals(0, picked)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun smartCleanPlanSheet_rendersMeterAndQuickSelectPresets() {
        val dup = MediaFile(
            path = "/storage/emulated/0/Download/copy.mp3",
            name = "copy.mp3",
            sizeBytes = 6_000_000L,
            modifiedMs = 1_700_000_000_000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3"
        )
        val plan = SmartPlan(
            exactDuplicateFiles = listOf(dup),
            junk = emptyList(),
            totalBytes = dup.sizeBytes
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                SmartCleanPlanSheet(
                    plan = plan,
                    hasScannedOnce = true,
                    onConfirm = {},
                    onScanNow = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("smart_plan_savings_meter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("smart_plan_quick_select_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("smart_plan_preset_clear").performClick()
        composeTestRule.onNodeWithTag("smart_plan_preset_safe").performClick()
        composeTestRule.onNodeWithTag("smart_plan_preset_all").assertIsDisplayed()
    }

    @Test
    fun dynamicShortcutsManager_buildsLiveMetricLabels() {
        val ctx = RuntimeEnvironment.getApplication()
        val stats = HomeStats(
            totalBytes = 128_000_000_000L,
            freeBytes = 40_000_000_000L,
            categoryTotals = emptyMap(),
            openGroups = 14,
            reclaimableBytes = 2_500_000_000L,
            trashCount = 7,
            trashBytes = 320_000_000L,
            lastScanAt = System.currentTimeMillis(),
            totalFreedBytes = 5_000_000_000L,
            totalMovedToTrashBytes = 320_000_000L
        )
        val labels = DynamicShortcutsManager.buildLabels(ctx, stats)
        assertEquals(4, labels.size)
        assertTrue(labels[DynamicShortcutsManager.ID_SMART_CLEAN]!!.second.contains("2.50 GB"))
        assertTrue(labels[DynamicShortcutsManager.ID_DUPLICATES]!!.first.contains("14"))
        assertTrue(labels[DynamicShortcutsManager.ID_RECYCLE_BIN]!!.first.contains("7"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun healthGaugeWidgetBitmap_rendersCrispNonEmptyArc() {
        val bmp = renderHealthGaugeBitmap(
            score = 84,
            arcColor = 0xFF2E9E5B.toInt(),
            trackColor = 0x33FFFFFF,
            textColor = 0xFF1D1B16.toInt(),
            sizePx = 180
        )
        assertEquals(180, bmp.width)
        assertEquals(180, bmp.height)
        var nonTransparent = 0
        for (y in 0 until bmp.height step 4) {
            for (x in 0 until bmp.width step 4) {
                if ((bmp.getPixel(x, y) ushr 24) > 0) nonTransparent++
            }
        }
        assertTrue("Expected rendered gauge arc & text pixels", nonTransparent > 40)
    }

    @Test
    fun wave21Strings_resolveCleanlyInEnHiAndEs() {
        val baseCtx = RuntimeEnvironment.getApplication()
        listOf("en", "hi", "es").forEach { lang ->
            val config = Configuration(baseCtx.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            val localized = baseCtx.createConfigurationContext(config)

            assertFalse(localized.getString(R.string.smart_plan_preset_safe).isBlank())
            assertFalse(localized.getString(R.string.explorer_select_all_visible).isBlank())
            assertTrue(localized.getString(R.string.history_biggest_session, "Sweep", "1.2 GB").contains("1.2 GB"))
            assertTrue(localized.getString(R.string.widget_health_gauge_cd, 88).contains("88"))
            assertTrue(localized.getString(R.string.shortcut_dyn_smart_clean_long, "3.1 GB").contains("3.1 GB"))
        }
    }
}
