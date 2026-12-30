package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.storage.StorageIndex
import com.example.data.storage.StorageNode
import com.example.data.storage.StorageSort
import com.example.data.storage.listing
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
import com.example.ui.theme.Spacing
import kotlin.math.max
import kotlin.math.min

enum class TreemapCategoryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Docs"),
    APPS("Apps & ZIP")
}

private val PHOTO_EXTS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "dng")
private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "3gp", "webm")
private val AUDIO_EXTS = setOf("mp3", "m4a", "flac", "wav", "aac", "ogg", "opus")
private val DOC_EXTS = setOf("pdf", "doc", "docx", "txt", "xlsx", "pptx", "csv", "md")
private val APP_ARCHIVE_EXTS = setOf("apk", "xapk", "apks", "zip", "rar", "7z", "tar", "gz")

fun fileMatchesTreemapFilter(fileName: String, filter: TreemapCategoryFilter): Boolean {
    if (filter == TreemapCategoryFilter.ALL) return true
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (filter) {
        TreemapCategoryFilter.ALL -> true
        TreemapCategoryFilter.PHOTOS -> ext in PHOTO_EXTS
        TreemapCategoryFilter.VIDEOS -> ext in VIDEO_EXTS
        TreemapCategoryFilter.AUDIO -> ext in AUDIO_EXTS
        TreemapCategoryFilter.DOCS -> ext in DOC_EXTS
        TreemapCategoryFilter.APPS -> ext in APP_ARCHIVE_EXTS
    }
}

private fun folderContainsFilter(
    index: StorageIndex,
    dirPath: String,
    filter: TreemapCategoryFilter,
    visited: MutableSet<String> = HashSet()
): Boolean {
    if (filter == TreemapCategoryFilter.ALL) return true
    if (!visited.add(dirPath)) return false
    if (index.filesIn[dirPath].orEmpty().any { fileMatchesTreemapFilter(it.path.substringAfterLast('/'), filter) }) {
        return true
    }
    return index.childDirs[dirPath].orEmpty().any { child ->
        folderContainsFilter(index, child, filter, visited)
    }
}

/**
 * Computes color token for a file extension or directory using MaterialTheme semantic tokens.
 */
fun getStorageNodeColor(
    node: StorageNode,
    socialColor: Color = CatArchive,
    neutralColor: Color = CatOther
): Color {
    if (node.isDir) {
        val name = node.name.lowercase()
        return when {
            name.contains("dcim") || name.contains("camera") || name.contains("picture") -> CatImage
            name.contains("movie") || name.contains("video") -> CatVideo
            name.contains("music") || name.contains("audio") || name.contains("podcast") -> CatAudio
            name.contains("download") || name.contains("document") -> CatDocument
            name.contains("whatsapp") || name.contains("telegram") -> socialColor
            else -> neutralColor
        }
    }

    val ext = node.name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in PHOTO_EXTS -> CatImage
        in VIDEO_EXTS -> CatVideo
        in AUDIO_EXTS -> CatAudio
        in DOC_EXTS -> CatDocument
        "zip", "rar", "7z", "tar", "gz" -> CatArchive
        "apk", "xapk", "apks" -> CatApk
        else -> neutralColor
    }
}

data class TreemapLayoutItem(
    val node: StorageNode,
    val bounds: Rect,
    val color: Color
)

/**
 * Squarified Treemap layout algorithm.
 * Recursively divides available rectangle into balanced tiles proportional to byte size.
 */
object TreemapSquarifier {

    fun layout(
        nodes: List<StorageNode>,
        bounds: Rect,
        socialColor: Color = CatArchive,
        neutralColor: Color = CatOther
    ): List<TreemapLayoutItem> {
        val validNodes = nodes.filter { it.bytes > 0 }.sortedByDescending { it.bytes }
        if (validNodes.isEmpty() || bounds.width <= 0f || bounds.height <= 0f) return emptyList()

        val totalBytes = validNodes.sumOf { it.bytes }.toFloat()
        val result = mutableListOf<TreemapLayoutItem>()

        squarify(
            children = validNodes,
            currentRow = mutableListOf(),
            bounds = bounds,
            totalBytes = totalBytes,
            socialColor = socialColor,
            neutralColor = neutralColor,
            out = result
        )

        return result
    }

