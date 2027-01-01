package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.db.CategoryTotal
import com.example.domain.model.MediaCategory
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatSystem
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LightText
import com.example.ui.theme.MonoMetricStyle
import java.util.Locale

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
            color = CatSystem,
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
                            text = androidx.compose.ui.res.stringResource(com.example.R.string.storage_viz_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = androidx.compose.ui.res.stringResource(
                                com.example.R.string.storage_viz_used_of,
                                Formatters.formatBytes(usedBytes),
                                Formatters.formatBytes(totalBytes)
                            ),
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
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.storage_viz_percent_used, (usedFraction * 100).toInt()),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            val chartStyle = com.example.ui.theme.LocalStorageChartStyle.current
            when (chartStyle) {
                com.example.data.settings.StorageChartStyle.DONUT -> {
                    RechartsDonutChart(
                        slices = slices,
                        usedFraction = usedFraction,
                        freeBytes = freeBytes,
                        selectedSliceIndex = selectedSliceIndex,
                        onSelectSlice = { index ->
                            selectedSliceIndex = if (selectedSliceIndex == index) null else index
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                    RechartsStackedStorageBar(
                        slices = slices,
                        freeFraction = (freeBytes.toFloat() / totalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f),
                        selectedSliceIndex = selectedSliceIndex,
                        onSelectSlice = { index ->
                            selectedSliceIndex = if (selectedSliceIndex == index) null else index
                        }
                    )
                }
                com.example.data.settings.StorageChartStyle.STACKED_BAR -> {
                    RechartsStackedStorageBar(
                        slices = slices,
                        freeFraction = (freeBytes.toFloat() / totalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f),
                        selectedSliceIndex = selectedSliceIndex,
                        onSelectSlice = { index ->
                            selectedSliceIndex = if (selectedSliceIndex == index) null else index
                        }
                    )
                }
                com.example.data.settings.StorageChartStyle.HORIZONTAL_BARS -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val maxSlice = (slices.maxOfOrNull { it.bytes } ?: 1L).coerceAtLeast(1L).toFloat()
                        slices.forEachIndexed { idx, slice ->
                            val frac = (slice.bytes.toFloat() / maxSlice).coerceIn(0.02f, 1f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedSliceIndex = if (selectedSliceIndex == idx) null else idx },
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selectedSliceIndex == idx) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = Formatters.formatBytes(slice.bytes),
                                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                                        color = slice.color
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(999.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .fillMaxHeight()
                                            .background(slice.color, RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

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
                                            text = androidx.compose.ui.res.stringResource(
                                                com.example.R.string.storage_viz_percent_disk,
                                                selectedSlice.fractionOfTotal * 100
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = selectedSlice.color,
                                            maxLines = 1
                                        )
                                    }
                                    val countText = if (selectedSlice.count > 0) {
                                        androidx.compose.ui.res.stringResource(com.example.R.string.storage_viz_files_count, selectedSlice.count)
                                    } else {
                                        androidx.compose.ui.res.stringResource(com.example.R.string.storage_viz_system_partition)
                                    }
                                    Text(
                                        text = "${Formatters.formatBytes(selectedSlice.bytes)} · $countText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (selectedSlice.category != null && onInspectCategory != null) {
                                val btnContentColor = if (selectedSlice.color.luminance() > 0.55f) LightText else Color.White
                                Button(
                                    onClick = { onInspectCategory(selectedSlice.category) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = selectedSlice.color,
                                        contentColor = btnContentColor
                                    ),
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        androidx.compose.ui.res.stringResource(com.example.R.string.storage_viz_duplicates_btn),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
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
