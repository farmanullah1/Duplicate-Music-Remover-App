package com.example.ui.history

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.db.CleanupHistoryEntity
import com.example.ui.components.SafaiCard
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.Gold400
import com.example.ui.theme.LocalIsPowerSaveMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success

data class WeeklySavingsBucket(
    val weekIndexOffset: Int, // -5 (oldest) .. 0 (this week)
    val label: String,
    val bytesFreed: Long,
    val runCount: Int
)

data class ToolImpactSlice(
    val toolSource: String,
    val label: String,
    val bytesFreed: Long,
    val runCount: Int,
    val share: Float
)

object CleanupHistoryAnalytics {
    private const val WEEK_MS = 7L * 86_400_000L

    fun buildWeeklyTimeline(
        entries: List<CleanupHistoryEntity>,
        weeksCount: Int = 6,
        nowMs: Long = System.currentTimeMillis()
    ): List<WeeklySavingsBucket> {
        val safeWeeks = weeksCount.coerceIn(2, 12)
        val totals = LongArray(safeWeeks)
        val counts = IntArray(safeWeeks)
        for (entry in entries) {
            if (entry.rolledBack) continue
            val ageMs = (nowMs - entry.timestampMs).coerceAtLeast(0L)
            val weeksAgo = (ageMs / WEEK_MS).toInt()
            if (weeksAgo in 0 until safeWeeks) {
                val bucketIdx = (safeWeeks - 1) - weeksAgo
                totals[bucketIdx] += entry.bytesFreed.coerceAtLeast(0L)
                counts[bucketIdx] += 1
            }
        }
        return (0 until safeWeeks).map { idx ->
            val offset = idx - (safeWeeks - 1)
            val label = if (offset == 0) "Now" else "${offset}w"
            WeeklySavingsBucket(
                weekIndexOffset = offset,
                label = label,
                bytesFreed = totals[idx],
                runCount = counts[idx]
            )
        }
    }

