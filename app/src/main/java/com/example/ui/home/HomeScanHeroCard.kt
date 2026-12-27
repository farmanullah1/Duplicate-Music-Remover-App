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
    onDeleteScanPreset: (String) -> Unit = {}
) {
    val reduceMotion = LocalReduceMotion.current
    val showCreatePresetDialogState = remember { mutableStateOf(false) }
    var optionsExpanded by rememberSaveable { mutableStateOf(false) }
    SafaiCard(
        brush = heroBrushFor(palette, isDark),
        contentPadding = PaddingValues(0.dp)
    ) {
        AnimatedContent(
            targetState = scanState,
            transitionSpec = {
                val dur = if (reduceMotion) 0 else Motion.Medium
                fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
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

                            if (totalBytes > 0L) {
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
                                enter = fadeIn(tween(if (reduceMotion) 0 else Motion.Short)) + expandVertically(),
                                exit = fadeOut(tween(if (reduceMotion) 0 else Motion.Short)) + shrinkVertically()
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
                    val p = targetState.progress
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                modifier = Modifier.weight(1f)
                            ) {
                                val radarProgress = if (p.total > 0) {
                                    (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                                } else null
                                ScanRadarGraphic(
                                    progressFraction = radarProgress,
                                    accentColor = Color.White,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("home_scan_radar")
                                )
                                Text(
                                    text = when (p.phase) {
                                        ScanPhase.ENUMERATING -> stringResource(R.string.home_phase_enumerating)
                                        ScanPhase.READING_INFO -> stringResource(R.string.home_phase_reading)
                                        ScanPhase.HASHING -> stringResource(R.string.home_phase_hashing)
                                        ScanPhase.COMPARING -> stringResource(R.string.home_phase_comparing)
                                        ScanPhase.SAVING -> stringResource(R.string.home_phase_saving)
                                        ScanPhase.DONE -> stringResource(R.string.home_phase_done)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = onCancelScan,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.home_cancel), color = Warning, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))

                        if (p.total > 0) {
                            val progressFraction = (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius)),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.22f)
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.home_scan_progress_files, p.processed, p.total),
                                    style = MonoMetricStyle,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = if (p.groupsFound > 0) stringResource(R.string.home_scan_progress_sets, p.groupsFound) else "",
                                    style = MonoMetricStyle,
                                    color = Gold400
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius)),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.22f)
                            )
                        }

                        if (p.throttleLabel != null) {
                            Spacer(Modifier.height(Spacing.xs))
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .semantics { liveRegion = LiveRegionMode.Polite }
                                    .testTag("scan_throttle_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BatterySaver,
                                        contentDescription = null,
                                        tint = Gold400,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = p.throttleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (p.currentPath.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = p.currentPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                is ScanState.Finished -> {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success)
                            Text(
                                text = stringResource(R.string.home_scan_completed),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.height(Spacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPill(
                                icon = Icons.Rounded.Description,
                                value = targetState.filesScanned.toString(),
                                label = stringResource(R.string.home_scan_stat_scanned)
                            )
                            StatPill(
                                icon = Icons.Rounded.ContentCopy,
                                value = targetState.groups.toString(),
                                label = stringResource(R.string.home_scan_stat_sets),
                                tint = Gold400
                            )
                            StatPill(
                                icon = Icons.Rounded.DeleteSweep,
                                value = Formatters.formatBytes(targetState.reclaimableBytes),
                                label = stringResource(R.string.home_scan_stat_can_free),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (targetState.unreadable > 0) {
                            Spacer(Modifier.height(Spacing.xs))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable(onClick = onShowUnreadableDialog)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = Warning,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.home_scan_unreadable_tap, targetState.unreadable),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Warning,
                                    textDecoration = TextDecoration.Underline
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            PrimaryButton(
                                text = stringResource(R.string.home_review_duplicates),
                                onClick = { onNavigateToDuplicates(null) },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onRequestScan,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.heightIn(min = 52.dp)
                            ) {
                                Text(stringResource(R.string.home_scan_again), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                is ScanState.Failed -> {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Text(
                            text = stringResource(R.string.home_scan_failed, targetState.message),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Danger
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        PrimaryButton(
                            text = stringResource(R.string.home_retry_scan),
                            onClick = onRequestScan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showCreatePresetDialogState.value) {
        val nameState = remember { androidx.compose.runtime.mutableStateOf("") }
        val minKbState = remember { androidx.compose.runtime.mutableStateOf("100") }
        val imagesState = remember { androidx.compose.runtime.mutableStateOf(true) }
        val videosState = remember { androidx.compose.runtime.mutableStateOf(true) }
        val audioState = remember { androidx.compose.runtime.mutableStateOf(true) }
        val docsState = remember { androidx.compose.runtime.mutableStateOf(true) }
        val apksState = remember { androidx.compose.runtime.mutableStateOf(true) }
        val ecoState = remember { androidx.compose.runtime.mutableStateOf(false) }

        com.example.ui.components.GlassDialog(
            onDismissRequest = { showCreatePresetDialogState.value = false },
            title = stringResource(R.string.home_scan_preset_dialog_title),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = nameState.value,
                        onValueChange = { nameState.value = it.take(32) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.home_scan_preset_name_label)) },
                        placeholder = { Text(stringResource(R.string.home_scan_preset_name_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_preset_name_input")
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = minKbState.value,
                        onValueChange = { v -> minKbState.value = v.filter { it.isDigit() }.take(6) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.home_scan_preset_min_size)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Photos" to imagesState,
                            "Videos" to videosState,
                            "Audio" to audioState,
                            "Docs" to docsState,
                            "APKs" to apksState
                        ).forEach { (label, state) ->
                            androidx.compose.material3.FilterChip(
                                selected = state.value,
                                onClick = { state.value = !state.value },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.home_scan_preset_eco),
                            style = MaterialTheme.typography.bodySmall
                        )
                        androidx.compose.material3.Switch(
                            checked = ecoState.value,
                            onCheckedChange = { ecoState.value = it }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameState.value.trim().isNotBlank(),
                    onClick = {
                        val preset = com.example.data.settings.ScanPreset(
                            name = nameState.value.trim(),
                            scanAudio = audioState.value,
                            scanImages = imagesState.value,
                            scanVideos = videosState.value,
                            scanDocuments = docsState.value,
                            scanArchivesApks = apksState.value,
                            minFileSizeKb = minKbState.value.toIntOrNull() ?: 10,
                            lowPowerMode = ecoState.value
                        )
                        onSaveScanPreset(preset)
                        showCreatePresetDialogState.value = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("scan_preset_save_btn")
                ) {
                    Text(stringResource(R.string.home_scan_preset_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreatePresetDialogState.value = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.home_cancel))
                }
            }
        )
    }
}

internal fun hasPostNotificationsPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else true
}

@Composable
internal fun ScanProfileSelectorRow(
    selected: ScanProfile,
    onSelect: (ScanProfile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScanProfile.entries.forEach { profile ->
                val isSelected = profile == selected
                Surface(
                    onClick = { onSelect(profile) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("scan_profile_${profile.name}"),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) Color.White else Color.White.copy(alpha = 0.28f)
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) LightText else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Text(
            text = "${selected.scopeBadge} · ${selected.description}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.testTag("scan_profile_scope_summary")
        )
    }
}

@Composable
internal fun PermissionUpgradeBannerCard(
    onFullRescanNow: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission_upgrade_banner"),
        tintOverride = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconBadge(
                icon = Icons.Rounded.Sync,
                tint = MaterialTheme.colorScheme.primary,
                size = 40.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_perm_upgrade_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.home_perm_upgrade_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassButton(
                text = stringResource(R.string.home_full_rescan_now),
                onClick = onFullRescanNow,
                icon = Icons.Rounded.Refresh,
                modifier = Modifier
                    .weight(1f)
                    .testTag("permission_upgrade_rescan_btn")
            )
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("permission_upgrade_later_btn")
            ) {
                Text(stringResource(R.string.home_later), maxLines = 1)
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    label: String,
    dotColor: Color,
    onClick: (() -> Unit)?
) {
    val content: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            color = Color.White.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MonoMetricStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
    if (onClick != null) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    } else {
        content()
    }
}

