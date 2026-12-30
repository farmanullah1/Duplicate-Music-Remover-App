package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.db.CleanupHistoryEntity
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrEntity
import com.example.data.db.SmartRuleEntity
import com.example.data.report.MonthlyReportCardRenderer
import com.example.data.settings.AppSettings
import com.example.data.settings.PinnedFolder
import com.example.data.settings.SettingsRepository
import com.example.ui.analyzer.MediaAnalyzerEngine
import com.example.ui.analyzer.VoiceNoteFilter
import com.example.ui.history.StreaksAndMilestonesCard
import com.example.ui.home.PinnedFoldersStrip
import com.example.ui.screenshots.ScreenshotBucket
import com.example.ui.screenshots.ScreenshotClassifier
import com.example.ui.search.SpotlightCatalog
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
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class Wave23CoreFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nowMs = 1_760_000_000_000L
    private val dayMs = 86_400_000L

    private fun fakeScannedFile(
        path: String,
        name: String,
        sizeBytes: Long = 1_000_000L,
        modifiedMs: Long = nowMs,
        category: String = "IMAGE",
        durationMs: Long? = null,
        bitrateKbps: Int? = null
    ) = ScannedFileEntity(
        path = path,
        name = name,
        sizeBytes = sizeBytes,
        modifiedMs = modifiedMs,
        category = category,
        mime = null,
        extension = name.substringAfterLast('.', ""),
        durationMs = durationMs,
        bitrateKbps = bitrateKbps,
        sampleRateHz = null,
        title = null,
        artist = null,
        album = null,
        width = null,
        height = null,
        quickHash = null,
        fullHash = null,
        pHash = null,
        uri = null,
        lastSeenScanId = 1L
    )

    @Test
    fun spotlightCatalog_matchesToolsDuplicatesHistoryRulesAndSnippets() {
        val toolMatches = SpotlightCatalog.matchTools("ocr")
        assertTrue(toolMatches.any { it.id == "screenshot_hub" })

        val prefixMatches = SpotlightCatalog.matchTools("media")
        assertTrue(prefixMatches.first().title.startsWith("Media"))

        val groups = listOf(
            DuplicateGroupEntity(1L, "IMAGE", "EXACT", 1f, 5_000L, 1L),
            DuplicateGroupEntity(2L, "VIDEO", "SIMILAR", 0.9f, 15_000L, 1L)
        )
        assertEquals(1, SpotlightCatalog.matchDuplicates("video", groups).size)
        assertEquals(2, SpotlightCatalog.matchDuplicates("dup", groups).size)

        val history = listOf(
            CleanupHistoryEntity(1L, nowMs, "SMART_CLEAN", "Smart Clean Run", 5, 1024L, sampleNames = "receipt.png")
        )
        assertEquals(1, SpotlightCatalog.matchHistory("receipt", history).size)

        val rules = listOf(
            SmartRuleEntity(1L, "Old WhatsApp", "WHATSAPP", 30, 5, nameContains = "VID", actionType = "TRASH", createdAtMs = nowMs)
        )
        assertEquals(1, SpotlightCatalog.matchRules("whatsapp", rules).size)

        val snippet = SpotlightCatalog.extractSnippet(
            "Payment confirmed for your monthly subscription invoice total Rs. 499 paid via UPI successfully today",
            "invoice"
        )
        assertTrue(snippet.contains("invoice", ignoreCase = true))
        assertTrue(snippet.startsWith("…"))
    }

    @Test
    fun screenshotClassifier_detectsPathsClassifiesBucketsAndFilters() {
        assertTrue(ScreenshotClassifier.isScreenshotPath("/storage/emulated/0/Pictures/Screenshots/a.png", "a.png"))
        assertTrue(ScreenshotClassifier.isScreenshotPath("/storage/emulated/0/DCIM/shot.png", "Screenshot_2026.png"))
        assertFalse(ScreenshotClassifier.isScreenshotPath("/storage/emulated/0/DCIM/Camera/IMG_001.jpg", "IMG_001.jpg"))

        val otpShot = fakeScannedFile("/Pictures/Screenshots/otp.png", "otp.png", modifiedMs = nowMs)
        val otpOcr = ScreenshotOcrEntity(otpShot.path, otpShot.name, "Your verification code is 482910. Do not share.", "otp", nowMs, nowMs)

        val receiptShot = fakeScannedFile("/Pictures/Screenshots/bill.png", "bill.png", modifiedMs = nowMs)
        val receiptOcr = ScreenshotOcrEntity(receiptShot.path, receiptShot.name, "Invoice Total Paid ₹1,240.00 GST", "bill", nowMs, nowMs)

        val docShot = fakeScannedFile("/Pictures/Screenshots/flight.png", "flight.png", modifiedMs = nowMs)
        val docOcr = ScreenshotOcrEntity(docShot.path, docShot.name, "Boarding Pass PNR ABC123", "travel", nowMs, nowMs)

        val socialShot = fakeScannedFile("/Pictures/Screenshots/ig.png", "ig.png", modifiedMs = nowMs)
        val socialOcr = ScreenshotOcrEntity(socialShot.path, socialShot.name, "Instagram followers 1.2k reply", "social", nowMs, nowMs)

        val oldShot = fakeScannedFile("/Pictures/Screenshots/old.png", "old.png", modifiedMs = nowMs - 45L * dayMs)
        val freshOther = fakeScannedFile("/Pictures/Screenshots/fresh.png", "fresh.png", modifiedMs = nowMs - 2L * dayMs)
        val cameraPhoto = fakeScannedFile("/DCIM/Camera/IMG_1.jpg", "IMG_1.jpg", modifiedMs = nowMs)

        val items = ScreenshotClassifier.buildItems(
            images = listOf(otpShot, receiptShot, docShot, socialShot, oldShot, freshOther, cameraPhoto),
            ocrEntries = listOf(otpOcr, receiptOcr, docOcr, socialOcr),
            nowMs = nowMs
        )
        assertEquals(6, items.size) // cameraPhoto excluded
        assertEquals(ScreenshotBucket.OTP_CODE, items.first { it.file.name == "otp.png" }.bucket)
        assertEquals(ScreenshotBucket.RECEIPT, items.first { it.file.name == "bill.png" }.bucket)
        assertEquals(ScreenshotBucket.DOCUMENT, items.first { it.file.name == "flight.png" }.bucket)
        assertEquals(ScreenshotBucket.SOCIAL, items.first { it.file.name == "ig.png" }.bucket)
        assertEquals(ScreenshotBucket.OLDER_30D, items.first { it.file.name == "old.png" }.bucket)
        assertEquals(ScreenshotBucket.OTHER, items.first { it.file.name == "fresh.png" }.bucket)

        val filtered = ScreenshotClassifier.filterItems(items, ScreenshotBucket.RECEIPT, "gst")
        assertEquals(1, filtered.size)
        assertEquals("bill.png", filtered.first().file.name)
    }

    @Test
    fun mediaAnalyzerEngine_ranksHeavyVideosAndFiltersVoiceNotes() {
        val mb = 1024L * 1024L
        val lightClip = fakeScannedFile("/Movies/light.mp4", "light.mp4", sizeBytes = 10 * mb, category = "VIDEO", durationMs = 60_000L, bitrateKbps = 1_500)
        val heavy4k = fakeScannedFile("/Movies/4k.mp4", "4k.mp4", sizeBytes = 240 * mb, category = "VIDEO", durationMs = 60_000L, bitrateKbps = 22_000)
        val mediumBig = fakeScannedFile("/Movies/big.mp4", "big.mp4", sizeBytes = 120 * mb, category = "VIDEO", durationMs = 120_000L, bitrateKbps = 8_000)

        val heavy = MediaAnalyzerEngine.analyzeHeavyVideos(listOf(lightClip, mediumBig, heavy4k))
        assertEquals(2, heavy.size)
        assertEquals("4k.mp4", heavy.first().file.name)
        assertTrue(heavy.first().mbPerMinute > 200f)
        assertTrue(heavy.first().estimatedSavingsBytes > heavy.last().estimatedSavingsBytes)

        val waShortOld = fakeScannedFile(
            "/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/PTT-20260101-WA0001.opus",
            "PTT-20260101-WA0001.opus",
            sizeBytes = 200_000L,
            modifiedMs = nowMs - 40L * dayMs,
            category = "AUDIO",
            durationMs = 3_000L
        )
        val tgLarge = fakeScannedFile(
            "/Telegram/Telegram Audio/note.ogg",
            "note.ogg",
            sizeBytes = 6 * mb,
            modifiedMs = nowMs - 5L * dayMs,
            category = "AUDIO",
            durationMs = 180_000L
        )
        val recNormal = fakeScannedFile(
            "/Recordings/Voice Recorder/rec_01.m4a",
            "rec_01.m4a",
            sizeBytes = 1 * mb,
            modifiedMs = nowMs - 2L * dayMs,
            category = "AUDIO",
            durationMs = 45_000L
        )
        val musicTrack = fakeScannedFile(
            "/Music/song.mp3",
            "song.mp3",
            sizeBytes = 8 * mb,
            modifiedMs = nowMs - 90L * dayMs,
            category = "AUDIO",
            durationMs = 240_000L
        )

        val notes = MediaAnalyzerEngine.analyzeVoiceNotes(listOf(waShortOld, tgLarge, recNormal, musicTrack), nowMs)
        assertEquals(3, notes.size) // musicTrack excluded
        assertEquals("WhatsApp", notes.first { it.file.name.startsWith("PTT-") }.sourceLabel)
        assertEquals("Telegram", notes.first { it.file.name == "note.ogg" }.sourceLabel)
        assertEquals("Recordings", notes.first { it.file.name == "rec_01.m4a" }.sourceLabel)

        assertEquals(1, MediaAnalyzerEngine.filterVoiceNotes(notes, VoiceNoteFilter.SHORT_UNDER_5S).size)
        assertEquals(1, MediaAnalyzerEngine.filterVoiceNotes(notes, VoiceNoteFilter.OLDER_30D).size)
        assertEquals(1, MediaAnalyzerEngine.filterVoiceNotes(notes, VoiceNoteFilter.LARGE_5MB).size)
    }

    @Test
    fun monthlyReportCardRenderer_aggregatesAndRenders1080x1350Bitmaps() {
        val zone = ZoneId.of("UTC")
        val targetMonth = YearMonth.of(2026, 11)
        val inMonth1 = LocalDate.of(2026, 11, 4).atStartOfDay(zone).toInstant().toEpochMilli()
        val inMonth2 = LocalDate.of(2026, 11, 19).atStartOfDay(zone).toInstant().toEpochMilli()
        val prevMonth = LocalDate.of(2026, 10, 12).atStartOfDay(zone).toInstant().toEpochMilli()

        val entries = listOf(
            CleanupHistoryEntity(1L, inMonth1, "SMART_CLEAN", "Smart", 10, 600L * 1024L * 1024L),
            CleanupHistoryEntity(2L, inMonth2, "DUPLICATES", "Dups", 4, 400L * 1024L * 1024L),
            CleanupHistoryEntity(3L, inMonth2, "JUNK_CLEANER", "Rolled back", 2, 900L * 1024L * 1024L, rolledBack = true),
            CleanupHistoryEntity(4L, prevMonth, "MEDIA_COMPRESSOR", "Comp", 2, 500L * 1024L * 1024L)
        )

        val stats = MonthlyReportCardRenderer.aggregate(
            entries = entries,
            yearMonth = targetMonth,
            healthScore = 91,
            streakWeeks = 3,
            bestStreakWeeks = 5,
            zoneId = zone
        )
        assertEquals(1_000L * 1024L * 1024L, stats.bytesFreed)
        assertEquals(1_500L * 1024L * 1024L, stats.lifetimeFreedBytes)
        assertEquals(2, stats.runCount)
        assertEquals(2, stats.activeDays)
        assertEquals(2, stats.topTools.size)
        assertEquals("Smart Clean", stats.topTools.first().toolLabel)
        assertEquals(0.6f, stats.topTools.first().share, 0.01f)

        val darkBmp = MonthlyReportCardRenderer.renderBitmap(stats, darkCard = true)
        assertNotNull(darkBmp)
        assertEquals(MonthlyReportCardRenderer.CARD_WIDTH, darkBmp.width)
        assertEquals(MonthlyReportCardRenderer.CARD_HEIGHT, darkBmp.height)

        val lightBmp = MonthlyReportCardRenderer.renderBitmap(stats, darkCard = false)
        assertNotNull(lightBmp)
        assertEquals(1080, lightBmp.width)
        assertEquals(1350, lightBmp.height)
    }

    @Test
    fun appSettings_recentSpotlightQueriesRoundTripAndCapAt6() {
        val original = AppSettings(
            recentSpotlightQueries = listOf("receipt", "otp", "video", "whatsapp", "apk", "pdf", "extra_should_drop")
        )
        val decoded = SettingsRepository.decode(SettingsRepository.encode(original))
        assertEquals(6, decoded.recentSpotlightQueries.size)
        assertEquals(listOf("receipt", "otp", "video", "whatsapp", "apk", "pdf"), decoded.recentSpotlightQueries)
    }

    @Test
    fun streaksCardAndPinnedFoldersStrip_renderAndTriggerClick() {
        var opened: PinnedFolder? = null
        val sampleFolder = PinnedFolder(path = "/storage/emulated/0/Download", label = "Downloads")
        val history = listOf(
            CleanupHistoryEntity(1L, nowMs, "SMART_CLEAN", "Clean", 3, 250L * 1024L * 1024L)
        )

        composeRule.setContent {
            SafaiTheme(settings = AppSettings()) {
                androidx.compose.foundation.layout.Column {
                    StreaksAndMilestonesCard(
                        entries = history,
                        streakWeeks = 4,
                        bestStreakWeeks = 6
                    )
                    PinnedFoldersStrip(
                        folders = listOf(sampleFolder),
                        onOpenFolder = { opened = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("history_milestones_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_pinned_folders_strip").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads").performClick()
        assertEquals(sampleFolder, opened)
    }
}