    private fun squarify(
        children: List<StorageNode>,
        currentRow: MutableList<StorageNode>,
        bounds: Rect,
        totalBytes: Float,
        socialColor: Color,
        neutralColor: Color,
        out: MutableList<TreemapLayoutItem>
    ) {
        if (bounds.width <= 1f || bounds.height <= 1f) return
        if (children.isEmpty()) {
            if (currentRow.isNotEmpty()) {
                layoutRow(currentRow, bounds, totalBytes, socialColor, neutralColor, out)
            }
            return
        }

        val shortestSide = min(bounds.width, bounds.height)
        val next = children.first()
        val rest = children.drop(1)

        val rowWithNext = currentRow + next
        val worstWithNext = worstAspectRatio(rowWithNext, shortestSide, totalBytes, bounds)
        val worstCurrent = if (currentRow.isEmpty()) Float.MAX_VALUE else worstAspectRatio(currentRow, shortestSide, totalBytes, bounds)

        if (worstWithNext <= worstCurrent) {
            currentRow.add(next)
            squarify(rest, currentRow, bounds, totalBytes, socialColor, neutralColor, out)
        } else {
            val remainingBounds = layoutRow(currentRow, bounds, totalBytes, socialColor, neutralColor, out)
            val newRow = mutableListOf(next)
            squarify(rest, newRow, remainingBounds, totalBytes, socialColor, neutralColor, out)
        }
    }

    private fun worstAspectRatio(
        row: List<StorageNode>,
        length: Float,
        totalBytes: Float,
        bounds: Rect
    ): Float {
        if (row.isEmpty() || length <= 0f || totalBytes <= 0f) return Float.MAX_VALUE
        val totalArea = bounds.width * bounds.height
        val rowBytes = row.sumOf { it.bytes }.toFloat()
        val rowArea = (rowBytes / totalBytes) * totalArea
        val rowWidth = rowArea / length
        if (rowWidth <= 0f) return Float.MAX_VALUE

        var worst = 0f
        for (item in row) {
            val itemArea = (item.bytes.toFloat() / totalBytes) * totalArea
            val itemLength = itemArea / rowWidth
            if (itemLength <= 0f) continue
            val ratio = max(rowWidth / itemLength, itemLength / rowWidth)
            if (ratio > worst) worst = ratio
        }
        return worst
    }

    private fun layoutRow(
        row: List<StorageNode>,
        bounds: Rect,
        totalBytes: Float,
        socialColor: Color,
        neutralColor: Color,
        out: MutableList<TreemapLayoutItem>
    ): Rect {
        if (row.isEmpty()) return bounds
        val totalArea = bounds.width * bounds.height
        val rowBytes = row.sumOf { it.bytes }.toFloat()
        val rowArea = (rowBytes / totalBytes) * totalArea

        val isHorizontal = bounds.width >= bounds.height
        val remainingBounds: Rect

        if (isHorizontal) {
            val rowWidth = (rowArea / bounds.height).coerceAtMost(bounds.width)
            var currentY = bounds.top
            for (node in row) {
                val nodeArea = (node.bytes.toFloat() / totalBytes) * totalArea
                val nodeHeight = if (rowWidth > 0f) (nodeArea / rowWidth).coerceAtMost(bounds.bottom - currentY) else 0f
                val rect = Rect(bounds.left, currentY, bounds.left + rowWidth, currentY + nodeHeight)
                out.add(TreemapLayoutItem(node, rect, getStorageNodeColor(node, socialColor, neutralColor)))
                currentY += nodeHeight
            }
            remainingBounds = Rect(bounds.left + rowWidth, bounds.top, bounds.right, bounds.bottom)
        } else {
            val rowHeight = (rowArea / bounds.width).coerceAtMost(bounds.height)
            var currentX = bounds.left
            for (node in row) {
                val nodeArea = (node.bytes.toFloat() / totalBytes) * totalArea
                val nodeWidth = if (rowHeight > 0f) (nodeArea / rowHeight).coerceAtMost(bounds.right - currentX) else 0f
                val rect = Rect(currentX, bounds.top, currentX + nodeWidth, bounds.top + rowHeight)
                out.add(TreemapLayoutItem(node, rect, getStorageNodeColor(node, socialColor, neutralColor)))
                currentX += nodeWidth
            }
            remainingBounds = Rect(bounds.left, bounds.top + rowHeight, bounds.right, bounds.bottom)
        }

        return remainingBounds
    }
}

