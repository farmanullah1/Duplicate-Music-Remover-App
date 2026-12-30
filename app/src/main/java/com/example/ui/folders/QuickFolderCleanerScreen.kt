package com.example.ui.folders

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.PersistedSafGrant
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
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafaiStickyHeader
import com.example.ui.components.SelectionBottomBar
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.dragMultiselect
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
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
    var safGrants by remember { mutableStateOf<List<PersistedSafGrant>>(emptyList()) }
    val hasFullAccess = StorageAccess.mode(context) == StorageAccess.Mode.FULL

    fun requestScan(grantsSnapshot: List<PersistedSafGrant> = safGrants) {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY || grantsSnapshot.isNotEmpty()) {
            viewModel.scan()
        } else {
            guardReport = report
        }
    }

    val safTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val persisted = StorageAccess.persistTreeGrant(context, uri)
            val updated = StorageAccess.persistedSafGrants(context)
            safGrants = updated
            if (persisted) {
                val display = StorageAccess.describeTreeUri(uri)
                val added = updated.firstOrNull { it.uriString == uri.toString() }
                onShowSnackbar(
                    if (added?.isWritePermitted == false) {
                        context.getString(R.string.saf_snack_added_readonly, display)
                    } else {
                        context.getString(R.string.saf_snack_added, display)
                    }
                )
                viewModel.scan()
            } else {
                onShowSnackbar(context.getString(R.string.saf_snack_failed))
            }
        }
    }

    LaunchedEffect(Unit) {
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            StorageAccess.persistedSafGrants(context)
        }
        safGrants = loaded
        if (!uiState.hasScanned) {
            requestScan(loaded)
        }
    }

    BackHandler(enabled = uiState.selectedPaths.isNotEmpty()) {
        viewModel.clearSelection()
    }

    val totalVisibleBytes = uiState.visibleItems.sumOf { it.file.sizeBytes }
    val selectedItems = uiState.allItems.filter { it.file.path in uiState.selectedPaths }
    val selectedBytes = selectedItems.sumOf { it.file.sizeBytes }
    val hasActiveFilter = uiState.sourceFilter != QuickFolderSourceFilter.ALL ||
        uiState.ageFilter != QuickFolderAgeFilter.ALL ||
        uiState.searchQuery.isNotBlank()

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
            ),
            TopBarOverflowAction(
                id = "quick_folders_add_saf",
                label = stringResource(R.string.saf_add_folder_btn),
                icon = Icons.Rounded.CreateNewFolder,
                onClick = {
                    haptics.tap()
                    safTreeLauncher.launch(null)
                }
            )
        ),
        actions = {
            val deletableVisibleCount = uiState.visibleItems.count { it.canDelete }
            if (deletableVisibleCount > 0) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        if (uiState.selectedPaths.size == deletableVisibleCount) {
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
        val grantedBucketLabel = stringResource(R.string.saf_quick_bucket_granted)
        val sourceOptions = remember(uiState.allItems, uiState.countsBySource, safGrants.size, grantedBucketLabel) {
            buildList {
                add(QuickFilterOption(QuickFolderSourceFilter.ALL, "All", uiState.allItems.size))
                add(
                    QuickFilterOption(
                        QuickFolderSourceFilter.WHATSAPP,
                        "WhatsApp",
                        uiState.countsBySource[QuickFolderSource.WHATSAPP] ?: 0
                    )
                )
                add(
                    QuickFilterOption(
                        QuickFolderSourceFilter.DOWNLOADS,
                        "Downloads",
                        uiState.countsBySource[QuickFolderSource.DOWNLOADS] ?: 0
                    )
                )
                add(
                    QuickFilterOption(
                        QuickFolderSourceFilter.SCREENSHOTS,
                        "Screenshots",
                        uiState.countsBySource[QuickFolderSource.SCREENSHOTS] ?: 0
                    )
                )
                val grantedCount = uiState.countsBySource[QuickFolderSource.GRANTED] ?: 0
                if (grantedCount > 0 || safGrants.isNotEmpty()) {
                    add(QuickFilterOption(QuickFolderSourceFilter.GRANTED, grantedBucketLabel, grantedCount))
                }
            }
        }
        val ageOptions = remember {
            QuickFolderAgeFilter.entries.map { QuickFilterOption(it, it.label) }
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
                            text = stringResource(R.string.w22_inspecting_whatsapp_download_381de),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (uiState.visibleItems.isEmpty() && !uiState.isScanning) {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    illustrationRes = R.drawable.img_empty_junk,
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
                            add(null)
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
                                QuickFolderSource.GRANTED -> grantedBucketLabel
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

        val searchAndSortControls: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = { Text(stringResource(R.string.quick_folders_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.setSearchQuery("") },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_folders_search_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    val sortOptions = listOf(
                        QuickFolderSort.LARGEST to R.string.quick_folders_sort_largest,
                        QuickFolderSort.OLDEST to R.string.quick_folders_sort_oldest,
                        QuickFolderSort.NEWEST to R.string.quick_folders_sort_newest,
                        QuickFolderSort.NAME to R.string.quick_folders_sort_name
                    )
                    sortOptions.forEach { (sort, labelRes) ->
                        FilterChip(
                            selected = uiState.sort == sort,
                            onClick = { viewModel.setSort(sort) },
                            label = { Text(stringResource(labelRes), maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_folders_sort_${sort.name.lowercase()}")
                        )
                    }
                }
            }
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.38f,
            secondaryWeight = 0.62f,
            primaryPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(end = Spacing.sm, bottom = Spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    searchAndSortControls()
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
                    if (!hasFullAccess || safGrants.isNotEmpty()) {
                        QuickFolderSafBannerCard(
                            safGrantCount = safGrants.size,
                            onAddFolder = { safTreeLauncher.launch(null) }
                        )
                    }
                    if (uiState.visibleItems.isNotEmpty()) {
                        QuickFolderSummaryCard(totalVisibleBytes, uiState.visibleItems.size)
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
                    searchAndSortControls()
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
                    if (!hasFullAccess || safGrants.isNotEmpty()) {
                        QuickFolderSafBannerCard(
                            safGrantCount = safGrants.size,
                            onAddFolder = { safTreeLauncher.launch(null) }
                        )
                    }
                    if (uiState.visibleItems.isNotEmpty() && !uiState.isScanning) {
                        QuickFolderSummaryCard(totalVisibleBytes, uiState.visibleItems.size)
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        itemsContent()
                    }
                }
            }
        )
    }

    if (showConfirmDialog && selectedItems.isNotEmpty()) {
        QuickFolderTrashDialog(
            selectedCount = selectedItems.size,
            selectedBytes = selectedBytes,
            onConfirm = {
                showConfirmDialog = false
                triggerTrashSelected()
            },
            onDismiss = { showConfirmDialog = false }
        )
    }

    val activeArchivePreview = archivePreview
    if (activeArchivePreview != null && selectedItems.isNotEmpty()) {
        QuickFolderArchiveDialog(
            preview = activeArchivePreview,
            onConfirm = {
                archivePreview = null
                val archiveDir = File(
                    StorageAccess.downloadsDirectory(context) ?: context.filesDir,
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
            onDismiss = { archivePreview = null }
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
            onRename = if (!activePreview.isSaf) {
                { newName -> viewModel.renameItem(activePreview, newName, onShowSnackbar) }
            } else null,
            onMoveToTrash = if (activePreview.canDelete) {
                {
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
                }
            } else null,
            onSecureShred = if (!activePreview.isSaf && activePreview.canDelete) {
                {
                    viewModel.shredSingle(activePreview) { shredRes ->
                        if (shredRes.shreddedCount > 0) {
                            onShowSnackbar("Securely shredded ${activePreview.file.name}")
                        } else {
                            onShowSnackbar(shredRes.failures.firstOrNull() ?: "Could not shred ${activePreview.file.name}")
                        }
                    }
                }
            } else null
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
