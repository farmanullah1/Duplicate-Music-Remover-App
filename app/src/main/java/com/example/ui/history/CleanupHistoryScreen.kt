package com.example.ui.history

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.example.R
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.core.UiError
import com.example.data.db.CleanupHistoryEntity
import com.example.data.report.StorageReportExporter
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.RollbackResult
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class HistoryToolFilter(val sourceKey: String?, val label: String) {
    ALL(null, "All Runs"),
    SMART_CLEAN("SMART_CLEAN", "Smart Clean"),
    DOWNLOADS("DOWNLOADS_ORGANIZER", "Downloads"),
    PHOTO_AUDIT("PHOTO_AUDIT", "Photo Audit"),
    DUPLICATES("DUPLICATES", "Duplicates")
}

class CleanupHistoryViewModel(
    private val repository: CleanupHistoryRepository,
    private val diagnostics: DiagnosticsLogger? = null,
    private val storageReportExporter: StorageReportExporter? = null
) : ViewModel() {

    val history: StateFlow<List<CleanupHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val netFreedBytes: StateFlow<Long> = repository.netFreedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _selectedFilter = MutableStateFlow(HistoryToolFilter.ALL)
    val selectedFilter: StateFlow<HistoryToolFilter> = _selectedFilter.asStateFlow()

    private val _rollingBackId = MutableStateFlow<Long?>(null)
    val rollingBackId: StateFlow<Long?> = _rollingBackId.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun setFilter(filter: HistoryToolFilter) {
        _selectedFilter.value = filter
    }

    fun clearError() {
        _errorState.value = null
    }

    fun rollbackRun(entryId: Long, onResult: (RollbackResult) -> Unit) {
        if (_rollingBackId.value != null) return
        viewModelScope.launch {
            _rollingBackId.value = entryId
            try {
                val res = repository.rollbackRun(entryId)
                onResult(res)
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Rollback failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Rollback Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onResult(RollbackResult(0, 0, err.message))
            } finally {
                _rollingBackId.value = null
            }
        }
    }

    fun exportReport(context: Context, uri: Uri, isPdf: Boolean, onDone: (String) -> Unit) {
        val exporter = storageReportExporter ?: run {
            onDone("Report exporter unavailable")
            return
        }
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = exporter.buildSnapshot()
                val res = if (isPdf) {
                    exporter.writePdfToUri(context, uri, snapshot)
                } else {
                    exporter.writeCsvToUri(context, uri, snapshot)
                }
                res.onSuccess {
                    onDone(if (isPdf) "Exported PDF storage report" else "Exported CSV storage report")
                }.onFailure { err ->
                    val uiErr = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Report export failed", err)
                        ?: UiError(DiagnosticsSubsystem.STORAGE, "Export Failed", err.localizedMessage ?: "Export failed")
                    _errorState.value = uiErr
                    onDone(uiErr.message)
                }
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareReport(context: Context, isPdf: Boolean, onReady: (File?, String) -> Unit) {
        val exporter = storageReportExporter ?: run {
            onReady(null, "Report exporter unavailable")
            return
        }
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = exporter.buildSnapshot()
                val file = exporter.createShareFile(context, isPdf, snapshot)
                onReady(file, if (isPdf) "application/pdf" else "text/csv")
            } catch (e: Exception) {
                val uiErr = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Report share failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Share Failed", e.localizedMessage ?: "Share failed")
                _errorState.value = uiErr
                onReady(null, uiErr.message)
            } finally {
                _isExporting.value = false
            }
        }
    }
}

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
                storageReportExporter = c.storageReportExporter
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val entries by viewModel.history.collectAsStateWithLifecycle()
    val netFreedBytes by viewModel.netFreedBytes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val rollingBackId by viewModel.rollingBackId.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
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
            onNavigateBack = onNavigateBack,
            modifier = contentModifier
        )
    }
}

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
    onShareReport: (() -> Unit)? = null
) {
    val filtered = remember(entries, selectedFilter) {
        val key = selectedFilter.sourceKey
        if (key == null) entries else entries.filter { it.toolSource == key }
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
            illustrationRes = R.drawable.img_empty_clean,
            title = "No Cleanup Runs Yet",
            message = "Smart Clean, Photo Audit, and Downloads Organizer runs will appear here with one-tap batch rollback.",
            actionLabel = "Back to Dashboard",
            onAction = onNavigateBack,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    val summaryPane: @Composable () -> Unit = {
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Net Reclaimed Storage",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatBytes(netFreedBytes),
                            style = MonoMetricStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${entries.size} total runs · $recoverableRuns reversible via Trash",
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onExportPdf != null) {
                            FilledTonalButton(
                                onClick = onExportPdf,
                                enabled = !isExporting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("history_export_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export PDF", maxLines = 1, fontSize = 12.sp)
                            }
                        }
                        if (onExportCsv != null) {
                            OutlinedButton(
                                onClick = onExportCsv,
                                enabled = !isExporting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("history_export_csv_btn")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export CSV", maxLines = 1, fontSize = 12.sp)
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

            MonthlyCleanupHeatmapCard(entries = entries)

            UnifiedFilterBar(
                options = filterOptions,
                selectedId = selectedFilter,
                onSelect = onSelectFilter,
                showReset = selectedFilter != HistoryToolFilter.ALL,
                onReset = { onSelectFilter(HistoryToolFilter.ALL) }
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
                onAction = { onSelectFilter(HistoryToolFilter.ALL) },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("history_list"),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(bottom = Spacing.xl)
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
                summaryPane()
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
                contentPadding = PaddingValues(bottom = Spacing.xl)
            ) {
                item(key = "history_summary_header") {
                    summaryPane()
                    Spacer(Modifier.height(Spacing.xs))
                }
                if (filtered.isEmpty()) {
                    item(key = "history_empty_filter") {
                        EmptyState(
                            icon = Icons.Rounded.FilterListOff,
                            title = "No Matching Activity",
                            message = "No cleanup runs recorded under ${selectedFilter.label}.",
                            actionLabel = "Show All Runs",
                            onAction = { onSelectFilter(HistoryToolFilter.ALL) },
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
            }
        }
    )
}

@Composable
fun MonthlyCleanupHeatmapCard(
    entries: List<CleanupHistoryEntity>,
    modifier: Modifier = Modifier,
    initialMonth: YearMonth = YearMonth.now()
) {
    var currentMonth by remember { mutableStateOf(initialMonth) }
    var selectedDayOfMonth by remember(currentMonth) { mutableStateOf<Int?>(null) }

    val zoneId = remember { ZoneId.systemDefault() }
    val dayStats = remember(entries, currentMonth, zoneId) {
        val map = HashMap<Int, Pair<Int, Long>>()
        for (entry in entries) {
            if (entry.rolledBack) continue
            val localDate = Instant.ofEpochMilli(entry.timestampMs).atZone(zoneId).toLocalDate()
            if (YearMonth.from(localDate) == currentMonth) {
                val cur = map[localDate.dayOfMonth] ?: (0 to 0L)
                map[localDate.dayOfMonth] = (cur.first + 1) to (cur.second + entry.bytesFreed.coerceAtLeast(0L))
            }
        }
        map
    }

    val maxBytes = remember(dayStats) {
        dayStats.values.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    }
    val activeDays = remember(dayStats) { dayStats.count { it.value.first > 0 } }
    val monthFreed = remember(dayStats) { dayStats.values.sumOf { it.second } }
    val monthLabel = remember(currentMonth) {
        val name = currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$name ${currentMonth.year}"
    }
    val monthShort = remember(currentMonth) {
        currentMonth.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
    val nowMonth = remember { YearMonth.now() }

    SafaiCard(
        tonal = false,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_heatmap_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { currentMonth = currentMonth.minusMonths(1) },
                modifier = Modifier.size(48.dp).testTag("history_heatmap_prev_btn")
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$activeDays active day(s) · ${Formatters.formatBytes(monthFreed)} freed",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = { if (currentMonth < nowMonth) currentMonth = currentMonth.plusMonths(1) },
                enabled = currentMonth < nowMonth,
                modifier = Modifier.size(48.dp).testTag("history_heatmap_next_btn")
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { dow ->
                Text(
                    text = dow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        val leadingBlanks = (currentMonth.atDay(1).dayOfWeek.value - 1).coerceIn(0, 6)
        val totalDays = currentMonth.lengthOfMonth()
        val totalCells = leadingBlanks + totalDays
        val weeks = (totalCells + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in 0 until weeks) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = week * 7 + col
                        val day = cellIndex - leadingBlanks + 1
                        if (day in 1..totalDays) {
                            val stats = dayStats[day]
                            val runs = stats?.first ?: 0
                            val bytes = stats?.second ?: 0L
                            val ratio = if (runs == 0) 0f else (bytes.toFloat() / maxBytes.toFloat()).coerceIn(0.15f, 1f)
                            val cellColor = when {
                                runs == 0 -> MaterialTheme.colorScheme.surfaceContainerHigh
                                ratio < 0.35f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                ratio < 0.70f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            val textColor = when {
                                runs > 0 && ratio >= 0.70f -> MaterialTheme.colorScheme.onPrimary
                                runs > 0 -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val isSelected = selectedDayOfMonth == day

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(cellColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.onSurface,
                                                RoundedCornerShape(8.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        selectedDayOfMonth = if (selectedDayOfMonth == day) null else day
                                    }
                                    .semantics {
                                        contentDescription = "$monthShort $day: $runs runs, ${Formatters.formatBytes(bytes)}"
                                    }
                                    .testTag("heatmap_day_$day"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.toString(),
                                    style = MonoMetricStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (runs > 0) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = textColor
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(36.dp))
                        }
                    }
                }
            }
        }

        selectedDayOfMonth?.let { day ->
            val stats = dayStats[day]
            val runs = stats?.first ?: 0
            val bytes = stats?.second ?: 0L
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_heatmap_day_detail")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$monthShort $day: $runs run(s) · ${Formatters.formatBytes(bytes)} freed",
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupHistoryEntryCard(
    entry: CleanupHistoryEntity,
    isRollingBack: Boolean,
    onRollback: () -> Unit
) {
    val canRollback = entry.trashIdsCsv.isNotBlank() && !entry.rolledBack
    val (toolLabel, toolIcon, toolTint) = remember(entry.toolSource) {
        toolVisuals(entry.toolSource)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (entry.rolledBack) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_entry_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(
                    icon = toolIcon,
                    tint = if (entry.rolledBack) MaterialTheme.colorScheme.onSurfaceVariant else toolTint,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.summaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$toolLabel · ${Formatters.formatDate(entry.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatBytes(entry.bytesFreed),
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = if (entry.rolledBack) MaterialTheme.colorScheme.onSurfaceVariant else Success
                    )
                    Text(
                        text = "${entry.itemCount} item(s)",
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entry.sampleNames.isNotBlank()) {
                Text(
                    text = entry.sampleNames,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    entry.rolledBack -> SafetyBadgeChip(
                        text = "Rolled Back",
                        icon = Icons.Rounded.CheckCircle,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    entry.trashIdsCsv.isNotBlank() -> SafetyBadgeChip(
                        text = "Recoverable via Trash",
                        icon = Icons.Rounded.RestoreFromTrash,
                        tint = Success
                    )
                    else -> SafetyBadgeChip(
                        text = "Direct Cache Purge",
                        icon = Icons.Rounded.Bolt,
                        tint = Warning
                    )
                }

                if (canRollback) {
                    FilledTonalButton(
                        onClick = onRollback,
                        enabled = !isRollingBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("history_rollback_${entry.id}")
                    ) {
                        if (isRollingBack) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Restoring…")
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Undo Run")
                        }
                    }
                }
            }
        }
    }
}

private fun toolVisuals(source: String): Triple<String, ImageVector, Color> = when (source) {
    "SMART_CLEAN" -> Triple("Smart Clean", Icons.Rounded.AutoAwesome, Success)
    "DOWNLOADS_ORGANIZER" -> Triple("Downloads Organizer", Icons.Rounded.DownloadDone, Gold400)
    "PHOTO_AUDIT" -> Triple("Photo Audit", Icons.Rounded.PhotoFilter, CatImage)
    "DUPLICATES" -> Triple("Duplicates", Icons.Rounded.ContentCopy, CatAudio)
    else -> Triple(source.replace('_', ' '), Icons.Rounded.CleaningServices, CatDocument)
}
