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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.components.IconBadge
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatImage
import com.example.ui.theme.rememberSafaiHaptics
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.heroBrushFor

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
                diagnostics = c.diagnosticsLogger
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
                    Button(
                        onClick = { showConfirmCompressDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("compress_now_btn"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Compress ${uiState.totalSelectedCount} Files (Save ~${Formatters.formatBytes(uiState.totalSelectedSavingsBytes)})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        modifier = modifier
    ) { contentModifier ->
        Box(modifier = contentModifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                contentPadding = PaddingValues(bottom = Spacing.xl, top = Spacing.xs)
            ) {
                // 1. Hero Summary Card
                item {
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
                }

                // 2. Compression Quality Profile Selector
                item {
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
                                val selected = uiState.quality == q
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setQuality(q) },
                                    shape = RoundedCornerShape(12.dp),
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
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Category Filter & Batch Selection Controls
                item {
                    val imageCount = uiState.items.count { it.category == MediaCategory.IMAGE }
                    val audioCount = uiState.items.count { it.category == MediaCategory.AUDIO }
                    val filterOptions = remember(uiState.items.size, imageCount, audioCount) {
                        listOf(
                            QuickFilterOption<MediaCategory?>(null, "All", uiState.items.size),
                            QuickFilterOption<MediaCategory?>(MediaCategory.IMAGE, "Photos", imageCount),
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${uiState.filteredItems.size} items shown",
                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                TextButton(
                                    onClick = { viewModel.selectAll() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Select All", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    onClick = { viewModel.deselectAll() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Clear", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // 4. Loading State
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
                    // 5. Items List
                    items(uiState.filteredItems, key = { it.file.path }) { item ->
                        val isSelected = item.file.path in uiState.selectedPaths
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { viewModel.toggleSelection(item.file.path) }
                        ) {
                            Row(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { viewModel.toggleSelection(item.file.path) }
                                )

                                IconBadge(
                                    icon = if (item.category == MediaCategory.IMAGE) Icons.Rounded.Image else Icons.Rounded.Audiotrack,
                                    tint = if (item.category == MediaCategory.IMAGE) CatImage else CatAudio,
                                    size = 40.dp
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

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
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

            // Compression in progress overlay
            if (uiState.isCompressing) {
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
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
                                Text(
                                    text = "Processing ${uiState.progress.first} of ${uiState.progress.second} files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(
                                    progress = {
                                        if (uiState.progress.second > 0) uiState.progress.first.toFloat() / uiState.progress.second else 0f
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation Dialog
    if (showConfirmCompressDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmCompressDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Compress Selected Media?") },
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
                    }
                ) {
                    Text("Compress Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCompressDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Success Dialog
    if (uiState.showSuccessDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissSuccessDialog() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success) },
            title = { Text("Compression Complete!") },
            text = {
                Text(
                    "Safai successfully reclaimed ${Formatters.formatBytes(uiState.lastFreedBytes)} of storage! Originals have been safely backed up to your Recycle Bin."
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissSuccessDialog() }) {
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
