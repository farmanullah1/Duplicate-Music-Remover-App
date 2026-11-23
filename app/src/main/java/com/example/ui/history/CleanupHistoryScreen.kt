package com.example.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.example.R
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.core.UiError
import com.example.data.db.CleanupHistoryEntity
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

enum class HistoryToolFilter(val sourceKey: String?, val label: String) {
    ALL(null, "All Runs"),
    SMART_CLEAN("SMART_CLEAN", "Smart Clean"),
    DOWNLOADS("DOWNLOADS_ORGANIZER", "Downloads"),
    PHOTO_AUDIT("PHOTO_AUDIT", "Photo Audit"),
    DUPLICATES("DUPLICATES", "Duplicates")
}

class CleanupHistoryViewModel(
    private val repository: CleanupHistoryRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    val history: StateFlow<List<CleanupHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val netFreedBytes: StateFlow<Long> = repository.netFreedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _selectedFilter = MutableStateFlow(HistoryToolFilter.ALL)
    val selectedFilter: StateFlow<HistoryToolFilter> = _selectedFilter.asStateFlow()

    private val _rollingBackId = MutableStateFlow<Long?>(null)
    val rollingBackId: StateFlow<Long?> = _rollingBackId.asStateFlow()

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
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val entries by viewModel.history.collectAsStateWithLifecycle()
    val netFreedBytes by viewModel.netFreedBytes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val rollingBackId by viewModel.rollingBackId.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val haptics = rememberSafaiHaptics()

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
    modifier: Modifier = Modifier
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
            }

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
        primaryWeight = 0.38f,
        secondaryWeight = 0.62f,
        primaryPane = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = Spacing.sm, top = Spacing.xs),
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
            Column(
                modifier = Modifier.fillMaxSize().padding(top = Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                summaryPane()
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    listPane()
                }
            }
        }
    )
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
