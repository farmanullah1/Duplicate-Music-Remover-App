package com.example.ui.audit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.Formatters
import com.example.ui.components.EmptyState
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import kotlin.math.max
import kotlin.math.min

/**
 * Returns the inclusive set of item paths between [anchorIndex] and [currentIndex]
 * inside [orderedPaths], safely handling empty lists, reversed drags, and out-of-bounds indices.
 */
internal fun computeGridDragRangePaths(
    orderedPaths: List<String>,
    anchorIndex: Int,
    currentIndex: Int
): Set<String> {
    if (orderedPaths.isEmpty()) return emptySet()
    if (anchorIndex !in orderedPaths.indices || currentIndex !in orderedPaths.indices) return emptySet()
    val lo = min(anchorIndex, currentIndex)
    val hi = max(anchorIndex, currentIndex)
    return orderedPaths.subList(lo, hi + 1).toSet()
}

@Composable
internal fun PhotoAuditBatchGrid(
    candidates: List<AuditCandidate>,
    selectedPaths: Set<String>,
    onToggleSelect: (String) -> Unit,
    onSelectPaths: (Set<String>) -> Unit = {},
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onStageSelected: () -> Unit,
    onInspectCandidate: (AuditCandidate) -> Unit,
    onDragSelectTick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val orderedPaths = remember(candidates) { candidates.map { it.file.path } }
    val currentPaths by rememberUpdatedState(orderedPaths)
    val currentOnSelectPaths by rememberUpdatedState(onSelectPaths)
    val currentOnTick by rememberUpdatedState(onDragSelectTick)

    val selectedCandidates = remember(candidates, selectedPaths) {
        candidates.filter { it.file.path in selectedPaths }
    }
    val selectedBytes = remember(selectedCandidates) {
        selectedCandidates.sumOf { it.file.sizeBytes }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (candidates.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.photo_audit_grid_empty_title),
                message = stringResource(R.string.photo_audit_grid_empty_body),
                illustrationRes = R.drawable.img_photo_audit,
                modifier = Modifier.fillMaxSize()
            )
            return@Column
        }

        Surface(
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audit_grid_toolbar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TextButton(
                            onClick = onSelectAll,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("audit_grid_select_all_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.photo_audit_grid_select_all, candidates.size),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedCandidates.isNotEmpty()) {
                            TextButton(
                                onClick = onClearSelection,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("audit_grid_clear_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.photo_audit_grid_clear),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (selectedCandidates.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.photo_audit_grid_selected_summary,
                                selectedCandidates.size,
                                Formatters.formatBytes(selectedBytes)
                            ),
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = Spacing.xs)
                        )
                    }
                }
                if (selectedCandidates.isNotEmpty() && candidates.size > 1) {
                    Text(
                        text = stringResource(R.string.photo_audit_grid_drag_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = Spacing.md)
                            .padding(bottom = 6.dp)
                            .testTag("audit_grid_drag_hint")
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            state = gridState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(gridState) {
                    var anchorIndex: Int? = null
                    var lastHitIndex: Int? = null

                    fun hitIndexAt(x: Float, y: Float): Int? =
                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                            val left = info.offset.x.toFloat()
                            val right = left + info.size.width.toFloat()
                            val top = info.offset.y.toFloat()
                            val bottom = top + info.size.height.toFloat()
                            x in left..right && y in top..bottom
                        }?.index

                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val startIdx = hitIndexAt(offset.x, offset.y)
                                ?: return@detectDragGesturesAfterLongPress
                            anchorIndex = startIdx
                            lastHitIndex = startIdx
                            val range = computeGridDragRangePaths(currentPaths, startIdx, startIdx)
                            if (range.isNotEmpty()) {
                                currentOnSelectPaths(range)
                                currentOnTick()
                            }
                        },
                        onDrag = { change, _ ->
                            val startIdx = anchorIndex ?: return@detectDragGesturesAfterLongPress
                            val hitIdx = hitIndexAt(change.position.x, change.position.y)
                                ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            if (hitIdx != lastHitIndex) {
                                lastHitIndex = hitIdx
                                val range = computeGridDragRangePaths(currentPaths, startIdx, hitIdx)
                                if (range.isNotEmpty()) {
                                    currentOnSelectPaths(range)
                                    currentOnTick()
                                }
                            }
                        },
                        onDragEnd = {
                            anchorIndex = null
                            lastHitIndex = null
                        },
                        onDragCancel = {
                            anchorIndex = null
                            lastHitIndex = null
                        }
                    )
                }
                .testTag("audit_batch_grid"),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            contentPadding = PaddingValues(bottom = Spacing.xs)
        ) {
            items(
                items = candidates,
                key = { it.file.path }
            ) { candidate ->
                val isSelected = candidate.file.path in selectedPaths
                PhotoAuditGridCell(
                    candidate = candidate,
                    isSelected = isSelected,
                    onToggleSelect = { onToggleSelect(candidate.file.path) },
                    onInspect = { onInspectCandidate(candidate) }
                )
            }
        }

        if (selectedCandidates.isNotEmpty()) {
            Button(
                onClick = onStageSelected,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(bottom = Spacing.xs)
                    .testTag("audit_grid_stage_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = Spacing.xs)
                        .size(18.dp)
                )
                Text(
                    text = stringResource(R.string.photo_audit_grid_stage_btn, selectedCandidates.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PhotoAuditGridCell(
    candidate: AuditCandidate,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onInspect: () -> Unit
) {
    val selectedStateText = stringResource(
        if (isSelected) R.string.photo_audit_grid_selected_state
        else R.string.photo_audit_grid_unselected_state
    )
    val cellContentDescription = stringResource(
        R.string.photo_audit_grid_photo_cd,
        candidate.file.name,
        candidate.issueTag,
        Formatters.formatBytes(candidate.file.sizeBytes)
    )
    val inspectCd = stringResource(R.string.photo_audit_grid_inspect_cd, candidate.file.name)
    val isRisk = candidate.corruptReason != null ||
        candidate.isReceiptOrDoc ||
        candidate.quality?.isBlurry == true ||
        candidate.quality?.isDark == true ||
        candidate.isOldScreenshot

    val scoreColor = when {
        candidate.corruptReason != null -> Danger
        (candidate.quality?.score ?: 100) < 48 -> Danger
        (candidate.quality?.score ?: 100) >= 75 -> Success
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .semantics {
                contentDescription = cellContentDescription
                stateDescription = selectedStateText
            }
            .clickable(role = Role.Checkbox, onClick = onToggleSelect)
            .testTag("audit_grid_item")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = candidate.file.uri ?: candidate.file.path,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                )
            }

            // Top row: selection state indicator + inspect action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onInspect,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("audit_grid_inspect_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = inspectCd,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Bottom gradient with quality score & issue pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        candidate.quality?.let { q ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = scoreColor.copy(alpha = 0.88f)
                            ) {
                                Text(
                                    text = stringResource(R.string.photo_audit_grid_score_badge, q.score),
                                    style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = Formatters.formatBytes(candidate.file.sizeBytes),
                            style = MonoMetricStyle.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isRisk) candidate.issueTag else candidate.file.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
