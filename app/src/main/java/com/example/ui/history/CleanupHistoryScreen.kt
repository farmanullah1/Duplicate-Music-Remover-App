package com.example.ui.history

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.db.CleanupHistoryEntity
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun CleanupHistoryScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiagnostics: () -> Unit = {},
    viewModel: CleanupHistoryViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            CleanupHistoryViewModel(
                repository = c.cleanupHistoryRepository,
                diagnostics = c.diagnosticsLogger,
                storageReportExporter = c.storageReportExporter,
                stringResolver = c.stringResolver
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val entries by viewModel.history.collectAsStateWithLifecycle()
    val netFreedBytes by viewModel.netFreedBytes.collectAsStateWithLifecycle()
    val netDiskReclaimedBytes by viewModel.netDiskReclaimedBytes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val rollingBackId by viewModel.rollingBackId.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = com.example.data.settings.AppSettings())
    val latestSession by appContainer.database.scanSessionDao().latest().collectAsStateWithLifecycle(initialValue = null)
    var showReportCardSheet by remember { mutableStateOf(false) }
    val haptics = rememberSafaiHaptics()

    val pdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.exportReport(context, uri, isPdf = true) { msg -> onShowSnackbar(msg) }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportReport(context, uri, isPdf = false) { msg -> onShowSnackbar(msg) }
        }
    }

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = "Cleanup Activity",
        subtitle = if (entries.isNotEmpty()) "${entries.size} recorded run(s)" else null,
        onNavigateBack = onNavigateBack,
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier
    ) { contentModifier ->
        CleanupHistoryContent(
            entries = entries,
            netFreedBytes = netFreedBytes,
            netDiskReclaimedBytes = netDiskReclaimedBytes,
            selectedFilter = selectedFilter,
            rollingBackId = rollingBackId,
            isExporting = isExporting,
            onSelectFilter = {
                haptics.tap()
                viewModel.setFilter(it)
            },
            onRollbackRun = { entry ->
                haptics.confirm()
                viewModel.rollbackRun(entry.id) { result ->
                    onShowSnackbar(result.message)
                }
            },
            onExportPdf = {
                haptics.tap()
                pdfExportLauncher.launch("safai_report_${System.currentTimeMillis()}.pdf")
            },
            onExportCsv = {
                haptics.tap()
                csvExportLauncher.launch("safai_report_${System.currentTimeMillis()}.csv")
            },
            onShareReport = {
                haptics.tap()
                viewModel.shareReport(context, isPdf = true) { file, mimeOrMsg ->
                    if (file != null) {
                        val res = SafeFileActions.shareFile(context, file, mimeOrMsg, appContainer.diagnosticsLogger)
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    } else {
                        onShowSnackbar(mimeOrMsg)
                    }
                }
            },
            onOpenReportCard = {
                haptics.tap()
                showReportCardSheet = true
            },
            streakWeeks = settings.cleanupStreakWeeks,
            bestStreakWeeks = settings.bestStreakWeeks,
            onNavigateBack = onNavigateBack,
            modifier = contentModifier
        )
    }

    if (showReportCardSheet) {
        MonthlyReportCardSheet(
            entries = entries,
            streakWeeks = settings.cleanupStreakWeeks,
            bestStreakWeeks = settings.bestStreakWeeks,
            healthScore = latestSession?.healthScore ?: 86,
            diagnostics = appContainer.diagnosticsLogger,
            onShowSnackbar = onShowSnackbar,
            onDismiss = { showReportCardSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CleanupHistoryContent(
    entries: List<CleanupHistoryEntity>,
    netFreedBytes: Long,
    selectedFilter: HistoryToolFilter,
    rollingBackId: Long?,
    onSelectFilter: (HistoryToolFilter) -> Unit,
    onRollbackRun: (CleanupHistoryEntity) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    isExporting: Boolean = false,
    onExportPdf: (() -> Unit)? = null,
    onExportCsv: (() -> Unit)? = null,
    onShareReport: (() -> Unit)? = null,
    onOpenReportCard: (() -> Unit)? = null,
    streakWeeks: Int = 0,
    bestStreakWeeks: Int = 0,
    netDiskReclaimedBytes: Long = netFreedBytes
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedWeekOffset by remember { mutableStateOf<Int?>(null) }
    val filtered = remember(entries, selectedFilter, searchQuery, selectedWeekOffset) {
        CleanupHistoryAnalytics.filterEntries(entries, selectedFilter, searchQuery, selectedWeekOffset)
    }

    val filterOptions = remember(entries) {
        HistoryToolFilter.entries.map { f ->
            val count = if (f.sourceKey == null) entries.size else entries.count { it.toolSource == f.sourceKey }
            QuickFilterOption(f, f.label, count)
        }
    }

    val recoverableRuns = remember(entries) {
        entries.count { !it.rolledBack && it.trashIdsCsv.isNotBlank() }
    }

    if (entries.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.History,
            illustrationRes = R.drawable.img_empty_history,
            title = "No Cleanup Runs Yet",
            message = "Smart Clean, Photo Audit, and Downloads Organizer runs will appear here with one-tap batch rollback.",
            actionLabel = "Back to Dashboard",
            onAction = onNavigateBack,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    val summaryPane: @Composable (showAnalyticsInline: Boolean) -> Unit = { showAnalyticsInline ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SafaiCard(
                tonal = true,
                modifier = Modifier.testTag("history_summary_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stagedInBinBytes = remember(entries) {
                        entries.filter { !it.rolledBack && it.movedToTrashBytes > 0L }
                            .sumOf { it.movedToTrashBytes }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.w22_net_reclaimed_storage_6bf16),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatBytes(netDiskReclaimedBytes),
                            style = MonoMetricStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        val stagedSuffix = if (stagedInBinBytes > 0L) {
                            " · ${Formatters.formatBytes(stagedInBinBytes)} staged in Trash"
                        } else ""
                        Text(
                            text = "${entries.size} total runs · $recoverableRuns reversible$stagedSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconBadge(
                        icon = Icons.Rounded.History,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 48.dp
                    )
                }

                if (onExportPdf != null || onExportCsv != null || onShareReport != null) {
                    Spacer(Modifier.height(Spacing.sm))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        if (onExportPdf != null) {
                            FilledTonalButton(
                                onClick = onExportPdf,
                                enabled = !isExporting,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("history_export_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.w22_export_pdf_af807), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                        if (onExportCsv != null) {
                            OutlinedButton(
                                onClick = onExportCsv,
                                enabled = !isExporting,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("history_export_csv_btn")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.w22_export_csv_c04f1), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                        if (onOpenReportCard != null) {
                            FilledTonalButton(
                                onClick = onOpenReportCard,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("history_report_card_btn")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.w23_report_card_btn), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                        if (onShareReport != null) {
                            IconButton(
                                onClick = onShareReport,
                                enabled = !isExporting,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("history_share_report_btn")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share storage report")
                            }
                        }
                    }
                }
            }

            if (showAnalyticsInline) {
                CleanupImpactTimelineCard(
                    entries = entries,
                    selectedWeekOffset = selectedWeekOffset,
                    onSelectWeekOffset = {
                        selectedWeekOffset = it
                    }
                )
                MonthlyCleanupHeatmapCard(entries = entries)
                StreaksAndMilestonesCard(
                    entries = entries,
                    streakWeeks = streakWeeks,
                    bestStreakWeeks = bestStreakWeeks
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = androidx.compose.ui.res.stringResource(R.string.history_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = androidx.compose.ui.res.stringResource(R.string.history_search_clear_cd)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )

            if (selectedWeekOffset != null) {
                val weekLabel = if (selectedWeekOffset == 0) "Now" else "${selectedWeekOffset}w"
                InputChip(
                    selected = true,
                    onClick = { selectedWeekOffset = null },
                    label = { Text("Week: $weekLabel", maxLines = 1) },
                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Clear week filter", modifier = Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_active_week_chip")
                )
            }

            UnifiedFilterBar(
                options = filterOptions,
                selectedId = selectedFilter,
                onSelect = onSelectFilter,
                showReset = selectedFilter != HistoryToolFilter.ALL || searchQuery.isNotBlank() || selectedWeekOffset != null,
                onReset = {
                    searchQuery = ""
                    selectedWeekOffset = null
                    onSelectFilter(HistoryToolFilter.ALL)
                }
            )
        }
    }

    val listPane: @Composable () -> Unit = {
        if (filtered.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.FilterListOff,
                title = "No Matching Activity",
                message = "No cleanup runs recorded under ${selectedFilter.label}.",
                actionLabel = "Show All Runs",
                onAction = {
                    searchQuery = ""
                    selectedWeekOffset = null
                    onSelectFilter(HistoryToolFilter.ALL)
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("history_list"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(bottom = Spacing.xxl)
            ) {
                items(filtered, key = { it.id }) { entry ->
                    CleanupHistoryEntryCard(
                        entry = entry,
                        isRollingBack = rollingBackId == entry.id,
                        onRollback = { onRollbackRun(entry) }
                    )
                }
            }
        }
    }

    TwoPaneSplitLayout(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.md),
        primaryWeight = 0.42f,
        secondaryWeight = 0.58f,
        primaryPane = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                summaryPane(true)
            }
        },
        secondaryPane = {
            Box(modifier = Modifier.fillMaxSize().padding(top = Spacing.xs)) {
                listPane()
            }
        },
        compactContent = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = Spacing.xs)
                    .testTag("history_list"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(bottom = Spacing.xxl)
            ) {
                item(key = "history_summary_header") {
                    summaryPane(false)
                    Spacer(Modifier.height(Spacing.xs))
                }
                if (filtered.isEmpty()) {
                    item(key = "history_empty_filter") {
                        EmptyState(
                            icon = Icons.Rounded.FilterListOff,
                            title = "No Matching Activity",
                            message = "No cleanup runs recorded under ${selectedFilter.label}.",
                            actionLabel = "Show All Runs",
                            onAction = {
                                searchQuery = ""
                                selectedWeekOffset = null
                                onSelectFilter(HistoryToolFilter.ALL)
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { entry ->
                        CleanupHistoryEntryCard(
                            entry = entry,
                            isRollingBack = rollingBackId == entry.id,
                            onRollback = { onRollbackRun(entry) }
                        )
                    }
                }
                item(key = "history_impact_timeline") {
                    Spacer(Modifier.height(Spacing.xs))
                    CleanupImpactTimelineCard(
                        entries = entries,
                        selectedWeekOffset = selectedWeekOffset,
                        onSelectWeekOffset = { selectedWeekOffset = it }
                    )
                }
                item(key = "history_monthly_heatmap") {
                    MonthlyCleanupHeatmapCard(entries = entries)
                }
                item(key = "history_milestones_card") {
                    StreaksAndMilestonesCard(
                        entries = entries,
                        streakWeeks = streakWeeks,
                        bestStreakWeeks = bestStreakWeeks
                    )
                }
            }
        }
    )
}
