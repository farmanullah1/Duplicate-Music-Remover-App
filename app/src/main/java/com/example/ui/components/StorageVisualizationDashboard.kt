package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.db.CategoryTotal
import com.example.domain.model.MediaCategory
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class StorageCategorySlice(
    val category: MediaCategory?,
    val label: String,
    val bytes: Long,
    val count: Int,
    val fractionOfTotal: Float,
    val fractionOfUsed: Float,
    val color: Color,
    val icon: ImageVector
)

/**
 * Builds standard storage visualization slices for Music, Photos, Videos, Documents, System/Other, and Free space.
 */
fun buildStorageSlices(
    totalBytes: Long,
    freeBytes: Long,
    categoryTotals: Map<MediaCategory, CategoryTotal>
): List<StorageCategorySlice> {
    val effectiveTotal = totalBytes.coerceAtLeast(1L)
    val usedBytes = (effectiveTotal - freeBytes).coerceAtLeast(0L)
    val effectiveUsed = usedBytes.coerceAtLeast(1L)

    val slices = mutableListOf<StorageCategorySlice>()

    // 1. Music (Audio)
    val audioTotal = categoryTotals[MediaCategory.AUDIO]
    val audioBytes = audioTotal?.bytes ?: 0L
    slices.add(
        StorageCategorySlice(
            category = MediaCategory.AUDIO,
            label = "Music",
            bytes = audioBytes,
            count = audioTotal?.count ?: 0,
            fractionOfTotal = (audioBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
            fractionOfUsed = (audioBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
            color = CatAudio,
            icon = Icons.Rounded.MusicNote
        )
    )

    // 2. Photos (Images)
    val imageTotal = categoryTotals[MediaCategory.IMAGE]
    val imageBytes = imageTotal?.bytes ?: 0L
    slices.add(
        StorageCategorySlice(
            category = MediaCategory.IMAGE,
            label = "Photos",
            bytes = imageBytes,
            count = imageTotal?.count ?: 0,
            fractionOfTotal = (imageBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
            fractionOfUsed = (imageBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
            color = CatImage,
            icon = Icons.Rounded.Image
        )
    )

    // 3. Videos
    val videoTotal = categoryTotals[MediaCategory.VIDEO]
    val videoBytes = videoTotal?.bytes ?: 0L
    slices.add(
        StorageCategorySlice(
            category = MediaCategory.VIDEO,
            label = "Videos",
            bytes = videoBytes,
            count = videoTotal?.count ?: 0,
            fractionOfTotal = (videoBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
            fractionOfUsed = (videoBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
            color = CatVideo,
            icon = Icons.Rounded.Videocam
        )
    )

    // 4. Documents
    val docTotal = categoryTotals[MediaCategory.DOCUMENT]
    val docBytes = docTotal?.bytes ?: 0L
    slices.add(
        StorageCategorySlice(
            category = MediaCategory.DOCUMENT,
            label = "Documents",
            bytes = docBytes,
            count = docTotal?.count ?: 0,
            fractionOfTotal = (docBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
            fractionOfUsed = (docBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
            color = CatDocument,
            icon = Icons.Rounded.Description
        )
    )

    // 5. APKs & Installers
    val apkTotal = categoryTotals[MediaCategory.APK]
    val apkBytes = apkTotal?.bytes ?: 0L
    if (apkBytes > 0L) {
        slices.add(
            StorageCategorySlice(
                category = MediaCategory.APK,
                label = "APKs",
                bytes = apkBytes,
                count = apkTotal?.count ?: 0,
                fractionOfTotal = (apkBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
                fractionOfUsed = (apkBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
                color = CatApk,
                icon = Icons.Rounded.Android
            )
        )
    }

    // 6. System & Other App Data
    val scannedSum = categoryTotals.values.sumOf { it.bytes }
    val systemBytes = (usedBytes - scannedSum).coerceAtLeast(0L)
    slices.add(
        StorageCategorySlice(
            category = null,
            label = "Apps & System",
            bytes = systemBytes,
            count = 0,
            fractionOfTotal = (systemBytes.toFloat() / effectiveTotal).coerceIn(0f, 1f),
            fractionOfUsed = (systemBytes.toFloat() / effectiveUsed).coerceIn(0f, 1f),
            color = Color(0xFF64748B),
            icon = Icons.Rounded.Storage
        )
    )

    return slices
}

/**
 * Storage Visualization Dashboard.
 * Recharts-inspired Interactive Donut Chart, Stacked Distribution Bar, and Category Metrics Grid.
 */
@Composable
fun StorageVisualizationDashboard(
    totalBytes: Long,
    freeBytes: Long,
    categoryTotals: Map<MediaCategory, CategoryTotal>,
    onInspectCategory: ((MediaCategory) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedFraction = (usedBytes.toFloat() / totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    val slices = remember(totalBytes, freeBytes, categoryTotals) {
        buildStorageSlices(totalBytes, freeBytes, categoryTotals)
    }

    var selectedSliceIndex by remember { mutableStateOf<Int?>(null) }
    val selectedSlice = selectedSliceIndex?.let { slices.getOrNull(it) }

    SafaiCard(
        modifier = modifier.fillMaxWidth(),
        tonal = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Storage Breakdown",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${Formatters.formatBytes(usedBytes)} used of ${Formatters.formatBytes(totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "${(usedFraction * 100).toInt()}% Used",
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Interactive Recharts-Style Donut Chart
            RechartsDonutChart(
                slices = slices,
                usedFraction = usedFraction,
                totalBytes = totalBytes,
                freeBytes = freeBytes,
                selectedSliceIndex = selectedSliceIndex,
                onSelectSlice = { index ->
                    selectedSliceIndex = if (selectedSliceIndex == index) null else index
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )

            // Recharts-Style Stacked Horizontal Storage Bar
            RechartsStackedStorageBar(
                slices = slices,
                freeFraction = (freeBytes.toFloat() / totalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f),
                selectedSliceIndex = selectedSliceIndex,
                onSelectSlice = { index ->
                    selectedSliceIndex = if (selectedSliceIndex == index) null else index
                }
            )

            // Active Slice Drilldown / Tooltip Card
            AnimatedVisibility(
                visible = selectedSlice != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut()
            ) {
                if (selectedSlice != null) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, selectedSlice.color.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(selectedSlice.color.copy(alpha = 0.2f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = selectedSlice.icon,
                                        contentDescription = null,
                                        tint = selectedSlice.color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = selectedSlice.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Text(
                                            text = String.format(java.util.Locale.US, "%.1f%% of disk", selectedSlice.fractionOfTotal * 100),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = selectedSlice.color,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = "${Formatters.formatBytes(selectedSlice.bytes)} · ${if (selectedSlice.count > 0) "${selectedSlice.count} files" else "System Partition"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (selectedSlice.category != null && onInspectCategory != null) {
                                val btnContentColor = if (selectedSlice.color.luminance() > 0.55f) Color(0xFF0F172A) else Color.White
                                Button(
                                    onClick = { onInspectCategory(selectedSlice.category) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = selectedSlice.color,
                                        contentColor = btnContentColor
                                    ),
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Duplicates", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Categories Legend & Metrics Grid
            StorageMetricsGrid(
                slices = slices,
                freeBytes = freeBytes,
                totalBytes = totalBytes,
                selectedSliceIndex = selectedSliceIndex,
                onSelectSlice = { index ->
                    selectedSliceIndex = if (selectedSliceIndex == index) null else index
                }
            )
        }
    }
}

/**
 * Interactive Recharts-Style Donut Chart with touch angle mapping, animated sweep, and center callout.
 */
@Composable
private fun RechartsDonutChart(
    slices: List<StorageCategorySlice>,
    usedFraction: Float,
    totalBytes: Long,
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

    // Active slice display data for the center of the donut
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
                        val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                        val outerRadius = size.width / 2f
                        val innerRadius = outerRadius - 32.dp.toPx()

                        // Check if tap fell inside donut ring
                        if (distance in (innerRadius * 0.7f)..(outerRadius * 1.2f)) {
                            // Calculate angle in degrees (0 to 360), starting from top (-90 degrees)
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

            // Background / Free space track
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
                        sweepAngle = (animatedSweep - 2f).coerceAtLeast(0.5f), // small gap between slices
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = actualStroke, cap = StrokeCap.Round)
                    )
                }
                startAngle += fullSweep
            }
        }

        // Center Callout (Recharts-style Tooltip / Donut Center)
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
                    text = String.format(java.util.Locale.US, "%.1f%%", activeSlice.fractionOfTotal * 100),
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
                    text = "USED",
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
 * Recharts-Style Stacked Horizontal Storage Bar with interactive slices.
 */
@Composable
private fun RechartsStackedStorageBar(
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
                .clip(RoundedCornerShape(7.dp))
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
private fun StorageMetricsGrid(
    slices: List<StorageCategorySlice>,
    freeBytes: Long,
    totalBytes: Long,
    selectedSliceIndex: Int?,
    onSelectSlice: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Render slices in pairs (2 per row)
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
                // If odd number in row, pad with empty space
                if (rowSlices.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Free Space row
        Surface(
            shape = RoundedCornerShape(10.dp),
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
                        text = "Free Storage Available",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${Formatters.formatBytes(freeBytes)} (${String.format(java.util.Locale.US, "%.1f%%", (freeBytes.toFloat() / totalBytes.coerceAtLeast(1L)) * 100)})",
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
                        text = String.format(java.util.Locale.US, "%.1f%%", slice.fractionOfTotal * 100),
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
