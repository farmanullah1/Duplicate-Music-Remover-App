package com.example.ui.compress

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.ui.components.EmptyState
import com.example.ui.components.FastScrollThumb
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonTone
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.dragMultiselect
import com.example.ui.components.rememberIsWideLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaCompressorScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    initialPreselectedPaths: Set<String> = emptySet(),
    onOpenAnalyzer: (() -> Unit)? = null,
    viewModel: MediaCompressorViewModel = run {
        val c = LocalAppContainer.current
        val compressor = com.example.data.compress.MediaCompressor(c.context, c.recycleBinManager, c.settingsRepository)
        viewModel(factory = viewModelFactory {
            MediaCompressorViewModel(
                mediaCompressor = compressor,
                fileRepository = c.fileRepository,
                statsRepository = c.statsRepository,
                settingsRepository = c.settingsRepository,
                diagnostics = c.diagnosticsLogger,
                exifPrivacyStripper = c.exifPrivacyStripper,
                recycleBinManager = c.recycleBinManager,
                safeCleanupUseCase = c.safeCleanupUseCase,
                initialPreselectedPaths = initialPreselectedPaths
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    var showConfirmCompressDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    val isWide = rememberIsWideLayout()

    fun requestLoad() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.loadCandidates()
        } else {
            guardReport = report
        }
    }

    androidx.activity.compose.BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = "Media Compressor",
        subtitle = if (uiState.items.isNotEmpty()) "${uiState.items.size} compressible items" else null,
        onNavigateBack = onNavigateBack,
        actions = {
            if (uiState.items.any { it.category == MediaCategory.IMAGE && it.file.path in uiState.selectedPaths }) {
                IconButton(
                    onClick = {
                        haptics.snap()
                        viewModel.stripExifForSelectedPhotos { res ->
                            val msg = if (res.processedCount > 0) {
                                "Stripped ${res.strippedTagsCount} EXIF/GPS tags from ${res.processedCount} photo(s)"
                            } else {
                                "No GPS or sensitive EXIF tags found in selected photos"
                            }
                            onShowSnackbar(msg)
                        }
                    },
                    enabled = !uiState.isLoading && !uiState.isCompressing,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("compressor_strip_exif_btn")
                ) {
                    Icon(Icons.Rounded.PrivacyTip, contentDescription = "Strip GPS & EXIF metadata")
                }
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    requestLoad()
                },
                enabled = !uiState.isLoading && !uiState.isCompressing,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("compressor_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestLoad()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            AnimatedVisibility(
                visible = uiState.totalSelectedCount > 0 && !uiState.isCompressing,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                ) {
                    GlassButton(
                        text = "Compress ${uiState.totalSelectedCount} Files (Save ~${Formatters.formatBytes(uiState.totalSelectedSavingsBytes)})",
                        icon = Icons.Rounded.AutoAwesome,
                        tone = GlassButtonTone.Primary,
                        onClick = { showConfirmCompressDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("compress_now_btn")
                    )
                }
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = { viewModel.selectAll() },
            onEscape = { viewModel.deselectAll() }
        )
    ) { contentModifier ->
        val summaryAndPresetsBlock: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (onOpenAnalyzer != null) {
                    androidx.compose.material3.Surface(
                        onClick = onOpenAnalyzer,
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compressor_open_analyzer_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.w23_analyzer_compressor_banner),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.w23_analyzer_compressor_cta),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        }
                    }
                }
                MediaCompressorSummaryHero(
                    uiState = uiState,
                    onSelectImageQuality = { viewModel.setQuality(it) },
                    onSelectVideoPreset = { viewModel.setVideoPreset(it) },
                    onApplyPreset = { viewModel.applyCompressionPreset(it) },
                    onDeletePreset = { viewModel.deleteCustomPreset(it) },
                    onOpenSavePresetDialog = { showSavePresetDialog = true },
                    onSelectTargetGoal = { viewModel.applyTargetSizePreset(it) }
                )
                if (uiState.queueEntries.isNotEmpty()) {
                    CompressionQueueStatusCard(
                        queue = uiState.queueEntries,
                        isCompressing = uiState.isCompressing,
                        onRetryFailed = {
                            viewModel.retryFailedQueue { count, freed ->
                                onShowSnackbar("Compressed $count retried file(s), freed ${Formatters.formatBytes(freed)}")
                            }
                        },
                        onDismissQueue = { viewModel.dismissQueue() }
                    )
                }
            }
        }

        val itemsListPane: @Composable (includeHeaderInList: Boolean) -> Unit = { includeHeader ->
            val listState = rememberLazyListState()
            val headerSlotCount = if (includeHeader) 2 else 1
            val visibleItems = uiState.filteredItems
            Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.md)
                    .dragMultiselect(
                        listState = listState,
                        enabled = visibleItems.isNotEmpty() && !uiState.isCompressing,
                        keyAtListIndex = { idx -> visibleItems.getOrNull(idx - headerSlotCount)?.file?.path },
                        isSelected = { path -> path in uiState.selectedPaths },
                        onSetSelected = { path, sel -> viewModel.setSelected(path, sel) },
                        onTick = { haptics.tap() }
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                contentPadding = PaddingValues(
                    bottom = if (uiState.totalSelectedCount > 0 && !uiState.isCompressing) 96.dp else Spacing.xxl,
                    top = Spacing.xs
                )
            ) {
                if (includeHeader) {
                    item { summaryAndPresetsBlock() }
                }

                item {
                    val imageCount = uiState.items.count { it.category == MediaCategory.IMAGE }
                    val videoCount = uiState.items.count { it.category == MediaCategory.VIDEO }
                    val audioCount = uiState.items.count { it.category == MediaCategory.AUDIO }
                    val filterOptions = remember(uiState.items.size, imageCount, videoCount, audioCount) {
                        listOf(
                            QuickFilterOption<MediaCategory?>(null, "All", uiState.items.size),
                            QuickFilterOption<MediaCategory?>(MediaCategory.IMAGE, "Photos", imageCount),
                            QuickFilterOption<MediaCategory?>(MediaCategory.VIDEO, "Videos", videoCount),
                            QuickFilterOption<MediaCategory?>(MediaCategory.AUDIO, "Audio", audioCount)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        UnifiedFilterBar(
                            options = filterOptions,
                            selectedId = uiState.filterCategory,
                            onSelect = { viewModel.setCategoryFilter(it) },
                            showReset = uiState.filterCategory != null,
                            onReset = { viewModel.resetFilters() }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = "${uiState.filteredItems.size} items shown",
                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                TextButton(
                                    onClick = { viewModel.selectAll() },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.w22_select_all_45e96), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                TextButton(
                                    onClick = { viewModel.deselectAll() },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.w22_clear_dc30b), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (uiState.isLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else if (uiState.filteredItems.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.CheckCircle,
                            title = "All Media Optimized",
                            message = "No oversized photos or uncompressed audio files match this filter.",
                            modifier = Modifier.padding(vertical = Spacing.lg)
                        )
                    }
                } else {
                    items(uiState.filteredItems, key = { it.file.path }) { item ->
                        MediaCompressorItemRow(
                            item = item,
                            isSelected = item.file.path in uiState.selectedPaths,
                            isPreviewed = uiState.inspectingItem?.file?.path == item.file.path,
                            onToggleSelection = { viewModel.toggleSelection(item.file.path) },
                            onInspect = {
                                haptics.tap()
                                viewModel.inspectItem(item)
                            }
                        )
                    }
                }
            }
            FastScrollThumb(
                listState = listState,
                totalItemsCount = visibleItems.size + headerSlotCount,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
            }
        }

        Box(modifier = contentModifier) {
            TwoPaneSplitLayout(
                primaryWeight = 0.45f,
                secondaryWeight = 0.55f,
                primaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
                    ) {
                        item { summaryAndPresetsBlock() }
                        item {
                            CompressionPreviewPane(
                                uiState = uiState,
                                onClear = { viewModel.clearPreview() },
                                onOpenFile = { file ->
                                    val outcome = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, uriString = file.uri)
                                    if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                                }
                            )
                        }
                    }
                },
                secondaryPane = { itemsListPane(false) },
                compactContent = { itemsListPane(true) }
            )

            // Compression in progress overlay
            if (uiState.isCompressing) {
                CompressionProgressOverlay(
                    uiState = uiState,
                    onCancel = { viewModel.cancelCompression() }
                )
            }
        }
    }

    // Compact-mode Before/After preview modal bottom sheet
    if (!isWide && (uiState.inspectingItem != null || uiState.isGeneratingPreview)) {
        GlassBottomSheet(
            onDismissRequest = { viewModel.clearPreview() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.md)
                    .padding(bottom = Spacing.lg)
            ) {
                CompressionPreviewPane(
                    uiState = uiState,
                    onClear = { viewModel.clearPreview() },
                    onOpenFile = { file ->
                        val outcome = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, uriString = file.uri)
                        if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                    }
                )
            }
        }
    }

    CompressionDialogsHost(
        showConfirmDialog = showConfirmCompressDialog,
        onDismissConfirm = { showConfirmCompressDialog = false },
        onConfirmCompress = {
            showConfirmCompressDialog = false
            viewModel.compressSelected { count, freed ->
                onShowSnackbar("Successfully compressed $count files and freed ${Formatters.formatBytes(freed)}")
            }
        },
        uiState = uiState,
        onDismissSuccess = { viewModel.dismissSuccessDialog() }
    )

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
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
                guardReport = null
                viewModel.loadCandidates()
            },
            onDismiss = { guardReport = null }
        )
    }

    if (showSavePresetDialog) {
        SaveCompressionPresetDialog(
            imageQuality = uiState.quality,
            videoPresetLabel = uiState.videoPreset.label,
            onConfirm = { name ->
                showSavePresetDialog = false
                viewModel.saveCurrentAsPreset(name)
                onShowSnackbar("Saved compression preset \"$name\"")
            },
            onDismiss = { showSavePresetDialog = false }
        )
    }
}
