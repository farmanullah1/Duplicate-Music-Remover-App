package com.example.ui.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.example.core.Formatters
import com.example.core.HealthGuardReport
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrEntity
import com.example.data.settings.AppSettings
import com.example.di.AppContainer
import com.example.domain.model.MediaFile
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.SmartSimulationReport
import com.example.ui.components.CleanupSummaryMilestoneSheet
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.components.FileExplorerDrawer
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickAppearanceSheet
import com.example.ui.components.SafetyTourSheet
import com.example.ui.theme.SafaiHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun HomeOverlaysHost(
    context: Context,
    appContainer: AppContainer,
    viewModel: HomeViewModel,
    haptics: SafaiHaptics,
    coroutineScope: CoroutineScope,
    settings: AppSettings,
    hasScannedOnce: Boolean,
    smartPlan: SmartPlan?,
    simulationReport: SmartSimulationReport?,
    pendingSimulationPaths: Set<String>,
    onUpdatePendingSimulationPaths: (Set<String>) -> Unit,
    showFolderDialog: Boolean,
    onDismissFolderDialog: () -> Unit,
    showUnreadableDialog: Boolean,
    onDismissUnreadableDialog: () -> Unit,
    showAppearanceSheet: Boolean,
    onDismissAppearanceSheet: () -> Unit,
    cleanupSummary: CleanupSummaryInfo?,
    pendingGuardAction: Pair<HealthGuardReport, () -> Unit>?,
    onClearPendingGuardAction: () -> Unit,
    previewingFile: MediaFile?,
    onDismissPreviewingFile: () -> Unit,
    searchResults: List<ScannedFileEntity>,
    ocrSearchMatches: List<ScreenshotOcrEntity>,
    previewOcrEntry: ScreenshotOcrEntity?,
    showExplorerDrawer: Boolean,
    explorerStartPaths: Set<String>,
    explorerMoveMode: Boolean,
    onDismissExplorerDrawer: () -> Unit,
    showToolCustomizerSheet: Boolean,
    onDismissToolCustomizerSheet: () -> Unit,
    showCloudAiConsentDialog: Boolean,
    onDismissCloudAiConsentDialog: () -> Unit,
    onTriggerScan: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    onNavigateToExactDuplicates: () -> Unit = {},
    onNavigateToJunk: () -> Unit = {},
    onNavigateToApkInspector: () -> Unit = {},
    onNavigateToQuickFolders: () -> Unit = {},
    onNavigateToSocialCleaner: () -> Unit = {}
) {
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

    val drillDown: (() -> Unit) -> Unit = { navigate ->
        haptics.tap()
        viewModel.dismissSimulation()
        viewModel.clearSmartPlan()
        navigate()
    }

    smartPlan?.let { plan ->
        if (simulationReport == null) {
            SmartCleanPlanSheet(
                plan = plan,
                hasScannedOnce = hasScannedOnce,
                onConfirm = runSmartCleanWithSnackbar,
                onScanNow = {
                    viewModel.clearSmartPlan()
                    onTriggerScan()
                },
                onDismiss = { viewModel.clearSmartPlan() },
                onSimulate = { selectedPaths ->
                    haptics.tap()
                    onUpdatePendingSimulationPaths(selectedPaths)
                    viewModel.simulateSmartPlan(selectedPaths)
                },
                onReviewDuplicates = { drillDown(onNavigateToExactDuplicates) },
                onReviewJunk = { drillDown(onNavigateToJunk) },
                onReviewApks = { drillDown(onNavigateToApkInspector) },
                onReviewQuickFolders = { drillDown(onNavigateToQuickFolders) },
                onReviewSocial = { drillDown(onNavigateToSocialCleaner) }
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
            onDismiss = { viewModel.dismissSimulation() },
            onInspectBucket = { bucketId ->
                when (bucketId) {
                    "duplicates" -> drillDown(onNavigateToExactDuplicates)
                    "junk" -> drillDown(onNavigateToJunk)
                    "apks" -> drillDown(onNavigateToApkInspector)
                    "quick_folders" -> drillDown(onNavigateToQuickFolders)
                    "social" -> drillDown(onNavigateToSocialCleaner)
                }
            }
        )
    }

    if (showFolderDialog) {
        SelectFolderScanDialog(
            onScanFolder = { target ->
                onDismissFolderDialog()
                viewModel.scanFolder(target)
            },
            onDismiss = onDismissFolderDialog
        )
    }

    if (showUnreadableDialog) {
        val issues by produceState<List<String>>(initialValue = emptyList()) {
            value = withContext(Dispatchers.IO) {
                viewModel.readScanIssues()
            }
        }
        UnreadableFilesDialog(
            issues = issues,
            onDismiss = onDismissUnreadableDialog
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
            onDismiss = onDismissAppearanceSheet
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
                onClearPendingGuardAction()
                val outcome = SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onContinueAnyway = {
                onClearPendingGuardAction()
                action()
            },
            onDismiss = onClearPendingGuardAction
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
                onDismissPreviewingFile()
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
            onDismiss = onDismissExplorerDrawer,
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
            onDismiss = onDismissToolCustomizerSheet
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
                onDismissCloudAiConsentDialog()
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
            onDismiss = onDismissCloudAiConsentDialog
        )
    }
}
