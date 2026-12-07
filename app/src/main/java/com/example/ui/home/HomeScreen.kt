package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.ai.AdvisorTargetTool
import com.example.data.db.ScannedFileEntity
import com.example.data.scan.ScanState
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaFile
import com.example.ui.components.CleanupSummaryMilestoneSheet
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.components.FileExplorerDrawer
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickAppearanceSheet
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyTourSheet
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.nav.Route
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToDuplicates: (String?) -> Unit,
    onNavigateToJunk: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToCompressor: () -> Unit = {},
    onNavigateToSocialCleaner: () -> Unit = {},
    onNavigateToPhotoAudit: () -> Unit = {},
    onNavigateToPrivateVault: () -> Unit = {},
    onNavigateToApkInspector: () -> Unit = {},
    onNavigateToQuickFolders: () -> Unit = {},
    onNavigateToRoute: (Route) -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    autoOpenSmartClean: Boolean = false,
    onConsumeAutoSmartClean: () -> Unit = {},
    autoStartScan: Boolean = false,
    onConsumeAutoStartScan: () -> Unit = {},
    autoFocusSearch: Boolean = false,
    onConsumeAutoFocusSearch: () -> Unit = {},
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            HomeViewModel(
                context = c.context,
                statsRepository = c.statsRepository,
                settingsRepository = c.settingsRepository,
                smartCleanUseCase = c.smartCleanUseCase,
                scannedFileDao = c.database.scannedFileDao(),
                trashUseCase = c.trashUseCase,
                vaultRepository = c.vaultRepository,
                fileRepository = c.fileRepository,
                geminiAdvisorService = c.geminiAdvisorService,
                diagnostics = c.diagnosticsLogger,
                computeStorageDiffUseCase = c.computeStorageDiffUseCase,
                screenshotOcrDao = c.database.screenshotOcrDao(),
                scanCheckpointDao = c.database.scanCheckpointDao()
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val focusManager = LocalFocusManager.current
    val haptics = rememberSafaiHaptics()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val smartPlan by viewModel.smartPlan.collectAsStateWithLifecycle()
    val isSmartCleaning by viewModel.isSmartCleaning.collectAsStateWithLifecycle()
    val scannedFolder by viewModel.scannedFolder.collectAsStateWithLifecycle()
    val hasExternalChanges by viewModel.hasExternalChanges.collectAsStateWithLifecycle()
    val cleanupSummary by viewModel.cleanupSummary.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val aiAdvisorState by viewModel.aiAdvisorState.collectAsStateWithLifecycle()
    val storageDiff by viewModel.storageDiff.collectAsStateWithLifecycle()
    val bloatAnomalies by viewModel.bloatAnomalies.collectAsStateWithLifecycle()
    val activeCheckpoint by viewModel.activeCheckpoint.collectAsStateWithLifecycle()
    val selectedScanProfile by viewModel.selectedScanProfile.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchActive by viewModel.searchActive.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val toolSearchMatches by viewModel.toolSearchMatches.collectAsStateWithLifecycle()
    val ocrSearchMatches by viewModel.ocrSearchMatches.collectAsStateWithLifecycle()
    val simulationReport by viewModel.simulationReport.collectAsStateWithLifecycle()
    val previewOcrEntry by viewModel.previewOcrEntry.collectAsStateWithLifecycle()
    val pagedSearchResults = if (searchActive || searchQuery.isNotEmpty()) {
        viewModel.pagedSearchResults.collectAsLazyPagingItems()
    } else null

    val isDark = LocalIsDarkTheme.current
    val palette = LocalAccentPalette.current

    var storageMode by remember { mutableStateOf(StorageAccess.mode(context)) }
    var showPermissionCard by remember { mutableStateOf(storageMode == StorageAccess.Mode.NONE) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showScanMenu by remember { mutableStateOf(false) }
    var showUnreadableDialog by remember { mutableStateOf(false) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showExplorerDrawer by remember { mutableStateOf(false) }
    var explorerStartPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var explorerMoveMode by remember { mutableStateOf(false) }
    var categoriesExpanded by rememberSaveable { mutableStateOf(false) }
    var insightsExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingGuardAction by remember { mutableStateOf<Pair<HealthGuardReport, () -> Unit>?>(null) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    var showToolCustomizerSheet by remember { mutableStateOf(false) }
    var pendingSimulationPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCloudAiConsentDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = searchActive) {
        viewModel.setSearchActive(false)
        focusManager.clearFocus()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, stats?.lastScanAt) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                storageMode = StorageAccess.mode(context)
                showPermissionCard = storageMode == StorageAccess.Mode.NONE
                viewModel.checkExternalChanges(stats?.lastScanAt)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val triggerScan = {
        val folder = scannedFolder
        if (folder != null) viewModel.scanFolder(folder) else viewModel.requestScan()
    }

    val runWithGuard: (() -> Unit) -> Unit = { action ->
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) action() else pendingGuardAction = report to action
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { triggerScan() }

    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { viewModel.refreshStats() }

    LaunchedEffect(autoOpenSmartClean) {
        if (autoOpenSmartClean) {
            onConsumeAutoSmartClean()
            runWithGuard { viewModel.prepareSmartPlan() }
        }
    }

    LaunchedEffect(autoStartScan) {
        if (autoStartScan) {
            onConsumeAutoStartScan()
            runWithGuard { triggerScan() }
        }
    }

    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            onConsumeAutoFocusSearch()
            viewModel.setSearchActive(true)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val todaySubtitle = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.app_name),
        subtitle = todaySubtitle,
        overflowActions = listOf(
            TopBarOverflowAction(
                id = "toggle_theme",
                label = if (isDark) "Switch to Light Mode" else "Switch to Dark Mode",
                icon = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                onClick = { viewModel.toggleDarkLight(isDark) }
            ),
            TopBarOverflowAction(
                id = "appearance",
                label = "Appearance & Colors",
                icon = Icons.Rounded.Palette,
                onClick = { showAppearanceSheet = true }
            )
        ),
        actions = {
            IconButton(
                onClick = onNavigateToRecycleBin,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("open_recycle_bin_btn")
            ) {
                val count = stats?.trashCount ?: 0
                if (count > 0) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                Text(count.toString())
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Recycle Bin",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Recycle Bin",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            viewModel.refreshStats()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier.safaiKeyboardShortcuts(
            onFind = { viewModel.setSearchActive(true) },
            onEscape = {
                if (searchActive) {
                    viewModel.setSearchActive(false)
                    focusManager.clearFocus()
                }
            },
            isTextInputActive = { searchActive || previewingFile != null }
        )
    ) { contentModifier ->
        val handleAiAction: (AdvisorTargetTool) -> Unit = { tool ->
            when (tool) {
                AdvisorTargetTool.SMART_CLEAN -> runWithGuard { viewModel.prepareSmartPlan() }
                AdvisorTargetTool.DUPLICATES -> onNavigateToDuplicates(null)
                AdvisorTargetTool.JUNK -> onNavigateToJunk()
                AdvisorTargetTool.QUICK_FOLDERS -> onNavigateToQuickFolders()
                AdvisorTargetTool.APK_INSPECTOR -> onNavigateToApkInspector()
                AdvisorTargetTool.SOCIAL_CLEANER -> onNavigateToSocialCleaner()
                AdvisorTargetTool.COMPRESSOR -> onNavigateToCompressor()
            }
        }

        val addSearchAndBanners: LazyListScope.() -> Unit = {
            addHomeSearchSection(
                searchQuery = searchQuery,
                searchFilter = searchFilter,
                searchActive = searchActive,
                searchResults = searchResults,
                toolSearchMatches = toolSearchMatches,
                ocrSearchMatches = ocrSearchMatches,
                pagedSearchResults = pagedSearchResults,
                hasScannedBefore = stats?.lastScanAt != null,
                focusManager = focusManager,
                haptics = haptics,
                onQueryChange = viewModel::setSearchQuery,
                onSetSearchActive = viewModel::setSearchActive,
                onSelectFilter = viewModel::setSearchFilter,
                onResetFilters = viewModel::resetSearchFilters,
                onNavigateToRoute = onNavigateToRoute,
                onPrepareSmartClean = { runWithGuard { viewModel.prepareSmartPlan() } },
                onPreviewFile = { media ->
                    viewModel.loadPreviewOcr(media.path)
                    previewingFile = media
                },
                onVaultItem = { entity ->
                    viewModel.vaultSearchItem(entity) { onShowSnackbar(it) }
                },
                onTrashItem = { entity ->
                    viewModel.trashSearchItemWithIds(entity) { msg, ids ->
                        if (ids.isNotEmpty()) {
                            onShowSnackbarWithAction(msg, "Undo") {
                                viewModel.undoTrash(ids) { restoredMsg -> onShowSnackbar(restoredMsg) }
                            }
                        } else {
                            onShowSnackbar(msg)
                        }
                    }
                },
                searchFocusRequester = searchFocusRequester
            )
        }

        val addOverviewPrimary: LazyListScope.() -> Unit = {
            addHomeOverviewPrimary(
                context = context,
                stats = stats,
                scanHistory = scanHistory,
                scanState = scanState,
                settings = settings,
                isSmartCleaning = isSmartCleaning,
                scannedFolder = scannedFolder,
                hasExternalChanges = hasExternalChanges,
                selectedScanProfile = selectedScanProfile,
                showPermissionUpgradeBanner = HomeViewModel.shouldShowPermissionUpgradePrompt(storageMode, stats, settings),
                aiAdvisorState = aiAdvisorState,
                storageDiff = storageDiff,
                bloatAnomalies = bloatAnomalies,
                activeCheckpoint = activeCheckpoint,
                showPermissionCard = showPermissionCard,
                showScanMenu = showScanMenu,
                isDark = isDark,
                palette = palette,
                insightsExpanded = insightsExpanded,
                onToggleInsights = { insightsExpanded = !insightsExpanded },
                onSetShowScanMenu = { showScanMenu = it },
                onSelectScanProfile = viewModel::selectScanProfile,
                onDismissPermissionUpgradeBanner = {
                    stats?.lastScanAt?.let { viewModel.dismissPermissionUpgradePrompt(it) }
                },
                onShowFolderDialog = { showFolderDialog = true },
                onShowUnreadableDialog = { showUnreadableDialog = true },
                onRequestPermission = {
                    val outcome = SafeFileActions.openSystemIntent(
                        context = context,
                        primaryIntent = StorageAccess.allFilesIntent(context),
                        fallbackIntent = StorageAccess.appDetailsIntent(context),
                        diagnostics = appContainer.diagnosticsLogger
                    )
                    if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                },
                onOpenAppDetails = {
                    val outcome = SafeFileActions.openSystemIntent(
                        context = context,
                        primaryIntent = StorageAccess.appDetailsIntent(context),
                        diagnostics = appContainer.diagnosticsLogger
                    )
                    if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                },
                onRequestScan = { viewModel.requestScan() },
                onForceFullScan = { viewModel.forceFullScan() },
                onTriggerScanWithNotifCheck = {
                    runWithGuard {
                        if (hasPostNotificationsPermission(context)) {
                            triggerScan()
                        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            triggerScan()
                        }
                    }
                },
                onCancelScan = viewModel::cancelScan,
                onPrepareSmartPlan = { runWithGuard { viewModel.prepareSmartPlan() } },
                onDismissLowSpaceAlert = viewModel::dismissLowSpaceAlertFor24h,
                onResumeInterruptedScan = { runWithGuard { viewModel.resumeInterruptedScan() } },
                onDiscardCheckpoint = viewModel::discardCheckpoint,
                onExploreStorage = {
                    explorerStartPaths = emptySet()
                    explorerMoveMode = false
                    showExplorerDrawer = true
                },
                onSelectSavingsGoal = viewModel::setSavingsGoalBytes,
                onAnalyzeAi = {
                    if (settings.cloudAiEnabled) viewModel.analyzeWithAi() else showCloudAiConsentDialog = true
                },
                onAiAction = handleAiAction,
                onNavigateToJunk = onNavigateToJunk,
                onNavigateToStorage = onNavigateToStorage,
                onNavigateToQuickFolders = onNavigateToQuickFolders,
                onNavigateToDuplicates = onNavigateToDuplicates,
                onNavigateToRoute = onNavigateToRoute
            )
        }

        val addToolsAndHistorySecondary: LazyListScope.() -> Unit = {
            addHomeToolsAndHistorySecondary(
                stats = stats,
                scanHistory = scanHistory,
                settings = settings,
                categoriesExpanded = categoriesExpanded,
                isDark = isDark,
                palette = palette,
                haptics = haptics,
                onToggleCategories = { categoriesExpanded = !categoriesExpanded },
                onDismissTip = viewModel::dismissTip,
                onShowCustomizer = { showToolCustomizerSheet = true },
                onResetHomeTools = viewModel::resetHomeTools,
                onOpenExplorer = {
                    explorerStartPaths = emptySet()
                    explorerMoveMode = false
                    showExplorerDrawer = true
                },
                onNavigateToDuplicates = onNavigateToDuplicates,
                onNavigateToJunk = onNavigateToJunk,
                onNavigateToStorage = onNavigateToStorage,
                onNavigateToRecycleBin = onNavigateToRecycleBin,
                onNavigateToStudio = onNavigateToStudio,
                onNavigateToCompressor = onNavigateToCompressor,
                onNavigateToSocialCleaner = onNavigateToSocialCleaner,
                onNavigateToPhotoAudit = onNavigateToPhotoAudit,
                onNavigateToPrivateVault = onNavigateToPrivateVault,
                onNavigateToApkInspector = onNavigateToApkInspector,
                onNavigateToQuickFolders = onNavigateToQuickFolders,
                onNavigateToRoute = onNavigateToRoute
            )
        }

        TwoPaneSplitLayout(
            modifier = contentModifier,
            primaryWeight = 0.46f,
            secondaryWeight = 0.54f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl),
                    content = addOverviewPrimary
                )
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl)
                ) {
                    addSearchAndBanners()
                    addToolsAndHistorySecondary()
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl)
                ) {
                    addSearchAndBanners()
                    addOverviewPrimary()
                    addToolsAndHistorySecondary()
                }
            }
        )
    }

    val runSmartCleanWithSnackbar: (Set<String>) -> Unit = { selectedPaths ->
        viewModel.executeSmartClean(selectedPaths) { batch ->
            haptics.celebrate()
            if (batch.failed.isNotEmpty() && batch.succeeded.isEmpty()) {
                onShowSnackbar("Could not clean: ${batch.failed.first()}")
            } else if (batch.succeeded.isNotEmpty()) {
                val ids = batch.succeeded.map { it.id }
                onShowSnackbarWithAction("Cleaned ${Formatters.formatBytes(batch.bytes)} safely", "Undo") {
                    viewModel.undoTrash(ids) { restoredMsg -> onShowSnackbar(restoredMsg) }
                }
            } else {
                onShowSnackbar("Cleaned ${Formatters.formatBytes(batch.bytes)} successfully")
            }
        }
    }

    smartPlan?.let { plan ->
        if (simulationReport == null) {
            SmartCleanPlanSheet(
                plan = plan,
                hasScannedOnce = stats?.lastScanAt != null,
                onConfirm = runSmartCleanWithSnackbar,
                onScanNow = {
                    viewModel.clearSmartPlan()
                    triggerScan()
                },
                onDismiss = { viewModel.clearSmartPlan() },
                onSimulate = { selectedPaths ->
                    haptics.tap()
                    pendingSimulationPaths = selectedPaths
                    viewModel.simulateSmartPlan(selectedPaths)
                }
            )
        }
    }

    simulationReport?.let { report ->
        SmartSimulationSheet(
            report = report,
            onConfirmExecute = {
                viewModel.dismissSimulation()
                runSmartCleanWithSnackbar(pendingSimulationPaths)
            },
            onDismiss = { viewModel.dismissSimulation() }
        )
    }

    if (showFolderDialog) {
        SelectFolderScanDialog(
            onScanFolder = { target ->
                showFolderDialog = false
                viewModel.scanFolder(target)
            },
            onDismiss = { showFolderDialog = false }
        )
    }

    if (showUnreadableDialog) {
        val issues by produceState<List<String>>(initialValue = emptyList()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                viewModel.readScanIssues()
            }
        }
        UnreadableFilesDialog(
            issues = issues,
            onDismiss = { showUnreadableDialog = false }
        )
    }

    if (showAppearanceSheet) {
        QuickAppearanceSheet(
            settings = settings,
            onSelectThemeMode = viewModel::setThemeMode,
            onSelectLightSurfaceStyle = viewModel::setLightSurfaceStyle,
            onUpdateNightHours = viewModel::setNightHours,
            onSelectPalette = viewModel::setAccentPalette,
            onToggleAmoled = viewModel::setAmoledBlack,
            onToggleDynamicColor = viewModel::setDynamicColor,
            onToggleBatterySaverDark = viewModel::setAutoDarkOnBatterySaver,
            onSelectFontScale = viewModel::setFontScalePreset,
            onToggleHighContrast = viewModel::setHighContrastMode,
            onDismiss = { showAppearanceSheet = false }
        )
    }

    cleanupSummary?.let { summary ->
        CleanupSummaryMilestoneSheet(
            freedThisRunBytes = summary.freedThisRunBytes,
            filesCleanedCount = summary.filesCount,
            totalFreedBytes = summary.totalFreedBytes,
            unlockedMilestone = summary.unlockedMilestone,
            onDismiss = { viewModel.dismissCleanupSummary() }
        )
    }

    pendingGuardAction?.let { (report, action) ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                pendingGuardAction = null
                val outcome = SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onContinueAnyway = {
                pendingGuardAction = null
                action()
            },
            onDismiss = { pendingGuardAction = null }
        )
    }

    previewingFile?.let { file ->
        val matchedEntity = searchResults.firstOrNull { it.path == file.path }
        val matchedOcr = ocrSearchMatches.firstOrNull { it.path == file.path }
            ?: previewOcrEntry?.takeIf { it.path == file.path }
        val ocrTags = matchedOcr?.detectedTagsCsv
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        FilePreviewSheet(
            file = file,
            onDismiss = {
                previewingFile = null
                viewModel.loadPreviewOcr(null)
            },
            ocrTextSnippet = matchedOcr?.extractedText,
            ocrTags = ocrTags,
            onOpen = {
                val outcome = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, file.uri)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onShare = {
                val outcome = SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, file.uri)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onRename = matchedEntity?.let { entity ->
                { newName -> viewModel.renameSearchItem(entity, newName) { onShowSnackbar(it) } }
            },
            onLockInVault = matchedEntity?.let { entity ->
                { viewModel.vaultSearchItem(entity) { onShowSnackbar(it) } }
            },
            onMoveToTrash = matchedEntity?.let { entity ->
                {
                    viewModel.trashSearchItemWithIds(entity) { msg, ids ->
                        if (ids.isNotEmpty()) {
                            onShowSnackbarWithAction(msg, "Undo") {
                                viewModel.undoTrash(ids) { restoredMsg -> onShowSnackbar(restoredMsg) }
                            }
                        } else {
                            onShowSnackbar(msg)
                        }
                    }
                }
            }
        )
    }

    if (showExplorerDrawer) {
        FileExplorerDrawer(
            preselectedPaths = explorerStartPaths,
            initialMoveMode = explorerMoveMode,
            onDismiss = { showExplorerDrawer = false },
            onShareFiles = { files ->
                val outcome = SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onMoveFiles = { paths, targetDir ->
                viewModel.moveFilesToDirectory(paths, targetDir) { res ->
                    if (res.movedPairs.isNotEmpty()) {
                        onShowSnackbarWithAction("Moved ${res.movedPairs.size} file(s) to ${targetDir.name}", "Undo") {
                            viewModel.undoMove(res.movedPairs) { restored -> onShowSnackbar("Moved back $restored file(s)") }
                        }
                    } else if (res.failed.isNotEmpty()) {
                        onShowSnackbar(res.failed.first())
                    }
                }
            },
            onTrashPaths = { paths ->
                viewModel.trashPathsWithIds(paths) { count, ids ->
                    if (ids.isNotEmpty()) {
                        onShowSnackbarWithAction("Moved $count file(s) to Recycle Bin", "Undo") {
                            viewModel.undoTrash(ids) { restoredMsg -> onShowSnackbar(restoredMsg) }
                        }
                    } else {
                        onShowSnackbar("No files were moved to Recycle Bin")
                    }
                }
            },
            onOpenFile = { file ->
                val outcome = SafeFileActions.openFile(context, file, null, appContainer.diagnosticsLogger)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            }
        )
    }

    if (showToolCustomizerSheet) {
        HomeToolCustomizerSheet(
            order = settings.homeToolOrder,
            hiddenTools = settings.hiddenHomeTools,
            onUpdateTools = viewModel::updateHomeTools,
            onResetDefaults = viewModel::resetHomeTools,
            onDismiss = { showToolCustomizerSheet = false }
        )
    }

    if (settings.onboardingDone && !settings.safetyTourCompleted) {
        SafetyTourSheet(
            onFinish = {
                viewModel.completeSafetyTour()
                onShowSnackbar("Safety guardrails confirmed")
            },
            onDismiss = viewModel::completeSafetyTour
        )
    }

    if (showCloudAiConsentDialog) {
        CloudAiConsentDialog(
            featureTitle = "Analyze Storage with Cloud AI",
            sharedDataSummary = "Sends aggregate storage totals (free/total bytes, duplicate count, junk bytes, health score) and up to 6 largest file names to Gemini. File contents are never uploaded.",
            onAllowAndContinue = {
                showCloudAiConsentDialog = false
                coroutineScope.launch {
                    appContainer.settingsRepository.update { s ->
                        s.copy(
                            cloudAiEnabled = true,
                            cloudAiConsentGrantedAtMs = System.currentTimeMillis()
                        )
                    }
                    viewModel.analyzeWithAi()
                }
            },
            onDismiss = { showCloudAiConsentDialog = false }
        )
    }
}
