package com.example.ui.inspector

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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.UiError
import com.example.data.quality.CorruptIssueType
import com.example.data.quality.CorruptMediaDetector
import com.example.data.quality.CorruptMediaFinding
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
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

data class CorruptMediaUiState(
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val inspectedCount: Int = 0,
    val findings: List<CorruptMediaFinding> = emptyList(),
    val selectedFilter: CorruptIssueType? = null,
    val selectedPaths: Set<String> = emptySet(),
    val isCleaning: Boolean = false
) {
    val visibleFindings: List<CorruptMediaFinding>
        get() = if (selectedFilter == null) findings else findings.filter { it.issueType == selectedFilter }

    val selectedBytes: Long
        get() = findings.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
}

class CorruptMediaViewModel(
    private val settingsRepository: SettingsRepository,
    private val safeCleanupUseCase: SafeCleanupUseCase,
    private val recycleBinManager: RecycleBinManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(CorruptMediaUiState())
    val uiState: StateFlow<CorruptMediaUiState> = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun startScan() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, inspectedCount = 0, findings = emptyList(), selectedPaths = emptySet()) }
            try {
                val protectedFolders = settingsRepository.flow.first().protectedFolders
                val roots = buildList {
                    val root = Environment.getExternalStorageDirectory()
                    if (root.exists() && root.canRead()) {
                        listOf("Download", "DCIM", "Pictures", "Movies", "Music", "Documents").forEach { name ->
                            val dir = File(root, name)
                            if (dir.exists() && dir.isDirectory) add(dir)
                        }
                    }
                }
                val found = withContext(Dispatchers.IO) {
                    CorruptMediaDetector.scanDirectories(
                        roots = roots,
                        protectedFolders = protectedFolders,
                        onProgress = { inspected, _ ->
                            _uiState.update { it.copy(inspectedCount = inspected) }
                        }
                    )
                }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        hasScanned = true,
                        findings = found,
                        selectedPaths = found.map { f -> f.path }.toSet()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isScanning = false, hasScanned = true) }
                _errorState.value = UiError(
                    com.example.core.DiagnosticsSubsystem.SCAN,
                    "Scan Error",
                    t.localizedMessage ?: "Failed to inspect files"
                )
            }
        }
    }

    fun setFilter(filter: CorruptIssueType?) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun togglePath(path: String) {
        _uiState.update { s ->
            val next = s.selectedPaths.toMutableSet()
            if (path in next) next.remove(path) else next.add(path)
            s.copy(selectedPaths = next)
        }
    }

    fun toggleSelectAllVisible() {
        _uiState.update { s ->
            val visible = s.visibleFindings.map { it.path }.toSet()
            val allSelected = visible.isNotEmpty() && visible.all { it in s.selectedPaths }
            val next = if (allSelected) s.selectedPaths - visible else s.selectedPaths + visible
            s.copy(selectedPaths = next)
        }
    }

    fun moveSelectedToTrash(onDone: (movedCount: Int, movedBytes: Long, trashIds: List<Long>) -> Unit) {
        val state = _uiState.value
        val targets = state.findings.filter { it.path in state.selectedPaths }
        if (targets.isEmpty() || state.isCleaning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleaning = true) }
            try {
                val candidates = targets.map { f ->
                    CleanupCandidate(
                        file = MediaFile(
                            path = f.path,
                            name = f.name,
                            sizeBytes = f.sizeBytes,
                            modifiedMs = f.modifiedMs,
                            category = guessCategory(f.extension),
                            mime = null,
                            extension = f.extension
                        ),
                        skipModifiedCheck = true
                    )
                }
                val summary = safeCleanupUseCase.execute(
                    candidates = candidates,
                    action = CleanupAction.MOVE_TO_TRASH,
                    toolSource = "CORRUPT_MEDIA",
                    summaryTitle = "Broken files cleanup (${targets.size})",
                    operationKey = "corrupt_media_${System.currentTimeMillis()}"
                )
                val removedPaths = targets.map { it.path }.toSet()
                _uiState.update { s ->
                    val remaining = s.findings.filterNot { it.path in removedPaths }
                    s.copy(
                        isCleaning = false,
                        findings = remaining,
                        selectedPaths = s.selectedPaths - removedPaths
                    )
                }
                onDone(summary.succeededCount, summary.movedToTrashBytes, summary.trashIds)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isCleaning = false) }
                _errorState.value = UiError(
                    com.example.core.DiagnosticsSubsystem.TRASH,
                    "Cleanup Error",
                    t.localizedMessage ?: "Could not move files to Recycle Bin"
                )
            }
        }
    }

    fun undoTrash(trashIds: List<Long>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val res = recycleBinManager.restore(trashIds)
            onDone(res.restored)
            startScan()
        }
    }

    private fun guessCategory(ext: String): MediaCategory = when (ext.lowercase()) {
        "jpg", "jpeg", "png", "webp", "gif" -> MediaCategory.IMAGE
        "mp4", "mkv", "mov", "avi" -> MediaCategory.VIDEO
        "mp3", "m4a", "wav", "flac", "ogg" -> MediaCategory.AUDIO
        "pdf", "docx", "xlsx" -> MediaCategory.DOCUMENT
        "zip" -> MediaCategory.ARCHIVE
        "apk" -> MediaCategory.APK
        else -> MediaCategory.OTHER
    }
}

