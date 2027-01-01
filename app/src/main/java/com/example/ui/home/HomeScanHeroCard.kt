package com.example.ui.home

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanPhase
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.settings.AccentPalette
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.IconBadge
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.StatPill
import com.example.ui.components.ScanRadarGraphic
import com.example.domain.model.MediaCategory
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.LightText
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import com.example.ui.theme.glassSpecularRim
import com.example.ui.theme.heroBrushFor

@Composable
internal fun HomeScanHeroCard(
    context: Context,
    stats: HomeStats?,
    scanState: ScanState,
    scannedFolder: String?,
    selectedScanProfile: ScanProfile,
    showScanMenu: Boolean,
    isDark: Boolean,
    palette: AccentPalette,
    onSetShowScanMenu: (Boolean) -> Unit,
    onSelectScanProfile: (ScanProfile) -> Unit,
    onShowFolderDialog: () -> Unit,
    onShowUnreadableDialog: () -> Unit,
    onRequestScan: () -> Unit,
    onForceFullScan: () -> Unit,
    onTriggerScanWithNotifCheck: () -> Unit,
    onCancelScan: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    scanPresets: List<com.example.data.settings.ScanPreset> = emptyList(),
    onRunScanPreset: (com.example.data.settings.ScanPreset) -> Unit = {},
    onSaveScanPreset: (com.example.data.settings.ScanPreset) -> Unit = {},
    onDeleteScanPreset: (String) -> Unit = {},
    showStorageBar: Boolean = true
) {
    val reduceMotion = LocalReduceMotion.current
    val medDur = com.example.ui.theme.rememberScaledDuration(Motion.Medium)
    val shortDur = com.example.ui.theme.rememberScaledDuration(Motion.Short)
    val showCreatePresetDialogState = remember { mutableStateOf(false) }
    var optionsExpanded by rememberSaveable { mutableStateOf(false) }
    SafaiCard(
        brush = heroBrushFor(palette, isDark),
        contentPadding = PaddingValues(0.dp)
    ) {
        AnimatedContent(
            targetState = scanState,
            transitionSpec = {
                fadeIn(tween(medDur)) togetherWith fadeOut(tween(medDur))
            },
            label = "scan_hero_morph"
        ) { targetState ->
            when (targetState) {
                is ScanState.Idle -> {
                    val density = LocalDensity.current
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_hero_scan)
                    } else null
                    val heroReq = remember(context, density.density) {
                        val wPx = with(density) { 420.dp.roundToPx().coerceAtLeast(480) }
                        val hPx = with(density) { 210.dp.roundToPx().coerceAtLeast(240) }
                        ImageRequest.Builder(context)
                            .data(R.drawable.img_hero_scan)
                            .size(wPx, hPx)
                            .crossfade(true)
                            .build()
                    }
                    val totalBytes = stats?.totalBytes ?: 0L
                    val freeBytes = stats?.freeBytes ?: 0L
                    val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
                    val usedFraction = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    val usedPct = (usedFraction * 100f).toInt().coerceIn(0, 100)

                    Box(modifier = Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = heroReq,
                            contentDescription = null,
                            placeholder = previewPainter,
                            error = previewPainter,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                            alpha = 0.42f
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF1E1708).copy(alpha = 0.62f),
                                            Color(0xFF261C0A).copy(alpha = 0.42f),
                                            Color(0xFF171106).copy(alpha = 0.74f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.home_scan_hero_title),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val lastScan = stats?.lastScanAt
                                    Text(
                                        text = if (lastScan == null) stringResource(R.string.home_scan_hero_never)
                                        else stringResource(R.string.home_scan_hero_last, Formatters.formatDate(lastScan)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (StorageAccess.mode(context) == StorageAccess.Mode.FULL) {
                                    Box {
                                        IconButton(
                                            onClick = { onSetShowScanMenu(true) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.MoreVert,
                                                contentDescription = stringResource(R.string.home_scan_options_cd),
                                                tint = Color.White
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showScanMenu,
                                            onDismissRequest = { onSetShowScanMenu(false) },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.home_scan_menu_folder)) },
                                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                                onClick = {
                                                    onSetShowScanMenu(false)
                                                    onShowFolderDialog()
                                                }
                                            )
                                            if (scannedFolder != null) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.home_scan_menu_entire)) },
                                                    leadingIcon = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                                                    onClick = {
                                                        onSetShowScanMenu(false)
                                                        onRequestScan()
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.home_scan_menu_force)) },
                                                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                                                onClick = {
                                                    onSetShowScanMenu(false)
                                                    onForceFullScan()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (showStorageBar && totalBytes > 0L) {
                                val categorySegments = remember(stats, totalBytes, usedBytes) {
                                    val catTotals = stats?.categoryTotals.orEmpty()
                                    val raw = listOf(
                                        (catTotals[MediaCategory.IMAGE]?.bytes ?: 0L) to CatImage,
                                        (catTotals[MediaCategory.VIDEO]?.bytes ?: 0L) to CatVideo,
                                        (catTotals[MediaCategory.AUDIO]?.bytes ?: 0L) to CatAudio,
                                        (catTotals[MediaCategory.DOCUMENT]?.bytes ?: 0L) to CatDocument,
                                        (catTotals[MediaCategory.ARCHIVE]?.bytes ?: 0L) to CatArchive,
                                        (catTotals[MediaCategory.APK]?.bytes ?: 0L) to CatApk
                                    ).filter { it.first > 0L }
                                    val indexedSum = raw.sumOf { it.first }
                                    val otherUsed = (usedBytes - indexedSum).coerceAtLeast(0L)
                                    val all = if (otherUsed > 0L) {
                                        raw + (otherUsed to Color.White.copy(alpha = 0.56f))
                                    } else {
                                        raw
                                    }
                                    all.map { (bytes, color) ->
                                        (bytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) to color
                                    }.filter { it.first >= 0.008f }
                                }
                                val totalIndexedFiles = remember(stats) {
                                    stats?.categoryTotals?.values?.sumOf { it.count } ?: 0
                                }
                                val openDupGroups = stats?.openGroups ?: 0
                                val reclaimBytes = stats?.reclaimableBytes ?: 0L

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.home_scan_storage_free,
                                                Formatters.formatBytes(freeBytes),
                                                Formatters.formatBytes(totalBytes)
                                            ),
                                            style = MonoMetricStyle.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White.copy(alpha = 0.94f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.home_scan_storage_used_pct, usedPct),
                                            style = MonoMetricStyle,
                                            color = Color.White.copy(alpha = 0.78f),
                                            maxLines = 1
                                        )
                                    }
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                            .testTag("home_hero_segment_bar")
                                    ) {
                                        val r = size.height / 2f
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.22f),
                                            size = size,
                                            cornerRadius = CornerRadius(r, r)
                                        )
                                        if (categorySegments.isNotEmpty()) {
                                            var x = 0f
                                            val gapPx = 2.dp.toPx()
                                            categorySegments.forEachIndexed { idx, (frac, col) ->
                                                val rawW = size.width * frac
                                                val segW = if (idx == categorySegments.lastIndex) rawW else (rawW - gapPx).coerceAtLeast(2f)
                                                if (x < size.width) {
                                                    drawRoundRect(
                                                        color = col,
                                                        topLeft = Offset(x, 0f),
                                                        size = Size(segW.coerceAtMost(size.width - x), size.height),
                                                        cornerRadius = CornerRadius(r, r)
                                                    )
                                                    x += rawW
                                                }
                                            }
                                        } else {
                                            drawRoundRect(
                                                color = Color.White,
                                                size = Size(size.width * usedFraction, size.height),
                                                cornerRadius = CornerRadius(r, r)
                                            )
                                        }
                                    }
                                    if (totalIndexedFiles > 0 || openDupGroups > 0 || reclaimBytes > 0L) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (openDupGroups > 0) {
                                                HeroMetricPill(
                                                    label = stringResource(R.string.home_hero_dup_sets_pill, openDupGroups),
                                                    dotColor = Gold400,
                                                    onClick = { onNavigateToDuplicates(null) }
                                                )
                                            }
                                            if (reclaimBytes > 0L) {
                                                HeroMetricPill(
                                                    label = stringResource(R.string.home_hero_reclaimable_pill, Formatters.formatBytes(reclaimBytes)),
                                                    dotColor = Success,
                                                    onClick = { onNavigateToDuplicates(null) }
                                                )
                                            }
                                            if (totalIndexedFiles > 0) {
                                                HeroMetricPill(
                                                    label = stringResource(R.string.home_hero_files_pill, totalIndexedFiles),
                                                    dotColor = CatImage,
                                                    onClick = null
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (scannedFolder != null) {
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = Spacing.sm, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.home_scan_target, scannedFolder),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = onRequestScan,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.home_clear_folder_cd),
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PrimaryButton(
                                    text = when {
                                        scannedFolder != null -> stringResource(R.string.home_scan_this_folder)
                                        selectedScanProfile == ScanProfile.FULL -> stringResource(R.string.home_scan_button)
                                        else -> stringResource(R.string.home_run_profile_scan, selectedScanProfile.label)
                                    },
                                    onClick = onTriggerScanWithNotifCheck,
                                    icon = Icons.Rounded.Radar,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_scan_btn")
                                )
                                Surface(
                                    onClick = { optionsExpanded = !optionsExpanded },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    color = Color.White.copy(alpha = if (optionsExpanded) 0.28f else 0.14f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("home_scan_options_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = selectedScanProfile.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = if (optionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = stringResource(
                                                if (optionsExpanded) R.string.home_scan_options_collapse_cd
                                                else R.string.home_scan_options_expand_cd
                                            ),
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = optionsExpanded,
                                enter = fadeIn(tween(shortDur)) + expandVertically(),
                                exit = fadeOut(tween(shortDur)) + shrinkVertically()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    modifier = Modifier.padding(top = Spacing.xxs)
                                ) {
                                    ScanProfileSelectorRow(
                                        selected = selectedScanProfile,
                                        onSelect = onSelectScanProfile
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        scanPresets.forEach { preset ->
                                            Surface(
                                                onClick = { onRunScanPreset(preset) },
                                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                                color = Color.White.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("scan_preset_chip_${preset.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = preset.name,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                    IconButton(
                                                        onClick = { onDeleteScanPreset(preset.id) },
                                                        modifier = Modifier.size(48.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = stringResource(R.string.home_scan_preset_delete_cd, preset.name),
                                                            tint = Color.White.copy(alpha = 0.8f),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Surface(
                                            onClick = { showCreatePresetDialogState.value = true },
                                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                            color = Color.White.copy(alpha = 0.10f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_add_scan_preset_btn")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.home_scan_preset_add),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (stats?.lastScanAt == null) {
                                Text(
                                    text = stringResource(R.string.home_first_scan_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                is ScanState.Running -> {
                    HomeScanRunningContent(
                        state = targetState,
                        onCancelScan = onCancelScan
                    )
                }

                is ScanState.Finished -> {
                    HomeScanFinishedContent(
                        state = targetState,
                        onShowUnreadableDialog = onShowUnreadableDialog,
                        onNavigateToDuplicates = onNavigateToDuplicates,
                        onRequestScan = onRequestScan
                    )
                }

                is ScanState.Failed -> {
                    HomeScanFailedContent(
                        state = targetState,
                        onRequestScan = onRequestScan
                    )
                }
            }
        }
    }

    if (showCreatePresetDialogState.value) {
        CreateScanPresetDialog(
            onSaveScanPreset = onSaveScanPreset,
            onDismiss = { showCreatePresetDialogState.value = false }
        )
    }
}
