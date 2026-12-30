package com.example.ui.compress

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.compress.CompressibleItem
import com.example.data.compress.VideoCompressionPreset
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.IconBadge
import com.example.ui.components.ImageCurtainComparison
import com.example.ui.components.SafaiCard
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.heroBrushFor

@Composable
internal fun MediaCompressorSummaryHero(
    uiState: CompressorUiState,
    onSelectImageQuality: (Int) -> Unit,
    onSelectVideoPreset: (VideoCompressionPreset) -> Unit,
    onApplyPreset: (com.example.data.settings.CompressionPreset) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onOpenSavePresetDialog: () -> Unit = {},
    onSelectTargetGoal: (TargetSizePreset) -> Unit = {}
) {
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
                            text = stringResource(R.string.w22_estimated_space_savings_4a332),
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

        TargetSizePresetsRow(
            selectedGoal = uiState.selectedTargetGoal,
            onSelectGoal = onSelectTargetGoal
        )

        BeforeAfterEstimateCard(
            originalBytes = uiState.totalSelectedOriginalBytes,
            estimatedAfterBytes = uiState.totalSelectedEstimatedAfterBytes,
            selectedCount = uiState.totalSelectedCount,
            activeGoal = uiState.selectedTargetGoal
        )

        SavedCompressionPresetsRow(
            presets = uiState.allPresets,
            activePresetId = uiState.activePresetId,
            onApplyPreset = onApplyPreset,
            onDeletePreset = onDeletePreset,
            onOpenSaveDialog = onOpenSavePresetDialog
        )

        MediaCompressorPresetCard(
            imageQuality = uiState.quality,
            videoPreset = uiState.videoPreset,
            onSelectImageQuality = onSelectImageQuality,
            onSelectVideoPreset = onSelectVideoPreset
        )
    }
}

@Composable
internal fun MediaCompressorItemRow(
    item: CompressibleItem,
    isSelected: Boolean,
    isPreviewed: Boolean,
    onToggleSelection: () -> Unit,
    onInspect: () -> Unit
) {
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
            .clickable(onClick = onToggleSelection)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelection() }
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
                    onClick = onInspect,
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

@Composable
internal fun CompressionProgressOverlay(
    uiState: CompressorUiState,
    onCancel: () -> Unit
) {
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
                        text = stringResource(R.string.w22_compressing_media_f02f8),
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
                        onClick = onCancel,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("compress_cancel_btn")
                    ) {
                        Text(stringResource(R.string.w22_cancel_ea478))
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompressionDialogsHost(
    showConfirmDialog: Boolean,
    onDismissConfirm: () -> Unit,
    onConfirmCompress: () -> Unit,
    uiState: CompressorUiState,
    onDismissSuccess: () -> Unit
) {
    if (showConfirmDialog) {
        GlassDialog(
            onDismissRequest = onDismissConfirm,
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
                    onClick = onConfirmCompress,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_compress_now_3c435))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissConfirm,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_cancel_ea478))
                }
            }
        )
    }

    if (uiState.showSuccessDialog) {
        GlassDialog(
            onDismissRequest = onDismissSuccess,
            icon = Icons.Rounded.CheckCircle,
            title = "Compression Complete!",
            text = {
                Text(
                    "Safai successfully reclaimed ${Formatters.formatBytes(uiState.lastFreedBytes)} of storage! Originals have been safely backed up to your Recycle Bin."
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissSuccess,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_done_f9296))
                }
            }
        )
    }
}

@Composable
internal fun CompressionPreviewPane(
    uiState: CompressorUiState,
    onClear: () -> Unit,
    onOpenFile: (MediaFile) -> Unit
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
                        text = stringResource(R.string.w22_before_after_quality_inspect_c34a7),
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
                    text = stringResource(R.string.w22_unable_to_decode_preview_for_c78bf),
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
            Text(stringResource(R.string.w22_compression_preset_57258), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
            Text(stringResource(R.string.w22_video_hevc_mp4_preset_527ec), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
