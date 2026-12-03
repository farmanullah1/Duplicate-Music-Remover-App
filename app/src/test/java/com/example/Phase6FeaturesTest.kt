package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.StorageAccess
import com.example.data.db.AppDatabase
import com.example.data.junk.JunkScanner
import com.example.data.quality.BurstShotDetector
import com.example.data.repository.HomeStats
import com.example.data.scan.FileScanner
import com.example.data.scan.Hasher
import com.example.data.scan.MediaStoreScanner
import com.example.data.scan.MetadataReader
import com.example.data.scan.ScanProfile
import com.example.data.scan.ThermalThrottleController
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.SettingsRepository
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.MemberUi
import com.example.domain.usecase.RecommendKeeperUseCase
import com.example.domain.usecase.ScanUseCase
import com.example.ui.duplicates.DuplicatesViewModel
import com.example.ui.duplicates.RulePresetPreview
import com.example.ui.duplicates.RulePresetPreviewDialog
import com.example.ui.home.HomeViewModel
import com.example.ui.home.PermissionUpgradeBannerCard
import com.example.ui.home.ScanProfileSelectorRow
import com.example.ui.theme.SafaiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Phase6FeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildScanUseCase(): ScanUseCase {
        return ScanUseCase(
            context = context,
            fileScanner = FileScanner(context),
            mediaStoreScanner = MediaStoreScanner(context),
            metadataReader = MetadataReader(context),
            hasher = Hasher(),
            recommendKeeperUseCase = RecommendKeeperUseCase(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            exclusionDao = db.exclusionDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = Dispatchers.IO,
            defaultDispatcher = Dispatchers.Default,
            diagnosticsLogger = null,
            scanSnapshotDao = db.scanSnapshotDao(),
            folderSyncStampDao = db.folderSyncStampDao(),
            scanCheckpointDao = db.scanCheckpointDao(),
            settingsRepository = settingsRepository,
            thermalThrottleController = ThermalThrottleController(context),
            burstShotDetector = BurstShotDetector()
        )
    }

    @Test
    fun scanProfilesRespectScopeAndFastExactMatching() = runBlocking {
        val root = tempFolder.newFolder("profile_scan_root")
        val docsDir = File(root, "Documents").apply { mkdirs() }
        val audioDir = File(root, "Music").apply { mkdirs() }

        val payloadA = ByteArray(1024) { 17 }
        val payloadB = ByteArray(1024) { 42 }

        File(docsDir, "invoice.pdf").writeBytes(payloadA)
        File(docsDir, "invoice_copy.pdf").writeBytes(payloadA)
        File(audioDir, "song_v1.mp3").writeBytes(payloadB)
        File(audioDir, "song_v2.mp3").writeBytes(payloadB)
        // Name variation pair that differs in bytes (should only appear when similarity/name-variation runs)
        File(audioDir, "demo_track.mp3").writeBytes(ByteArray(1200) { 3 })
        File(audioDir, "demo_track (1).mp3").writeBytes(ByteArray(1205) { 4 })

        val scanUseCase = buildScanUseCase()
        val settings = AppSettings(
            minFileSizeKb = 0,
            scanDocuments = true,
            scanAudio = true,
            detectNameVariations = true
        )

        // MEDIA_ONLY profile should exclude the 2 PDFs even though settings.scanDocuments = true
        val mediaOnlySummary = scanUseCase(
            settings = settings,
            mode = StorageAccess.Mode.FULL,
            rootOverride = root.absolutePath,
            profile = ScanProfile.MEDIA_ONLY
        ) {}
        assertEquals(4, mediaOnlySummary.filesScanned)

        // DUPLICATES_FAST should scan all 6 files, detect the 2 exact groups, and skip name-variation match
        val fastSummary = scanUseCase(
            settings = settings,
            mode = StorageAccess.Mode.FULL,
            rootOverride = root.absolutePath,
            profile = ScanProfile.DUPLICATES_FAST
        ) {}
        assertEquals(6, fastSummary.filesScanned)
        assertEquals(2, fastSummary.groupsFound)

        // DEEP_AUDIT should scan all 6 files, bypass folder sync cache, and pick up exact + name variation groups
        val deepSummary = scanUseCase(
            settings = settings,
            mode = StorageAccess.Mode.FULL,
            rootOverride = root.absolutePath,
            profile = ScanProfile.DEEP_AUDIT
        ) {}
        assertEquals(6, deepSummary.filesScanned)
        assertEquals(0, deepSummary.skippedUnchangedFolders)
        assertEquals(3, deepSummary.groupsFound)
    }

    @Test
    fun junkGuardsProtectNomediaGitkeepAndActiveDownloads() {
        val nowMs = 1_750_000_000_000L
        val downloadDir = "/storage/emulated/0/Download"
        val dcimDir = "/storage/emulated/0/DCIM/Camera"

        // Zero-byte guardrails
        assertFalse(JunkScanner.isSafeZeroByteJunk(".nomedia", dcimDir, 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk(".keep", downloadDir, 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk(".gitkeep", downloadDir, 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk(".hidden_marker", downloadDir, 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk("index", "/storage/emulated/0/Project/.git/objects", 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk("cache.bin", "/storage/emulated/0/Android/data/com.foo", 0L))
        assertFalse(JunkScanner.isSafeZeroByteJunk("nonempty.txt", downloadDir, 12L))
        assertTrue(JunkScanner.isSafeZeroByteJunk("stale_leftover.empty", downloadDir, 0L))

        // Unfinished download age guardrails (24h threshold)
        val freshMs = nowMs - 2L * 3600L * 1000L
        val staleMs = nowMs - 30L * 3600L * 1000L

        assertFalse(JunkScanner.isStaleIncompleteDownload("movie.crdownload", downloadDir, freshMs, nowMs))
        assertFalse(JunkScanner.isStaleIncompleteDownload("iso.part", downloadDir, freshMs, nowMs))
        assertFalse(JunkScanner.isStaleIncompleteDownload("archive.tmp", downloadDir, freshMs, nowMs))
        assertFalse(JunkScanner.isStaleIncompleteDownload("~" + '$' + "doc.tmp", downloadDir, staleMs, nowMs))
        assertFalse(JunkScanner.isStaleIncompleteDownload("cache.part", "/storage/emulated/0/Android/data/x", staleMs, nowMs))

        assertTrue(JunkScanner.isStaleIncompleteDownload("movie.crdownload", downloadDir, staleMs, nowMs))
        assertTrue(JunkScanner.isStaleIncompleteDownload("iso.part", downloadDir, staleMs, nowMs))
        assertTrue(JunkScanner.isStaleIncompleteDownload("archive.tmp", downloadDir, staleMs, nowMs))
    }

    @Test
    fun computeRulePresetPreviewCalculatesImpactAndProtectsAllowlist() {
        val protectedFile = MediaFile(
            path = "/storage/emulated/0/Music/Archive/track.mp3",
            name = "track.mp3",
            sizeBytes = 2_000_000L,
            modifiedMs = 1000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 128
        )
        val unprotectedCopy = MediaFile(
            path = "/storage/emulated/0/Download/track.mp3",
            name = "track.mp3",
            sizeBytes = 8_000_000L,
            modifiedMs = 9000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 320
        )

        val group = DuplicateGroupUi(
            id = 10L,
            category = MediaCategory.AUDIO,
            matchType = MatchType.EXACT_CONTENT,
            score = 1.0f,
            files = listOf(
                MemberUi(protectedFile, recommendedKeep = false, reason = null),
                MemberUi(unprotectedCopy, recommendedKeep = true, reason = null)
            ),
            reclaimableBytes = 2_000_000L
        )

        val preview = DuplicatesViewModel.computeRulePresetPreview(
            groups = listOf(group),
            preset = DuplicateRulePreset.BEST_QUALITY,
            protectedFolders = setOf("/storage/emulated/0/Music/Archive"),
            currentOverrides = emptyMap()
        )

        assertEquals(1, preview.totalGroupsCount)
        assertEquals(1, preview.changedGroupsCount)
        assertEquals(1, preview.removeFilesCount)
        // Protected file is kept even though its bitrate is lower, so only the unprotected 8MB copy is marked REMOVE
        assertEquals(8_000_000L, preview.reclaimBytes)
        assertEquals(1, preview.protectedKeptCount)
    }

    @Test
    fun permissionUpgradePromptTriggersOnlyWhenUpgradedFromMediaOnlyUntilDismissed() {
        val stats = HomeStats(
            totalBytes = 64_000_000_000L,
            freeBytes = 20_000_000_000L,
            categoryTotals = emptyMap(),
            openGroups = 2,
            reclaimableBytes = 5_000_000L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = 1_750_000_100_000L,
            totalFreedBytes = 0L
        )

        val mediaLastSettings = AppSettings(
            lastScanAccessMode = StorageAccess.Mode.MEDIA_ONLY.name,
            dismissedUpgradePromptScanAtMs = 0L
        )
        assertTrue(HomeViewModel.shouldShowPermissionUpgradePrompt(StorageAccess.Mode.FULL, stats, mediaLastSettings))
        assertFalse(HomeViewModel.shouldShowPermissionUpgradePrompt(StorageAccess.Mode.MEDIA_ONLY, stats, mediaLastSettings))

        val dismissed = mediaLastSettings.copy(dismissedUpgradePromptScanAtMs = stats.lastScanAt!!)
        assertFalse(HomeViewModel.shouldShowPermissionUpgradePrompt(StorageAccess.Mode.FULL, stats, dismissed))

        val upgradedScanDone = mediaLastSettings.copy(lastScanAccessMode = StorageAccess.Mode.FULL.name)
        assertFalse(HomeViewModel.shouldShowPermissionUpgradePrompt(StorageAccess.Mode.FULL, stats, upgradedScanDone))
    }

    @Test
    fun scanProfileSelectorUpgradeBannerAndRulePreviewDialogRenderAndRespond() {
        var selectedProfile = ScanProfile.FULL
        var rescanClicked = false
        var dismissClicked = false
        var ruleConfirmed = false
        var ruleCancelled = false

        val preview = RulePresetPreview(
            preset = DuplicateRulePreset.SPACE_SAVER,
            totalGroupsCount = 4,
            changedGroupsCount = 3,
            removeFilesCount = 5,
            reclaimBytes = 42_000_000L,
            protectedKeptCount = 2
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                androidx.compose.foundation.layout.Column {
                    ScanProfileSelectorRow(
                        selected = selectedProfile,
                        onSelect = { selectedProfile = it }
                    )
                    PermissionUpgradeBannerCard(
                        onFullRescanNow = { rescanClicked = true },
                        onDismiss = { dismissClicked = true }
                    )
                }
                RulePresetPreviewDialog(
                    preview = preview,
                    onConfirm = { ruleConfirmed = true },
                    onDismiss = { ruleCancelled = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rule_preset_preview_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Preview: Space Saver").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rule_preset_confirm_btn").performClick()
        assertTrue(ruleConfirmed)

        composeTestRule.onNodeWithTag("rule_preset_cancel_btn").performClick()
        assertTrue(ruleCancelled)

        composeTestRule.onNodeWithTag("scan_profile_DEEP_AUDIT").performScrollTo().performClick()
        assertEquals(ScanProfile.DEEP_AUDIT, selectedProfile)

        composeTestRule.onNodeWithTag("permission_upgrade_rescan_btn").performClick()
        assertTrue(rescanClicked)

        composeTestRule.onNodeWithTag("permission_upgrade_later_btn").performClick()
        assertTrue(dismissClicked)
    }
}
