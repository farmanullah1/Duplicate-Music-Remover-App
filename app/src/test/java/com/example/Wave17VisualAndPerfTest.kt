package com.example

import android.app.Application
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.ContextCompat
import com.example.data.db.CategoryTotal
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.ui.components.GlassSurface
import com.example.ui.components.HealthScoreCard
import com.example.ui.components.StorageHealthRingCard
import com.example.ui.home.HomeScanHeroCard
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.SafaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave17VisualAndPerfTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleStats() = HomeStats(
        totalBytes = 128_000_000_000L,
        freeBytes = 42_000_000_000L,
        categoryTotals = mapOf(
            MediaCategory.IMAGE to CategoryTotal("IMAGE", 3200, 18_000_000_000L),
            MediaCategory.VIDEO to CategoryTotal("VIDEO", 140, 32_000_000_000L),
            MediaCategory.AUDIO to CategoryTotal("AUDIO", 850, 9_500_000_000L),
            MediaCategory.DOCUMENT to CategoryTotal("DOCUMENT", 420, 4_200_000_000L)
        ),
        openGroups = 14,
        reclaimableBytes = 6_400_000_000L,
        trashCount = 3,
        trashBytes = 180_000_000L,
        lastScanAt = 1_760_000_000_000L,
        totalFreedBytes = 24_000_000_000L
    )

    @Test
    fun newMinimalHeroDrawables_loadAndDecodeAsValidBitmaps() {
        val ctx = RuntimeEnvironment.getApplication()
        val drawables = listOf(
            R.drawable.img_clean_hero_minimal,
            R.drawable.img_tools_hero_minimal
        )
        drawables.forEach { resId ->
            assertNotNull("Drawable $resId must resolve", ContextCompat.getDrawable(ctx, resId))
            val bitmap = BitmapFactory.decodeResource(ctx.resources, resId)
            assertNotNull("Drawable $resId must decode as bitmap", bitmap)
            assertTrue("Drawable $resId width/height must be positive", bitmap.width > 0 && bitmap.height > 0)
        }
    }

    @Test
    fun homeScanHeroCard_startsCompactAndTogglesScanOptions() {
        val ctx = RuntimeEnvironment.getApplication()
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                HomeScanHeroCard(
                    context = ctx,
                    stats = sampleStats(),
                    scanState = ScanState.Idle,
                    scannedFolder = null,
                    selectedScanProfile = ScanProfile.FULL,
                    showScanMenu = false,
                    isDark = true,
                    palette = AccentPalette.INDIGO,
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

        // Starts minimal: scan profile chips collapsed behind toggle
        composeTestRule.onNodeWithTag("scan_profile_DEEP_AUDIT").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_scan_options_toggle").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scan_profile_DEEP_AUDIT").assertIsDisplayed()
    }

    @Test
    fun glassSurfaceWithAllowBlur_keepsForegroundContentDisplayed() {
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                GlassSurface(
                    level = GlassSurfaceLevel.Chrome,
                    allowBlur = true
                ) {
                    Text("Razor sharp foreground")
                }
            }
        }

        composeTestRule.onNodeWithText("Razor sharp foreground").assertIsDisplayed()
    }

    @Test
    fun storageHealthRingAndScoreCards_renderCleanlyWithHistory() {
        val stats = sampleStats()
        val history = listOf(
            ScanSessionEntity(
                id = 1L,
                startedAt = 1_750_000_000_000L,
                finishedAt = 1_750_000_010_000L,
                filesScanned = 4500,
                groupsFound = 22,
                reclaimableBytes = 9_000_000_000L,
                unreadableFiles = 0,
                healthScore = 64,
                freeBytesSnapshot = 34_000_000_000L
            ),
            ScanSessionEntity(
                id = 2L,
                startedAt = 1_755_000_000_000L,
                finishedAt = 1_755_000_012_000L,
                filesScanned = 4600,
                groupsFound = 14,
                reclaimableBytes = 6_400_000_000L,
                unreadableFiles = 0,
                healthScore = 76,
                freeBytesSnapshot = 42_000_000_000L
            )
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    StorageHealthRingCard(
                        stats = stats,
                        onExploreStorage = {},
                        onReviewDuplicates = {}
                    )
                    HealthScoreCard(
                        stats = stats,
                        history = history,
                        onNavigateRoute = {},
                        onExploreStorage = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("health_score_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("health_sparkline_canvas").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("health_delta_badge").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun wave17Strings_haveExactPlaceholderParityAcrossEnHiEs() {
        val baseCtx = RuntimeEnvironment.getApplication()
        val keyIds = listOf(
            R.string.home_scan_options_toggle,
            R.string.home_scan_options_expand_cd,
            R.string.home_scan_options_collapse_cd,
            R.string.home_scan_storage_free,
            R.string.home_scan_storage_used_pct
        )
        val placeholderRegex = Regex("%(\\d+\\$)?[sdif]")

        fun placeholdersFor(locale: Locale): Map<Int, List<String>> {
            val cfg = Configuration(baseCtx.resources.configuration).apply { setLocale(locale) }
            val locCtx = baseCtx.createConfigurationContext(cfg)
            return keyIds.associateWith { id ->
                placeholderRegex.findAll(locCtx.getString(id)).map { it.value }.sorted().toList()
            }
        }

        val en = placeholdersFor(Locale.ENGLISH)
        val hi = placeholdersFor(Locale.forLanguageTag("hi"))
        val es = placeholdersFor(Locale.forLanguageTag("es"))

        keyIds.forEach { id ->
            val name = baseCtx.resources.getResourceEntryName(id)
            assertEquals("HI placeholder mismatch for $name", en[id], hi[id])
            assertEquals("ES placeholder mismatch for $name", en[id], es[id])
        }
    }
}
