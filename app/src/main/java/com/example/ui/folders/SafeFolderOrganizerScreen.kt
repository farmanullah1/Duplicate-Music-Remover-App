package com.example.ui.folders

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.data.cleaner.OrganizeRule
import com.example.data.cleaner.OrganizerBatchHistoryStore
import com.example.data.cleaner.OrganizerBatchRecord
import com.example.data.cleaner.OrganizerMovePlanItem
import com.example.data.cleaner.SafeFolderOrganizer
import com.example.data.settings.SettingsRepository
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class OrganizerTargetFolder(
    val id: String,
    val label: String,
    val dir: File
)

data class FolderOrganizerUiState(
    val targets: List<OrganizerTargetFolder> = emptyList(),
    val selectedTargetId: String = "downloads",
    val selectedRule: OrganizeRule = OrganizeRule.BY_TYPE,
    val isPlanning: Boolean = false,
    val isApplying: Boolean = false,
    val plan: List<OrganizerMovePlanItem> = emptyList(),
    val historyBatches: List<OrganizerBatchRecord> = emptyList(),
    val showHistory: Boolean = false
) {
    val selectedTarget: OrganizerTargetFolder?
        get() = targets.firstOrNull { it.id == selectedTargetId } ?: targets.firstOrNull()

    val latestBatch: OrganizerBatchRecord?
        get() = historyBatches.firstOrNull()
}

class SafeFolderOrganizerViewModel(
    private val settingsRepository: SettingsRepository,
    private val historyStore: OrganizerBatchHistoryStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(FolderOrganizerUiState(targets = defaultTargets()))
    val uiState: StateFlow<FolderOrganizerUiState> = _uiState.asStateFlow()

    init {
        loadHistory()
        refreshPreview()
    }

    private fun defaultTargets(): List<OrganizerTargetFolder> {
        val root = Environment.getExternalStorageDirectory()
        return listOf(
            OrganizerTargetFolder("downloads", "Downloads", File(root, "Download")),
            OrganizerTargetFolder("screenshots", "Screenshots", File(root, "Pictures/Screenshots")),
            OrganizerTargetFolder("documents", "Documents", File(root, "Documents"))
        )
    }

    private fun loadHistory() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { historyStore.loadBatches() }
            _uiState.update { it.copy(historyBatches = loaded) }
        }
    }

    fun selectTarget(id: String) {
        _uiState.update { it.copy(selectedTargetId = id) }
        refreshPreview()
    }

    fun selectRule(rule: OrganizeRule) {
        _uiState.update { it.copy(selectedRule = rule) }
        refreshPreview()
    }

    fun toggleShowHistory() {
        _uiState.update { it.copy(showHistory = !it.showHistory) }
    }

    fun refreshPreview() {
        val target = _uiState.value.selectedTarget ?: return
        val rule = _uiState.value.selectedRule
        viewModelScope.launch {
            _uiState.update { it.copy(isPlanning = true) }
            try {
                val protectedFolders = settingsRepository.flow.first().protectedFolders
                val plan = withContext(Dispatchers.IO) {
                    SafeFolderOrganizer.buildDryRunPlan(
                        targetDir = target.dir,
                        rule = rule,
                        protectedFolders = protectedFolders
                    )
                }
                _uiState.update { it.copy(isPlanning = false, plan = plan) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { it.copy(isPlanning = false, plan = emptyList()) }
            }
        }
    }

    fun applyPlan(onDone: (moved: Int, failed: Int) -> Unit) {
        val state = _uiState.value
        val plan = state.plan
        val target = state.selectedTarget ?: return
        if (plan.isEmpty() || state.isApplying) return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true) }
            try {
                val result = withContext(Dispatchers.IO) {
                    SafeFolderOrganizer.executePlan(plan)
                }
                val updatedHistory = if (result.appliedMoves.isNotEmpty()) {
                    val record = OrganizerBatchRecord(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        targetLabel = target.label,
                        targetPath = target.dir.absolutePath,
                        ruleName = state.selectedRule.name,
                        result = result
                    )
                    withContext(Dispatchers.IO) { historyStore.saveBatch(record) }
                } else {
                    state.historyBatches
                }
                _uiState.update {
                    it.copy(
                        isApplying = false,
                        historyBatches = updatedHistory,
                        plan = emptyList()
                    )
                }
                onDone(result.appliedMoves.size, result.failedCount)
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { it.copy(isApplying = false) }
                onDone(0, plan.size)
            }
        }
    }

    fun undoBatchById(batchId: String, onDone: (restored: Int) -> Unit) {
        val batch = _uiState.value.historyBatches.firstOrNull { it.id == batchId } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true) }
            try {
                val restored = withContext(Dispatchers.IO) {
                    SafeFolderOrganizer.undoBatch(batch.result)
                }
                val updatedHistory = withContext(Dispatchers.IO) {
                    historyStore.removeBatch(batchId)
                }
                _uiState.update { it.copy(isApplying = false, historyBatches = updatedHistory) }
                onDone(restored)
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { it.copy(isApplying = false) }
                onDone(0)
            }
        }
    }
}

