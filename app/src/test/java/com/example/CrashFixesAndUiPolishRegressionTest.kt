package com.example

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.core.StorageVolumeStats
import com.example.data.ai.AdvisorTargetTool
import com.example.data.ai.GeminiAdvisorService
import com.example.data.db.AppDatabase
import com.example.data.db.CategoryTotal
import com.example.data.db.RecycleBinEntity
import com.example.data.quality.CorruptMediaDetector
import com.example.data.repository.HomeStats
import com.example.data.scan.AudioFingerprint
import com.example.data.scan.DocumentSimilarity
import com.example.data.scan.MediaStoreScanner
import com.example.data.scan.PerceptualHash
import com.example.data.scan.ScanProgress
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import com.example.data.scan.VideoSimilarityMatcher
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.MemberUi
import com.example.domain.usecase.RecommendKeeperUseCase
import com.example.service.ScanService
import com.example.ui.clean.CleanHubContent
import com.example.ui.components.AudioSpectrogramVisualizer
import com.example.ui.components.DualSynchronizedWaveformScrubber
import com.example.ui.components.LocalOpenGlobalSearch
import com.example.ui.components.LocalOpenQuickActions
import com.example.ui.components.LocalOpenSettings
import com.example.ui.components.PhotoQualityBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiTopBar
import com.example.ui.components.StorageHealthRingCard
import com.example.ui.components.StorageVisualizationDashboard
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.duplicates.DuplicatesViewModel
import com.example.ui.home.AiAdvisorUiState
import com.example.ui.home.AiCleanupAdvisorCard
import com.example.ui.home.addHomeOverviewPrimary
import com.example.ui.screens.SoundTrackPreviewCard
import com.example.ui.screens.SynthesizedTrack
import com.example.ui.settings.SettingsAppearanceCard
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.SafaiTheme
import com.example.ui.tools.ToolsHubContent
import com.example.ui.vault.findFragmentActivity
import com.example.widget.resolveWidgetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CrashFixesAndUiPolishRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun scanServiceCancelIsSafeWhenIdleAndRunning() {
        ScanStateHolder.state.value = ScanState.Idle
        ScanService.cancel(context)
        assertEquals(ScanState.Idle, ScanStateHolder.state.value)

        ScanStateHolder.state.value = ScanState.Running(ScanProgress(processed = 5, total = 10))
        ScanService.cancel(context)
        // Must not throw ForegroundService / startService exception in Robolectric
        ScanStateHolder.state.value = ScanState.Idle
    }

    @Test
    fun storageVolumeStatsReadExternalOrFallbackHandlesMissingFallbackSafely() {
        val nonexistent = File(tempFolder.root, "does_not_exist")
        val snap = StorageVolumeStats.readExternalOrFallback(
            fallbackDir = nonexistent,
            defaultTotalBytes = 32_000_000_000L,
            defaultFreeBytes = 12_000_000_000L
        )
        assertTrue(snap.totalBytes >= 0L)
        assertTrue(snap.freeBytes >= 0L)
        assertTrue(snap.usedBytes >= 0L)
        assertTrue(snap.freeBytes <= snap.totalBytes || snap.totalBytes == 0L)
    }

    @Test
    fun zeroSizedCanvasComponentsRenderWithoutBoundsCrash() {
        val audioFile = MediaFile(
            path = "/storage/emulated/0/Music/sample.mp3",
            name = "sample.mp3",
            sizeBytes = 0L,
            modifiedMs = 1_730_000_000L,
            category = MediaCategory.AUDIO,
            extension = "mp3",
            mime = "audio/mpeg"
        )
        val stats = HomeStats(
            totalBytes = 0L,
            freeBytes = 0L,
            categoryTotals = emptyMap(),
            openGroups = 0,
            reclaimableBytes = 0L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = null,
            totalFreedBytes = 0L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Box(modifier = Modifier.size(0.dp)) {
                    AudioSpectrogramVisualizer(fileA = audioFile, height = 0.dp)
                    StorageHealthRingCard(stats = stats, onExploreStorage = {}, onReviewDuplicates = {})
                    StorageVisualizationDashboard(totalBytes = 0L, freeBytes = 0L, categoryTotals = emptyMap())
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun recommendKeeperHandlesNullableAudioImageVideoMetadataWithoutForceUnwrap() {
        val useCase = RecommendKeeperUseCase()
        val settings = AppSettings()

        val tracks = listOf(
            MediaFile("/a/1.mp3", "1.mp3", 1024L, 100L, MediaCategory.AUDIO, "mp3", "audio/mpeg"),
            MediaFile("/a/2.mp3", "2 (1).mp3", 2048L, 200L, MediaCategory.AUDIO, "mp3", "audio/mpeg")
        )
        val audioRes = useCase.execute(tracks, settings)
        assertEquals(2, audioRes.size)
        assertEquals(1, audioRes.count { it.recommendedKeep })

        val photos = listOf(
            MediaFile("/p/1.jpg", "1.jpg", 1000L, 100L, MediaCategory.IMAGE, "jpg", "image/jpeg"),
            MediaFile("/p/2.jpg", "2.jpg", 2000L, 200L, MediaCategory.IMAGE, "jpg", "image/jpeg")
        )
        val imageRes = useCase.execute(photos, settings)
        assertEquals(2, imageRes.size)
        assertEquals(1, imageRes.count { it.recommendedKeep })

        val videos = listOf(
            MediaFile("/v/1.mp4", "1.mp4", 4000L, 100L, MediaCategory.VIDEO, "mp4", "video/mp4"),
            MediaFile("/v/2.mp4", "2.mp4", 8000L, 200L, MediaCategory.VIDEO, "mp4", "video/mp4")
        )
        val videoRes = useCase.execute(videos, settings)
        assertEquals(2, videoRes.size)
        assertEquals(1, videoRes.count { it.recommendedKeep })
    }

    @Test
    fun tonalGlassTokensUseCardRadiusAndSafaiTopBarConsolidatesOverflow() {
        var sortClicked = false
        var searchClicked = false
        var settingsClicked = false
        var resolvedTonalCorner = 0.dp

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                resolvedTonalCorner = GlassTokens.resolveStyle(GlassSurfaceLevel.TonalCard).cornerRadius
                CompositionLocalProvider(
                    LocalOpenGlobalSearch provides { searchClicked = true },
                    LocalOpenSettings provides { settingsClicked = true },
                    LocalOpenQuickActions provides {}
                ) {
                    androidx.compose.foundation.layout.Column {
                        SafaiTopBar(
                            title = "Very Long Screen Title For Compact Phones",
                            overflowActions = listOf(
                                TopBarOverflowAction(
                                    id = "sort_items",
                                    label = "Sort Items",
                                    icon = Icons.AutoMirrored.Rounded.Sort,
                                    onClick = { sortClicked = true }
                                )
                            )
                        )
                        SafaiCard(tonal = true) {
                            Text("Unified frosted card")
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(GlassTokens.CardCornerRadius, resolvedTonalCorner)
        // Consolidated global buttons stay inside the overflow menu rather than crowding the top bar
        composeTestRule.onNodeWithTag("top_bar_search_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_bar_overflow_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_overflow_sort_items").performClick()
        assertTrue(sortClicked)

        composeTestRule.onNodeWithTag("top_bar_overflow_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_settings_btn").performClick()
        assertTrue(settingsClicked)
        assertFalse(searchClicked)
    }

    @Test
    fun homeOverviewPrioritizesHeroScanAndSmartCleanAndCollapsesSecondaryInsights() {
        var insightsExpanded by mutableStateOf(false)
        var fallbackClicked = false
        val stats = HomeStats(
            totalBytes = 64_000_000_000L,
            freeBytes = 24_000_000_000L,
            categoryTotals = mapOf(MediaCategory.IMAGE to CategoryTotal(MediaCategory.IMAGE.name, 120, 400_000_000L)),
            openGroups = 3,
            reclaimableBytes = 90_000_000L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = 1_700_000_000_000L,
            totalFreedBytes = 0L
        )

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                LazyColumn(modifier = Modifier.fillMaxSize().testTag("home_test_list")) {
                    addHomeOverviewPrimary(
                        context = context,
                        stats = stats,
                        scanState = ScanState.Idle,
                        scanHistory = emptyList(),
                        settings = AppSettings(reduceMotion = true),
                        isSmartCleaning = false,
                        scannedFolder = null,
                        hasExternalChanges = false,
                        selectedScanProfile = ScanProfile.FULL,
                        showPermissionUpgradeBanner = false,
                        aiAdvisorState = AiAdvisorUiState.Idle,
                        storageDiff = null,
                        bloatAnomalies = emptyList(),
                        activeCheckpoint = null,
                        showPermissionCard = false,
                        showScanMenu = false,
                        isDark = false,
                        palette = AccentPalette.INDIGO,
                        insightsExpanded = insightsExpanded,
                        onToggleInsights = { insightsExpanded = !insightsExpanded },
                        onSetShowScanMenu = {},
                        onSelectScanProfile = {},
                        onDismissPermissionUpgradeBanner = {},
                        onShowFolderDialog = {},
                        onShowUnreadableDialog = {},
                        onRequestPermission = {},
                        onOpenAppDetails = {},
                        onRequestScan = {},
                        onForceFullScan = {},
                        onTriggerScanWithNotifCheck = {},
                        onCancelScan = {},
                        onPrepareSmartPlan = {},
                        onDismissLowSpaceAlert = {},
                        onResumeInterruptedScan = {},
                        onDiscardCheckpoint = {},
                        onExploreStorage = {},
                        onSelectSavingsGoal = {},
                        onAnalyzeAi = {},
                        onAiAction = { if (it == AdvisorTargetTool.SMART_CLEAN) fallbackClicked = true },
                        onNavigateToJunk = {},
                        onNavigateToStorage = {},
                        onNavigateToQuickFolders = {},
                        onNavigateToDuplicates = {},
                        onNavigateToRoute = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Deep Storage Scan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Smart Clean").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_ai_advisor_card").assertDoesNotExist()

        composeTestRule.onNodeWithTag("home_test_list").performScrollToNode(hasTestTag("home_insights_toggle"))
        composeTestRule.onNodeWithTag("home_insights_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_test_list").performScrollToNode(hasTestTag("home_ai_advisor_card"))
        composeTestRule.onNodeWithTag("home_ai_advisor_card").assertIsDisplayed()
    }

    @Test
    fun aiCleanupAdvisorShowsOfflineSmartCleanFallbackOnError() {
        var fallbackClicked = false
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                AiCleanupAdvisorCard(
                    state = AiAdvisorUiState.Error("Offline"),
                    onAnalyze = {},
                    onActionClick = { if (it == AdvisorTargetTool.SMART_CLEAN) fallbackClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_ai_offline_fallback_btn").assertIsDisplayed().performClick()
        assertTrue(fallbackClicked)
    }

    @Test
    fun geminiAdvisorUsesSupportedModelsAndSafeTransientClassification() = runBlocking {
        assertEquals("gemini-4-hydrogen", GeminiAdvisorService.PRIMARY_MODEL_NAME)
        assertEquals("gemini-3.5-flash-lite", GeminiAdvisorService.FALLBACK_MODEL_NAME)

        assertTrue(GeminiAdvisorService.isTransientServerMessage("503 Service unavailable"))
        assertTrue(GeminiAdvisorService.isTransientServerMessage("429 Too many requests"))
        assertTrue(GeminiAdvisorService.isTransientServerMessage("Model overloaded due to high demand"))
        assertFalse(GeminiAdvisorService.isTransientServerMessage("403 App Check token invalid"))
        assertFalse(GeminiAdvisorService.isTransientServerMessage("400 Invalid thinking level"))
        assertFalse(GeminiAdvisorService.isTransientAiFailure(IllegalArgumentException("bad input")))
    }

    @Test
    fun storageAccessHasAllFilesAndHelpersAreSafeOnApi36() {
        val allFiles = StorageAccess.hasAllFilesAccess()
        val mode = StorageAccess.mode(context)
        val root = StorageAccess.primaryExternalRoot(context)
        val downloads = StorageAccess.downloadsDirectory(context)

        assertFalse(allFiles)
        assertEquals(StorageAccess.Mode.NONE, mode)
        assertNotNull(root)
        assertNotNull(downloads)
    }

    @Test
    fun findFragmentActivityUnwrapsContextWrapper() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        val wrapped = ContextWrapper(ContextWrapper(activity))
        assertSame(activity, wrapped.findFragmentActivity())
    }

    @Test
    fun recycleBinManagerChunksOverFiveHundredIdsWithoutSqliteBindCrash() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val fileOps = FileOps(context)
        try {
            val dao = db.recycleBinDao()
            val manager = RecycleBinManager(
                ctx = context,
                dao = dao,
                fileOps = fileOps,
                io = Dispatchers.IO
            )
            val ids = (1..1050).map { idx ->
                val trashFile = File(fileOps.trashDir, "trash_$idx.txt").apply { writeText("data_$idx") }
                val targetFile = File(tempFolder.root, "restored_$idx.txt")
                dao.insert(
                    RecycleBinEntity(
                        originalPath = targetFile.absolutePath,
                        trashPath = trashFile.absolutePath,
                        name = "item_$idx.txt",
                        sizeBytes = 6L,
                        category = MediaCategory.DOCUMENT.name,
                        mime = "text/plain",
                        deletedAt = 1_700_000_000_000L
                    )
                )
            }
            val result = manager.purgeDetailed(ids)
            assertEquals(1050, result.purgedCount)
            assertTrue(dao.all().isEmpty())
        } finally {
            fileOps.trashDir.listFiles()?.forEach { it.deleteRecursively() }
            db.close()
        }
    }

    @Test
    fun mediaStoreScannerSafelyHandlesEmptyOrRestrictedProvider() = runBlocking {
        val scanner = MediaStoreScanner(context)
        val files = scanner.query(AppSettings()) { _, _ -> }
        assertTrue(files.size >= 0)
    }

    @Test
    fun settingsRepositoryRecoversGracefullyFromCorruptDataStore() = runBlocking {
        val datastoreDir = File(context.filesDir, "datastore").apply { mkdirs() }
        val prefsFile = File(datastoreDir, "safai_settings.preferences_pb")
        prefsFile.writeBytes(byteArrayOf(0x00, 0xFF.toByte(), 0x13, 0x37))

        val repo = SettingsRepository(context)
        val loaded = repo.flow.first()
        assertEquals(AppSettings().trashRetentionDays, loaded.trashRetentionDays)
        assertFalse(loaded.cloudAiEnabled)
    }

    @Test
    fun safeFileActionsHandlesMissingFilesAndUnreadableContentUrisSafely() {
        val missing = File(tempFolder.root, "missing_audio.mp3")
        val openMissing = SafeFileActions.openFile(context, missing)
        assertFalse(openMissing.success)
        assertNotNull(openMissing.message)

        val shareMissing = SafeFileActions.shareFile(context, missing)
        assertFalse(shareMissing.success)
        assertNotNull(shareMissing.message)

        val openBadUri = SafeFileActions.openFile(
            context = context,
            file = missing,
            uriString = "content://com.example.nonexistent.provider/item/999"
        )
        assertFalse(openBadUri.success)
        assertNotNull(openBadUri.message)
    }

    @Test
    fun mainActivityExtractRouteFromIntentHandlesNullBlankLegacyAndNormalRoutes() {
        assertNull(MainActivity.extractRouteFromIntent(null))
        assertNull(MainActivity.extractRouteFromIntent(Intent()))
        assertNull(MainActivity.extractRouteFromIntent(Intent().putExtra(MainActivity.EXTRA_ROUTE, "   ")))

        val direct = Intent().putExtra(MainActivity.EXTRA_ROUTE, "smart_clean")
        assertEquals("smart_clean", MainActivity.extractRouteFromIntent(direct))

        val legacy = Intent().putExtra(MainActivity.LEGACY_EXTRA_ROUTE, "duplicates")
        assertEquals("duplicates", MainActivity.extractRouteFromIntent(legacy))
    }

    @Test
    fun duplicatesViewModelRulePresetProtectsAllowlistedFolders() {
        val protectedPath = "/storage/emulated/0/DCIM/Camera/IMG_001.jpg"
        val downloadPath = "/storage/emulated/0/Download/IMG_001 (1).jpg"
        val protectedSet = setOf("DCIM/Camera")

        assertTrue(DuplicatesViewModel.isPathProtected(protectedPath, protectedSet))
        assertFalse(DuplicatesViewModel.isPathProtected(downloadPath, protectedSet))

        val protectedFile = MediaFile(
            path = protectedPath,
            name = "IMG_001.jpg",
            sizeBytes = 5_000_000L,
            modifiedMs = 1_700_000_000L,
            category = MediaCategory.IMAGE,
            extension = "jpg",
            mime = "image/jpeg"
        )
        val duplicateDownload = MediaFile(
            path = downloadPath,
            name = "IMG_001 (1).jpg",
            sizeBytes = 1_200_000L,
            modifiedMs = 1_700_005_000L,
            category = MediaCategory.IMAGE,
            extension = "jpg",
            mime = "image/jpeg"
        )
        val group = DuplicateGroupUi(
            id = 42L,
            matchType = MatchType.EXACT_CONTENT,
            score = 1.0f,
            category = MediaCategory.IMAGE,
            files = listOf(
                MemberUi(file = protectedFile, recommendedKeep = false, reason = "Larger"),
                MemberUi(file = duplicateDownload, recommendedKeep = true, reason = "Smaller")
            ),
            reclaimableBytes = 1_200_000L
        )

        val overrides = DuplicatesViewModel.computePresetKeepOverrides(
            groups = listOf(group),
            preset = DuplicateRulePreset.SPACE_SAVER,
            protectedFolders = protectedSet
        )
        assertEquals(true, overrides[protectedPath])
    }

    @Test
    fun polishedCompactPhoneAndLargeFontComponentsRenderWithoutOverflowCrash() {
        val fileA = MediaFile(
            path = "/storage/emulated/0/Music/VeryLongTrackNameThatCouldOverflowNarrowScreens.flac",
            name = "VeryLongTrackNameThatCouldOverflowNarrowScreens.flac",
            sizeBytes = 42_000_000L,
            modifiedMs = 1_730_000_000L,
            category = MediaCategory.AUDIO,
            extension = "flac",
            mime = "audio/flac",
            bitrateKbps = 1411,
            durationMs = 180_000L
        )
        val fileB = fileA.copy(
            path = "/storage/emulated/0/Download/VeryLongTrackNameCopy.mp3",
            name = "VeryLongTrackNameCopy.mp3",
            extension = "mp3",
            bitrateKbps = 128
        )
        val synthTrack = SynthesizedTrack(
            title = "Midnight Ambient Cascade With Extra Long Title",
            artist = "Safai Synth",
            genre = "Ambient Drone",
            description = "Warm evolving analog drone",
            bpm = 78,
            musicalKey = "D Minor",
            wavFile = File(tempFolder.root, "preview.wav"),
            uri = android.net.Uri.EMPTY,
            durationSeconds = 30,
            isSavedToDevice = true
        )

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)
            ) {
                SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        DualSynchronizedWaveformScrubber(
                            fileA = fileA,
                            fileB = fileB,
                            activeTrackIndex = 0,
                            progressMs = 15_000L,
                            durationMs = 180_000L,
                            isPlaying = false,
                            loopEnabled = true,
                            loopStartMs = 5_000L,
                            loopEndMs = 25_000L,
                            onSeek = {},
                            onSelectTrack = {}
                        )
                        PhotoQualityBadge(filePath = "/does/not/exist.jpg")
                        SoundTrackPreviewCard(
                            track = synthTrack,
                            isPlaying = false,
                            playbackPositionMs = 5_000L,
                            durationMs = 30_000L,
                            onSeekRatio = {},
                            onTogglePlayPause = {},
                            onSaveToDevice = {}
                        )
                        SettingsAppearanceCard(
                            settings = AppSettings(reduceMotion = true),
                            onUpdateSettings = {},
                            onRestoreTips = {},
                            onReplaySafetyTour = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Midnight Ambient Cascade With Extra Long Title")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Saved")[0].assertIsDisplayed()
        composeTestRule.onNodeWithText("Theme Mode").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun glanceWidgetFollowsSystemLightAndDarkTheme() = runBlocking {
        val dayCfg = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
        val nightCfg = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val dayCtx = context.createConfigurationContext(dayCfg)
        val nightCtx = context.createConfigurationContext(nightCfg)

        val dayColors = resolveWidgetColors(dayCtx)
        val nightColors = resolveWidgetColors(nightCtx)

        assertFalse(dayColors.isDark)
        assertTrue(nightColors.isDark)
        assertNotEquals(dayColors.surface.getColor(dayCtx), nightColors.surface.getColor(nightCtx))
        assertNotEquals(dayColors.onSurface.getColor(dayCtx), nightColors.onSurface.getColor(nightCtx))
    }

    @Test
    fun nullSafeDetectorsAndHashersHandleInvalidAndContentUriSafely() {
        val missingContentPath = "content://media/external/images/media/999999"
        assertNull(PerceptualHash.dHash(missingContentPath, context = null, uri = missingContentPath))
        assertNull(AudioFingerprint.compute(missingContentPath, durationMs = 10_000L, context = null, uri = missingContentPath))
        assertNull(VideoSimilarityMatcher.computeSignature(missingContentPath, context = null, uri = missingContentPath))
        assertNull(DocumentSimilarity.computeSimHash(missingContentPath, ext = "pdf", context = null, uri = missingContentPath))
        val badMedia = MediaFile(
            path = missingContentPath,
            name = "missing.jpg",
            sizeBytes = 512L,
            modifiedMs = 1_700_000_000L,
            category = MediaCategory.IMAGE,
            extension = "jpg",
            mime = "image/jpeg",
            uri = missingContentPath
        )
        assertNull(CorruptMediaDetector.inspectFile(badMedia, context = null))
    }

    @Test
    fun nanoBananaArtworkAndModularHubScreensRenderWithoutCrash() {
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    CleanHubContent(
                        stats = null,
                        isScanning = false,
                        onSmartClean = {},
                        onNavigateToDuplicates = {},
                        onNavigateToPhotoAudit = {},
                        onNavigateToJunk = {},
                        onNavigateToQuickFolders = {},
                        onNavigateToSocialCleaner = {},
                        onNavigateToApkInspector = {},
                        onNavigateToScan = {},
                        modifier = Modifier.weight(1f)
                    )
                    ToolsHubContent(
                        stats = null,
                        settings = AppSettings(reduceMotion = true),
                        vaultCount = 2,
                        activeRulesCount = 1,
                        onNavigateToPrivateVault = {},
                        onNavigateToCompressor = {},
                        onNavigateToStudio = {},
                        onNavigateToRecycleBin = {},
                        onNavigateToSmartRules = {},
                        onNavigateToCleanupHistory = {},
                        onNavigateToSettings = {},
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clean_hub_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_hub_privacy_card").assertIsDisplayed()
    }
}
