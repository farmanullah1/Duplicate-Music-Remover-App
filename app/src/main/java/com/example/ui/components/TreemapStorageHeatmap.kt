package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.theme.MonoMetricStyle
import kotlin.math.max
import kotlin.math.min

/**
 * Computes color token for a file extension or directory.
 */
fun getStorageNodeColor(node: StorageNode): Color {
    if (node.isDir) {
        val name = node.name.lowercase()
        return when {
            name.contains("dcim") || name.contains("camera") || name.contains("picture") -> CatImage
            name.contains("movie") || name.contains("video") -> CatVideo
            name.contains("music") || name.contains("audio") || name.contains("podcast") -> CatAudio
            name.contains("download") || name.contains("document") -> CatDocument
            name.contains("whatsapp") || name.contains("telegram") -> Color(0xFF14B8A6)
            else -> Color(0xFF64748B)
        }
    }

    val ext = node.name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "webp", "heic", "gif" -> CatImage
        "mp4", "mkv", "mov", "avi", "3gp", "webm" -> CatVideo
        "mp3", "m4a", "flac", "wav", "aac", "ogg", "opus" -> CatAudio
        "pdf", "doc", "docx", "txt", "xlsx", "pptx" -> CatDocument
        "zip", "rar", "7z", "tar", "gz" -> CatArchive
        "apk", "xapk", "apks" -> CatApk
        else -> CatOther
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
        bounds: Rect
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
            out = result
        )

        return result
    }

    private fun squarify(
        children: List<StorageNode>,
        currentRow: MutableList<StorageNode>,
        bounds: Rect,
        totalBytes: Float,
        out: MutableList<TreemapLayoutItem>
    ) {
        if (bounds.width <= 1f || bounds.height <= 1f) return
        if (children.isEmpty()) {
            if (currentRow.isNotEmpty()) {
                layoutRow(currentRow, bounds, totalBytes, out)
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
            squarify(rest, currentRow, bounds, totalBytes, out)
        } else {
            val remainingBounds = layoutRow(currentRow, bounds, totalBytes, out)
            val newRow = mutableListOf(next)
            squarify(rest, newRow, remainingBounds, totalBytes, out)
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
        out: MutableList<TreemapLayoutItem>
    ): Rect {
        if (row.isEmpty()) return bounds
        val totalArea = bounds.width * bounds.height
        val rowBytes = row.sumOf { it.bytes }.toFloat()
        val rowArea = (rowBytes / totalBytes) * totalArea

        val isHorizontal = bounds.width >= bounds.height
        var remainingBounds: Rect

        if (isHorizontal) {
            val rowWidth = (rowArea / bounds.height).coerceAtMost(bounds.width)
            var currentY = bounds.top
            for (node in row) {
                val nodeArea = (node.bytes.toFloat() / totalBytes) * totalArea
                val nodeHeight = if (rowWidth > 0f) (nodeArea / rowWidth).coerceAtMost(bounds.bottom - currentY) else 0f
                val rect = Rect(bounds.left, currentY, bounds.left + rowWidth, currentY + nodeHeight)
                out.add(TreemapLayoutItem(node, rect, getStorageNodeColor(node)))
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
                out.add(TreemapLayoutItem(node, rect, getStorageNodeColor(node)))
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
    modifier: Modifier = Modifier
) {
    val rootPath = index?.roots?.firstOrNull() ?: ""
    val pathStack = remember { mutableStateListOf<String>() }

    val currentPath = pathStack.lastOrNull() ?: rootPath
    var inspectingNode by remember { mutableStateOf<StorageNode?>(null) }

    val currentNodes = remember(index, currentPath) {
        if (index != null && currentPath.isNotEmpty()) {
            index.listing(currentPath, StorageSort.SIZE)
        } else emptyList()
    }

    SafaiCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header with Breadcrumbs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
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
                        text = "Interactive Treemap Heatmap",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (pathStack.isNotEmpty()) {
                    IconButton(
                        onClick = { pathStack.removeAt(pathStack.lastIndex) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                    }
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
                        shape = RoundedCornerShape(6.dp),
                        color = if (pathStack.isEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.clickable { pathStack.clear() }
                    ) {
                        Text(
                            text = "Root",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (pathStack.isEmpty()) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                itemsIndexed(pathStack) { indexStep, stepPath ->
                    Text("/", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val label = stepPath.substringAfterLast('/').ifEmpty { stepPath }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (indexStep == pathStack.lastIndex) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.clickable {
                            while (pathStack.size > indexStep + 1) {
                                pathStack.removeAt(pathStack.lastIndex)
                            }
                        }
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (indexStep == pathStack.lastIndex) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Legend Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LegendBadge("Photos", CatImage)
                LegendBadge("Videos", CatVideo)
                LegendBadge("Audio", CatAudio)
                LegendBadge("Docs", CatDocument)
                LegendBadge("Apps/Archives", CatApk)
                LegendBadge("Other/System", Color(0xFF64748B))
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
                        text = "Scan storage to generate treemap heatmap visualization.",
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

                    val layoutItems = remember(currentNodes, widthPx, heightPx) {
                        TreemapSquarifier.layout(currentNodes, Rect(0f, 0f, widthPx, heightPx))
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(layoutItems) {
                                detectTapGestures { tapOffset ->
                                    val hit = layoutItems.firstOrNull { it.bounds.contains(tapOffset) }
                                    if (hit != null) {
                                        if (hit.node.isDir) {
                                            pathStack.add(hit.node.path)
                                        } else {
                                            inspectingNode = hit.node
                                        }
                                    }
                                }
                            }
                    ) {
                        for (item in layoutItems) {
                            val r = item.bounds
                            if (r.width > 2f && r.height > 2f) {
                                // Draw Tile Fill
                                drawRect(
                                    color = item.color.copy(alpha = 0.85f),
                                    topLeft = Offset(r.left + 1f, r.top + 1f),
                                    size = Size(r.width - 2f, r.height - 2f)
                                )
                                // Draw Border
                                drawRect(
                                    color = Color.Black.copy(alpha = 0.35f),
                                    topLeft = Offset(r.left, r.top),
                                    size = Size(r.width, r.height),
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
                                    .clickable {
                                        if (item.node.isDir) {
                                            pathStack.add(item.node.path)
                                        } else {
                                            inspectingNode = item.node
                                        }
                                    }
                                    .padding(2.dp)
                            ) {
                                Column {
                                    Text(
                                        text = item.node.name,
                                        color = Color.White,
                                        fontSize = if (wDp > 80.dp) 11.sp else 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatters.formatBytes(item.node.bytes),
                                        style = MonoMetricStyle.copy(fontSize = 9.sp),
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Tip: Tap any block to zoom into that folder. Smallest sub-blocks can be inspected directly.",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Node Inspector Dialog
    if (inspectingNode != null) {
        val target = inspectingNode!!
        AlertDialog(
            onDismissRequest = { inspectingNode = null },
            icon = {
                Icon(
                    imageVector = if (target.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = getStorageNodeColor(target)
                )
            },
            title = {
                Text(target.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Size: ${Formatters.formatBytes(target.bytes)}", fontWeight = FontWeight.Bold)
                    Text("Type: ${if (target.isDir) "Directory (${target.fileCount} files)" else "File"}")
                    Text("Path: ${target.path}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val node = target
                        inspectingNode = null
                        onDeleteFile(node)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Danger)
                ) {
                    Text("Recycle")
                }
            },
            dismissButton = {
                Row {
                    if (!target.isDir) {
                        TextButton(onClick = {
                            val node = target
                            inspectingNode = null
                            onOpenFile(node)
                        }) {
                            Text("Open")
                        }
                    }
                    TextButton(onClick = { inspectingNode = null }) {
                        Text("Close")
                    }
                }
            }
        )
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
