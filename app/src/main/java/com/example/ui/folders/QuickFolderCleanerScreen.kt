package com.example.ui.folders

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.cleaner.QuickFolderItem
import com.example.data.cleaner.QuickFolderSource
import com.example.data.cleaner.ZipArchivePreview
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.FastScrollThumb
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.OneTapIgnoreFolderButton
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafaiStickyHeader
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.SelectionBottomBar
import com.example.ui.components.ThumbnailImage
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.dragMultiselect
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickFolderCleanerScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: QuickFolderCleanerViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            QuickFolderCleanerViewModel(
                scanner = c.quickFolderScanner,
                recycleBinManager = c.recycleBinManager,
                trashUseCase = c.trashUseCase,
                scannedFileDao = c.database.scannedFileDao(),
                duplicateDao = c.database.duplicateDao(),
                scanSessionDao = c.database.scanSessionDao(),
                statsRepository = c.statsRepository,
                fileRepository = c.fileRepository,
                settingsRepository = c.settingsRepository,
                diagnostics = c.diagnosticsLogger,
                folderZipArchiver = c.folderZipArchiver,
                secureShredder = c.secureShredder,
                safeCleanupUseCase = c.safeCleanupUseCase
            )
        })
    }
) {
    val context = LocalContext.current
    val c = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var archivePreview by remember { mutableStateOf<ZipArchivePreview?>(null) }
    var previewItem by remember { mutableStateOf<QuickFolderItem?>(null) }

    fun requestScan() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.scan()
        } else {
            guardReport = report
        }
    }

    LaunchedEffect(Unit) {
        if (!uiState.hasScanned) {
            requestScan()
        }
    }

    BackHandler(enabled = uiState.selectedPaths.isNotEmpty()) {
        viewModel.clearSelection()
    }

    val totalVisibleBytes = uiState.visibleItems.sumOf { it.file.sizeBytes }
    val selectedItems = uiState.allItems.filter { it.file.path in uiState.selectedPaths }
    val selectedBytes = selectedItems.sumOf { it.file.sizeBytes }
    val hasActiveFilter = uiState.sourceFilter != QuickFolderSourceFilter.ALL ||
        uiState.ageFilter != QuickFolderAgeFilter.ALL

    fun triggerTrashSelected() {
        viewModel.trashSelected { summary ->
            if (summary.count > 0) {
                val msg = "Moved ${summary.count} file(s) (${Formatters.formatBytes(summary.freedBytes)}) to Recycle Bin"
                if (summary.trashedIds.isNotEmpty()) {
                    onShowSnackbarWithAction(msg, "Undo") {
                        viewModel.undoTrash(summary.trashedIds) { restored ->
                            onShowSnackbar("Restored $restored file(s)")
                        }
                    }
                } else {
                    onShowSnackbar(msg)
                }
            } else if (summary.failedCount > 0) {
                onShowSnackbar("Could not clean ${summary.failedCount} file(s)")
            }
        }
    }

    SafaiScreenScaffold(
        title = "Quick Folder Cleaner",
        subtitle = if (uiState.hasScanned) "${uiState.visibleItems.size} items · ${Formatters.formatBytes(totalVisibleBytes)}" else null,
        onNavigateBack = onNavigateBack,
        overflowActions = listOf(
            TopBarOverflowAction(
                id = "quick_folders_refresh",
                label = "Rescan Folders",
                icon = Icons.Rounded.Refresh,
                enabled = !uiState.isScanning,
                onClick = {
                    haptics.tap()
                    requestScan()
                }
            )
        ),
        actions = {
            if (uiState.visibleItems.isNotEmpty()) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        if (uiState.selectedPaths.size == uiState.visibleItems.size) {
                            viewModel.clearSelection()
                        } else {
                            viewModel.selectAllVisible()
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("quick_folders_select_all_btn")
                ) {
                    Icon(Icons.Rounded.DoneAll, contentDescription = "Select all")
                }
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestScan()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            if (uiState.selectedPaths.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                archivePreview = viewModel.estimateArchiveForSelected()
                            },
                            enabled = !uiState.isCleaning,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_folders_archive_zip_btn")
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Archive ${uiState.selectedPaths.size} to ZIP",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    SelectionBottomBar(
                        count = uiState.selectedPaths.size,
                        size = selectedBytes,
                        onClear = { viewModel.clearSelection() },
                        onDelete = { showConfirmDialog = true },
                        label = "To Trash"
                    )
                }
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = {
                if (uiState.visibleItems.isNotEmpty()) {
                    viewModel.selectAllVisible()
                }
            },
            onDeleteSelection = {
                if (uiState.selectedPaths.isNotEmpty()) {
                    showConfirmDialog = true
                }
            },
            onEscape = {
                if (uiState.selectedPaths.isNotEmpty()) {
                    viewModel.clearSelection()
                }
            }
        )
    ) { contentModifier ->
        val sourceOptions = remember(uiState.allItems, uiState.countsBySource) {
            listOf(
                QuickFilterOption(QuickFolderSourceFilter.ALL, "All", uiState.allItems.size),
                QuickFilterOption(
                    QuickFolderSourceFilter.WHATSAPP,
                    "WhatsApp",
                    uiState.countsBySource[QuickFolderSource.WHATSAPP] ?: 0
                ),
                QuickFilterOption(
                    QuickFolderSourceFilter.DOWNLOADS,
                    "Downloads",
                    uiState.countsBySource[QuickFolderSource.DOWNLOADS] ?: 0
                ),
                QuickFilterOption(
                    QuickFolderSourceFilter.SCREENSHOTS,
                    "Screenshots",
                    uiState.countsBySource[QuickFolderSource.SCREENSHOTS] ?: 0
                )
            )
        }
        val ageOptions = remember {
            QuickFolderAgeFilter.entries.map { QuickFilterOption(it, it.label) }
        }

        val summaryCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconBadge(
                            icon = Icons.Rounded.FolderSpecial,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Formatters.formatBytes(totalVisibleBytes),
                                style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.visibleItems.size} file(s) ready to review",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    SafetyBadgeChip(text = "Safe Trash", tint = Success)
                }
            }
        }

        val itemsContent: @Composable () -> Unit = {
            if (uiState.isScanning && !uiState.hasScanned) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Inspecting WhatsApp, Downloads & Screenshots…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (uiState.visibleItems.isEmpty() && !uiState.isScanning) {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    illustrationRes = R.drawable.img_empty_clean,
                    title = if (hasActiveFilter) "No Matching Files" else "Quick Folders Are Tidy",
                    message = if (hasActiveFilter) {
                        "No items match the current folder or age filters."
                    } else {
                        "Your WhatsApp media, Downloads, and Screenshots folders look clean."
                    },
                    actionLabel = if (hasActiveFilter) "Reset Filters" else "Scan Folders",
                    onAction = {
                        if (hasActiveFilter) viewModel.resetFilters() else requestScan()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val listState = rememberLazyListState()
                val grouped = remember(uiState.visibleItems) {
                    uiState.visibleItems.groupBy { it.source }
                }
                val flatKeys = remember(grouped) {
                    buildList<String?> {
                        grouped.forEach { (_, list) ->
                            add(null) // stickyHeader
                            list.forEach { add(it.file.path) }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .dragMultiselect(
                                listState = listState,
                                keyAtListIndex = { idx -> flatKeys.getOrNull(idx) },
                                isSelected = { key -> key in uiState.selectedPaths },
                                onSetSelected = { key, selected -> viewModel.setSelected(key, selected) },
                                onTick = { haptics.tap() }
                            ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(
                            top = Spacing.xxs,
                            bottom = if (uiState.selectedPaths.isNotEmpty()) 136.dp else Spacing.xxl
                        )
                    ) {
                        grouped.forEach { (src, list) ->
                            val headerTitle = when (src) {
                                QuickFolderSource.WHATSAPP -> "WhatsApp Media"
                                QuickFolderSource.DOWNLOADS -> "Downloads"
                                QuickFolderSource.SCREENSHOTS -> "Screenshots"
                            }
                            stickyHeader(key = "header_${src.name}") {
                                SafaiStickyHeader(
                                    title = headerTitle,
                                    count = list.size
                                )
                            }
                            items(list, key = { it.file.path }) { item ->
                                val isSelected = item.file.path in uiState.selectedPaths
                                QuickFolderItemRow(
                                    item = item,
                                    selected = isSelected,
                                    onToggleSelect = {
                                        haptics.snap()
                                        viewModel.toggleSelect(item.file.path)
                                    },
                                    onPreview = { previewItem = item },
                                    onIgnoreFolder = {
                                        val folderPath = File(item.file.path).parent ?: item.file.folder
                                        val folderLabel = File(folderPath).name.ifBlank { folderPath }
                                        viewModel.ignoreFolder(folderPath) {
                                            onShowSnackbarWithAction(
                                                "Ignored \"$folderLabel\" from future cleanup",
                                                "Undo"
                                            ) {
                                                viewModel.undoIgnoreFolder(folderPath)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    FastScrollThumb(
                        listState = listState,
                        totalItemsCount = flatKeys.size,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.38f,
            secondaryWeight = 0.62f,
            primaryPane = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    UnifiedFilterBar(
                        options = sourceOptions,
                        selectedId = uiState.sourceFilter,
                        onSelect = { viewModel.setSourceFilter(it) },
                        showReset = hasActiveFilter,
                        onReset = { viewModel.resetFilters() }
                    )
                    UnifiedFilterBar(
                        options = ageOptions,
                        selectedId = uiState.ageFilter,
                        onSelect = { viewModel.setAgeFilter(it) },
                        showReset = false,
                        onReset = {}
                    )
                    if (uiState.visibleItems.isNotEmpty()) {
                        summaryCard()
                    }
                }
            },
            secondaryPane = itemsContent,
            compactContent = {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    UnifiedFilterBar(
                        options = sourceOptions,
                        selectedId = uiState.sourceFilter,
                        onSelect = { viewModel.setSourceFilter(it) },
                        showReset = hasActiveFilter,
                        onReset = { viewModel.resetFilters() }
                    )
                    UnifiedFilterBar(
                        options = ageOptions,
                        selectedId = uiState.ageFilter,
                        onSelect = { viewModel.setAgeFilter(it) },
                        showReset = false,
                        onReset = {}
                    )
                    if (uiState.visibleItems.isNotEmpty() && !uiState.isScanning) {
                        summaryCard()
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        itemsContent()
                    }
                }
            }
        )
    }

    if (showConfirmDialog && selectedItems.isNotEmpty()) {
        GlassDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = "Move to Recycle Bin?",
            text = {
                Text(
                    "Safely move ${selectedItems.size} file(s) (${Formatters.formatBytes(selectedBytes)}) to the 30-day Recycle Bin?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        triggerTrashSelected()
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Move to Trash")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val activeArchivePreview = archivePreview
    if (activeArchivePreview != null && selectedItems.isNotEmpty()) {
        GlassDialog(
            onDismissRequest = { archivePreview = null },
            modifier = Modifier.testTag("quick_folders_archive_dialog"),
            icon = Icons.Rounded.FolderZip,
            title = "Archive Selected to ZIP?",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = "Compress ${activeArchivePreview.fileCount} file(s) (${Formatters.formatBytes(activeArchivePreview.originalBytes)}) into Downloads/Safai_Archives.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Estimated ZIP size: ~${Formatters.formatBytes(activeArchivePreview.estimatedCompressedBytes)} (saves ~${Formatters.formatBytes(activeArchivePreview.estimatedSavingsBytes)}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Originals are moved to your 30-day Recycle Bin so you can undo anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        archivePreview = null
                        val archiveDir = File(
                            com.example.core.StorageAccess.downloadsDirectory(context) ?: context.filesDir,
                            "Safai_Archives"
                        )
                        viewModel.archiveSelectedToZip(archiveDir) { res ->
                            if (res.archivedCount > 0) {
                                val msg = "Archived ${res.archivedCount} file(s) (${Formatters.formatBytes(res.archiveBytes)})"
                                if (res.trashIds.isNotEmpty()) {
                                    onShowSnackbarWithAction(msg, "Undo") {
                                        viewModel.undoTrash(res.trashIds) { restored ->
                                            onShowSnackbar("Restored $restored original file(s)")
                                        }
                                    }
                                } else {
                                    onShowSnackbar(msg)
                                }
                            } else {
                                res.error?.let { onShowSnackbar(it) }
                            }
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_folders_archive_confirm_btn")
                ) {
                    Text("Create ZIP")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { archivePreview = null },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val activePreview = previewItem
    if (activePreview != null) {
        FilePreviewSheet(
            file = activePreview.file,
            onDismiss = { previewItem = null },
            onOpen = {
                val res = SafeFileActions.openFile(context, File(activePreview.file.path), activePreview.file.mime, c.diagnosticsLogger, uriString = activePreview.file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = SafeFileActions.shareFile(context, File(activePreview.file.path), activePreview.file.mime, c.diagnosticsLogger, uriString = activePreview.file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onRename = { newName ->
                viewModel.renameItem(activePreview, newName, onShowSnackbar)
            },
            onMoveToTrash = {
                viewModel.trashSingle(activePreview) { summary ->
                    if (summary.count > 0) {
                        onShowSnackbarWithAction(
                            "Moved ${activePreview.file.name} to Recycle Bin",
                            "Undo"
                        ) {
                            viewModel.undoTrash(summary.trashedIds) { restored ->
                                onShowSnackbar("Restored $restored file(s)")
                            }
                        }
                    }
                }
            },
            onSecureShred = {
                viewModel.shredSingle(activePreview) { shredRes ->
                    if (shredRes.shreddedCount > 0) {
                        onShowSnackbar("Securely shredded ${activePreview.file.name}")
                    } else {
                        onShowSnackbar(shredRes.failures.firstOrNull() ?: "Could not shred ${activePreview.file.name}")
                    }
                }
            }
        )
    }

    val report = guardReport
    if (report != null) {
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val res = SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = c.diagnosticsLogger
                )
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onContinueAnyway = {
                guardReport = null
                viewModel.scan()
            },
            onDismiss = { guardReport = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickFolderItemRow(
    item: QuickFolderItem,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onIgnoreFolder: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .combinedClickable(
                onClick = onPreview,
                onLongClick = onToggleSelect
            )
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggleSelect() }
            )
            ThumbnailImage(file = item.file, size = 48.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.relativeFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = Formatters.formatBytes(item.file.sizeBytes),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "· ${item.ageDays}d old",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OneTapIgnoreFolderButton(
                folderPath = File(item.file.path).parent ?: item.file.folder,
                onIgnoreFolder = { onIgnoreFolder() },
                compact = true
            )
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Select for cleanup",
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
