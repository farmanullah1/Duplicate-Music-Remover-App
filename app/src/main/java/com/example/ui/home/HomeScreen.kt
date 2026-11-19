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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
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
                diagnostics = c.diagnosticsLogger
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

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchActive by viewModel.searchActive.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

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

    var crashInfo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        viewModel.refreshStats()
        val (crashed, msg) = com.example.SafaiApp.checkAndClearCrashMarker(context)
        if (crashed) {
            crashInfo = msg ?: "Unexpected termination recovered"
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
        modifier = modifier
    ) { contentModifier ->
        LazyColumn(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg)
        ) {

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

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val visibleMatches = remember(searchResults) { searchResults.take(20) }
                            if (visibleMatches.isEmpty()) {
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
                                        text = "Search checks filenames and folder paths across all scanned categories.",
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
                                            text = if (searchQuery.isBlank()) "Largest Indexed Files" else "Matches (${searchResults.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Showing ${visibleMatches.size}",
                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    visibleMatches.forEach { entity ->
                                        val media = remember(entity) { entity.toMediaFile() }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable {
                                                    haptics.tap()
                                                    previewingFile = media
                                                }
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

        // Crash Recovery Banner
        if (crashInfo != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Safai Recovered from an Error",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Crash detected: ${crashInfo}. Diagnostics were recorded safely to crash.log.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { crashInfo = null }) {
                                Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    crashInfo = null
                                    val f = File(context.filesDir, "crash.log")
                                    val outcome = SafeFileActions.shareFile(
                                        context = context,
                                        file = f,
                                        mime = "text/plain",
                                        diagnostics = appContainer.diagnosticsLogger
                                    )
                                    if (!outcome.success && outcome.message != null) {
                                        onShowSnackbar(outcome.message)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Share Crash Log", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Low storage banner
        val freeBytes = stats?.freeBytes ?: Long.MAX_VALUE
        if (freeBytes < 1024L * 1024L * 1024L) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Warning.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Warning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = Warning)
                            Text(
                                text = stringResource(R.string.home_low_storage_banner),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = onNavigateToJunk) {
                            Text("Clean now", color = Warning, fontWeight = FontWeight.Bold)
                        }
                    }
                }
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

        // 3. Interactive Storage Health Score & Cleanup History Timeline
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
            CleanupTimelineCard(
                history = scanHistory,
                totalFreedBytes = stats?.totalFreedBytes ?: 0L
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

        // 5. Consolidated Clean & Utility Tools
        item {
            SectionHeader(title = "Clean & Utility Tools")
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_duplicates"),
                        onClick = {
                            haptics.tap()
                            onNavigateToDuplicates(null)
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.ContentCopy, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Duplicates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${stats?.openGroups ?: 0} sets to review",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_photo_audit"),
                        onClick = {
                            haptics.tap()
                            onNavigateToPhotoAudit()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.PhotoFilter, CatImage)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Photo Audit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Swipe blurry & dark shots",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_junk"),
                        onClick = {
                            haptics.tap()
                            onNavigateToJunk()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.CleaningServices, CatApk)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Junk Clean", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Temp caches & empty files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_apk_inspector"),
                        onClick = {
                            haptics.tap()
                            onNavigateToApkInspector()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.InstallMobile, Gold400)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("APK & Downloads", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Inspect installers & old files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_social_cleaner"),
                        onClick = {
                            haptics.tap()
                            onNavigateToSocialCleaner()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.Chat, CatVideo)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Social Cleaner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "WhatsApp & Telegram junk",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_compressor"),
                        onClick = {
                            haptics.tap()
                            onNavigateToCompressor()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.Speed, MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Media Compressor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Shrink photos & audio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_storage"),
                        onClick = {
                            haptics.tap()
                            onNavigateToStorage()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.PieChart, CatDocument)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Storage & Apps", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Treemap, forecast & apps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_recycle_bin"),
                        onClick = {
                            haptics.tap()
                            onNavigateToRecycleBin()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.DeleteOutline, Danger)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Recycle Bin", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${stats?.trashCount ?: 0} files staged safely",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_quick_folders"),
                        onClick = {
                            haptics.tap()
                            onNavigateToQuickFolders()
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.FolderDelete, CatAudio)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("Quick Folders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "WhatsApp, Downloads & Shots",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SafaiCard(
                        modifier = Modifier.weight(1f).testTag("tool_file_explorer"),
                        onClick = {
                            haptics.tap()
                            explorerStartPaths = emptySet()
                            explorerMoveMode = false
                            showExplorerDrawer = true
                        },
                        tonal = true
                    ) {
                        IconBadge(Icons.Rounded.FolderOpen, CatArchive)
                        Spacer(Modifier.height(Spacing.xs))
                        Text("File Explorer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Browse, batch move & share",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

        // 7. Milestones & Impact Card
        item {
            MilestoneProgressCard(totalFreedBytes = stats?.totalFreedBytes ?: 0L)
        }

        item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }

    // Smart Clean Bottom Sheet
    if (smartPlan != null) {
        val plan = smartPlan!!
        ModalBottomSheet(
            onDismissRequest = { viewModel.clearSmartPlan() },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    IconBadge(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "Smart Clean Plan",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Safe to clean ${Formatters.formatBytes(plan.totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                SafetyBadgeChip(
                    text = "Always keeps 1 original copy · Moves trash safely",
                    tint = Success
                )

                Text(
                    text = "Includes only 100% byte-identical duplicate copies and safe temporary junk.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Exact duplicate copies:", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${plan.exactDuplicateFiles.size} files (${Formatters.formatBytes(plan.exactDuplicateFiles.sumOf { it.sizeBytes })})",
                                style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Safe auto-selected junk:", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${plan.junk.sumOf { it.items.size }} items (${Formatters.formatBytes(plan.junk.sumOf { it.totalBytes })})",
                                style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                if (plan.totalBytes > 0) {
                    PrimaryButton(
                        text = "Clean ${Formatters.formatBytes(plan.totalBytes)}",
                        onClick = {
                            viewModel.executeSmartClean { batch ->
                                if (batch.failed.isNotEmpty() && batch.succeeded.isEmpty()) {
                                    onShowSnackbar("Could not clean: ${batch.failed.first()}")
                                } else {
                                    onShowSnackbar("Cleaned ${Formatters.formatBytes(batch.bytes)} successfully")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        val hasScanned = stats?.lastScanAt != null
                        if (!hasScanned) {
                            Text(
                                text = "No scan data found yet. Safai needs to perform a quick scan first to discover exact duplicate files and junk.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PrimaryButton(
                                text = "Scan Now",
                                onClick = {
                                    viewModel.clearSmartPlan()
                                    triggerScan()
                                },
                                icon = Icons.Rounded.Radar,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = "Everything is already clean! No exact duplicate copies or temporary junk files were found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { viewModel.clearSmartPlan() },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }
        }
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
        FilePreviewSheet(
            file = file,
            onDismiss = { previewingFile = null },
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
}
