package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.example.data.db.ScanSessionEntity
import com.example.data.storage.CategoryTrendPoint
import com.example.data.storage.ForecastConfidence
import com.example.data.storage.StorageForecastEngine
import com.example.data.storage.StorageForecastResult
import com.example.data.storage.StorageHealthStatus
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalIsPowerSaveMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import kotlin.math.abs

/** Backwards-compatible wrapper delegating to [StorageForecastEngine]. */
typealias StorageForecast = StorageForecastResult

object StorageForecastCalculator {
    fun calculate(
        totalBytes: Long,
        freeBytes: Long,
        sessions: List<ScanSessionEntity>,
        storageDiff: StorageGrowthDiff? = null,
        categoryTotals: Map<MediaCategory, Long> = emptyMap()
    ): StorageForecastResult = StorageForecastEngine.calculate(
        totalBytes = totalBytes,
        freeBytes = freeBytes,
        sessions = sessions,
        storageDiff = storageDiff,
        categoryTotals = categoryTotals
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageForecastCard(
    totalBytes: Long,
    freeBytes: Long,
    sessions: List<ScanSessionEntity>,
    modifier: Modifier = Modifier,
    storageDiff: StorageGrowthDiff? = null,
    categoryTotals: Map<MediaCategory, Long> = emptyMap()
) {
    val forecast = remember(totalBytes, freeBytes, sessions, storageDiff, categoryTotals) {
        StorageForecastEngine.calculate(
            totalBytes = totalBytes,
            freeBytes = freeBytes,
            sessions = sessions,
            storageDiff = storageDiff,
            categoryTotals = categoryTotals
        )
    }

    val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedPct = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes) * 100f else 0f

    val badgeColor = when (forecast.healthStatus) {
        StorageHealthStatus.CRITICAL -> Danger
        StorageHealthStatus.WARNING -> Warning
        StorageHealthStatus.GOOD -> MaterialTheme.colorScheme.primary
        StorageHealthStatus.EXCELLENT -> Success
    }

    val badgeText = stringResource(
        when (forecast.healthStatus) {
            StorageHealthStatus.CRITICAL -> R.string.forecast_status_critical
            StorageHealthStatus.WARNING -> R.string.forecast_status_warning
            StorageHealthStatus.GOOD -> R.string.forecast_status_good
            StorageHealthStatus.EXCELLENT -> R.string.forecast_status_excellent
        }
    )

    val confidenceText = stringResource(
        when (forecast.confidence) {
            ForecastConfidence.MEASURED_HIGH -> R.string.forecast_confidence_high
            ForecastConfidence.MEASURED_SHORT_SPAN -> R.string.forecast_confidence_medium
            ForecastConfidence.ESTIMATE_SINGLE_SCAN -> R.string.forecast_confidence_estimate
        }
    )

    val daysLabel = forecast.daysUntilFull?.let {
        stringResource(R.string.forecast_days_value, it)
    } ?: stringResource(R.string.forecast_stable_value)

    val fullDateText = forecast.projectedFullDateMs?.let {
        stringResource(R.string.forecast_full_date_label, Formatters.formatDate(it))
    }

    val chartCd = stringResource(
        R.string.forecast_chart_cd,
        usedPct.toInt(),
        Formatters.formatBytes(forecast.projected30DayUsageBytes)
    )

    SafaiCard(modifier = modifier.fillMaxWidth().testTag("storage_forecast_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timeline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.forecast_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Text(
                            text = confidenceText,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Projected Full Date Callout Banner
            if (fullDateText != null) {
                Surface(
                    color = badgeColor.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = fullDateText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Stat Cards Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ForecastMetricTile(
                    icon = if (forecast.daysUntilFull != null && forecast.daysUntilFull < 30) {
                        Icons.Rounded.Warning
                    } else Icons.Rounded.DateRange,
                    iconTint = badgeColor,
                    label = stringResource(R.string.forecast_metric_days),
                    value = daysLabel,
                    modifier = Modifier.weight(1f)
                )
                ForecastMetricTile(
                    icon = if (forecast.isNetGrowing) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                    iconTint = if (forecast.isNetGrowing) Danger else Success,
                    label = stringResource(R.string.forecast_metric_velocity),
                    value = if (forecast.isNetGrowing) {
                        "+${Formatters.formatBytes(forecast.dailyRateBytes)}/d"
                    } else {
                        "-${Formatters.formatBytes(abs(forecast.dailyRateBytes))}/d"
                    },
                    modifier = Modifier.weight(1f)
                )
                ForecastMetricTile(
                    icon = Icons.Rounded.Speed,
                    iconTint = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.forecast_metric_available),
                    value = Formatters.formatBytes(freeBytes),
                    modifier = Modifier.weight(1f)
                )
            }

            // Predictive Trend Chart
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                    )
                    .padding(12.dp)
                    .semantics(mergeDescendants = true) { contentDescription = chartCd }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.forecast_current_pct, Formatters.formatBytes(usedBytes), usedPct.toInt()),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.forecast_30d_est, Formatters.formatBytes(forecast.projected30DayUsageBytes)),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.height(8.dp))

                val primaryColor = MaterialTheme.colorScheme.primary
                val outlineColor = MaterialTheme.colorScheme.outlineVariant
                val skipAnim = LocalReduceMotion.current || LocalIsPowerSaveMode.current
                var chartEntered by remember { mutableStateOf(skipAnim) }
                LaunchedEffect(skipAnim) { chartEntered = true }
                val animReveal by animateFloatAsState(
                    targetValue = if (chartEntered) 1f else 0f,
                    animationSpec = if (skipAnim) tween(0) else tween(800, easing = Motion.Emphasized),
                    label = "forecast_chart_reveal"
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    drawLine(
                        color = outlineColor.copy(alpha = 0.3f),
                        start = Offset(0f, h),
                        end = Offset(w, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = outlineColor.copy(alpha = 0.15f),
                        start = Offset(0f, h * 0.5f),
                        end = Offset(w, h * 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )

                    val midX = w * 0.45f
                    val currentFrac = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes).coerceIn(0.08f, 0.96f) else 0.5f
                    val pastFrac = (currentFrac - if (forecast.isNetGrowing) 0.05f else -0.04f).coerceIn(0.04f, 0.96f)
                    val futureFrac = if (totalBytes > 0) {
                        (forecast.projected30DayUsageBytes.toFloat() / totalBytes).coerceIn(0.06f, 1f)
                    } else 0.75f

                    val yPast = h * (1f - pastFrac)
                    val yMid = h * (1f - currentFrac)
                    val yFuture = h * (1f - futureFrac)

                    clipRect(right = (w * animReveal).coerceAtLeast(0f)) {
                        val fillPath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, yPast)
                            cubicTo(midX * 0.5f, (yPast + yMid) / 2f, midX * 0.8f, yMid, midX, yMid)
                            lineTo(midX, h)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryColor.copy(alpha = 0.3f), Color.Transparent),
                                startY = minOf(yPast, yMid),
                                endY = h
                            )
                        )

                        val forecastFillPath = Path().apply {
                            moveTo(midX, h)
                            lineTo(midX, yMid)
                            lineTo(w, yFuture)
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = forecastFillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(badgeColor.copy(alpha = 0.16f), Color.Transparent),
                                startY = minOf(yMid, yFuture),
                                endY = h
                            )
                        )

                        val historyPath = Path().apply {
                            moveTo(0f, yPast)
                            cubicTo(midX * 0.5f, (yPast + yMid) / 2f, midX * 0.8f, yMid, midX, yMid)
                        }
                        drawPath(
                            path = historyPath,
                            color = primaryColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )

                        val forecastPath = Path().apply {
                            moveTo(midX, yMid)
                            lineTo(w, yFuture)
                        }
                        drawPath(
                            path = forecastPath,
                            color = badgeColor,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                cap = StrokeCap.Round
                            )
                        )

                        drawCircle(primaryColor.copy(alpha = 0.25f), 7.dp.toPx(), Offset(midX, yMid))
                        drawCircle(Color.White, 4.dp.toPx(), Offset(midX, yMid))
                        drawCircle(primaryColor, 2.5.dp.toPx(), Offset(midX, yMid))

                        drawCircle(badgeColor.copy(alpha = 0.28f), 6.5.dp.toPx(), Offset(w, yFuture))
                        drawCircle(badgeColor, 3.5.dp.toPx(), Offset(w, yFuture))
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.forecast_axis_past), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.forecast_axis_today), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.forecast_axis_future), fontSize = 9.sp, color = badgeColor, fontWeight = FontWeight.SemiBold)
                }
            }

            // Category Trend Breakdown
            if (forecast.categoryTrends.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.forecast_category_trends_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    forecast.categoryTrends.forEach { trend ->
                        CategoryTrendBarRow(trend = trend)
                    }
                }
            }

            // Contextual Tip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(
                        when (forecast.healthStatus) {
                            StorageHealthStatus.CRITICAL -> R.string.forecast_tip_critical
                            StorageHealthStatus.WARNING -> R.string.forecast_tip_warning
                            else -> R.string.forecast_tip_healthy
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ForecastMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MonoMetricStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryTrendBarRow(trend: CategoryTrendPoint) {
    val barColor = when (trend.category.uppercase()) {
        "IMAGE" -> CatImage
        "VIDEO" -> CatVideo
        "AUDIO" -> CatAudio
        "DOCUMENT" -> CatDocument
        "ARCHIVE" -> CatArchive
        "APK" -> CatApk
        else -> CatOther
    }
    val label = trend.category.lowercase().replaceFirstChar { it.uppercase() }
    val deltaLabel = when {
        trend.deltaBytes > 0L -> "+${Formatters.formatBytes(trend.deltaBytes)}"
        trend.deltaBytes < 0L -> "-${Formatters.formatBytes(abs(trend.deltaBytes))}"
        else -> Formatters.formatBytes(trend.currentBytes)
    }
    val deltaColor = when {
        trend.deltaBytes > 0L -> Danger
        trend.deltaBytes < 0L -> Success
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = deltaLabel,
                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = deltaColor,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(trend.shareOfMax)
                    .height(6.dp)
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                    .background(barColor)
            )
        }
    }
}
