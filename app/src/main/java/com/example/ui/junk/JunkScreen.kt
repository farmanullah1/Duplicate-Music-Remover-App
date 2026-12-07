package com.example.ui.junk

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JunkScreen(
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onNavigateToApkInspector: () -> Unit = {},
    onNavigateToQuickFolders: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    viewModel: JunkViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            JunkViewModel(
                junkScanner = c.junkScanner,
                fileOps = c.fileOps,
                trashUseCase = c.trashUseCase,
                recycleBinManager = c.recycleBinManager,
                scanSessionDao = c.database.scanSessionDao(),
                settingsRepository = c.settingsRepository,
                statsRepository = c.statsRepository,
                fileRepository = c.fileRepository,
                diagnostics = c.diagnosticsLogger,
                scannedFileDao = c.database.scannedFileDao(),
                safeCleanupUseCase = c.safeCleanupUseCase,
                cleanupHistoryRepository = c.cleanupHistoryRepository
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val scanningDir by viewModel.currentScanningDir.collectAsStateWithLifecycle()
    val categories by viewModel.junkCategories.collectAsStateWithLifecycle()
    val selectedKinds by viewModel.selectedKinds.collectAsStateWithLifecycle()
    val largeFiles by viewModel.largeFiles.collectAsStateWithLifecycle()
    val selectedLargeFiles by viewModel.selectedLargeFiles.collectAsStateWithLifecycle()
    val cleanResult by viewModel.cleanResult.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val pagedLargeFiles = viewModel.pagedLargeFiles.collectAsLazyPagingItems()

    var largeThresholdMb by remember { mutableIntStateOf(settings.largeFileThresholdMb) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showConfirmLargeFilesDialog by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<com.example.core.HealthGuardReport?>(null) }
    var previewingLargeFile by remember { mutableStateOf<MediaFile?>(null) }

    val hasFullAccess = StorageAccess.mode(context) == StorageAccess.Mode.FULL

    fun requestJunkScan() {
        val report = com.example.core.PermissionHealthGuard.inspect(context)
        if (report.level == com.example.core.HealthGuardLevel.READY) {
            viewModel.scanJunk()
        } else {
            guardReport = report
        }
    }

    LaunchedEffect(selectedTab, largeThresholdMb) {
        if (selectedTab == 1 && largeFiles.isEmpty()) {
            viewModel.loadLargeFiles(largeThresholdMb)
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_junk),
        subtitle = if (selectedTab == 0 && categories.isNotEmpty()) {
            "${Formatters.formatBytes(categories.sumOf { it.totalBytes })} detected"
        } else if (selectedTab == 1 && largeFiles.isNotEmpty()) {
            "${largeFiles.size} files ≥ $largeThresholdMb MB"
        } else null,
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            if (selectedTab == 0) requestJunkScan() else viewModel.loadLargeFiles(largeThresholdMb)
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        topContent = {
            val cleanupLabel = stringResource(R.string.junk_tab_cleanup)
            val largeLabel = stringResource(R.string.junk_tab_large)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                GlassSegmentedControl(
                    options = listOf(0 to cleanupLabel, 1 to largeLabel),
                    selectedId = selectedTab,
                    onSelect = { tab ->
                        selectedTab = tab
                        if (tab == 1) viewModel.loadLargeFiles(largeThresholdMb)
                    },
                    modifier = Modifier.testTag("junk_segmented_tabs")
                )
            }
        },
        bottomBar = {
            if (selectedTab == 0 && categories.isNotEmpty()) {
                val selectedBytes = categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
                val selectedCount = categories.filter { it.kind in selectedKinds }.sumOf { it.items.size }
                if (selectedBytes > 0 || selectedCount > 0) {
                    SelectionBottomBar(
                        count = selectedCount,
                        size = selectedBytes,
                        onClear = { viewModel.clearSelectedKinds() },
                        onDelete = { showConfirmDialog = true },
                        label = "Clean"
                    )
                }
            } else if (selectedTab == 1 && selectedLargeFiles.isNotEmpty()) {
                val knownSizes = remember(largeFiles, pagedLargeFiles.itemCount) {
                    buildMap<String, Long> {
                        largeFiles.forEach { put(it.path, it.sizeBytes) }
                        for (i in 0 until pagedLargeFiles.itemCount) {
                            pagedLargeFiles.peek(i)?.let { put(it.path, it.sizeBytes) }
                        }
                    }
                }
                val selectedBytes = selectedLargeFiles.sumOf { p -> knownSizes[p] ?: 0L }
                SelectionBottomBar(
                    count = selectedLargeFiles.size,
                    size = selectedBytes,
                    onClear = { viewModel.clearSelectedLargeFiles() },
                    onDelete = { showConfirmLargeFilesDialog = true },
                    label = "To Trash"
                )
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = {
                if (selectedTab == 1) {
                    val paths = if (pagedLargeFiles.itemCount > 0) {
                        (0 until pagedLargeFiles.itemCount).mapNotNull { pagedLargeFiles.peek(it)?.path }
                    } else {
                        largeFiles.map { it.path }
                    }
                    viewModel.selectAllLargeFiles(paths)
                }
            },
            onDeleteSelection = {
                if (selectedTab == 1 && selectedLargeFiles.isNotEmpty()) {
                    showConfirmLargeFilesDialog = true
                }
            },
            onEscape = {
                if (selectedTab == 1 && selectedLargeFiles.isNotEmpty()) {
                    viewModel.clearSelectedLargeFiles()
                }
            }
        )
    ) { contentModifier ->
        if (selectedTab == 0) {
            JunkCleanupTabContent(
                context = context,
                appContainer = appContainer,
                hasFullAccess = hasFullAccess,
                isScanning = isScanning,
                scanningDir = scanningDir,
                categories = categories,
                selectedKinds = selectedKinds,
                onRequestJunkScan = ::requestJunkScan,
                onToggleCategory = viewModel::toggleCategory,
                onCleanSingleCategory = { kind, onDone -> viewModel.cleanSingleCategory(kind, onDone) },
                onNavigateToQuickFolders = onNavigateToQuickFolders,
                onNavigateToApkInspector = onNavigateToApkInspector,
                onShowSnackbar = onShowSnackbar,
                modifier = contentModifier
            )
        } else {
            Column(modifier = contentModifier) {
                JunkLargeFilesTabContent(
                    largeFiles = largeFiles,
                    pagedLargeFiles = pagedLargeFiles,
                    selectedLargeFiles = selectedLargeFiles,
                    largeThresholdMb = largeThresholdMb,
                    defaultThresholdMb = settings.largeFileThresholdMb,
                    onSelectThreshold = { threshold ->
                        largeThresholdMb = threshold
                        viewModel.loadLargeFiles(threshold)
                    },
                    onToggleLargeFileSelection = viewModel::toggleLargeFileSelection,
                    onSetLargeFileSelected = viewModel::setLargeFileSelected,
                    onSetLargeFilesSelected = viewModel::setLargeFilesSelected,
                    onSelectAllLargeFiles = viewModel::selectAllLargeFiles,
                    onClearSelectedLargeFiles = viewModel::clearSelectedLargeFiles,
                    onIgnoreFolder = { folder, onDone -> viewModel.ignoreFolder(folder, onDone) },
                    onUndoIgnoreFolder = viewModel::undoIgnoreFolder,
                    onPreviewFile = { previewingLargeFile = it },
                    onShowSnackbarWithAction = onShowSnackbarWithAction
                )
            }
        }
    }

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val res = com.example.core.SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger,
                    errorMessage = "Could not open storage permission settings"
                )
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onContinueAnyway = {
                guardReport = null
                viewModel.scanJunk()
            },
            onDismiss = { guardReport = null }
        )
    }

    previewingLargeFile?.let { file ->
        FilePreviewSheet(
            file = file,
            onDismiss = { previewingLargeFile = null },
            onOpen = {
                val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = com.example.core.SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onRename = { newName ->
                viewModel.renameLargeFile(file.path, newName, largeThresholdMb, onShowSnackbar)
            },
            onMoveToTrash = {
                viewModel.trashLargeFilesWithIds(setOf(file.path)) { count, ids ->
                    val msg = "Moved ${file.name} to Recycle Bin"
                    if (ids.isNotEmpty()) {
                        onShowSnackbarWithAction(msg, "Undo") {
                            viewModel.undoTrash(ids) { restored -> onShowSnackbar("Restored $restored file(s)") }
                        }
                    } else if (count == 0) {
                        onShowSnackbar("Could not move ${file.name}")
                    } else {
                        onShowSnackbar(msg)
                    }
                }
            }
        )
    }

    if (showConfirmLargeFilesDialog) {
        val selectedBytes = largeFiles.filter { it.path in selectedLargeFiles }.sumOf { it.sizeBytes }
        GlassDialog(
            onDismissRequest = { showConfirmLargeFilesDialog = false },
            icon = Icons.Rounded.DeleteSweep,
            title = "Move Large Files to Recycle Bin?",
            text = {
                Text("Move ${selectedLargeFiles.size} selected file(s) (${Formatters.formatBytes(selectedBytes)}) to the Recycle Bin? You can restore them anytime within 30 days.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = selectedLargeFiles
                        showConfirmLargeFilesDialog = false
                        viewModel.trashLargeFilesWithIds(targets) { count, ids ->
                            val msg = "Moved $count large file(s) to Recycle Bin"
                            if (ids.isNotEmpty()) {
                                onShowSnackbarWithAction(msg, "Undo") {
                                    viewModel.undoTrash(ids) { restored -> onShowSnackbar("Restored $restored file(s)") }
                                }
                            } else {
                                onShowSnackbar(msg)
                            }
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Move to Trash") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmLargeFilesDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }

    if (showConfirmDialog) {
        val selectedBytes = categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
        GlassDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = Icons.Rounded.CleaningServices,
            title = "Clean Selected Junk?",
            text = {
                Text(
                    "You are about to free approximately ${Formatters.formatBytes(selectedBytes)}.\n\n" +
                        "Temporary files, cache, and empty folders will be deleted permanently. Any APK files, screenshots, old downloads, or messaging media will be moved safely to your Recycle Bin."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        viewModel.cleanSelectedJunk { res ->
                            val msg = when {
                                res.movedToTrashBytes > 0L && res.permanentlyDeletedBytes > 0L ->
                                    "Moved ${Formatters.formatBytes(res.movedToTrashBytes)} to Recycle Bin · Freed ${Formatters.formatBytes(res.permanentlyDeletedBytes)}"
                                res.movedToTrashBytes > 0L ->
                                    "Moved ${Formatters.formatBytes(res.movedToTrashBytes)} to Recycle Bin"
                                else ->
                                    "Freed ${Formatters.formatBytes(res.freedBytes)} permanently"
                            }
                            onShowSnackbar(msg)
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Clean Now") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }

    cleanResult?.let { res ->
        CleanupSummaryMilestoneSheet(
            freedThisRunBytes = res.freedBytes,
            filesCleanedCount = res.filesCount,
            totalFreedBytes = res.totalFreedBytes,
            unlockedMilestone = res.unlockedMilestone,
            onDismiss = { viewModel.dismissCleanResult() }
        )
    }
}
