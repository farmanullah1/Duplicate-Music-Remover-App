package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanState
import com.example.data.settings.HomeHeroStyle
import com.example.data.settings.HomeQuickActionId
import com.example.data.settings.StudioCustomizationDefaults
import com.example.ui.components.SafaiCard
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactHomeHeroVariant(
    style: HomeHeroStyle,
    stats: HomeStats?,
    scanState: ScanState,
    onScanNow: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
    showStorageBar: Boolean = true
) {
    val total = stats?.totalBytes ?: 0L
    val free = stats?.freeBytes ?: 0L
    val used = (total - free).coerceAtLeast(0L)
    val usedRatio = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val usedPct = (usedRatio * 100f).toInt().coerceIn(0, 100)
    val reclaimable = stats?.reclaimableBytes ?: 0L
    val isScanning = scanState is ScanState.Running

    val clickMod = Modifier
        .clip(RoundedCornerShape(GlassTokens.CardCornerRadius))
        .combinedClickable(
            onClick = {},
            onDoubleClick = onDoubleTap
        )

    when (style) {
        HomeHeroStyle.COMPACT_BAR -> {
            SafaiCard(
                tonal = true,
                modifier = modifier
                    .then(clickMod)
                    .testTag("home_hero_compact_bar")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isScanning) stringResource(R.string.w24_hero_scanning)
                            else stringResource(R.string.w24_hero_used_free, usedPct, Formatters.formatBytes(free)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showStorageBar) {
                            LinearProgressIndicator(
                                progress = { usedRatio },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                    Button(
                        onClick = onScanNow,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("hero_compact_scan_btn")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_scan_now), maxLines = 1)
                    }
                }
            }
        }
        HomeHeroStyle.SPLIT_METRIC -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .then(clickMod)
                    .testTag("home_hero_split_metric"),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                SafaiCard(tonal = true, modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.w24_hero_free_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatBytes(free),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(R.string.w24_hero_used_pct, usedPct),
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SafaiCard(
                    tonal = false,
                    onClick = onScanNow,
                    modifier = Modifier.weight(1f).testTag("hero_split_scan_card")
                ) {
                    Text(
                        text = stringResource(R.string.w24_hero_reclaimable_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatBytes(reclaimable),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = if (isScanning) stringResource(R.string.w24_hero_scanning)
                        else stringResource(R.string.w24_hero_tap_to_scan),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        HomeHeroStyle.MINIMAL -> {
            SafaiCard(
                tonal = false,
                modifier = modifier
                    .then(clickMod)
                    .testTag("home_hero_minimal")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Formatters.formatBytes(free) + " " + stringResource(R.string.w24_hero_available_word),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (reclaimable > 0L) {
                                stringResource(R.string.w24_hero_ready_reclaim, Formatters.formatBytes(reclaimable))
                            } else {
                                stringResource(R.string.w24_hero_all_clean)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onScanNow,
                        enabled = !isScanning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.action_scan_now), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        HomeHeroStyle.FULL_GAUGE -> Unit
    }
}

@Composable
internal fun HomeQuickActionDock(
    actions: List<HomeQuickActionId>,
    onTrigger: (HomeQuickActionId) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()
    val safeActions = StudioCustomizationDefaults.normalizeQuickActions(actions)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("home_quick_action_dock"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        safeActions.forEach { action ->
            val (icon, labelRes) = action.iconAndLabel()
            Surface(
                onClick = {
                    haptics.tap()
                    onTrigger(action)
                },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("quick_action_${action.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun HomeQuickActionId.iconAndLabel(): Pair<ImageVector, Int> = when (this) {
    HomeQuickActionId.SMART_CLEAN -> Icons.Rounded.AutoAwesome to R.string.w24_qa_smart_clean
    HomeQuickActionId.SPOTLIGHT -> Icons.Rounded.Search to R.string.w24_qa_search
    HomeQuickActionId.DUPLICATES -> Icons.Rounded.ContentCopy to R.string.w24_qa_duplicates
    HomeQuickActionId.SCREENSHOTS -> Icons.Rounded.DocumentScanner to R.string.w24_qa_screenshots
    HomeQuickActionId.ANALYZER -> Icons.Rounded.GraphicEq to R.string.w24_qa_analyzer
    HomeQuickActionId.COMPRESSOR -> Icons.Rounded.Compress to R.string.w24_qa_compressor
    HomeQuickActionId.VAULT -> Icons.Rounded.Lock to R.string.w24_qa_vault
    HomeQuickActionId.JUNK -> Icons.Rounded.DeleteSweep to R.string.w24_qa_junk
}
