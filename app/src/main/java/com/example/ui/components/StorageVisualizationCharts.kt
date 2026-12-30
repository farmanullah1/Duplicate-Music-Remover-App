package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Interactive Donut Chart with touch angle mapping, animated sweep, and center callout.
 */
@Composable
internal fun RechartsDonutChart(
    slices: List<StorageCategorySlice>,
    usedFraction: Float,
    freeBytes: Long,
    selectedSliceIndex: Int?,
    onSelectSlice: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduce = LocalReduceMotion.current
    var animationPlayed by remember { mutableStateOf(reduce) }
    val animatedProgress by animateFloatAsState(
        targetValue = if (animationPlayed) 1f else 0f,
        animationSpec = if (reduce) tween(0) else tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "donut_animation"
    )
    val animatedUsedPct by animateFloatAsState(
        targetValue = if (animationPlayed) usedFraction * 100f else 0f,
        animationSpec = if (reduce) tween(0) else tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "donut_used_pct"
    )

    LaunchedEffect(Unit) {
        animationPlayed = true
    }

    val activeSlice = selectedSliceIndex?.let { slices.getOrNull(it) }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(190.dp)
                .pointerInput(slices) {
                    detectTapGestures { offset ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = offset.x - center.x
                        val dy = offset.y - center.y
                        val distance = sqrt(dx * dx + dy * dy)
                        val outerRadius = size.width / 2f
                        val innerRadius = outerRadius - 32.dp.toPx()

                        if (distance in (innerRadius * 0.7f)..(outerRadius * 1.2f)) {
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            angle = (angle + 90f + 360f) % 360f

                            var currentAngle = 0f
                            slices.forEachIndexed { index, slice ->
                                val sweep = slice.fractionOfTotal * 360f
                                if (angle >= currentAngle && angle <= currentAngle + sweep) {
                                    onSelectSlice(index)
                                    return@detectTapGestures
                                }
                                currentAngle += sweep
                            }
                        }
                    }
                }
        ) {
            val strokeWidthPx = 28.dp.toPx()
            val canvasSize = size.minDimension
            val radius = (canvasSize - strokeWidthPx) / 2f
            if (radius <= 0f) return@Canvas
            val arcSize = Size(radius * 2, radius * 2)
            val topLeft = Offset((size.width - radius * 2) / 2f, (size.height - radius * 2) / 2f)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )

            var startAngle = -90f
            slices.forEachIndexed { index, slice ->
                val fullSweep = slice.fractionOfTotal * 360f
                val animatedSweep = fullSweep * animatedProgress
                val isSelected = selectedSliceIndex == index

                if (animatedSweep > 0.5f) {
                    val actualStroke = if (isSelected) strokeWidthPx + 6.dp.toPx() else strokeWidthPx
                    val actualColor = if (isSelected) slice.color else slice.color.copy(alpha = 0.9f)

                    drawArc(
                        color = actualColor,
                        startAngle = startAngle,
                        sweepAngle = (animatedSweep - 2f).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = actualStroke, cap = StrokeCap.Round)
                    )
                }
                startAngle += fullSweep
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .size(110.dp)
                .clip(CircleShape)
                .clickable { onSelectSlice(-1) }
        ) {
            if (activeSlice != null) {
                Icon(
                    imageVector = activeSlice.icon,
                    contentDescription = null,
                    tint = activeSlice.color,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = activeSlice.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = activeSlice.color,
                    maxLines = 1
                )
                Text(
                    text = Formatters.formatBytes(activeSlice.bytes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format(Locale.US, "%.1f%%", activeSlice.fractionOfTotal * 100),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "${animatedUsedPct.toInt()}%",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.w22_used_d725e),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "${Formatters.formatBytes(freeBytes)} free",
                    style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Stacked Horizontal Storage Bar with interactive slices.
 */
@Composable
internal fun RechartsStackedStorageBar(
    slices: List<StorageCategorySlice>,
    freeFraction: Float,
    selectedSliceIndex: Int?,
    onSelectSlice: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            slices.forEachIndexed { index, slice ->
                val weight = slice.fractionOfTotal.coerceAtLeast(0f)
                if (weight > 0.005f) {
                    val isSelected = selectedSliceIndex == index
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(14.dp)
                            .background(if (isSelected) slice.color else slice.color.copy(alpha = 0.85f))
                            .clickable { onSelectSlice(index) }
                    )
                }
            }
            if (freeFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(freeFraction)
                        .height(14.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            }
        }
    }
}

/**
 * 2-Column Responsive Grid showing file type breakdowns (Music, Photos, Videos, Documents, etc.)
 */
@Composable
internal fun StorageMetricsGrid(
    slices: List<StorageCategorySlice>,
    freeBytes: Long,
    totalBytes: Long,
    selectedSliceIndex: Int?,
    onSelectSlice: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val chunked = slices.chunked(2)
        chunked.forEach { rowSlices ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowSlices.forEach { slice ->
                    val index = slices.indexOf(slice)
                    val isSelected = selectedSliceIndex == index
                    StorageMetricCard(
                        slice = slice,
                        isSelected = isSelected,
                        onClick = { onSelectSlice(index) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowSlices.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                    Text(
                        text = stringResource(R.string.w22_free_storage_available_ba574),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${Formatters.formatBytes(freeBytes)} (${String.format(Locale.US, "%.1f%%", (freeBytes.toFloat() / totalBytes.coerceAtLeast(1L)) * 100)})",
                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StorageMetricCard(
    slice: StorageCategorySlice,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (isSelected) slice.color.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (isSelected) slice.color else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(slice.color.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = slice.icon,
                    contentDescription = null,
                    tint = slice.color,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%%", slice.fractionOfTotal * 100),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = slice.color,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                Text(
                    text = Formatters.formatBytes(slice.bytes),
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
