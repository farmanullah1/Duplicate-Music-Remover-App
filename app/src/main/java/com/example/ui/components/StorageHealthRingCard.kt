package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.domain.model.MediaCategory
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

data class StorageHealthSummary(
    val score: Int,
    val grade: String,
    val gradeColor: Color,
    val usedPercent: Int,
    val freeBytes: Long,
    val totalBytes: Long,
    val reclaimableBytes: Long
)

fun computeStorageHealth(stats: HomeStats?): StorageHealthSummary {
    val total = (stats?.totalBytes ?: 1L).coerceAtLeast(1L)
    val free = (stats?.freeBytes ?: 0L).coerceAtLeast(0L)
    val used = (total - free).coerceAtLeast(0L)
    val usedPercent = ((used.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
    val reclaimable = (stats?.reclaimableBytes ?: 0L).coerceAtLeast(0L)

    val freePenalty = when {
        usedPercent >= 95 -> 50
        usedPercent >= 88 -> 34
        usedPercent >= 78 -> 20
        usedPercent >= 65 -> 10
        else -> 0
    }
    val dupRatio = (reclaimable.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val dupPenalty = (dupRatio * 120f).toInt().coerceIn(0, 35)
    val score = (100 - freePenalty - dupPenalty).coerceIn(10, 100)

    val (grade, color) = when {
        score >= 85 -> "Optimal" to Success
        score >= 68 -> "Healthy" to CatImage
        score >= 48 -> "Needs Clean" to Warning
        else -> "Low Space" to Danger
    }
    return StorageHealthSummary(
        score = score,
        grade = grade,
        gradeColor = color,
        usedPercent = usedPercent,
        freeBytes = free,
        totalBytes = total,
        reclaimableBytes = reclaimable
    )
}

@Composable
fun StorageHealthRingCard(
    stats: HomeStats?,
    onExploreStorage: () -> Unit,
    onReviewDuplicates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val health = computeStorageHealth(stats)
    val total = health.totalBytes
    val free = health.freeBytes
    val used = (total - free).coerceAtLeast(0L)
    val usedFraction = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    val animHealth by animateFloatAsState(
        targetValue = health.score / 100f,
        animationSpec = tween(900, easing = Motion.Emphasized),
        label = "health_ring"
    )

    val segments = mutableListOf<Pair<Float, Color>>()
    stats?.categoryTotals?.forEach { (cat, catTotal) ->
        val frac = (catTotal.bytes.toFloat() / total.toFloat()).coerceAtLeast(0f)
        val color = when (cat) {
            MediaCategory.AUDIO -> CatAudio
            MediaCategory.IMAGE -> CatImage
            MediaCategory.VIDEO -> CatVideo
            MediaCategory.DOCUMENT -> CatDocument
            MediaCategory.ARCHIVE -> CatArchive
            MediaCategory.APK -> CatApk
            else -> CatOther
        }
        if (frac > 0.005f) segments.add(frac to color)
    }
    val scannedSum = stats?.categoryTotals?.values?.sumOf { it.bytes } ?: 0L
    val systemBytes = (used - scannedSum).coerceAtLeast(0L)
    val systemFrac = (systemBytes.toFloat() / total.toFloat()).coerceAtLeast(0f)
    if (systemFrac > 0.01f) {
        segments.add(systemFrac to MaterialTheme.colorScheme.outline)
    }

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    SafaiCard(modifier = modifier) {
        // Top Header with Health Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Storage Health",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = health.gradeColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, health.gradeColor.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(health.gradeColor)
                    )
                    Text(
                        text = "${health.grade} · ${health.score}/100",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = health.gradeColor
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        // Main Dual-Gauge Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Box(
                modifier = Modifier.size(134.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val outerStroke = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round)
                    val innerStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)

                    // Outer category / usage track
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = outerStroke
                    )

                    var currentStart = -90f
                    if (segments.isNotEmpty()) {
                        for ((segFrac, segColor) in segments) {
                            val sweep = 360f * segFrac
                            if (sweep > 0f) {
                                drawArc(
                                    color = segColor,
                                    startAngle = currentStart,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = outerStroke
                                )
                                currentStart += sweep
                            }
                        }
                    } else {
                        drawArc(
                            color = health.gradeColor,
                            startAngle = -90f,
                            sweepAngle = 360f * usedFraction,
                            useCenter = false,
                            style = outerStroke
                        )
                    }

                    // Inner health arc
                    val inset = 15.dp.toPx()
                    val innerWidth = size.width - inset * 2f
                    val innerHeight = size.height - inset * 2f
                    if (innerWidth > 0f && innerHeight > 0f) {
                        drawArc(
                            color = health.gradeColor.copy(alpha = 0.85f),
                            startAngle = -90f,
                            sweepAngle = 360f * animHealth,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                            size = androidx.compose.ui.geometry.Size(innerWidth, innerHeight),
                            style = innerStroke
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${health.usedPercent}%",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = "${Formatters.formatBytes(free)} free",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "of ${Formatters.formatBytes(total)} capacity",
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (health.reclaimableBytes > 0L) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${Formatters.formatBytes(health.reclaimableBytes)} reclaimable",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Button(
                        onClick = onExploreStorage,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Analyze", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if ((stats?.openGroups ?: 0) > 0) {
                        OutlinedButton(
                            onClick = onReviewDuplicates,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "${stats?.openGroups} Sets",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
