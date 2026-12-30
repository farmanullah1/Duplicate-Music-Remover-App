package com.example

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.data.scan.FileStub
import com.example.data.settings.AppSettings
import com.example.data.storage.StorageIndex
import com.example.data.storage.StorageNode
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.HealthScoreCard
import com.example.ui.components.TreemapStorageHeatmap
import com.example.ui.components.WaveformDifferenceBadge
import com.example.ui.theme.SafaiTheme
import com.example.ui.tools.ToolsHubContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class Wave20PolishAndUxTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun formatCount_groupsThousandsUnderUsLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("6,297", Formatters.formatCount(6297))
            assertEquals("0", Formatters.formatCount(0))
            assertEquals("1,250,000", Formatters.formatCount(1_250_000))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun waveformDifferenceBadge_exactMatch_showsIdenticalAudioSignature() {
        val fileA = MediaFile(
            path = "/storage/emulated/0/Music/track_a.mp3",
            name = "track_a.mp3",
            sizeBytes = 5_000_000L,
            modifiedMs = 1_700_000_000_000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            durationMs = 180_000L,
            bitrateKbps = 320
        )
        val fileB = fileA.copy(
            path = "/storage/emulated/0/Downloads/copy_of_track_z.mp3",
            name = "copy_of_track_z.mp3"
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                WaveformDifferenceBadge(
                    fileA = fileA,
                    fileB = fileB,
                    isExactMatch = true
                )
            }
        }

        composeTestRule.onNodeWithText("Identical Audio Signature").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Fidelity Variance", substring = true).assertCountEquals(0)
    }

    @Test
    fun waveformDifferenceBadge_bitrateDiff_showsBitrateComparison() {
        val fileA = MediaFile(
            path = "/storage/emulated/0/Music/song_hq.mp3",
            name = "song_hq.mp3",
            sizeBytes = 8_000_000L,
            modifiedMs = 1_700_000_000_000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            durationMs = 200_000L,
            bitrateKbps = 320
        )
        val fileB = fileA.copy(
            path = "/storage/emulated/0/Music/song_lq.mp3",
            name = "song_lq.mp3",
            bitrateKbps = 128
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                WaveformDifferenceBadge(
                    fileA = fileA,
                    fileB = fileB,
                    isExactMatch = false
                )
            }
        }

        composeTestRule.onNodeWithText("Bitrate Diff (320 vs 128 kbps)").assertIsDisplayed()
    }

    @Test
    fun toolsHub_pinnedFavorite_notDuplicatedInCategorySection() {
        val ctx = RuntimeEnvironment.getApplication()
        val vaultTitle = ctx.getString(R.string.vault_title)
        val settings = AppSettings(favoriteToolIds = setOf("vault"))

        composeTestRule.setContent {
            SafaiTheme(settings = settings) {
                ToolsHubContent(
                    stats = null,
                    settings = settings,
                    vaultCount = 3,
                    activeRulesCount = 1,
                    onNavigateToPrivateVault = {},
                    onNavigateToCompressor = {},
                    onNavigateToStudio = {},
                    onNavigateToRecycleBin = {},
                    onNavigateToSmartRules = {},
                    onNavigateToCleanupHistory = {},
                    onNavigateToSettings = {}
                )
            }
        }

        composeTestRule.onAllNodesWithText(vaultTitle).assertCountEquals(1)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun treemapStorageHeatmap_quickCleanBar_targetsLargestNode() {
        val root = "/storage/emulated/0"
        val bigFile = FileStub("$root/huge_video.mp4", 4_500_000_000L, 1_700_000_000_000L)
        val smallFile = FileStub("$root/note.txt", 12_000L, 1_700_000_000_000L)
        val index = StorageIndex(
            roots = listOf(root),
            dirBytes = mapOf(root to (bigFile.size + smallFile.size)),
            dirFileCount = mapOf(root to 2),
            childDirs = emptyMap(),
            filesIn = mapOf(root to listOf(smallFile, bigFile))
        )
        var deletedNode: StorageNode? = null

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                TreemapStorageHeatmap(
                    index = index,
                    onOpenFile = {},
                    onDeleteFile = { deletedNode = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("treemap_quick_clean_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("treemap_quick_inspect_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("treemap_quick_clean_btn").assertIsDisplayed()
        composeTestRule.onNodeWithText("Largest: huge_video.mp4").assertIsDisplayed()

        composeTestRule.onNodeWithTag("treemap_quick_clean_btn").performClick()
        assertEquals(bigFile.path, deletedNode?.path)
    }

    @Test
    fun healthScoreCard_rendersFullFreeAndUsedSubtitle() {
        val stats = HomeStats(
            totalBytes = 128_000_000_000L,
            freeBytes = 46_200_000_000L,
            openGroups = 4,
            reclaimableBytes = 1_200_000_000L,
            totalFreedBytes = 2_000_000_000L,
            trashCount = 2,
            trashBytes = 150_000_000L,
            lastScanAt = System.currentTimeMillis(),
            categoryTotals = emptyMap()
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                HealthScoreCard(
                    stats = stats,
                    history = emptyList(),
                    onNavigateRoute = {},
                    onExploreStorage = {}
                )
            }
        }

        composeTestRule.onNodeWithText("free · ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("% used", substring = true).assertIsDisplayed()
    }

    @Test
    fun wave20Strings_resolveInEnHiAndEs() {
        val baseCtx = RuntimeEnvironment.getApplication()
        listOf("en", "hi", "es").forEach { lang ->
            val config = Configuration(baseCtx.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            val localizedCtx = baseCtx.createConfigurationContext(config)

            val largest = localizedCtx.getString(R.string.storage_treemap_largest_label, "DCIM")
            val inspect = localizedCtx.getString(R.string.storage_treemap_quick_inspect)
            val clean = localizedCtx.getString(R.string.storage_treemap_quick_clean)

            assertTrue("Expected DCIM in $lang largest label: $largest", largest.contains("DCIM"))
            assertFalse("Expected non-blank inspect label in $lang", inspect.isBlank())
            assertFalse("Expected non-blank clean label in $lang", clean.isBlank())
        }
    }
}