    fun buildToolBreakdown(
        entries: List<CleanupHistoryEntity>,
        maxSlices: Int = 4
    ): List<ToolImpactSlice> {
        val active = entries.filter { !it.rolledBack && it.bytesFreed > 0L }
        if (active.isEmpty()) return emptyList()
        val grouped = active.groupBy { it.toolSource }
        val totalBytes = active.sumOf { it.bytesFreed }.coerceAtLeast(1L)
        return grouped.entries
            .map { (source, list) ->
                val sum = list.sumOf { it.bytesFreed }
                ToolImpactSlice(
                    toolSource = source,
                    label = toolDisplayName(source),
                    bytesFreed = sum,
                    runCount = list.size,
                    share = (sum.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.bytesFreed }
            .take(maxSlices)
    }

    fun biggestSession(entries: List<CleanupHistoryEntity>): CleanupHistoryEntity? =
        entries.filter { !it.rolledBack && it.bytesFreed > 0L }.maxByOrNull { it.bytesFreed }

    fun buildCumulativeSeries(buckets: List<WeeklySavingsBucket>): List<Long> {
        var running = 0L
        return buckets.map { b ->
            running += b.bytesFreed.coerceAtLeast(0L)
            running
        }
    }

    fun filterEntries(
        entries: List<CleanupHistoryEntity>,
        selectedFilter: HistoryToolFilter,
        query: String,
        weekOffsetFilter: Int? = null,
        nowMs: Long = System.currentTimeMillis()
    ): List<CleanupHistoryEntity> {
        val key = selectedFilter.sourceKey
        val q = query.trim().lowercase()
        return entries.filter { entry ->
            val matchesTool = key == null || entry.toolSource == key
            val matchesQuery = q.isEmpty() ||
                entry.summaryTitle.lowercase().contains(q) ||
                entry.sampleNames.lowercase().contains(q) ||
                toolDisplayName(entry.toolSource).lowercase().contains(q)
            val matchesWeek = weekOffsetFilter == null || run {
                val ageMs = (nowMs - entry.timestampMs).coerceAtLeast(0L)
                val entryOffset = -((ageMs / WEEK_MS).toInt())
                entryOffset == weekOffsetFilter
            }
            matchesTool && matchesQuery && matchesWeek
        }
    }

    private fun toolDisplayName(source: String): String = when (source) {
        "SMART_CLEAN" -> "Smart Clean"
        "DOWNLOADS_ORGANIZER", "FOLDER_ORGANIZER" -> "Organizer"
        "PHOTO_AUDIT" -> "Photo Audit"
        "BURST_CLEAN" -> "Burst Picker"
        "DUPLICATES" -> "Duplicates"
        "JUNK_CLEANER" -> "Junk Cleaner"
        "RECYCLE_BIN", "AUTO_PURGE" -> "Trash Purge"
        "MEDIA_COMPRESSOR" -> "Compressor"
        "SOCIAL_CLEANER" -> "Social"
        "CORRUPT_MEDIA" -> "Broken Files"
        "QUICK_FOLDERS" -> "Quick Folders"
        "LARGE_FILES" -> "Large Files"
        "AUTO_CLEAN" -> "Auto-Clean"
        "SMART_RULE", "SMART_RULE_VAULT" -> "Smart Rule"
        "SECURE_SHRED" -> "Shredder"
        "ZIP_ARCHIVE" -> "ZIP Archiver"
        else -> source.replace('_', ' ')
    }
}

@Composable
internal fun CleanupImpactTimelineCard(
    entries: List<CleanupHistoryEntity>,
    modifier: Modifier = Modifier,
    selectedWeekOffset: Int? = null,
    onSelectWeekOffset: ((Int?) -> Unit)? = null
) {
    val buckets = remember(entries) { CleanupHistoryAnalytics.buildWeeklyTimeline(entries) }
    val cumulative = remember(buckets) { CleanupHistoryAnalytics.buildCumulativeSeries(buckets) }
    val slices = remember(entries) { CleanupHistoryAnalytics.buildToolBreakdown(entries) }
    val biggest = remember(entries) { CleanupHistoryAnalytics.biggestSession(entries) }
    val maxBucket = remember(buckets) { buckets.maxOfOrNull { it.bytesFreed }?.coerceAtLeast(1L) ?: 1L }
    val sixWeekTotal = remember(buckets) { buckets.sumOf { it.bytesFreed } }

    val reduceMotion = LocalReduceMotion.current
    val powerSave = LocalIsPowerSaveMode.current
    var revealed by remember { mutableStateOf(reduceMotion || powerSave) }
    LaunchedEffect(entries.size, reduceMotion, powerSave) {
        revealed = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion || powerSave) 0 else Motion.Long),
        label = "history_timeline_reveal"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val chartCd = stringResource(
        R.string.history_timeline_chart_cd,
        Formatters.formatBytes(sixWeekTotal)
    )

    SafaiCard(
        tonal = false,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_impact_timeline_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(
                    Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.history_timeline_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = Formatters.formatBytes(sixWeekTotal),
                style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = Success
            )
        }

        if (biggest != null) {
            Spacer(Modifier.height(Spacing.xs))
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(com.example.ui.theme.GlassTokens.PillCornerRadius),
                color = Success.copy(alpha = 0.12f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Success.copy(alpha = 0.30f)),
                modifier = Modifier.testTag("history_biggest_session_badge")
            ) {
                Text(
                    text = stringResource(
                        R.string.history_biggest_session,
                        biggest.summaryTitle,
                        Formatters.formatBytes(biggest.bytesFreed)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Success,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = chartCd },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            buckets.forEach { bucket ->
                val isSelected = selectedWeekOffset == bucket.weekIndexOffset
                val isDimmed = selectedWeekOffset != null && !isSelected
                val barColor = when {
                    isSelected -> Success
                    isDimmed -> primaryColor.copy(alpha = 0.25f)
                    bucket.weekIndexOffset == 0 -> primaryColor
                    else -> primaryColor.copy(alpha = 0.65f)
                }
                val fraction = if (bucket.bytesFreed > 0L) {
                    (bucket.bytesFreed.toFloat() / maxBucket.toFloat()).coerceIn(0.1f, 1f)
                } else 0f
                val interactiveModifier = if (onSelectWeekOffset != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onSelectWeekOffset(if (isSelected) null else bucket.weekIndexOffset)
                        }
                        .testTag("history_week_bar_${bucket.weekIndexOffset}")
                } else {
                    Modifier
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 104.dp)
                        .then(interactiveModifier)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(trackColor),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((78.dp * fraction * animProgress).coerceAtLeast(4.dp))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(barColor)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bucket.label,
                        style = MonoMetricStyle.copy(fontSize = 10.sp),
                        color = when {
                            isSelected -> Success
                            bucket.weekIndexOffset == 0 -> primaryColor
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (isSelected || bucket.weekIndexOffset == 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        if (cumulative.lastOrNull() ?: 0L > 0L) {
            Spacer(Modifier.height(Spacing.sm))
            val sparkMax = cumulative.last().coerceAtLeast(1L).toFloat()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.history_cumulative_trend),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatBytes(cumulative.last()),
                    style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = primaryColor
                )
            }
            Spacer(Modifier.height(4.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .testTag("history_cumulative_sparkline")
            ) {
                if (cumulative.size >= 2) {
                    val stepX = size.width / (cumulative.size - 1).toFloat()
                    val path = androidx.compose.ui.graphics.Path()
                    val fillPath = androidx.compose.ui.graphics.Path()
                    cumulative.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val norm = (value.toFloat() / sparkMax).coerceIn(0f, 1f) * animProgress
                        val y = size.height - (norm * (size.height - 4.dp.toPx())) - 2.dp.toPx()
                        if (idx == 0) {
                            path.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        color = primaryColor.copy(alpha = 0.14f)
                    )
                    drawPath(
                        path = path,
                        color = primaryColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.dp.toPx(),
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    )
                }
            }
        }

        if (slices.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.history_impact_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.xs))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slices.forEach { slice ->
                    val tint = toolSliceTint(slice.toolSource)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = slice.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${Formatters.formatBytes(slice.bytesFreed)} · ${(slice.share * 100).toInt()}%",
                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(trackColor)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((slice.share * animProgress).coerceIn(0.03f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(tint)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun toolSliceTint(source: String): Color = when (source) {
    "SMART_CLEAN", "AUTO_CLEAN" -> Success
    "DUPLICATES" -> CatAudio
    "PHOTO_AUDIT", "BURST_CLEAN" -> CatImage
    "MEDIA_COMPRESSOR" -> CatVideo
    "JUNK_CLEANER", "DOWNLOADS_ORGANIZER", "FOLDER_ORGANIZER" -> Gold400
    "RECYCLE_BIN", "AUTO_PURGE", "SECURE_SHRED", "CORRUPT_MEDIA" -> Danger
    "ZIP_ARCHIVE", "QUICK_FOLDERS" -> CatArchive
    else -> CatDocument
}
