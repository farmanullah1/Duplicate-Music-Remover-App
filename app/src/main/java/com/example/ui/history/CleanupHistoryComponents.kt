package com.example.ui.history

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.db.CleanupHistoryEntity
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.*
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MonthlyCleanupHeatmapCard(
    entries: List<CleanupHistoryEntity>,
    modifier: Modifier = Modifier,
    initialMonth: YearMonth = YearMonth.now()
) {
    var currentMonth by remember { mutableStateOf(initialMonth) }
    var selectedDayOfMonth by remember(currentMonth) { mutableStateOf<Int?>(null) }

    val zoneId = remember { ZoneId.systemDefault() }
    val dayStats = remember(entries, currentMonth, zoneId) {
        val map = HashMap<Int, Pair<Int, Long>>()
        for (entry in entries) {
            if (entry.rolledBack) continue
            val localDate = Instant.ofEpochMilli(entry.timestampMs).atZone(zoneId).toLocalDate()
            if (YearMonth.from(localDate) == currentMonth) {
                val cur = map[localDate.dayOfMonth] ?: (0 to 0L)
                map[localDate.dayOfMonth] = (cur.first + 1) to (cur.second + entry.bytesFreed.coerceAtLeast(0L))
            }
        }
        map
    }

    val maxBytes = remember(dayStats) {
        dayStats.values.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    }
    val activeDays = remember(dayStats) { dayStats.count { it.value.first > 0 } }
    val monthFreed = remember(dayStats) { dayStats.values.sumOf { it.second } }
    val monthLabel = remember(currentMonth) {
        val name = currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$name ${currentMonth.year}"
    }
    val monthShort = remember(currentMonth) {
        currentMonth.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
    val nowMonth = remember { YearMonth.now() }

    SafaiCard(
        tonal = false,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_heatmap_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { currentMonth = currentMonth.minusMonths(1) },
                modifier = Modifier.size(48.dp).testTag("history_heatmap_prev_btn")
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$activeDays active day(s) · ${Formatters.formatBytes(monthFreed)} freed",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = { if (currentMonth < nowMonth) currentMonth = currentMonth.plusMonths(1) },
                enabled = currentMonth < nowMonth,
                modifier = Modifier.size(48.dp).testTag("history_heatmap_next_btn")
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { dow ->
                Text(
                    text = dow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        val leadingBlanks = (currentMonth.atDay(1).dayOfWeek.value - 1).coerceIn(0, 6)
        val totalDays = currentMonth.lengthOfMonth()
        val totalCells = leadingBlanks + totalDays
        val weeks = (totalCells + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in 0 until weeks) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = week * 7 + col
                        val day = cellIndex - leadingBlanks + 1
                        if (day in 1..totalDays) {
                            val stats = dayStats[day]
                            val runs = stats?.first ?: 0
                            val bytes = stats?.second ?: 0L
                            val ratio = if (runs == 0) 0f else (bytes.toFloat() / maxBytes.toFloat()).coerceIn(0.15f, 1f)
                            val cellColor = when {
                                runs == 0 -> MaterialTheme.colorScheme.surfaceContainerHigh
                                ratio < 0.35f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                ratio < 0.70f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            val textColor = when {
                                runs > 0 && ratio >= 0.70f -> MaterialTheme.colorScheme.onPrimary
                                runs > 0 -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val isSelected = selectedDayOfMonth == day

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(cellColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.onSurface,
                                                RoundedCornerShape(8.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        selectedDayOfMonth = if (selectedDayOfMonth == day) null else day
                                    }
                                    .semantics {
                                        contentDescription = "$monthShort $day: $runs runs, ${Formatters.formatBytes(bytes)}"
                                    }
                                    .testTag("heatmap_day_$day"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.toString(),
                                    style = MonoMetricStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (runs > 0) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = textColor
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(36.dp))
                        }
                    }
                }
            }
        }

        selectedDayOfMonth?.let { day ->
            val stats = dayStats[day]
            val runs = stats?.first ?: 0
            val bytes = stats?.second ?: 0L
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_heatmap_day_detail")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$monthShort $day: $runs run(s) · ${Formatters.formatBytes(bytes)} freed",
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CleanupHistoryEntryCard(
    entry: CleanupHistoryEntity,
    isRollingBack: Boolean,
    onRollback: () -> Unit
) {
    val canRollback = entry.trashIdsCsv.isNotBlank() && !entry.rolledBack
    val (toolLabel, toolIcon, toolTint) = remember(entry.toolSource) {
        toolVisuals(entry.toolSource)
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (entry.rolledBack) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_entry_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(
                    icon = toolIcon,
                    tint = if (entry.rolledBack) MaterialTheme.colorScheme.onSurfaceVariant else toolTint,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.summaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$toolLabel · ${Formatters.formatDate(entry.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatBytes(entry.bytesFreed),
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = if (entry.rolledBack) MaterialTheme.colorScheme.onSurfaceVariant else Success
                    )
                    Text(
                        text = "${entry.itemCount} item(s)",
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entry.sampleNames.isNotBlank()) {
                Text(
                    text = entry.sampleNames,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                when {
                    entry.rolledBack -> SafetyBadgeChip(
                        text = "Rolled Back",
                        icon = Icons.Rounded.CheckCircle,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    entry.trashIdsCsv.isNotBlank() -> SafetyBadgeChip(
                        text = "Recoverable via Trash",
                        icon = Icons.Rounded.RestoreFromTrash,
                        tint = Success
                    )
                    entry.actionType == "COMPRESS_REPLACE" -> SafetyBadgeChip(
                        text = "Compressed & Saved",
                        icon = Icons.Rounded.Compress,
                        tint = Success
                    )
                    entry.actionType == "TRASH_PURGE" -> SafetyBadgeChip(
                        text = "Permanently Purged",
                        icon = Icons.Rounded.DeleteForever,
                        tint = Danger
                    )
                    else -> SafetyBadgeChip(
                        text = "Direct Cache Purge",
                        icon = Icons.Rounded.Bolt,
                        tint = Warning
                    )
                }

                if (canRollback) {
                    FilledTonalButton(
                        onClick = onRollback,
                        enabled = !isRollingBack,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("history_rollback_${entry.id}")
                    ) {
                        if (isRollingBack) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.w22_restoring_b9832), maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.w22_undo_run_cc911), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun toolVisuals(source: String): Triple<String, ImageVector, Color> = when (source) {
    "SMART_CLEAN" -> Triple("Smart Clean", Icons.Rounded.AutoAwesome, Success)
    "DOWNLOADS_ORGANIZER" -> Triple("Downloads Organizer", Icons.Rounded.DownloadDone, Gold400)
    "PHOTO_AUDIT" -> Triple("Photo Audit", Icons.Rounded.PhotoFilter, CatImage)
    "BURST_CLEAN" -> Triple("Burst Shot Picker", Icons.Rounded.BurstMode, CatImage)
    "DUPLICATES" -> Triple("Duplicates", Icons.Rounded.ContentCopy, CatAudio)
    "JUNK_CLEANER" -> Triple("Junk Cleaner", Icons.Rounded.CleaningServices, Gold400)
    "RECYCLE_BIN", "AUTO_PURGE" -> Triple("Recycle Bin Purge", Icons.Rounded.DeleteForever, Danger)
    "MEDIA_COMPRESSOR" -> Triple("Media Compressor", Icons.Rounded.Compress, Success)
    "SOCIAL_CLEANER" -> Triple("Social Cleaner", Icons.Rounded.ChatBubbleOutline, CatVideo)
    "QUICK_FOLDERS" -> Triple("Quick Folders", Icons.Rounded.FolderOpen, CatArchive)
    "LARGE_FILES" -> Triple("Large Files", Icons.Rounded.Storage, CatDocument)
    "AUTO_CLEAN" -> Triple("Weekly Auto-Clean", Icons.Rounded.EventRepeat, Success)
    "SMART_RULE", "SMART_RULE_VAULT" -> Triple("Smart Rule", Icons.AutoMirrored.Rounded.Rule, CatAudio)
    "SECURE_SHRED" -> Triple("Secure Shredder", Icons.Rounded.DeleteForever, Danger)
    "ZIP_ARCHIVE" -> Triple("Folder ZIP Archiver", Icons.Rounded.FolderZip, CatArchive)
    else -> Triple(source.replace('_', ' '), Icons.Rounded.CleaningServices, CatDocument)
}
