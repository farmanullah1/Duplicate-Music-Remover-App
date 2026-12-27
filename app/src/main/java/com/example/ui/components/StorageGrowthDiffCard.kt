package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.theme.*
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageGrowthDiffCard(
    diff: StorageGrowthDiff?,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (diff == null) {
        SafaiCard(
            modifier = modifier.fillMaxWidth(),
            tonal = true
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(Icons.AutoMirrored.Rounded.CompareArrows, MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = stringResource(R.string.storage_diff_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.storage_diff_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    val netGrowing = diff.netBytesDelta >= 0L
    val netColor = if (netGrowing) Warning else Success
    val signPrefix = if (netGrowing) "+" else "-"
    val netFormatted = "$signPrefix${Formatters.formatBytes(abs(diff.netBytesDelta))}"
    val fastestGrowing = diff.topGrowingFolders.filter { it.deltaBytes > 0L }.maxByOrNull { it.deltaBytes }

    SafaiCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        tonal = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(netColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (netGrowing) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                        contentDescription = null,
                        tint = netColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.storage_diff_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.storage_diff_compared, Formatters.formatDate(diff.previousScanTimeMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = netColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, netColor.copy(alpha = 0.4f))
            ) {
                Text(
                    text = netFormatted,
                    style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = netColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp)
                )
            }
        }

        if (fastestGrowing != null) {
            Spacer(Modifier.height(Spacing.xs))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Warning.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Warning.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = Warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.storage_diff_fastest_folder,
                            fastestGrowing.displayName,
                            "+${Formatters.formatBytes(fastestGrowing.deltaBytes)}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (diff.categoryDeltas.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.storage_diff_category_deltas),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                diff.categoryDeltas.take(if (compact) 3 else 6).forEach { cat ->
                    val growing = cat.deltaBytes > 0L
                    val chipColor = if (growing) Warning else Success
                    val prefix = if (growing) "+" else "-"
                    val catLabel = cat.category.lowercase().replaceFirstChar { it.uppercase() }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = chipColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, chipColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "$catLabel $prefix${Formatters.formatBytes(abs(cat.deltaBytes))}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (diff.topGrowingFolders.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            val folders = if (compact) diff.topGrowingFolders.take(3) else diff.topGrowingFolders.take(5)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                folders.forEach { folder ->
                    val growing = folder.deltaBytes > 0L
                    val color = if (growing) Warning else Success
                    val prefix = if (growing) "+" else "-"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = Spacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (folder.fileCountDelta != 0) {
                                val fSign = if (folder.fileCountDelta > 0) "+" else ""
                                Text(
                                    text = stringResource(R.string.storage_diff_file_delta, fSign, folder.fileCountDelta),
                                    style = MonoMetricStyle.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = "$prefix${Formatters.formatBytes(abs(folder.deltaBytes))}",
                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = color,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
