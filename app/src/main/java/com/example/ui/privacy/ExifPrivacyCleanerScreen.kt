package com.example.ui.privacy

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
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ScannedFileDao
import com.example.data.privacy.ExifAuditInfo
import com.example.data.privacy.ExifPrivacyStripper
import com.example.data.trash.RecycleBinManager
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExifFilterMode {
    ALL,
    GPS_ONLY,
    CAMERA_INFO,
    TIMESTAMPS
}

data class ExifExposureReport(
    val exposedPhotoCount: Int,
    val gpsCount: Int,
    val cameraCount: Int,
    val timestampCount: Int,
    val totalSensitiveTags: Int
)

fun buildExifExposureReport(items: List<ExifAuditInfo>): ExifExposureReport {
    val exposed = items.filter { it.sensitiveTagCount > 0 }
    return ExifExposureReport(
        exposedPhotoCount = exposed.size,
        gpsCount = exposed.count { it.hasGps },
        cameraCount = exposed.count { it.hasCameraInfo },
        timestampCount = exposed.count { it.hasTimestamp },
        totalSensitiveTags = exposed.sumOf { it.sensitiveTagCount }
    )
}

fun filterExifItems(items: List<ExifAuditInfo>, filter: ExifFilterMode): List<ExifAuditInfo> =
    when (filter) {
        ExifFilterMode.ALL -> items
        ExifFilterMode.GPS_ONLY -> items.filter { it.hasGps }
        ExifFilterMode.CAMERA_INFO -> items.filter { it.hasCameraInfo }
        ExifFilterMode.TIMESTAMPS -> items.filter { it.hasTimestamp }
    }

data class ExifCleanerUiState(
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val isStripping: Boolean = false,
    val scannedTotalCount: Int = 0,
    val exposedItems: List<ExifAuditInfo> = emptyList(),
    val selectedFilter: ExifFilterMode = ExifFilterMode.ALL,
    val selectedPaths: Set<String> = emptySet(),
    val keepBackupInTrash: Boolean = true,
    val lastStrippedTags: Int = 0,
    val lastProcessedPhotos: Int = 0
) {
    val report: ExifExposureReport
        get() = buildExifExposureReport(exposedItems)

    val visibleItems: List<ExifAuditInfo>
        get() = filterExifItems(exposedItems, selectedFilter)
}

