package com.example.ui.junk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
                scannedFileDao = c.database.scannedFileDao()
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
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
    var previewingLargeFile by remember { mutableStateOf<com.example.domain.model.MediaFile?>(null) }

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
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.junk_tab_cleanup)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        viewModel.loadLargeFiles(largeThresholdMb)
                    },
                    text = { Text(stringResource(R.string.junk_tab_large)) }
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
                val selectedBytes = selectedLargeFiles.sumOf { p -> knownSizes[p] ?: File(p).length() }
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
        Column(modifier = contentModifier) {
            if (selectedTab == 0) {
                // CLEANUP TAB
                if (!hasFullAccess) {
                    PermissionCard(
                        title = stringResource(R.string.perm_all_files_title),
                        text = "To find and clean junk documents, temp files, cache, and empty folders, All Files Access is required.",
                        buttonLabel = stringResource(R.string.perm_all_files_button),
                        onClick = {
                            val res = com.example.core.SafeFileActions.openSystemIntent(
                                context = context,
                                primaryIntent = StorageAccess.allFilesIntent(context),
                                fallbackIntent = StorageAccess.appDetailsIntent(context),
                                diagnostics = appContainer.diagnosticsLogger,
                                errorMessage = "Could not open storage permission settings"
                            )
                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                        },
                        modifier = Modifier.padding(Spacing.md)
                    )
                } else if (categories.isEmpty() && !isScanning) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        EmptyState(
                            icon = Icons.Rounded.CleaningServices,
                            illustrationRes = R.drawable.img_empty_clean,
                            title = stringResource(R.string.junk_scan_title),
                            message = stringResource(R.string.junk_scan_desc),
                            actionLabel = stringResource(R.string.junk_scan_button),
                            onAction = { requestJunkScan() },
                            modifier = Modifier.weight(1f)
                        )
                        SafaiCard(
                            tonal = true,
                            onClick = onNavigateToQuickFolders,
                            modifier = Modifier
                                .padding(horizontal = Spacing.md, vertical = Spacing.xxs)
                                .testTag("junk_quick_folders_card")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconBadge(Icons.Rounded.FolderDelete, CatAudio, size = 40.dp)
                                    Column {
                                        Text(
                                            text = "Quick Folder Cleaner",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "WhatsApp, Downloads & Screenshots",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }

                        SafaiCard(
                            tonal = true,
                            onClick = onNavigateToApkInspector,
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconBadge(Icons.Rounded.InstallMobile, Gold400, size = 40.dp)
                                    Column {
                                        Text(
                                            text = "Inspect APK Installers & Downloads",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Detect superseded versions & corrupt installers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                } else if (isScanning) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.height(Spacing.lg))
                        Text(
                            text = "Analyzing storage for junk files…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (scanningDir.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = scanningDir,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    val selectedBytes = categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
                    val totalFoundBytes = categories.sumOf { it.totalBytes }
                    val autoCategories = categories.filter { it.preselected }
                    val reviewCategories = categories.filter { !it.preselected }

                    val junkSummaryCard: @Composable () -> Unit = {
                        SafaiCard(tonal = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = "Junk & Cache Detected",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    AnimatedCounterText(
                                        value = totalFoundBytes,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    SafetyBadgeChip(
                                        text = "Safe to clean · App data untouched",
                                        tint = Success
                                    )
                                }
                                OutlinedButton(
                                    onClick = { requestJunkScan() },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(Sizes.iconSm))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Rescan")
                                }
                            }
                        }
                    }

                    val categoriesLazyList: @Composable (Boolean) -> Unit = { includeHeroHeader ->
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            contentPadding = PaddingValues(bottom = if (selectedBytes > 0) 80.dp else Spacing.md)
                        ) {
                            if (includeHeroHeader) {
                                item { junkSummaryCard() }
                            }

                            if (autoCategories.isNotEmpty()) {
                                items(autoCategories) { cat ->
                                    JunkCategoryCard(
                                        category = cat,
                                        isSelected = cat.kind in selectedKinds,
                                        onToggle = { viewModel.toggleCategory(cat.kind) },
                                        onCleanCategory = if (cat.kind == JunkKind.EMPTY_FOLDER || cat.kind == JunkKind.EMPTY_FILE) {
                                            { kind ->
                                                viewModel.cleanSingleCategory(kind) {
                                                    onShowSnackbar("Cleaned ${cat.items.size} ${if (kind == JunkKind.EMPTY_FOLDER) "empty folders" else "empty files"}")
                                                }
                                            }
                                        } else null
                                    )
                                }
                            }

                            if (reviewCategories.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Column {
                                        Text(
                                            text = "Review Before Cleaning",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Nothing here is auto-checked — selected items move safely to your 30-day Recycle Bin.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(Spacing.xxs))
                                }

                                items(reviewCategories) { cat ->
                                    JunkCategoryCard(
                                        category = cat,
                                        isSelected = cat.kind in selectedKinds,
                                        onToggle = { viewModel.toggleCategory(cat.kind) }
                                    )
                                }
                            }

                            item {
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    text = stringResource(R.string.junk_honest_footer),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = Spacing.xs)
                                )
                                Spacer(Modifier.height(Spacing.xl))
                            }
                        }
                    }

                    TwoPaneSplitLayout(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = Spacing.md),
                        primaryWeight = 0.38f,
                        secondaryWeight = 0.62f,
                        primaryPane = {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(end = Spacing.sm, top = Spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                junkSummaryCard()
                                SafaiCard(tonal = true, onClick = onNavigateToQuickFolders) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            IconBadge(Icons.Rounded.FolderDelete, CatAudio, size = 36.dp)
                                            Column {
                                                Text("Quick Folder Cleaner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text("WhatsApp, Downloads & Screenshots", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                    }
                                }
                                SafaiCard(tonal = true, onClick = onNavigateToApkInspector) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            IconBadge(Icons.Rounded.InstallMobile, Gold400, size = 36.dp)
                                            Column {
                                                Text("APK & Old Downloads", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text("Detect superseded installers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        },
                        secondaryPane = { categoriesLazyList(false) },
                        compactContent = { categoriesLazyList(true) }
                    )
                }
            } else {
                // LARGE FILES TAB
                var groupLargeByFolder by remember { mutableStateOf(true) }
                val thresholdOptions = remember {
                    listOf(
                        QuickFilterOption(50, "50 MB+"),
                        QuickFilterOption(100, "100 MB+"),
                        QuickFilterOption(500, "500 MB+"),
                        QuickFilterOption(1024, "1 GB+")
                    )
                }
                val largeFilesListPane: @Composable () -> Unit = {
                    val usePaged = !groupLargeByFolder && pagedLargeFiles.itemCount > 0
                    val hasAny = usePaged || largeFiles.isNotEmpty()
                    if (!hasAny) {
                        EmptyState(
                            icon = Icons.Rounded.Storage,
                            illustrationRes = R.drawable.img_empty_clean,
                            title = "No large files found",
                            message = "No files larger than $largeThresholdMb MB found on storage.",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val listState = rememberLazyListState()
                        val groupedByFolder = remember(largeFiles, usePaged) {
                            if (usePaged) emptyMap()
                            else largeFiles.groupBy { item ->
                                File(item.path).parentFile?.name?.ifBlank { "Storage" } ?: "Storage"
                            }
                        }
                        val orderedNonPagedPaths = remember(groupedByFolder) {
                            groupedByFolder.values.flatten().map { it.path }
                        }
                        val indexToPathNonPaged = remember(groupedByFolder) {
                            buildList<String?> {
                                groupedByFolder.forEach { (_, itemsInFolder) ->
                                    add(null) // stickyHeader
                                    itemsInFolder.forEach { add(it.path) }
                                }
                            }
                        }
                        val totalVisibleCount = if (usePaged) pagedLargeFiles.itemCount else largeFiles.size

                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = groupLargeByFolder,
                                    onClick = { groupLargeByFolder = true },
                                    label = { Text("By Folder", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(groupLargeByFolder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("junk_large_group_folder_chip")
                                )
                                FilterChip(
                                    selected = !groupLargeByFolder,
                                    onClick = { groupLargeByFolder = false },
                                    label = { Text("By Size", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(!groupLargeByFolder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("junk_large_group_size_chip")
                                )
                            }

                            if (selectedLargeFiles.isNotEmpty()) {
                                val currentOrderedPaths = remember(usePaged, orderedNonPagedPaths, pagedLargeFiles.itemCount) {
                                    if (usePaged) {
                                        (0 until pagedLargeFiles.itemCount).mapNotNull { pagedLargeFiles.peek(it)?.path }
                                    } else {
                                        orderedNonPagedPaths
                                    }
                                }
                                val anchorBounds = remember(selectedLargeFiles, currentOrderedPaths) {
                                    val idxs = currentOrderedPaths.mapIndexedNotNull { idx, p ->
                                        if (p in selectedLargeFiles) idx to p else null
                                    }
                                    if (idxs.size >= 2) idxs.first().second to idxs.last().second else null
                                }
                                RangeSelectionBar(
                                    selectedCount = selectedLargeFiles.size,
                                    onSelectRange = anchorBounds?.let { (fromPath, toPath) ->
                                        {
                                            val slice = selectPathRange(currentOrderedPaths, fromPath, toPath)
                                            viewModel.selectAllLargeFiles(slice)
                                        }
                                    },
                                    onSelectAll = { viewModel.selectAllLargeFiles(currentOrderedPaths) },
                                    onClear = { viewModel.clearSelectedLargeFiles() }
                                )
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .rangeDragSelectable(
                                            listState = listState,
                                            enabled = totalVisibleCount > 0,
                                            keyAtListIndex = { idx ->
                                                if (usePaged) {
                                                    val dataIdx = idx - 1
                                                    if (dataIdx < 0) null else pagedLargeFiles.peek(dataIdx)?.path
                                                } else {
                                                    indexToPathNonPaged.getOrNull(idx)
                                                }
                                            },
                                            isSelected = { path -> path in selectedLargeFiles },
                                            onSetSelected = { path, sel -> viewModel.setLargeFileSelected(path, sel) },
                                            onTick = { haptics.tap() }
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    contentPadding = PaddingValues(bottom = Spacing.lg)
                                ) {
                                    if (usePaged) {
                                        val pagedPaths = (0 until pagedLargeFiles.itemCount).mapNotNull { pagedLargeFiles.peek(it)?.path }
                                        val pagedTotalBytes = (0 until pagedLargeFiles.itemCount).sumOf { pagedLargeFiles.peek(it)?.sizeBytes ?: 0L }
                                        stickyHeader(key = "hdr_large_files") {
                                            StickyFolderHeader(
                                                folderTitle = "Indexed Large Files",
                                                itemCount = totalVisibleCount,
                                                totalBytes = pagedTotalBytes,
                                                selectedCount = pagedPaths.count { it in selectedLargeFiles },
                                                onToggleSelectFolder = {
                                                    val allSel = pagedPaths.isNotEmpty() && pagedPaths.all { it in selectedLargeFiles }
                                                    viewModel.setLargeFilesSelected(pagedPaths, !allSel)
                                                }
                                            )
                                        }
                                        items(
                                            count = pagedLargeFiles.itemCount,
                                            key = { idx -> pagedLargeFiles.peek(idx)?.path ?: "lf_$idx" }
                                        ) { idx ->
                                            val entity = pagedLargeFiles[idx] ?: return@items
                                            val isSelected = entity.path in selectedLargeFiles
                                            val parentFolder = entity.path.substringBeforeLast('/')
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { viewModel.toggleLargeFileSelection(entity.path) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(Spacing.sm),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                                ) {
                                                    Checkbox(
                                                        checked = isSelected,
                                                        onCheckedChange = { viewModel.toggleLargeFileSelection(entity.path) }
                                                    )

                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = entity.name,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = parentFolder,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${Formatters.formatBytes(entity.sizeBytes)} · ${Formatters.formatDate(entity.modifiedMs)}",
                                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }

                                                    if (parentFolder.isNotBlank()) {
                                                        OneTapIgnoreFolderButton(
                                                            folderPath = parentFolder,
                                                            compact = true,
                                                            onIgnoreFolder = { folder ->
                                                                viewModel.ignoreFolder(folder) {
                                                                    onShowSnackbarWithAction(
                                                                        "Protected folder ${File(folder).name}",
                                                                        "Undo"
                                                                    ) { viewModel.undoIgnoreFolder(folder) }
                                                                }
                                                            }
                                                        )
                                                    }

                                                    IconButton(
                                                        onClick = {
                                                            previewingLargeFile = com.example.domain.model.MediaFile(
                                                                path = entity.path,
                                                                name = entity.name,
                                                                sizeBytes = entity.sizeBytes,
                                                                modifiedMs = entity.modifiedMs,
                                                                category = com.example.domain.model.MediaCategory.OTHER,
                                                                extension = entity.extension,
                                                                mime = entity.mime
                                                            )
                                                        },
                                                        modifier = Modifier.size(48.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Info, contentDescription = "Inspect file")
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        groupedByFolder.forEach { (folderTitle, folderItems) ->
                                            val folderPaths = folderItems.map { it.path }
                                            val folderSelectedCount = folderPaths.count { it in selectedLargeFiles }
                                            stickyHeader(key = "hdr_large_folder_$folderTitle") {
                                                StickyFolderHeader(
                                                    folderTitle = folderTitle,
                                                    itemCount = folderItems.size,
                                                    totalBytes = folderItems.sumOf { it.sizeBytes },
                                                    selectedCount = folderSelectedCount,
                                                    onToggleSelectFolder = {
                                                        val selectAll = folderSelectedCount < folderPaths.size
                                                        viewModel.setLargeFilesSelected(folderPaths, selectAll)
                                                    }
                                                )
                                            }
                                            items(folderItems, key = { it.path }) { item ->
                                                val isSelected = item.path in selectedLargeFiles
                                                val ioFile = File(item.path)
                                                val parentFolder = item.path.substringBeforeLast('/')
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                                    border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { viewModel.toggleLargeFileSelection(item.path) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(Spacing.sm),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                                    ) {
                                                        Checkbox(
                                                            checked = isSelected,
                                                            onCheckedChange = { viewModel.toggleLargeFileSelection(item.path) }
                                                        )

                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = ioFile.name,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = parentFolder,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatDate(item.modifiedMs)}",
                                                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }

                                                        if (parentFolder.isNotBlank()) {
                                                            OneTapIgnoreFolderButton(
                                                                folderPath = parentFolder,
                                                                compact = true,
                                                                onIgnoreFolder = { folder ->
                                                                    viewModel.ignoreFolder(folder) {
                                                                        onShowSnackbarWithAction(
                                                                            "Protected folder ${File(folder).name}",
                                                                            "Undo"
                                                                        ) { viewModel.undoIgnoreFolder(folder) }
                                                                    }
                                                                }
                                                            )
                                                        }

                                                        IconButton(
                                                            onClick = {
                                                                previewingLargeFile = com.example.domain.model.MediaFile(
                                                                    path = item.path,
                                                                    name = ioFile.name,
                                                                    sizeBytes = item.sizeBytes,
                                                                    modifiedMs = item.modifiedMs,
                                                                    category = com.example.domain.model.MediaCategory.OTHER,
                                                                    extension = ioFile.extension,
                                                                    mime = null
                                                                )
                                                            },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Info, contentDescription = "Inspect file")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                FastScrollThumb(
                                    listState = listState,
                                    totalItemsCount = totalVisibleCount + groupedByFolder.size + 1,
                                    modifier = Modifier.align(Alignment.CenterEnd)
                                )
                            }
                        }
                    }
                }

                TwoPaneSplitLayout(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Spacing.md),
                    primaryWeight = 0.36f,
                    secondaryWeight = 0.64f,
                    primaryPane = {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(end = Spacing.sm, top = Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            SafaiCard(tonal = true) {
                                Text("Large Files Filter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${largeFiles.size} file(s) · ${Formatters.formatBytes(largeFiles.sumOf { it.sizeBytes })}",
                                    style = MonoMetricStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            UnifiedFilterBar(
                                options = thresholdOptions,
                                selectedId = largeThresholdMb,
                                onSelect = { threshold ->
                                    largeThresholdMb = threshold
                                    viewModel.loadLargeFiles(threshold)
                                },
                                showReset = largeThresholdMb != settings.largeFileThresholdMb,
                                onReset = {
                                    largeThresholdMb = settings.largeFileThresholdMb
                                    viewModel.loadLargeFiles(settings.largeFileThresholdMb)
                                }
                            )
                        }
                    },
                    secondaryPane = largeFilesListPane,
                    compactContent = {
                        Column(modifier = Modifier.fillMaxSize()) {
                            UnifiedFilterBar(
                                options = thresholdOptions,
                                selectedId = largeThresholdMb,
                                onSelect = { threshold ->
                                    largeThresholdMb = threshold
                                    viewModel.loadLargeFiles(threshold)
                                },
                                showReset = largeThresholdMb != settings.largeFileThresholdMb,
                                onReset = {
                                    largeThresholdMb = settings.largeFileThresholdMb
                                    viewModel.loadLargeFiles(settings.largeFileThresholdMb)
                                },
                                modifier = Modifier.padding(vertical = Spacing.xs)
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                largeFilesListPane()
                            }
                        }
                    }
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
                val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = com.example.core.SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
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
                            viewModel.undoTrash(ids) { restored ->
                                onShowSnackbar("Restored $restored file(s)")
                            }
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

    // Confirm Dialog for Large Files
    if (showConfirmLargeFilesDialog) {
        val selectedBytes = largeFiles.filter { it.path in selectedLargeFiles }.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { showConfirmLargeFilesDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Move Large Files to Recycle Bin?") },
            text = {
                Text(
                    "Move ${selectedLargeFiles.size} selected file(s) (${Formatters.formatBytes(selectedBytes)}) to the Recycle Bin? You can restore them anytime within 30 days."
                )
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
                                    viewModel.undoTrash(ids) { restored ->
                                        onShowSnackbar("Restored $restored file(s)")
                                    }
                                }
                            } else {
                                onShowSnackbar(msg)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Move to Trash")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmLargeFilesDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Confirm Dialog for Junk Clean
    if (showConfirmDialog) {
        val selectedBytes = categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Clean Selected Junk?") },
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
                            onShowSnackbar("Cleaned ${Formatters.formatBytes(res.freedBytes)} successfully")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Clean Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Animated Cleanup Summary & Milestone Sheet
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

@Composable
private fun JunkCategoryCard(
    category: JunkCategoryResult,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onCleanCategory: ((JunkKind) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }

    val (title, icon, color) = when (category.kind) {
        JunkKind.TEMP_LOG -> Triple("Junk Documents & Temp Logs", Icons.Rounded.Description, CatDocument)
        JunkKind.THUMBNAILS -> Triple("Cached Thumbnails", Icons.Rounded.Image, CatImage)
        JunkKind.EMPTY_FILE -> Triple("Empty Zero-Byte Files", Icons.AutoMirrored.Rounded.InsertDriveFile, CatOther)
        JunkKind.EMPTY_FOLDER -> Triple("Empty Folders", Icons.Rounded.Folder, CatArchive)
        JunkKind.INCOMPLETE_DOWNLOAD -> Triple("Incomplete Downloads", Icons.Rounded.Download, CatAudio)
        JunkKind.APP_CACHE -> Triple("App Cache", Icons.Rounded.Cached, MaterialTheme.colorScheme.primary)
        JunkKind.APK_INSTALLER -> Triple("Old APK Installers", Icons.Rounded.Android, CatApk)
        JunkKind.MESSAGING_MEDIA -> Triple("Old WhatsApp Media (>30d)", Icons.AutoMirrored.Rounded.Message, CatVideo)
        JunkKind.SCREENSHOTS -> Triple("Old Screenshots (>30d)", Icons.Rounded.Screenshot, CatImage)
        JunkKind.OLD_DOWNLOADS -> Triple("Old Downloads (>90d)", Icons.Rounded.FolderZip, CatArchive)
        JunkKind.ORPHANED_FOLDERS -> Triple("Orphaned App Folders (>14d)", Icons.Rounded.FolderOff, CatOther)
        else -> Triple(category.kind.name, Icons.Rounded.CleaningServices, CatOther)
    }

    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggle() })
                IconBadge(icon = icon, tint = color, size = 40.dp)
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (category.kind == JunkKind.EMPTY_FOLDER) {
                            "${category.items.size} empty folders"
                        } else if (category.kind == JunkKind.EMPTY_FILE) {
                            "${category.items.size} zero-byte files"
                        } else {
                            "${category.items.size} items · ${Formatters.formatBytes(category.totalBytes)}"
                        },
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }
        }

        if (expanded && category.items.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(Spacing.xs))

            if (onCleanCategory != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (category.kind == JunkKind.EMPTY_FOLDER) "Safe to remove without deleting files" else "Zero-byte leftover files",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onCleanCategory(category.kind) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (category.kind == JunkKind.EMPTY_FOLDER) "Purge Folders" else "Purge Files", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                category.items.take(20).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (category.kind == JunkKind.EMPTY_FOLDER) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = CatArchive,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = File(item.path).name.ifEmpty { item.path },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (category.kind == JunkKind.EMPTY_FOLDER) {
                                if (item.nested > 0) "${item.nested} subdirs" else "empty"
                            } else {
                                Formatters.formatBytes(item.sizeBytes)
                            },
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (category.items.size > 20) {
                    Text(
                        text = "…and ${category.items.size - 20} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
