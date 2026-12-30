package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.compress.CompressibleItem
import com.example.data.compress.VideoCompressionPreset
import com.example.data.db.VaultItemEntity
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.compress.BeforeAfterEstimateCard
import com.example.ui.compress.TargetSizePreset
import com.example.ui.compress.TargetSizePresetsRow
import com.example.ui.compress.estimateCompressedOutputBytes
import com.example.ui.duplicates.DupMinSizeFilter
import com.example.ui.duplicates.DupSourceFilter
import com.example.ui.duplicates.DuplicatesSourceAndSizeFilterRow
import com.example.ui.rules.SmartRulesScheduleGuardCard
import com.example.ui.rules.WEEKLY_INTERVAL_MS
import com.example.ui.rules.computeNextScheduledRunRemainingMs
import com.example.ui.rules.formatCountdownShort
import com.example.ui.theme.SafaiTheme
import com.example.ui.vault.VaultItemGridTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class Wave22CoreUpgradesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dupSourceFilter_matchesCanonicalPaths() {
        assertTrue(DupSourceFilter.WHATSAPP.matchesPath("/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/IMG.jpg"))
        assertFalse(DupSourceFilter.WHATSAPP.matchesPath("/storage/emulated/0/DCIM/Camera/IMG.jpg"))
        assertTrue(DupSourceFilter.TELEGRAM.matchesPath("/storage/emulated/0/Pictures/Telegram/video.mp4"))
        assertTrue(DupSourceFilter.DOWNLOADS.matchesPath("/storage/emulated/0/Download/report.pdf"))
        assertTrue(DupSourceFilter.CAMERA.matchesPath("/storage/emulated/0/DCIM/Camera/2026.jpg"))
    }

    @Test
    fun duplicatesQuickFilterRow_triggersSourceAndSizeCallbacks() {
        var pickedSource = DupSourceFilter.ALL
        var pickedSize = DupMinSizeFilter.ALL

        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                DuplicatesSourceAndSizeFilterRow(
                    selectedSource = pickedSource,
                    selectedMinSize = pickedSize,
                    onSelectSource = { pickedSource = it },
                    onSelectMinSize = { pickedSize = it }
                )
            }
        }

        composeRule.onNodeWithTag("dup_source_chip_whatsapp").performClick()
        assertEquals(DupSourceFilter.WHATSAPP, pickedSource)

        composeRule.onNodeWithTag("dup_size_chip_10mb").performClick()
        assertEquals(DupMinSizeFilter.OVER_10_MB, pickedSize)
    }

    @Test
    fun mediaCompressor_targetSizeEstimatorRespectsCapAndReduction() {
        val bigVideo = CompressibleItem(
            file = MediaFile(
                path = "/storage/emulated/0/Movies/clip.mp4",
                name = "clip.mp4",
                extension = "mp4",
                mime = "video/mp4",
                category = MediaCategory.VIDEO,
                sizeBytes = 60L * 1024L * 1024L,
                modifiedMs = 1_700_000_000_000L
            ),
            estimatedSavingsBytes = 20L * 1024L * 1024L,
            category = MediaCategory.VIDEO
        )
        val noGoalAfter = estimateCompressedOutputBytes(
            listOf(bigVideo),
            imageQuality = 75,
            videoPreset = VideoCompressionPreset.HEVC_720P,
            targetGoal = null
        )
        val emailGoalAfter = estimateCompressedOutputBytes(
            listOf(bigVideo),
            imageQuality = 55,
            videoPreset = VideoCompressionPreset.HEVC_720P,
            targetGoal = TargetSizePreset.EMAIL_10MB
        )
        assertTrue("Expected goal estimate ($emailGoalAfter) <= no-goal ($noGoalAfter)", emailGoalAfter <= noGoalAfter)
        assertTrue("Expected Email 10MB cap to keep estimate <= 10MB", emailGoalAfter <= 10L * 1024L * 1024L)
    }

    @Test
    fun mediaCompressor_targetGoalsAndPreviewCard_renderAndRespond() {
        var selectedGoal: TargetSizePreset? = null
        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                androidx.compose.foundation.layout.Column {
                    TargetSizePresetsRow(
                        selectedGoal = selectedGoal,
                        onSelectGoal = { selectedGoal = it }
                    )
                    BeforeAfterEstimateCard(
                        originalBytes = 40L * 1024L * 1024L,
                        estimatedAfterBytes = 14L * 1024L * 1024L,
                        selectedCount = 3,
                        activeGoal = TargetSizePreset.WHATSAPP_16MB
                    )
                }
            }
        }
        composeRule.onNodeWithTag("compress_goal_chip_whatsapp_16mb").performClick()
        assertEquals(TargetSizePreset.WHATSAPP_16MB, selectedGoal)
        composeRule.onNodeWithTag("compress_before_after_card").assertIsDisplayed()
        composeRule.onNodeWithText("-65%", substring = true).assertIsDisplayed()
    }

    @Test
    fun smartRules_countdownAndChargingGuard_behaveCorrectly() {
        val now = 1_700_000_000_000L
        val twoDaysAgo = now - (2L * 86_400_000L)
        val rem = computeNextScheduledRunRemainingMs(twoDaysAgo, now, WEEKLY_INTERVAL_MS)
        assertEquals(5L * 86_400_000L, rem)
        assertEquals("5d 0h", formatCountdownShort(rem))
        assertEquals("< 1m", formatCountdownShort(0L))

        var charging = true
        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                SmartRulesScheduleGuardCard(
                    autoCleanEnabled = true,
                    lastAutoCleanAtMs = twoDaysAgo,
                    requiresCharging = charging,
                    onToggleRequiresCharging = { charging = it },
                    nowMs = now
                )
            }
        }
        composeRule.onNodeWithTag("rules_next_run_countdown").assertIsDisplayed()
        composeRule.onNodeWithTag("rules_charging_guard_switch").performClick()
        assertFalse(charging)
    }

    @Test
    fun appSettings_wave22Fields_roundTripJson() {
        val original = AppSettings(smartCleanRequiresCharging = false, vaultGridView = false)
        val encoded = SettingsRepository.encode(original)
        val decoded = SettingsRepository.decode(encoded)
        assertFalse(decoded.smartCleanRequiresCharging)
        assertFalse(decoded.vaultGridView)
    }

    @Test
    fun vaultGridTile_rendersDisplayName() {
        val item = VaultItemEntity(
            id = 42L,
            displayName = "passport_scan.pdf",
            originalPath = "/storage/emulated/0/Download/passport_scan.pdf",
            vaultFileName = "enc_42",
            sizeBytes = 250_000L,
            category = MediaCategory.DOCUMENT.name,
            mime = "application/pdf",
            addedAt = 1_700_000_000_000L
        )
        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                VaultItemGridTile(
                    item = item,
                    isSelected = true,
                    loadThumb = { null },
                    onInspect = {},
                    onToggleSelect = {}
                )
            }
        }
        composeRule.onNodeWithTag("vault_grid_tile_42").assertIsDisplayed()
        composeRule.onNodeWithText("passport_scan.pdf").assertIsDisplayed()
    }

    @Test
    fun stringsXml_enHiEs_haveFullKeyAndFormatParity() {
        val fmtRegex = Regex("""%(?:\d+\$)?[-+#0,(]*\d*(?:\.\d+)?[sdfxXbBhHceEgGaAtTn]""")
        fun load(path: String): Map<String, String> {
            val f = File(path)
            if (!f.exists()) return emptyMap()
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
            val nodes = doc.getElementsByTagName("string")
            val out = mutableMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val name = el.attributes.getNamedItem("name").nodeValue
                out[name] = el.textContent ?: ""
            }
            return out
        }

        val en = load("src/main/res/values/strings.xml")
        val hi = load("src/main/res/values-hi/strings.xml")
        val es = load("src/main/res/values-es/strings.xml")
        assertTrue("Expected > 1700 EN strings, got ${en.size}", en.size >= 1700)
        assertEquals("Missing HI keys: ${en.keys - hi.keys}", emptySet<String>(), en.keys - hi.keys)
        assertEquals("Missing ES keys: ${en.keys - es.keys}", emptySet<String>(), en.keys - es.keys)
        for ((k, ev) in en) {
            val ef = fmtRegex.findAll(ev).map { it.value }.sorted().toList()
            assertEquals("HI format mismatch for $k", ef, fmtRegex.findAll(hi.getValue(k)).map { it.value }.sorted().toList())
            assertEquals("ES format mismatch for $k", ef, fmtRegex.findAll(es.getValue(k)).map { it.value }.sorted().toList())
        }
    }
}
