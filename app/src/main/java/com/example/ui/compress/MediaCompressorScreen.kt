package com.example.ui.compress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.IconBadge
import com.example.ui.components.ImageCurtainComparison
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.dragMultiselect
import com.example.ui.components.rememberIsWideLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.data.compress.VideoCompressionPreset
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.rememberSafaiHaptics
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.heroBrushFor
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaCompressorScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: MediaCompressorViewModel = run {
        val c = LocalAppContainer.current
        val compressor = com.example.data.compress.MediaCompressor(c.context, c.recycleBinManager)
        viewModel(factory = viewModelFactory {
            MediaCompressorViewModel(
                mediaCompressor = compressor,
                fileRepository = c.fileRepository,
                statsRepository = c.statsRepository,
                settingsRepository = c.settingsRepository,
                diagnostics = c.diagnosticsLogger,
                exifPrivacyStripper = c.exifPrivacyStripper,
                recycleBinManager = c.recycleBinManager,
                safeCleanupUseCase = c.safeCleanupUseCase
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
                val palette = LocalAccentPalette.current
                val isDark = LocalIsDarkTheme.current
                SafaiCard(brush = heroBrushFor(palette, isDark)) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Estimated Space Savings",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = Formatters.formatBytes(uiState.totalSelectedSavingsBytes),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                            IconBadge(
                                icon = Icons.Rounded.Speed,
                                tint = Color.White,
                                size = 48.dp
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = "${uiState.totalSelectedCount} of ${uiState.items.size} selected · Originals backed up safely in Recycle Bin for 30 days",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                MediaCompressorPresetCard(
                    imageQuality = uiState.quality,
                    videoPreset = uiState.videoPreset,
                    onSelectImageQuality = { viewModel.setQuality(it) },
                    onSelectVideoPreset = { viewModel.setVideoPreset(it) }
                )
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
                                    Text("Select All", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                TextButton(
                                    onClick = { viewModel.deselectAll() },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear", style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                        val isSelected = item.file.path in uiState.selectedPaths
                        val isPreviewed = uiState.inspectingItem?.file?.path == item.file.path
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isPreviewed -> MaterialTheme.colorScheme.secondary
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                .clickable { viewModel.toggleSelection(item.file.path) }
                        ) {
                            Row(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { viewModel.toggleSelection(item.file.path) }
                                )

                                IconBadge(
                                    icon = when (item.category) {
                                        MediaCategory.IMAGE -> Icons.Rounded.Image
                                        MediaCategory.VIDEO -> Icons.Rounded.Videocam
                                        else -> Icons.Rounded.Audiotrack
                                    },
                                    tint = when (item.category) {
                                        MediaCategory.IMAGE -> CatImage
                                        MediaCategory.VIDEO -> CatVideo
                                        else -> CatAudio
                                    },
                                    size = 38.dp
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(item.file.sizeBytes)} · ${item.file.extension.uppercase()}",
                                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (item.category == MediaCategory.IMAGE) {
                                    IconButton(
                                        onClick = {
                                            haptics.tap()
                                            viewModel.inspectItem(item)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("compress_preview_${item.file.name}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Compare,
                                            contentDescription = "Before/After quality preview",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    color = Success.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, Success.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "-${Formatters.formatBytes(item.estimatedSavingsBytes)}",
                                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = Success,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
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
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(Spacing.lg)
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.lg),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.md)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Compressing Media...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (uiState.currentFileName.isNotBlank()) {
                                    Text(
                                        text = uiState.currentFileName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "File ${uiState.progress.first} of ${uiState.progress.second} · ${(uiState.currentItemProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                GlassProgressIndicator(
                                    progress = run {
                                        val total = uiState.progress.second.coerceAtLeast(1)
                                        val completed = (uiState.progress.first - 1).coerceAtLeast(0)
                                        ((completed + uiState.currentItemProgress) / total.toFloat()).coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = { viewModel.cancelCompression() },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("compress_cancel_btn")
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }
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

    // Confirmation Dialog
    if (showConfirmCompressDialog) {
        GlassDialog(
            onDismissRequest = { showConfirmCompressDialog = false },
            icon = Icons.Rounded.AutoAwesome,
            title = "Compress Selected Media?",
            text = {
                Text(
                    "You are about to compress ${uiState.totalSelectedCount} files to reclaim ~${Formatters.formatBytes(uiState.totalSelectedSavingsBytes)} of storage.\n\n" +
                    "Your original high-resolution files will be backed up to the Recycle Bin so you can restore them anytime within 30 days if desired."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmCompressDialog = false
                        viewModel.compressSelected { count, freed ->
                            onShowSnackbar("Successfully compressed $count files and freed ${Formatters.formatBytes(freed)}")
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Compress Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmCompressDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Success Dialog
    if (uiState.showSuccessDialog) {
        GlassDialog(
            onDismissRequest = { viewModel.dismissSuccessDialog() },
            icon = Icons.Rounded.CheckCircle,
            title = "Compression Complete!",
            text = {
                Text(
                    "Safai successfully reclaimed ${Formatters.formatBytes(uiState.lastFreedBytes)} of storage! Originals have been safely backed up to your Recycle Bin."
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissSuccessDialog() },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done")
                }
            }
        )
    }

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
}

@Composable
private fun CompressionPreviewPane(
    uiState: CompressorUiState,
    onClear: () -> Unit,
    onOpenFile: (com.example.domain.model.MediaFile) -> Unit
) {
    val inspecting = uiState.inspectingItem
    val preview = uiState.previewResult
    if (inspecting == null) {
        SafaiCard(tonal = true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(Icons.Rounded.Compare, MaterialTheme.colorScheme.primary, size = 40.dp)
                Column {
                    Text(
                        text = "Before / After Quality Inspector",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap the compare icon on any photo to preview WebP ${uiState.quality}% quality side-by-side before compressing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    SafaiCard(tonal = true) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quality Preview (${uiState.quality}% WebP)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = inspecting.file.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                }
            }

            if (uiState.isGeneratingPreview) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (preview != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${Formatters.formatBytes(preview.originalSizeBytes)} -> ${Formatters.formatBytes(preview.previewSizeBytes)}",
                        style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val pct = if (preview.originalSizeBytes > 0) {
                        ((preview.estimatedSavingsBytes.toFloat() / preview.originalSizeBytes) * 100f).toInt().coerceIn(0, 99)
                    } else 0
                    Text(
                        text = "Saves ${Formatters.formatBytes(preview.estimatedSavingsBytes)} ($pct%)",
                        style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = Success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ImageCurtainComparison(
                    fileA = preview.originalFile,
                    fileB = preview.previewFile,
                    onOpenFile = onOpenFile
                )
            } else {
                Text(
                    text = "Unable to decode preview for this image format.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun MediaCompressorPresetCard(
    imageQuality: Int,
    videoPreset: VideoCompressionPreset,
    onSelectImageQuality: (Int) -> Unit,
    onSelectVideoPreset: (VideoCompressionPreset) -> Unit
) {
    SafaiCard(tonal = true) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text("Compression Preset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(Spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(
                Triple(85, "High Quality", "WebP 85%"),
                Triple(75, "Balanced", "WebP 75% (Best)"),
                Triple(60, "Max Savings", "WebP 60%")
            ).forEach { (q, title, subtitle) ->
                val selected = imageQuality == q
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .clickable { onSelectImageQuality(q) }
                        .testTag("photo_preset_$q"),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = CatVideo, modifier = Modifier.size(16.dp))
            Text("Video HEVC / MP4 Preset", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(Spacing.xxs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            VideoCompressionPreset.entries.forEach { preset ->
                val selected = videoPreset == preset
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .clickable { onSelectVideoPreset(preset) }
                        .testTag("video_preset_${preset.name}"),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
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