@Composable
fun SafeFolderOrganizerScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SafeFolderOrganizerViewModel = run {
        val c = LocalAppContainer.current
        val ctx = LocalContext.current
        viewModel(factory = viewModelFactory {
            SafeFolderOrganizerViewModel(
                settingsRepository = c.settingsRepository,
                historyStore = OrganizerBatchHistoryStore(
                    File(ctx.filesDir, OrganizerBatchHistoryStore.FILE_NAME)
                )
            )
        })
    }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dateFmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = stringResource(R.string.organizer_screen_title),
        subtitle = stringResource(R.string.organizer_screen_subtitle),
        onNavigateBack = onNavigateBack,
        actions = {
            if (uiState.historyBatches.isNotEmpty()) {
                IconButton(
                    onClick = { viewModel.toggleShowHistory() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("organizer_history_toggle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.organizer_history_title),
                        tint = if (uiState.showHistory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            IconButton(
                onClick = { viewModel.refreshPreview() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_rescan))
            }
        },
        modifier = modifier
    ) { contentModifier ->
        val undoBanner: @Composable () -> Unit = {
            uiState.latestBatch?.let { last ->
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = Success.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Success.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("organizer_undo_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.toggleShowHistory() }
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.organizer_last_batch_label, last.movedCount),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.organizer_saved_batches_count, uiState.historyBatches.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                viewModel.undoBatchById(last.id) { restored ->
                                    onShowSnackbar("Restored $restored file(s) to original locations")
                                }
                            },
                            enabled = !uiState.isApplying,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("organizer_undo_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_undo), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        val historyCard: @Composable () -> Unit = {
            if (uiState.showHistory && uiState.historyBatches.isNotEmpty()) {
                SafaiCard(
                    tonal = false,
                    modifier = Modifier.testTag("organizer_history_card")
                ) {
                    Text(
                        text = stringResource(R.string.organizer_history_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        uiState.historyBatches.take(6).forEach { batch ->
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.sm, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${batch.targetLabel} · ${batch.movedCount} file(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dateFmt.format(Date(batch.timestampMs))} · ${batch.ruleName.replace('_', ' ')}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.undoBatchById(batch.id) { restored ->
                                                onShowSnackbar("Restored $restored file(s)")
                                            }
                                        },
                                        enabled = !uiState.isApplying,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.action_undo), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val controlsCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = stringResource(R.string.organizer_target_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        uiState.targets.forEach { target ->
                            FilterChip(
                                selected = uiState.selectedTargetId == target.id,
                                onClick = { viewModel.selectTarget(target.id) },
                                label = { Text(target.label, maxLines = 1) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.organizer_rule_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        val rules = listOf(
                            OrganizeRule.BY_TYPE to R.string.organizer_rule_type,
                            OrganizeRule.BY_MONTH to R.string.organizer_rule_month,
                            OrganizeRule.BY_TYPE_AND_MONTH to R.string.organizer_rule_mixed
                        )
                        rules.forEach { (rule, labelRes) ->
                            FilterChip(
                                selected = uiState.selectedRule == rule,
                                onClick = { viewModel.selectRule(rule) },
                                label = { Text(stringResource(labelRes), maxLines = 1) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }

        val planContent: @Composable (Modifier) -> Unit = { planModifier ->
            Column(
                modifier = planModifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                if (uiState.isPlanning) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                        title = stringResource(R.string.organizer_planning_title),
                        message = stringResource(R.string.organizer_planning_body),
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (uiState.plan.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.CheckCircleOutline,
                        illustrationRes = R.drawable.img_empty_junk,
                        title = stringResource(R.string.organizer_empty_title),
                        message = stringResource(R.string.organizer_empty_body),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.organizer_preview_header, uiState.plan.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = {
                                viewModel.applyPlan { moved, failed ->
                                    val suffix = if (failed > 0) " ($failed skipped)" else ""
                                    onShowSnackbar("Organized $moved file(s)$suffix")
                                }
                            },
                            enabled = !uiState.isApplying,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("organizer_apply_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.organizer_apply_btn))
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.xxl)
                    ) {
                        items(uiState.plan, key = { it.sourcePath }) { item ->
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "${item.targetSubfolder}/ · ${Formatters.formatBytes(item.sizeBytes)}",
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
                }
            }
        }

        TwoPaneSplitLayout(
            modifier = contentModifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            primaryWeight = 0.42f,
            secondaryWeight = 0.58f,
            primaryPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    undoBanner()
                    historyCard()
                    controlsCard()
                }
            },
            secondaryPane = { planContent(Modifier.fillMaxSize().padding(top = Spacing.xs)) },
            compactContent = {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    undoBanner()
                    historyCard()
                    controlsCard()
                    planContent(Modifier.weight(1f))
                }
            }
        )
    }
}