@Composable
fun CorruptMediaScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CorruptMediaViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            CorruptMediaViewModel(
                settingsRepository = c.settingsRepository,
                safeCleanupUseCase = c.safeCleanupUseCase,
                recycleBinManager = c.recycleBinManager
            )
        })
    }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val undoLabel = stringResource(R.string.action_undo)

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = stringResource(R.string.corrupt_screen_title),
        subtitle = if (uiState.hasScanned) {
            stringResource(R.string.corrupt_screen_subtitle, uiState.findings.size)
        } else null,
        onNavigateBack = onNavigateBack,
        actions = {
            if (uiState.hasScanned && !uiState.isScanning) {
                IconButton(
                    onClick = { viewModel.startScan() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_rescan))
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.startScan() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier
    ) { contentModifier ->
        Column(
            modifier = contentModifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (!uiState.hasScanned && !uiState.isScanning) {
                SafaiCard(tonal = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            IconBadge(icon = Icons.Rounded.BrokenImage, tint = Warning, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.corrupt_hero_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.corrupt_hero_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.startScan() },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("corrupt_scan_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.corrupt_scan_btn))
                        }
                    }
                }
            } else if (uiState.isScanning) {
                EmptyState(
                    icon = Icons.Rounded.BrokenImage,
                    title = stringResource(R.string.corrupt_scanning_title),
                    message = stringResource(R.string.corrupt_scanning_body, uiState.inspectedCount),
                    modifier = Modifier.fillMaxSize()
                )
            } else if (uiState.findings.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Verified,
                    illustrationRes = R.drawable.img_empty_junk,
                    title = stringResource(R.string.corrupt_empty_title),
                    message = stringResource(R.string.corrupt_empty_body, uiState.inspectedCount),
                    actionLabel = stringResource(R.string.action_rescan),
                    onAction = { viewModel.startScan() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val filterChipsRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        val chips = listOf(
                            null to stringResource(R.string.recycle_filter_all),
                            CorruptIssueType.ZERO_BYTE to stringResource(R.string.corrupt_filter_zero),
                            CorruptIssueType.BAD_HEADER to stringResource(R.string.corrupt_filter_header),
                            CorruptIssueType.BROKEN_IMAGE to stringResource(R.string.corrupt_filter_image),
                            CorruptIssueType.TRUNCATED_STUB to stringResource(R.string.corrupt_filter_stub)
                        )
                        chips.forEach { (type, label) ->
                            val count = if (type == null) uiState.findings.size else uiState.findings.count { it.issueType == type }
                            if (type == null || count > 0 || uiState.selectedFilter == type) {
                                FilterChip(
                                    selected = uiState.selectedFilter == type,
                                    onClick = { viewModel.setFilter(type) },
                                    label = { Text("$label ($count)", maxLines = 1) },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                val summaryCard: @Composable () -> Unit = {
                    SafaiCard(tonal = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            IconBadge(icon = Icons.Rounded.BrokenImage, tint = Warning, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.corrupt_screen_subtitle, uiState.findings.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${uiState.selectedPaths.size} selected · ${Formatters.formatBytes(uiState.selectedBytes)}",
                                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val actionsRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { viewModel.toggleSelectAllVisible() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.corrupt_toggle_select_all))
                        }
                        Button(
                            onClick = {
                                viewModel.moveSelectedToTrash { count, bytes, trashIds ->
                                    val msg = "Moved $count broken file(s) (${Formatters.formatBytes(bytes)}) to Recycle Bin"
                                    if (trashIds.isNotEmpty()) {
                                        onShowSnackbarWithAction(msg, undoLabel) {
                                            viewModel.undoTrash(trashIds) { restored ->
                                                onShowSnackbar("Restored $restored file(s)")
                                            }
                                        }
                                    } else {
                                        onShowSnackbar(msg)
                                    }
                                }
                            },
                            enabled = uiState.selectedPaths.isNotEmpty() && !uiState.isCleaning,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("corrupt_move_trash_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.corrupt_move_trash_btn,
                                    uiState.selectedPaths.size
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                val findingsList: @Composable (Modifier) -> Unit = { listModifier ->
                    LazyColumn(
                        modifier = listModifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.xxl)
                    ) {
                        items(uiState.visibleFindings, key = { it.path }) { item ->
                            val selected = item.path in uiState.selectedPaths
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                    .clickable { viewModel.togglePath(item.path) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { viewModel.togglePath(item.path) }
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Warning,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.formatBytes(item.sizeBytes)} · ${item.path.substringBeforeLast('/')}",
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

                TwoPaneSplitLayout(
                    modifier = Modifier.weight(1f),
                    primaryWeight = 0.38f,
                    secondaryWeight = 0.62f,
                    primaryPane = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xxl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            summaryCard()
                            filterChipsRow()
                            actionsRow()
                        }
                    },
                    secondaryPane = { findingsList(Modifier.fillMaxHeight()) },
                    compactContent = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            filterChipsRow()
                            actionsRow()
                            findingsList(Modifier.weight(1f))
                        }
                    }
                )
            }
        }
    }
}
