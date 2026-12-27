package com.example

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.db.CategoryTotal
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.ui.home.HomeScanHeroCard
import com.example.ui.theme.SafaiTheme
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
class Wave19VisualDetailTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeHero_rendersSegmentedStorageBarAndLiveMetricPills() {
        val ctx = RuntimeEnvironment.getApplication()
        val stats = HomeStats(
            totalBytes = 128_000_000_000L,
            freeBytes = 48_000_000_000L,
            openGroups = 12,
            reclaimableBytes = 3_200_000_000L,
            totalFreedBytes = 1_500_000_000L,
            trashCount = 4,
            trashBytes = 250_000_000L,
            lastScanAt = System.currentTimeMillis(),
            categoryTotals = mapOf(
                MediaCategory.IMAGE to CategoryTotal("IMAGE", 420, 18_000_000_000L),
                MediaCategory.VIDEO to CategoryTotal("VIDEO", 38, 28_000_000_000L),
                MediaCategory.AUDIO to CategoryTotal("AUDIO", 190, 4_200_000_000L),
                MediaCategory.DOCUMENT to CategoryTotal("DOCUMENT", 64, 1_100_000_000L)
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                HomeScanHeroCard(
                    context = ctx,
                    stats = stats,
                    scanState = ScanState.Idle,
                    scannedFolder = null,
                    selectedScanProfile = ScanProfile.FULL,
                    showScanMenu = false,
                    isDark = false,
                    palette = AccentPalette.HONEY,
                    onSetShowScanMenu = {},
                    onSelectScanProfile = {},
                    onShowFolderDialog = {},
                    onShowUnreadableDialog = {},
                    onRequestScan = {},
                    onForceFullScan = {},
                    onTriggerScanWithNotifCheck = {},
                    onCancelScan = {},
                    onNavigateToDuplicates = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("home_hero_segment_bar").assertIsDisplayed()
        composeTestRule.onNodeWithText("12 sets").assertIsDisplayed()
        composeTestRule.onNodeWithText("712 files").assertIsDisplayed()
    }

    @Test
    fun wave19Strings_resolveWithoutMissingPlaceholders() {
        val ctx = RuntimeEnvironment.getApplication()
        assertTrue(ctx.getString(R.string.home_hero_dup_sets_pill, 5).contains("5"))
        assertTrue(ctx.getString(R.string.home_hero_reclaimable_pill, "2.4 GB").contains("2.4 GB"))
        assertTrue(ctx.getString(R.string.home_hero_files_pill, 840).contains("840"))
        assertTrue(ctx.getString(R.string.clean_hub_stat_files, 320).contains("320"))
        assertTrue(ctx.getString(R.string.tools_hub_stat_tools, 9).contains("9"))
        assertTrue(ctx.getString(R.string.home_tool_bin_detail, 3, "120 MB").contains("120 MB"))
    }

    @Test
    fun allRefreshedHoneyGlassIllustrations_decodeCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val refreshed = listOf(
            R.drawable.img_onboarding_welcome,
            R.drawable.img_onboarding_privacy,
            R.drawable.img_vault_shield,
            R.drawable.img_sound_studio,
            R.drawable.img_photo_audit,
            R.drawable.img_empty_duplicates,
            R.drawable.img_empty_history,
            R.drawable.img_empty_junk,
            R.drawable.img_empty_recycle
        )
        refreshed.forEach { id ->
            val bmp = BitmapFactory.decodeResource(ctx.resources, id)
            assertNotNull("Expected honey-glass drawable $id to decode", bmp)
            assertTrue("Expected non-empty dimensions for $id", bmp.width >= 400 && bmp.height >= 400)
        }
    }
}
