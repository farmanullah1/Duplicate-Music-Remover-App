package com.example.ui.history

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.db.CleanupHistoryEntity
import com.example.data.report.MonthlyReportCardRenderer
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.SafaiCard
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyReportCardSheet(
    entries: List<CleanupHistoryEntity>,
    streakWeeks: Int,
    bestStreakWeeks: Int,
    healthScore: Int,
    diagnostics: DiagnosticsLogger?,
    onShowSnackbar: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberSafaiHaptics()
    val appContainer = com.example.di.LocalAppContainer.current
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = com.example.data.settings.AppSettings())
    var darkCard by remember(settings.reportCardTemplate) { mutableStateOf(settings.reportCardTemplate.darkCard) }
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    val nowMonth = remember { YearMonth.now() }
    val accentArgb = MaterialTheme.colorScheme.primary.toArgb()

    val reclaimedLbl = stringResource(R.string.w23_report_card_reclaimed)
    val topToolLbl = stringResource(R.string.w23_report_card_top_tool).uppercase()
    val footerLbl = stringResource(R.string.w23_report_card_footer)

    val stats = remember(entries, selectedMonth, healthScore, streakWeeks, bestStreakWeeks) {
        MonthlyReportCardRenderer.aggregate(
            entries = entries,
            yearMonth = selectedMonth,
            healthScore = healthScore,
            streakWeeks = streakWeeks,
            bestStreakWeeks = bestStreakWeeks
        )
    }

    val activeTemplate = remember(darkCard, settings.reportCardTemplate) {
        if (darkCard == settings.reportCardTemplate.darkCard) settings.reportCardTemplate
        else if (darkCard) com.example.data.settings.ReportCardTemplate.HONEY_DARK
        else com.example.data.settings.ReportCardTemplate.EDITORIAL_CREAM
    }
    val previewBitmap: Bitmap = remember(stats, activeTemplate, accentArgb, settings.reportCardDisplayName, settings.reportCardShowStreaks, settings.reportCardShowTopTools) {
        MonthlyReportCardRenderer.renderBitmap(
            stats = stats,
            darkCard = activeTemplate.darkCard,
            accentColor = accentArgb,
            reclaimedLabel = reclaimedLbl,
            topToolLabel = topToolLbl,
            footerLabel = footerLbl,
            template = activeTemplate,
            displayName = settings.reportCardDisplayName,
            showStreaks = settings.reportCardShowStreaks,
            showTopTools = settings.reportCardShowTopTools
        )
    }

    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.md)
                .testTag("report_card_sheet"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.w23_report_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("report_card_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.w22_close_d3d2e))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        selectedMonth = selectedMonth.minusMonths(1)
                    },
                    modifier = Modifier.size(48.dp).testTag("report_card_prev_month")
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.w22_prev_14230))
                }
                Text(
                    text = stats.monthTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        if (selectedMonth < nowMonth) {
                            haptics.tap()
                            selectedMonth = selectedMonth.plusMonths(1)
                        }
                    },
                    enabled = selectedMonth < nowMonth,
                    modifier = Modifier.size(48.dp).testTag("report_card_next_month")
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.w22_next_10ac3))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                FilterChip(
                    selected = darkCard,
                    onClick = { haptics.tap(); darkCard = true },
                    label = { Text(stringResource(R.string.w23_report_card_dark_mode)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("report_card_dark_chip")
                )
                FilterChip(
                    selected = !darkCard,
                    onClick = { haptics.tap(); darkCard = false },
                    label = { Text(stringResource(R.string.w23_report_card_light_mode)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("report_card_light_chip")
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(4f / 5f)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(20.dp))
                    .testTag("report_card_preview_image")
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = stats.monthTitle,
                    contentScale = ContentScale.Fit
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.confirm()
                        val name = "safai_report_${selectedMonth.year}_${selectedMonth.monthValue}.png"
                        val ok = MonthlyReportCardRenderer.saveToGallery(context, previewBitmap, name)
                        onShowSnackbar(
                            if (ok) context.getString(R.string.w23_report_card_saved_ok)
                            else context.getString(R.string.w23_report_card_save_fail)
                        )
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_card_save_btn")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.w23_report_card_save_png), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        haptics.confirm()
                        val name = "safai_report_${selectedMonth.year}_${selectedMonth.monthValue}.png"
                        val file = MonthlyReportCardRenderer.writeCachePng(context, previewBitmap, name)
                        val res = SafeFileActions.shareFile(context, file, "image/png", diagnostics)
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_card_share_btn")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.w23_report_card_share_png), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun StreaksAndMilestonesCard(
    entries: List<CleanupHistoryEntity>,
    streakWeeks: Int,
    bestStreakWeeks: Int,
    modifier: Modifier = Modifier
) {
    val lifetimeBytes = remember(entries) {
        entries.filter { !it.rolledBack }.sumOf { it.bytesFreed.coerceAtLeast(0L) }
    }
    val tiers = remember {
        listOf(
            "100 MB" to 100L * 1024L * 1024L,
            "1 GB" to 1024L * 1024L * 1024L,
            "5 GB" to 5L * 1024L * 1024L * 1024L,
            "10 GB" to 10L * 1024L * 1024L * 1024L,
            "25 GB" to 25L * 1024L * 1024L * 1024L
        )
    }
    val nextTier = tiers.firstOrNull { lifetimeBytes < it.second } ?: tiers.last()
    val rawProgress = (lifetimeBytes.toFloat() / nextTier.second.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(600),
        label = "milestone_progress"
    )
    val pct = (rawProgress * 100f).toInt()

    SafaiCard(
        tonal = false,
        modifier = modifier.fillMaxWidth().testTag("history_milestones_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = stringResource(R.string.w23_milestones_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            R.string.w23_milestones_sub,
                            maxOf(streakWeeks, bestStreakWeeks),
                            Formatters.formatBytes(lifetimeBytes)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Success.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Success, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${streakWeeks}w",
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = Success
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.w23_milestone_next, nextTier.first, pct),
            style = MonoMetricStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
