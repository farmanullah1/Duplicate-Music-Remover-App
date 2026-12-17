package com.example.ui.home

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
    onNavigateToDuplicates: (String?) -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    SafaiCard(brush = heroBrushFor(palette, isDark)) {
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
                    val heroReq = remember(context, density.density) {
                        val px = with(density) { 54.dp.roundToPx().coerceAtLeast(64) }
                        ImageRequest.Builder(context)
                            .data(R.drawable.img_hero_scan)
                            .size(px)
                            .crossfade(true)
                            .build()
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    AsyncImage(
                                        model = heroReq,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.home_scan_hero_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    val lastScan = stats?.lastScanAt
                                    Text(
                                        text = if (lastScan == null) stringResource(R.string.home_scan_hero_never)
                                        else stringResource(R.string.home_scan_hero_last, Formatters.formatDate(lastScan)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                }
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

                        if (scannedFolder != null) {
                            Spacer(Modifier.height(Spacing.xs))
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = Color.White.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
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

                        Spacer(Modifier.height(Spacing.sm))
                        ScanProfileSelectorRow(
                            selected = selectedScanProfile,
                            onSelect = onSelectScanProfile
                        )

                        Spacer(Modifier.height(Spacing.md))
                        PrimaryButton(
                            text = when {
                                scannedFolder != null -> stringResource(R.string.home_scan_this_folder)
                                selectedScanProfile == ScanProfile.FULL -> stringResource(R.string.home_scan_button)
                                else -> stringResource(R.string.home_run_profile_scan, selectedScanProfile.label)
                            },
                            onClick = onTriggerScanWithNotifCheck,
                            icon = Icons.Rounded.Radar,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_scan_btn")
                        )

                        if (stats?.lastScanAt == null) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = stringResource(R.string.home_first_scan_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                is ScanState.Running -> {
                    val p = targetState.progress
                    Column {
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 3.dp,
                                    color = Color.White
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
                    Column {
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
                    Column {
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
