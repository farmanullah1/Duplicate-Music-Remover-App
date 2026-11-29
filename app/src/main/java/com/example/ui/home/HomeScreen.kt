package com.example.ui.home

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import com.example.data.repository.toMediaFile
import com.example.data.scan.ScanPhase
import com.example.data.scan.ScanState
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.nav.Route
import com.example.ui.theme.*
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

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchActive by viewModel.searchActive.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val toolSearchMatches by viewModel.toolSearchMatches.collectAsStateWithLifecycle()
    val ocrSearchMatches by viewModel.ocrSearchMatches.collectAsStateWithLifecycle()
    val simulationReport by viewModel.simulationReport.collectAsStateWithLifecycle()
    val previewOcrEntry by viewModel.previewOcrEntry.collectAsStateWithLifecycle()
    val pagedSearchResults = viewModel.pagedSearchResults.collectAsLazyPagingItems()

    val isDark = LocalIsDarkTheme.current
    val palette = LocalAccentPalette.current

    var showPermissionCard by remember { mutableStateOf(StorageAccess.mode(context) == StorageAccess.Mode.NONE) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showScanMenu by remember { mutableStateOf(false) }
    var showUnreadableDialog by remember { mutableStateOf(false) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showExplorerDrawer by remember { mutableStateOf(false) }
    var explorerStartPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var explorerMoveMode by remember { mutableStateOf(false) }
    var categoriesExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingGuardAction by remember { mutableStateOf<Pair<HealthGuardReport, () -> Unit>?>(null) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    var showToolCustomizerSheet by remember { mutableStateOf(false) }
    var pendingSimulationPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = searchActive) {
        viewModel.setSearchActive(false)
        focusManager.clearFocus()
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, stats?.lastScanAt) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                showPermissionCard = StorageAccess.mode(context) == StorageAccess.Mode.NONE
                viewModel.checkExternalChanges(stats?.lastScanAt)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val triggerScan = {
        val folder = scannedFolder
        if (folder != null) {
            viewModel.scanFolder(folder)
        } else {
            viewModel.requestScan()
        }
    }

    val runWithGuard: (() -> Unit) -> Unit = { action ->
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            action()
        } else {
            pendingGuardAction = report to action
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        triggerScan()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStats()
    }

    LaunchedEffect(autoOpenSmartClean) {
        if (autoOpenSmartClean) {
            onConsumeAutoSmartClean()
            runWithGuard { viewModel.prepareSmartPlan() }
        }
    }

    val todaySubtitle = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.app_name),
        subtitle = todaySubtitle,
        actions = {
            IconButton(
                onClick = { viewModel.toggleDarkLight(isDark) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("toggle_theme_btn")
            ) {
                Icon(
                    imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = if (isDark) "Switch to Light Mode" else "Switch to Dark Mode",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = { showAppearanceSheet = true },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("open_appearance_sheet_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Customize theme & colors",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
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

        val addSearchAndBanners: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {

        // Top header rendered inside SafaiScreenScaffold above

        // 1b. Unified Global File Search Bar + Instant Results
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        if (!searchActive) viewModel.setSearchActive(true)
                        viewModel.setSearchQuery(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { state ->
                            if (state.isFocused && !searchActive) {
                                viewModel.setSearchActive(true)
                            }
                        }
                        .testTag("home_global_search"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.global_search_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchActive || searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                haptics.tap()
                                viewModel.setSearchActive(false)
                                focusManager.clearFocus()
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close global search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                AnimatedVisibility(visible = searchActive || searchQuery.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        val filterOptions = remember {
                            GlobalSearchFilter.entries.map { QuickFilterOption(it, it.label) }
                        }
                        UnifiedFilterBar(
                            options = filterOptions,
                            selectedId = searchFilter,
                            onSelect = { viewModel.setSearchFilter(it) },
                            showReset = searchQuery.isNotBlank() || searchFilter != GlobalSearchFilter.ALL,
                            onReset = { viewModel.resetSearchFilters() }
                        )

                        if (toolSearchMatches.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Quick Tools",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    androidx.compose.foundation.lazy.LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        items(toolSearchMatches.size, key = { toolSearchMatches[it].id }) { idx ->
                                            val tool = toolSearchMatches[idx]
                                            AssistChip(
                                                onClick = {
                                                    haptics.tap()
                                                    viewModel.setSearchActive(false)
                                                    focusManager.clearFocus()
                                                    if (tool.route != null) {
                                                        onNavigateToRoute(tool.route)
                                                    } else if (tool.id == "smart_clean") {
                                                        runWithGuard { viewModel.prepareSmartPlan() }
                                                    }
                                                },
                                                label = { Text(tool.title, fontWeight = FontWeight.SemiBold) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AutoAwesome,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("search_tool_${tool.id}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (ocrSearchMatches.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DocumentScanner,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Screenshot & Receipt OCR (${ocrSearchMatches.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    ocrSearchMatches.take(5).forEach { ocr ->
                                        val ioFile = remember(ocr.path) { File(ocr.path) }
                                        val ocrMedia = remember(ocr) {
                                            MediaFile(
                                                path = ocr.path,
                                                name = ocr.fileName,
                                                sizeBytes = if (ioFile.exists()) ioFile.length() else 0L,
                                                modifiedMs = ocr.fileModifiedMs,
                                                category = MediaCategory.IMAGE,
                                                extension = ioFile.extension,
                                                mime = "image/*"
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable {
                                                    haptics.tap()
                                                    viewModel.loadPreviewOcr(ocr.path)
                                                    previewingFile = ocrMedia
                                                }
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ThumbnailImage(file = ocrMedia, size = 38.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ocr.fileName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = ocr.extractedText.ifBlank { ocr.detectedTagsCsv },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (pagedSearchResults.itemCount == 0 && searchResults.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Spacing.md),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (stats?.lastScanAt == null) "Run a storage scan first to index files" else "No matching files found",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Search checks filenames, folder paths, tools & offline screenshot OCR text.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (searchQuery.isBlank()) "Indexed Files (${pagedSearchResults.itemCount})" else "Matches (${pagedSearchResults.itemCount})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Paged index",
                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    androidx.compose.foundation.lazy.LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 360.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items(
                                            count = pagedSearchResults.itemCount,
                                            key = { idx -> pagedSearchResults[idx]?.path ?: "ph_$idx" }
                                        ) { idx ->
                                            val entity = pagedSearchResults[idx] ?: return@items
                                            val media = remember(entity) { entity.toMediaFile() }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .clickable {
                                                        haptics.tap()
                                                        viewModel.loadPreviewOcr(media.path)
                                                        previewingFile = media
                                                    }
                                                    .semantics(mergeDescendants = true) {}
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                ThumbnailImage(file = media, size = 40.dp)
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = entity.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${Formatters.formatBytes(entity.sizeBytes)} · ${entity.path.substringBeforeLast('/').substringAfterLast('/')}",
                                                        style = MonoMetricStyle.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        haptics.snap()
                                                        viewModel.vaultSearchItem(entity) { onShowSnackbar(it) }
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Lock,
                                                        contentDescription = "Lock in Private Vault",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        haptics.warning()
                                                        viewModel.trashSearchItemWithIds(entity) { msg, ids ->
                                                            if (ids.isNotEmpty()) {
                                                                onShowSnackbarWithAction(msg, "Undo") {
                                                                    viewModel.undoTrash(ids) { restoredMsg ->
                                                                        onShowSnackbar(restoredMsg)
                                                                    }
                                                                }
                                                            } else {
                                                                onShowSnackbar(msg)
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Move to Recycle Bin",
                                                        tint = Danger,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        val addOverviewPrimary: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        // Low storage banner (honors user-configurable lowSpaceAlertThresholdPercent & 24h dismiss)
        val totalDeviceBytes = stats?.totalBytes ?: 0L
        val freeBytes = stats?.freeBytes ?: Long.MAX_VALUE
        val freeRatio = if (totalDeviceBytes > 0L) freeBytes.toFloat() / totalDeviceBytes.toFloat() else 1f
        val thresholdRatio = settings.lowSpaceAlertThresholdPercent.coerceIn(3, 35) / 100f
        val isAlertDismissed = System.currentTimeMillis() < settings.lowSpaceAlertDismissedUntilMs
        if (!isAlertDismissed && (freeBytes < 1_000_000_000L || (totalDeviceBytes > 0L && freeRatio < thresholdRatio))) {
            item {
                LowSpaceAlertBanner(
                    freeBytes = freeBytes,
                    freePercent = (freeRatio * 100f).toInt().coerceIn(0, 100),
                    onCleanNow = onNavigateToJunk,
                    onSmartRules = { onNavigateToRoute(Route.SmartRules) },
                    onDismiss = { viewModel.dismissLowSpaceAlertFor24h() }
                )
            }
        }

        // Resume interrupted deep scan banner
        val checkpoint = activeCheckpoint
        if (checkpoint != null && scanState !is ScanState.Running) {
            item {
                ResumeScanBanner(
                    processedCount = checkpoint.processedCount,
                    totalCandidates = checkpoint.totalCandidates,
                    phase = checkpoint.phase,
                    onResume = { runWithGuard { viewModel.resumeInterruptedScan() } },
                    onDiscard = { viewModel.discardCheckpoint() }
                )
            }
        }

        // Permission Card if needed
        if (showPermissionCard) {
            item {
                PermissionCard(
                    title = stringResource(R.string.perm_all_files_title),
                    text = stringResource(R.string.perm_all_files_desc),
                    buttonLabel = stringResource(R.string.perm_all_files_button),
                    onClick = {
                        val outcome = SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = StorageAccess.allFilesIntent(context),
                            fallbackIntent = StorageAccess.appDetailsIntent(context),
                            diagnostics = appContainer.diagnosticsLogger
                        )
                        if (!outcome.success && outcome.message != null) {
                            onShowSnackbar(outcome.message)
                        }
                    }
                )
            }
        }

        // Partial media access banner if on Android 14+ with only selected photos
        if (StorageAccess.isPartialMediaAccess(context)) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable {
                        val outcome = SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = StorageAccess.appDetailsIntent(context),
                            diagnostics = appContainer.diagnosticsLogger
                        )
                        if (!outcome.success && outcome.message != null) {
                            onShowSnackbar(outcome.message)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Partial Photo Access (Selected Only)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Safai can only see photos you selected. Tap to allow all photos in Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // External changes rescan chip
        if (hasExternalChanges) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.requestScan() }
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Files changed on storage",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "New or modified files detected since last scan. Tap to rescan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Smart Clean Card
        item {
            SafaiCard(
                brush = brandGradientFor(palette, isDark),
                onClick = { runWithGuard { viewModel.prepareSmartPlan() } }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Text(
                                text = stringResource(R.string.home_smart_clean_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            text = stringResource(R.string.home_smart_clean_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    Button(
                        onClick = { runWithGuard { viewModel.prepareSmartPlan() } },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0F172A)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !isSmartCleaning
                    ) {
                        if (isSmartCleaning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Analyzing…",
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = "Clean Safe",
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 3. Interactive Storage Health Score & Weekly Savings Goal
        item {
            HealthScoreCard(
                stats = stats,
                history = scanHistory,
                onNavigateRoute = onNavigateToRoute,
                onExploreStorage = {
                    explorerStartPaths = emptySet()
                    explorerMoveMode = false
                    showExplorerDrawer = true
                }
            )
        }

        item {
            WeeklySavingsGoalCard(
                settings = settings,
                onSelectGoalBytes = { viewModel.setSavingsGoalBytes(it) }
            )
        }

        if (storageDiff != null || stats?.lastScanAt != null) {
            item {
                WeeklyGrowthInsightsCard(
                    diff = storageDiff,
                    anomalies = bloatAnomalies,
                    onInspectStorage = onNavigateToStorage,
                    onCleanQuickFolders = onNavigateToQuickFolders
                )
            }
        }

        item {
            AiCleanupAdvisorCard(
                state = aiAdvisorState,
                onAnalyze = { viewModel.analyzeWithAi() },
                onActionClick = handleAiAction
            )
        }

        // 4. Scan Hero Card (Morphs between Idle, Running, Finished)
        item {
            SafaiCard(
                brush = heroBrushFor(palette, isDark)
            ) {
                AnimatedContent(
                    targetState = scanState,
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                    label = "scan_hero_morph"
                ) { targetState ->
                    when (targetState) {
                        is ScanState.Idle -> {
                            Column {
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
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                            modifier = Modifier.size(54.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.img_hero_scan),
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = stringResource(R.string.home_scan_hero_title),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                            val lastScan = stats?.lastScanAt
                                            Text(
                                                text = if (lastScan == null) stringResource(R.string.home_scan_hero_never)
                                                else "Last scan: " + Formatters.formatDate(lastScan),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White.copy(alpha = 0.8f)
                                            )
                                        }
                                    }

                                    if (StorageAccess.mode(context) == StorageAccess.Mode.FULL) {
                                        Box {
                                            IconButton(onClick = { showScanMenu = true }) {
                                                Icon(
                                                    Icons.Rounded.MoreVert,
                                                    contentDescription = "Scan options",
                                                    tint = Color.White
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showScanMenu,
                                                onDismissRequest = { showScanMenu = false },
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Scan a folder…") },
                                                    leadingIcon = {
                                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        showScanMenu = false
                                                        showFolderDialog = true
                                                    }
                                                )
                                                if (scannedFolder != null) {
                                                    DropdownMenuItem(
                                                        text = { Text("Scan entire storage") },
                                                        leadingIcon = {
                                                            Icon(Icons.Rounded.Storage, contentDescription = null)
                                                        },
                                                        onClick = {
                                                            showScanMenu = false
                                                            viewModel.requestScan()
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Force full rescan (bypass delta)") },
                                                    leadingIcon = {
                                                        Icon(Icons.Rounded.Sync, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        showScanMenu = false
                                                        viewModel.forceFullScan()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (scannedFolder != null) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White.copy(alpha = 0.15f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Target: $scannedFolder",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { viewModel.requestScan() },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Clear folder",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(Spacing.md))
                                PrimaryButton(
                                    text = if (scannedFolder != null) "Scan This Folder" else stringResource(R.string.home_scan_button),
                                    onClick = {
                                        runWithGuard {
                                            val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                androidx.core.content.ContextCompat.checkSelfPermission(
                                                    context,
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                            } else true

                                            if (hasNotif) {
                                                triggerScan()
                                            } else {
                                                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                    },
                                    icon = Icons.Rounded.Radar,
                                    modifier = Modifier.fillMaxWidth().testTag("home_scan_btn")
                                )

                                if (stats?.lastScanAt == null) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Text(
                                        text = "The first scan can take several minutes on large libraries. You can leave the app.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.75f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        is ScanState.Running -> {
                            val p = targetState.progress
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 3.dp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = when (p.phase) {
                                                ScanPhase.ENUMERATING -> "Discovering files…"
                                                ScanPhase.READING_INFO -> "Reading file info…"
                                                ScanPhase.HASHING -> "Checking exact matches…"
                                                ScanPhase.COMPARING -> "Grouping duplicates…"
                                                ScanPhase.SAVING -> "Saving results…"
                                                ScanPhase.DONE -> "Finishing up…"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    TextButton(onClick = { viewModel.cancelScan() }) {
                                        Text(stringResource(R.string.home_cancel), color = Warning)
                                    }
                                }
                                Spacer(Modifier.height(Spacing.sm))

                                if (p.total > 0) {
                                    val progressFraction = (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = Color.White,
                                        trackColor = Color.White.copy(alpha = 0.22f)
                                    )
                                    Spacer(Modifier.height(Spacing.xs))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${p.processed} of ${p.total} files",
                                            style = MonoMetricStyle,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                        Text(
                                            text = if (p.groupsFound > 0) "${p.groupsFound} sets found" else "",
                                            style = MonoMetricStyle,
                                            color = Gold400
                                        )
                                    }
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = Color.White,
                                        trackColor = Color.White.copy(alpha = 0.22f)
                                    )
                                }

                                if (p.throttleLabel != null) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .semantics { liveRegion = LiveRegionMode.Polite }
                                            .testTag("scan_throttle_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BatterySaver,
                                                contentDescription = null,
                                                tint = Gold400,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = p.throttleLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                if (p.currentPath.isNotBlank()) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Text(
                                        text = p.currentPath,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        is ScanState.Finished -> {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success)
                                    Text(
                                        text = "Scan Completed",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Spacer(Modifier.height(Spacing.md))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    StatPill(
                                        icon = Icons.Rounded.Description,
                                        value = targetState.filesScanned.toString(),
                                        label = "Scanned"
                                    )
                                    StatPill(
                                        icon = Icons.Rounded.ContentCopy,
                                        value = targetState.groups.toString(),
                                        label = "Sets",
                                        tint = Gold400
                                    )
                                    StatPill(
                                        icon = Icons.Rounded.DeleteSweep,
                                        value = Formatters.formatBytes(targetState.reclaimableBytes),
                                        label = "Can free",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (targetState.unreadable > 0) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.clickable { showUnreadableDialog = true }
                                    ) {
                                        Icon(
                                            Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = Warning,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${targetState.unreadable} files could not be read (tap to view)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Warning,
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                                        )
                                    }
                                }
                                Spacer(Modifier.height(Spacing.md))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    PrimaryButton(
                                        text = stringResource(R.string.home_review_duplicates),
                                        onClick = { onNavigateToDuplicates(null) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.requestScan() },
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) {
                                        Text(stringResource(R.string.home_scan_again))
                                    }
                                }
                            }
                        }
                        is ScanState.Failed -> {
                            Column {
                                Text(
                                    text = "Scan Failed: ${targetState.message}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Danger
                                )
                                Spacer(Modifier.height(Spacing.sm))
                                PrimaryButton(
                                    text = "Retry Scan",
                                    onClick = { viewModel.requestScan() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        val addToolsAndHistorySecondary: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        // Guided Smart Tip
        item {
            SmartTipBanner(
                visible = "tip_home_sharpest" !in settings.dismissedTips,
                title = "Pro Tip · Auto-Spot Blurry Shots",
                message = "Tap Keep Sharpest Photo inside Duplicates to score image clarity and remove soft or dark copies safely.",
                actionLabel = "Try",
                onAction = { onNavigateToDuplicates("IMAGE") },
                onDismiss = { viewModel.dismissTip("tip_home_sharpest") }
            )
        }

        // 5. Customizable Clean & Utility Tools
        item {
            val visibleTools = remember(settings.homeToolOrder, settings.hiddenHomeTools) {
                settings.homeToolOrder.filter { it !in settings.hiddenHomeTools }
            }
            SectionHeader(
                title = "Clean & Utility Tools",
                action = {
                    TextButton(
                        onClick = {
                            haptics.tap()
                            showToolCustomizerSheet = true
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_customize_tools_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Customize")
                    }
                }
            )
            if (visibleTools.isEmpty()) {
                SafaiCard(tonal = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All quick tools are hidden",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { viewModel.resetHomeTools() }) {
                            Text("Restore Defaults")
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    visibleTools.chunked(2).forEach { rowIds ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            rowIds.forEach { toolId ->
                                val meta = homeToolMeta(toolId)
                                val tint = meta.accentTint ?: when (toolId) {
                                    "compressor" -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                val subtitleText = when (toolId) {
                                    "duplicates" -> "${stats?.openGroups ?: 0} sets to review"
                                    "recycle_bin" -> "${stats?.trashCount ?: 0} files staged safely"
                                    else -> meta.defaultSubtitle
                                }
                                val isMonoSubtitle = toolId == "duplicates" || toolId == "recycle_bin"
                                SafaiCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tool_$toolId"),
                                    onClick = {
                                        haptics.tap()
                                        when (toolId) {
                                            "duplicates" -> onNavigateToDuplicates(null)
                                            "photo_audit" -> onNavigateToPhotoAudit()
                                            "junk" -> onNavigateToJunk()
                                            "smart_rules" -> onNavigateToRoute(Route.SmartRules)
                                            "apk_inspector" -> onNavigateToApkInspector()
                                            "social_cleaner" -> onNavigateToSocialCleaner()
                                            "compressor" -> onNavigateToCompressor()
                                            "storage" -> onNavigateToStorage()
                                            "recycle_bin" -> onNavigateToRecycleBin()
                                            "quick_folders" -> onNavigateToQuickFolders()
                                            "file_explorer" -> {
                                                explorerStartPaths = emptySet()
                                                explorerMoveMode = false
                                                showExplorerDrawer = true
                                            }
                                        }
                                    },
                                    tonal = true
                                ) {
                                    IconBadge(meta.icon, tint)
                                    Spacer(Modifier.height(Spacing.xs))
                                    Text(meta.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = subtitleText,
                                        style = if (isMonoSubtitle) MonoMetricStyle.copy(fontSize = 11.sp) else MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (rowIds.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Security Vault Strip: Biometric Private Vault
        item {
            SafaiCard(
                tonal = true,
                onClick = {
                    haptics.tap()
                    onNavigateToPrivateVault()
                },
                modifier = Modifier.testTag("tool_private_vault")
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_vault_shield),
                                contentDescription = "Private Vault Shield",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Private Vault",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                SafetyBadgeChip(
                                    text = "AES-256",
                                    icon = Icons.Rounded.Lock,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Encrypt sensitive photos, docs & clips behind fingerprint or PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Private Vault",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Creative Utility Strip: AI Music Studio (theme-aware)
        item {
            SafaiCard(
                brush = heroBrushFor(palette, isDark),
                onClick = {
                    haptics.tap()
                    onNavigateToStudio()
                }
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
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "AI Music Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Compose Lo-Fi, Synthwave & Ambient tracks offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open AI Music Studio",
                        tint = Color.White
                    )
                }
            }
        }

        // 6. Collapsible Library Categories (Minimal by default)
        item {
            val totalIndexed = stats?.categoryTotals?.values?.sumOf { it.count } ?: 0
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { categoriesExpanded = !categoriesExpanded }
                        .padding(vertical = 2.dp)
                        .testTag("home_categories_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "File Categories",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (totalIndexed > 0) "$totalIndexed indexed files across 6 types" else "Run a scan to categorize files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (categoriesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (categoriesExpanded) "Hide categories" else "Show categories",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = categoriesExpanded) {
                    val categories = listOf(
                        MediaCategory.AUDIO to ("Audio" to CatAudio),
                        MediaCategory.IMAGE to ("Photos" to CatImage),
                        MediaCategory.VIDEO to ("Videos" to CatVideo),
                        MediaCategory.DOCUMENT to ("Documents" to CatDocument),
                        MediaCategory.ARCHIVE to ("Archives" to CatArchive),
                        MediaCategory.APK to ("APKs" to CatApk)
                    )

                    Column(
                        modifier = Modifier.padding(top = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        categories.chunked(3).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                row.forEach { (cat, info) ->
                                    val catData = stats?.categoryTotals?.get(cat)
                                    SafaiCard(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(92.dp),
                                        onClick = { onNavigateToDuplicates(cat.name) },
                                        tonal = false
                                    ) {
                                        Text(
                                            text = info.first,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = info.second
                                        )
                                        Spacer(Modifier.height(Spacing.xxs))
                                        Text(
                                            text = Formatters.formatBytes(catData?.bytes ?: 0L),
                                            style = MonoMetricStyle.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${catData?.count ?: 0} files",
                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            CleanupTimelineCard(
                history = scanHistory,
                totalFreedBytes = stats?.totalFreedBytes ?: 0L,
                onOpenActivityTimeline = {
                    haptics.tap()
                    onNavigateToRoute(Route.CleanupHistory)
                }
            )
        }

        // 7. Milestones & Impact Card
        item {
            MilestoneProgressCard(totalFreedBytes = stats?.totalFreedBytes ?: 0L)
        }

        item { Spacer(Modifier.height(Spacing.xl)) }
        }

        TwoPaneSplitLayout(
            modifier = contentModifier,
            primaryWeight = 0.46f,
            secondaryWeight = 0.54f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg),
                    content = addOverviewPrimary
                )
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg)
                ) {
                    addSearchAndBanners()
                    addToolsAndHistorySecondary()
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg)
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
                onShowSnackbarWithAction(
                    "Cleaned ${Formatters.formatBytes(batch.bytes)} safely",
                    "Undo"
                ) {
                    viewModel.undoTrash(ids) { restoredMsg ->
                        onShowSnackbar(restoredMsg)
                    }
                }
            } else {
                onShowSnackbar("Cleaned ${Formatters.formatBytes(batch.bytes)} successfully")
            }
        }
    }

    // Smart Clean Bottom Sheet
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
        var customPath by remember { mutableStateOf("") }
        val commonFolders = remember {
            listOf(
                "Downloads" to "/storage/emulated/0/Download",
                "Camera & Photos (DCIM)" to "/storage/emulated/0/DCIM",
                "Pictures" to "/storage/emulated/0/Pictures",
                "Music" to "/storage/emulated/0/Music",
                "Documents" to "/storage/emulated/0/Documents",
                "Movies & Videos" to "/storage/emulated/0/Movies"
            )
        }

        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text("Select Folder to Scan", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        "Scan only a specific directory instead of the whole storage:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customPath,
                        onValueChange = { customPath = it },
                        label = { Text("Custom Folder Path") },
                        placeholder = { Text("/storage/emulated/0/...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        trailingIcon = {
                            if (customPath.isNotBlank()) {
                                IconButton(onClick = { customPath = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                }
                            }
                        }
                    )
                    Text(
                        "Or choose a common folder:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(commonFolders.size) { idx ->
                            val (name, path) = commonFolders[idx]
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (customPath == path) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { customPath = path }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = customPath.trim()
                        if (target.isNotBlank()) {
                            showFolderDialog = false
                            viewModel.scanFolder(target)
                        }
                    },
                    enabled = customPath.isNotBlank()
                ) {
                    Text("Scan Folder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showUnreadableDialog) {
        val issues = remember { viewModel.readScanIssues() }
        AlertDialog(
            onDismissRequest = { showUnreadableDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Warning)
                    Text("Unreadable Files (${issues.size})", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        "These files could not be opened or hashed due to Android permission restrictions, broken symlinks, or file system errors:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (issues.isEmpty()) {
                        Text("No detailed issues logged.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(issues.size) { idx ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = issues[idx],
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(Spacing.sm)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUnreadableDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showAppearanceSheet) {
        QuickAppearanceSheet(
            settings = settings,
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onSelectLightSurfaceStyle = { viewModel.setLightSurfaceStyle(it) },
            onUpdateNightHours = { s, e -> viewModel.setNightHours(s, e) },
            onSelectPalette = { viewModel.setAccentPalette(it) },
            onToggleAmoled = { viewModel.setAmoledBlack(it) },
            onToggleDynamicColor = { viewModel.setDynamicColor(it) },
            onToggleBatterySaverDark = { viewModel.setAutoDarkOnBatterySaver(it) },
            onSelectFontScale = { viewModel.setFontScalePreset(it) },
            onToggleHighContrast = { viewModel.setHighContrastMode(it) },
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
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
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
                val outcome = SafeFileActions.openFile(
                    context = context,
                    file = File(file.path),
                    mime = file.mime,
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            },
            onShare = {
                val outcome = SafeFileActions.shareFile(
                    context = context,
                    file = File(file.path),
                    mime = file.mime,
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            },
            onRename = matchedEntity?.let { entity ->
                { newName ->
                    viewModel.renameSearchItem(entity, newName) { onShowSnackbar(it) }
                }
            },
            onLockInVault = matchedEntity?.let { entity ->
                {
                    viewModel.vaultSearchItem(entity) { onShowSnackbar(it) }
                }
            },
            onMoveToTrash = matchedEntity?.let { entity ->
                {
                    viewModel.trashSearchItemWithIds(entity) { msg, ids ->
                        if (ids.isNotEmpty()) {
                            onShowSnackbarWithAction(msg, "Undo") {
                                viewModel.undoTrash(ids) { restoredMsg ->
                                    onShowSnackbar(restoredMsg)
                                }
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
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            },
            onMoveFiles = { paths, targetDir ->
                viewModel.moveFilesToDirectory(paths, targetDir) { res ->
                    if (res.movedPairs.isNotEmpty()) {
                        onShowSnackbarWithAction(
                            "Moved ${res.movedPairs.size} file(s) to ${targetDir.name}",
                            "Undo"
                        ) {
                            viewModel.undoMove(res.movedPairs) { restored ->
                                onShowSnackbar("Moved back $restored file(s)")
                            }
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
                            viewModel.undoTrash(ids) { restoredMsg ->
                                onShowSnackbar(restoredMsg)
                            }
                        }
                    } else {
                        onShowSnackbar("No files were moved to Recycle Bin")
                    }
                }
            },
            onOpenFile = { file ->
                val outcome = SafeFileActions.openFile(context, file, null, appContainer.diagnosticsLogger)
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            }
        )
    }

    if (showToolCustomizerSheet) {
        HomeToolCustomizerSheet(
            order = settings.homeToolOrder,
            hiddenTools = settings.hiddenHomeTools,
            onUpdateTools = { nextOrder, nextHidden ->
                viewModel.updateHomeTools(nextOrder, nextHidden)
            },
            onResetDefaults = {
                viewModel.resetHomeTools()
            },
            onDismiss = { showToolCustomizerSheet = false }
        )
    }

    if (settings.onboardingDone && !settings.safetyTourCompleted) {
        SafetyTourSheet(
            onFinish = {
                viewModel.completeSafetyTour()
                onShowSnackbar("Safety guardrails confirmed")
            },
            onDismiss = { viewModel.completeSafetyTour() }
        )
    }
}