/**
 * Interactive Squarified Treemap Storage Heatmap Component.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TreemapStorageHeatmap(
    index: StorageIndex?,
    onOpenFile: (StorageNode) -> Unit,
    onDeleteFile: (StorageNode) -> Unit,
    modifier: Modifier = Modifier,
    onArchiveFolder: ((StorageNode) -> Unit)? = null,
    onNodeSelected: ((StorageNode?) -> Unit)? = null,
    useInlineInspector: Boolean = false,
    externalDrillPath: String? = null,
    onExternalDrillConsumed: (() -> Unit)? = null
) {
    val rootPath = index?.roots?.firstOrNull() ?: ""
    val pathStack = remember(rootPath) { mutableStateListOf<String>() }
    var selectedFilter by remember { mutableStateOf(TreemapCategoryFilter.ALL) }

    androidx.compose.runtime.LaunchedEffect(externalDrillPath) {
        if (!externalDrillPath.isNullOrBlank()) {
            pathStack.add(externalDrillPath)
            onExternalDrillConsumed?.invoke()
        }
    }

    val currentPath = pathStack.lastOrNull() ?: rootPath
    var inspectingNode by remember { mutableStateOf<StorageNode?>(null) }

    val socialColor = MaterialTheme.colorScheme.secondary
    val neutralColor = MaterialTheme.colorScheme.outline
    val borderStrokeColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)

    val currentNodes = remember(index, currentPath, selectedFilter) {
        if (index != null && currentPath.isNotEmpty()) {
            val all = index.listing(currentPath, StorageSort.SIZE)
            if (selectedFilter == TreemapCategoryFilter.ALL) {
                all
            } else {
                all.filter { node ->
                    if (node.isDir) {
                        folderContainsFilter(index, node.path, selectedFilter)
                    } else {
                        fileMatchesTreemapFilter(node.name, selectedFilter)
                    }
                }
            }
        } else {
            emptyList()
        }
    }

    SafaiCard(modifier = modifier.fillMaxWidth().testTag("treemap_storage_heatmap")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (pathStack.isNotEmpty()) {
                    IconButton(
                        onClick = { pathStack.removeAt(pathStack.lastIndex) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("treemap_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_back_cd),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Category Filter Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                items(TreemapCategoryFilter.entries.size) { idx ->
                    val filter = TreemapCategoryFilter.entries[idx]
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("treemap_filter_${filter.name.lowercase()}")
                    )
                }
            }

            // Breadcrumb path chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = if (pathStack.isEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                            .clickable { pathStack.clear() }
                            .testTag("treemap_root_chip")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_root_chip),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pathStack.isEmpty()) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                itemsIndexed(pathStack) { indexStep, stepPath ->
                    Text("/", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val label = stepPath.substringAfterLast('/').ifEmpty { stepPath }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = if (indexStep == pathStack.lastIndex) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                            .clickable {
                                while (pathStack.size > indexStep + 1) {
                                    pathStack.removeAt(pathStack.lastIndex)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (indexStep == pathStack.lastIndex) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Legend Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_photos), CatImage)
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_videos), CatVideo)
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_audio), CatAudio)
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_docs), CatDocument)
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_apps), CatApk)
                LegendBadge(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_legend_other), neutralColor)
            }

            if (index == null || currentNodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (index == null) {
                            androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_scan_hint)
                        } else {
                            androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_filter_empty, selectedFilter.label.lowercase())
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.toPx() }
                    val heightPx = with(density) { maxHeight.toPx() }

                    val layoutItems = remember(currentNodes, widthPx, heightPx, socialColor, neutralColor) {
                        TreemapSquarifier.layout(
                            nodes = currentNodes,
                            bounds = Rect(0f, 0f, widthPx, heightPx),
                            socialColor = socialColor,
                            neutralColor = neutralColor
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(layoutItems, useInlineInspector) {
                                detectTapGestures(
                                    onTap = { tapOffset ->
                                        val hit = layoutItems.firstOrNull { it.bounds.contains(tapOffset) }
                                        if (hit != null) {
                                            onNodeSelected?.invoke(hit.node)
                                            if (hit.node.isDir) {
                                                pathStack.add(hit.node.path)
                                            } else if (!useInlineInspector) {
                                                inspectingNode = hit.node
                                            }
                                        }
                                    },
                                    onLongPress = { pressOffset ->
                                        val hit = layoutItems.firstOrNull { it.bounds.contains(pressOffset) }
                                        if (hit != null) {
                                            onNodeSelected?.invoke(hit.node)
                                            if (hit.node.isDir) {
                                                if (!useInlineInspector) inspectingNode = hit.node
                                            } else {
                                                onOpenFile(hit.node)
                                            }
                                        }
                                    }
                                )
                            }
                    ) {
                        for (item in layoutItems) {
                            val r = item.bounds
                            if (r.width > 2f && r.height > 2f) {
                                val inset = 1.5f
                                val tileW = (r.width - inset * 2f).coerceAtLeast(1f)
                                val tileH = (r.height - inset * 2f).coerceAtLeast(1f)
                                val radiusPx = 6.dp.toPx().coerceAtMost(minOf(tileW, tileH) / 4f)
                                val cornerRadius = CornerRadius(radiusPx, radiusPx)
                                val topLeft = Offset(r.left + inset, r.top + inset)
                                val tileSize = Size(tileW, tileH)

                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            item.color.copy(alpha = 0.94f),
                                            item.color.copy(alpha = 0.72f)
                                        ),
                                        startY = topLeft.y,
                                        endY = topLeft.y + tileSize.height
                                    ),
                                    topLeft = topLeft,
                                    size = tileSize,
                                    cornerRadius = cornerRadius
                                )
                                if (tileH > 12f && tileW > 12f) {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.24f),
                                                Color.Transparent
                                            ),
                                            startY = topLeft.y,
                                            endY = topLeft.y + (tileSize.height * 0.34f).coerceAtLeast(1f)
                                        ),
                                        topLeft = topLeft,
                                        size = tileSize,
                                        cornerRadius = cornerRadius
                                    )
                                }
                                drawRoundRect(
                                    color = borderStrokeColor,
                                    topLeft = topLeft,
                                    size = tileSize,
                                    cornerRadius = cornerRadius,
                                    style = Stroke(width = 1f)
                                )
                            }
                        }
                    }

                    // Render labels for tiles with sufficient size
                    for (item in layoutItems) {
                        val r = item.bounds
                        val wDp = with(density) { r.width.toDp() }
                        val hDp = with(density) { r.height.toDp() }

                        if (wDp > 45.dp && hDp > 28.dp) {
                            Box(
                                modifier = Modifier
                                    .padding(
                                        start = with(density) { r.left.toDp() + 2.dp },
                                        top = with(density) { r.top.toDp() + 2.dp }
                                    )
                                    .size(wDp - 4.dp, hDp - 4.dp)
                                    .semantics {
                                        contentDescription = "${item.node.name}, ${Formatters.formatBytes(item.node.bytes)}"
                                    }
                                    .pointerInput(item.node, useInlineInspector) {
                                        detectTapGestures(
                                            onTap = {
                                                onNodeSelected?.invoke(item.node)
                                                if (item.node.isDir) {
                                                    pathStack.add(item.node.path)
                                                } else if (!useInlineInspector) {
                                                    inspectingNode = item.node
                                                }
                                            },
                                            onLongPress = {
                                                onNodeSelected?.invoke(item.node)
                                                if (item.node.isDir) {
                                                    if (!useInlineInspector) inspectingNode = item.node
                                                } else {
                                                    onOpenFile(item.node)
                                                }
                                            }
                                        )
                                    }
                                    .padding(2.dp)
                                    .testTag("treemap_tile_${item.node.name}")
                            ) {
                                val tileTextColor = if (item.color.luminance() > 0.55f) com.example.ui.theme.LightText else Color.White
                                Column {
                                    Text(
                                        text = item.node.name,
                                        color = tileTextColor,
                                        fontSize = if (wDp > 80.dp) 11.sp else 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatters.formatBytes(item.node.bytes),
                                        style = MonoMetricStyle.copy(fontSize = 9.sp),
                                        color = tileTextColor.copy(alpha = 0.88f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                val largestNode = remember(currentNodes) { currentNodes.maxByOrNull { it.bytes } }
                if (largestNode != null) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("treemap_quick_clean_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (largestNode.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(
                                        com.example.R.string.storage_treemap_largest_label,
                                        largestNode.name
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatBytes(largestNode.bytes),
                                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            TextButton(
                                onClick = { inspectingNode = largestNode },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("treemap_quick_inspect_btn")
                            ) {
                                Text(
                                    androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_quick_inspect),
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = { onDeleteFile(largestNode) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("treemap_quick_clean_btn")
                            ) {
                                Text(
                                    androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_quick_clean),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Text(
                    text = androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_tap_hint),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Node Inspector Dialog (compact / non-split layouts)
    if (!useInlineInspector) {
        inspectingNode?.let { target ->
            GlassDialog(
                onDismissRequest = { inspectingNode = null },
                icon = if (target.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                title = target.name,
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_inspector_size, Formatters.formatBytes(target.bytes)),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (target.isDir) {
                                androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_inspector_type_dir, target.fileCount)
                            } else {
                                androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_inspector_type_file)
                            }
                        )
                        Text(
                            androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_inspector_path, target.path),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (onArchiveFolder != null) {
                            Spacer(Modifier.height(4.dp))
                            TextButton(
                                onClick = {
                                    val node = target
                                    inspectingNode = null
                                    onArchiveFolder(node)
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("treemap_archive_btn")
                            ) {
                                Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_archive_btn))
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val node = target
                            inspectingNode = null
                            onDeleteFile(node)
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Danger,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("treemap_recycle_btn")
                    ) {
                        Text(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_recycle_btn), maxLines = 1)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        if (!target.isDir) {
                            TextButton(
                                onClick = {
                                    val node = target
                                    inspectingNode = null
                                    onOpenFile(node)
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.example.R.string.storage_treemap_preview_btn), maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { inspectingNode = null },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(androidx.compose.ui.res.stringResource(com.example.R.string.action_close), maxLines = 1)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LegendBadge(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