class ExifPrivacyCleanerViewModel(
    private val scannedFileDao: ScannedFileDao,
    private val exifPrivacyStripper: ExifPrivacyStripper,
    private val recycleBinManager: RecycleBinManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExifCleanerUiState())
    val uiState: StateFlow<ExifCleanerUiState> = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun startScan() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, exposedItems = emptyList(), selectedPaths = emptySet()) }
            try {
                val paths = withContext(Dispatchers.IO) {
                    scannedFileDao.byCategory(MediaCategory.IMAGE.name)
                        .filter { !it.path.startsWith("content://") }
                        .take(250)
                        .map { it.path }
                }
                val auditResults = exifPrivacyStripper.inspect(paths)
                    .filter { it.sensitiveTagCount > 0 }
                    .sortedWith(compareByDescending<ExifAuditInfo> { it.hasGps }.thenByDescending { it.sensitiveTagCount })

                _uiState.update {
                    it.copy(
                        isScanning = false,
                        hasScanned = true,
                        scannedTotalCount = paths.size,
                        exposedItems = auditResults,
                        selectedPaths = auditResults.filter { item -> item.hasGps }.map { item -> item.path }.toSet()
                            .ifEmpty { auditResults.map { item -> item.path }.toSet() }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isScanning = false, hasScanned = true) }
                _errorState.value = UiError(
                    DiagnosticsSubsystem.STORAGE,
                    "EXIF Scan Error",
                    t.localizedMessage ?: "Failed to scan photo metadata"
                )
            }
        }
    }

    fun setFilter(filter: ExifFilterMode) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun setKeepBackup(enabled: Boolean) {
        _uiState.update { it.copy(keepBackupInTrash = enabled) }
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
            val visible = s.visibleItems.map { it.path }.toSet()
            val allSelected = visible.isNotEmpty() && visible.all { it in s.selectedPaths }
            val next = if (allSelected) s.selectedPaths - visible else s.selectedPaths + visible
            s.copy(selectedPaths = next)
        }
    }

    fun stripSelected(onDone: (processed: Int, tagsStripped: Int, backupIds: List<Long>) -> Unit) {
        val state = _uiState.value
        val targets = state.selectedPaths.toList()
        if (targets.isEmpty() || state.isStripping) return
        viewModelScope.launch {
            _uiState.update { it.copy(isStripping = true) }
            try {
                val summary = exifPrivacyStripper.stripBatch(
                    paths = targets,
                    keepBackupInRecycleBin = state.keepBackupInTrash
                )
                val remaining = state.exposedItems.filterNot { it.path in targets }
                _uiState.update { s ->
                    s.copy(
                        isStripping = false,
                        exposedItems = remaining,
                        selectedPaths = emptySet(),
                        lastProcessedPhotos = summary.processedCount,
                        lastStrippedTags = summary.strippedTagsCount
                    )
                }
                onDone(summary.processedCount, summary.strippedTagsCount, summary.backupTrashIds)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isStripping = false) }
                _errorState.value = UiError(
                    DiagnosticsSubsystem.STORAGE,
                    "Metadata Strip Error",
                    t.localizedMessage ?: "Failed to strip EXIF tags"
                )
            }
        }
    }

    fun restoreBackups(backupIds: List<Long>, onDone: (Int) -> Unit) {
        if (backupIds.isEmpty()) return
        viewModelScope.launch {
            val res = recycleBinManager.restore(backupIds)
            onDone(res.restored)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExifPrivacyCleanerScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ExifPrivacyCleanerViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            ExifPrivacyCleanerViewModel(
                scannedFileDao = c.database.scannedFileDao(),
                exifPrivacyStripper = c.exifPrivacyStripper,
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
        title = stringResource(R.string.exif_screen_title),
        subtitle = if (uiState.hasScanned) {
            stringResource(R.string.exif_screen_subtitle, uiState.exposedItems.size)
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
                            IconBadge(icon = Icons.Rounded.LocationOff, tint = Teal400, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.exif_hero_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.exif_hero_body),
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
                                .testTag("exif_scan_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.exif_scan_btn))
                        }
                    }
                }
            } else if (uiState.isScanning) {
                EmptyState(
                    icon = Icons.Rounded.LocationOff,
                    title = stringResource(R.string.exif_scanning_title),
                    message = stringResource(R.string.exif_scanning_body),
                    modifier = Modifier.fillMaxSize()
                )
            } else if (uiState.exposedItems.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.VerifiedUser,
                    illustrationRes = R.drawable.img_vault_shield,
                    title = stringResource(R.string.exif_empty_title),
                    message = stringResource(R.string.exif_empty_body, uiState.scannedTotalCount),
                    actionLabel = stringResource(R.string.action_rescan),
                    onAction = { viewModel.startScan() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val report = uiState.report
                val reportCard: @Composable () -> Unit = {
                    SafaiCard(
                        tonal = true,
                        modifier = Modifier.testTag("exif_report_card")
                    ) {
                        Text(
                            text = stringResource(R.string.exif_report_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            ExifStatPill(
                                label = stringResource(R.string.exif_stat_gps),
                                value = report.gpsCount.toString(),
                                tint = Danger,
                                modifier = Modifier.weight(1f)
                            )
                            ExifStatPill(
                                label = stringResource(R.string.exif_stat_camera),
                                value = report.cameraCount.toString(),
                                tint = Warning,
                                modifier = Modifier.weight(1f)
                            )
                            ExifStatPill(
                                label = stringResource(R.string.exif_stat_tags),
                                value = report.totalSensitiveTags.toString(),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.exif_backup_switch_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = uiState.keepBackupInTrash,
                                onCheckedChange = { viewModel.setKeepBackup(it) },
                                modifier = Modifier.testTag("exif_backup_switch")
                            )
                        }
                    }
                }

                val filterChipsRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        val chips = listOf(
                            ExifFilterMode.ALL to stringResource(R.string.tools_filter_all),
                            ExifFilterMode.GPS_ONLY to stringResource(R.string.exif_filter_gps),
                            ExifFilterMode.CAMERA_INFO to stringResource(R.string.exif_filter_camera),
                            ExifFilterMode.TIMESTAMPS to stringResource(R.string.exif_filter_time)
                        )
                        chips.forEach { (mode, label) ->
                            val count = filterExifItems(uiState.exposedItems, mode).size
                            FilterChip(
                                selected = uiState.selectedFilter == mode,
                                onClick = { viewModel.setFilter(mode) },
                                label = { Text("$label ($count)", maxLines = 1) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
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
                                viewModel.stripSelected { processed, tags, backupIds ->
                                    val msg = "Stripped $tags tag(s) from $processed photo(s)"
                                    if (backupIds.isNotEmpty()) {
                                        onShowSnackbarWithAction(msg, undoLabel) {
                                            viewModel.restoreBackups(backupIds) { restored ->
                                                onShowSnackbar("Restored $restored backup(s)")
                                            }
                                        }
                                    } else {
                                        onShowSnackbar(msg)
                                    }
                                }
                            },
                            enabled = uiState.selectedPaths.isNotEmpty() && !uiState.isStripping,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("exif_strip_btn")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.exif_strip_btn, uiState.selectedPaths.size),
                                maxLines = 1
                            )
                        }
                    }
                }

                val itemsList: @Composable (Modifier) -> Unit = { listModifier ->
                    LazyColumn(
                        modifier = listModifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.xxl)
                    ) {
                        items(uiState.visibleItems, key = { it.path }) { item ->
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
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { viewModel.togglePath(item.path) }
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = item.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (item.hasGps) {
                                                SafetyBadgeChip(
                                                    text = "GPS Location",
                                                    icon = Icons.Rounded.LocationOn,
                                                    tint = Danger
                                                )
                                            }
                                            if (item.hasCameraInfo) {
                                                SafetyBadgeChip(
                                                    text = "Camera / Lens",
                                                    icon = Icons.Rounded.CameraAlt,
                                                    tint = Warning
                                                )
                                            }
                                            if (item.hasTimestamp) {
                                                SafetyBadgeChip(
                                                    text = "Timestamp",
                                                    icon = Icons.Rounded.Schedule,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${item.sensitiveTagCount} tag(s) · ${item.path.substringBeforeLast('/')}",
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
                    primaryWeight = 0.40f,
                    secondaryWeight = 0.60f,
                    primaryPane = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xxl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            reportCard()
                            filterChipsRow()
                            actionsRow()
                        }
                    },
                    secondaryPane = { itemsList(Modifier.fillMaxHeight()) },
                    compactContent = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            reportCard()
                            filterChipsRow()
                            actionsRow()
                            itemsList(Modifier.weight(1f))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ExifStatPill(
    label: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
