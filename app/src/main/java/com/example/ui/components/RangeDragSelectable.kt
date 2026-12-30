package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import kotlin.math.max
import kotlin.math.min

/**
 * Sticky folder header for grouped LazyColumn file lists with item count, total byte size,
 * and one-tap folder batch selection toggle (>= 48.dp touch target).
 */
@Composable
fun StickyFolderHeader(
    folderTitle: String,
    itemCount: Int,
    totalBytes: Long,
    selectedCount: Int,
    onToggleSelectFolder: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val allSelected = itemCount > 0 && selectedCount >= itemCount
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.97f),
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .testTag("sticky_folder_header_$folderTitle")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xs, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = folderTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$itemCount · ${Formatters.formatBytes(totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                if (onToggleSelectFolder != null) {
                    TextButton(
                        onClick = onToggleSelectFolder,
                        contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sticky_folder_toggle_$folderTitle")
                    ) {
                        Icon(
                            imageVector = if (allSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (allSelected) "Clear ($selectedCount)" else "Select Folder",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}

/**
 * Compact utility bar displayed during multi-selection to select an inclusive range
 * between chosen anchor items, select all visible items, or clear selection.
 */
@Composable
fun RangeSelectionBar(
    selectedCount: Int,
    onSelectRange: (() -> Unit)?,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("range_selection_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SelectAll,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$selectedCount selected · Drag-hold for range",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onSelectRange != null) {
                    TextButton(
                        onClick = onSelectRange,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("range_select_fill_btn")
                    ) {
                        Text(stringResource(R.string.w22_fill_range_88d4e), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(
                    onClick = onSelectAll,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("range_select_all_btn")
                ) {
                    Text(stringResource(R.string.w22_all_b1c94), style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("range_select_clear_btn")
                ) {
                    Text(stringResource(R.string.w22_clear_dc30b), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/**
 * Computes an inclusive slice of paths between [fromPath] and [toPath] inside [orderedPaths],
 * supporting both forward and backward range orders.
 */
fun selectPathRange(
    orderedPaths: List<String>,
    fromPath: String,
    toPath: String
): Set<String> {
    if (orderedPaths.isEmpty()) return emptySet()
    val startIdx = orderedPaths.indexOf(fromPath)
    val endIdx = orderedPaths.indexOf(toPath)
    if (startIdx < 0 || endIdx < 0) return emptySet()
    val lo = min(startIdx, endIdx)
    val hi = max(startIdx, endIdx)
    return orderedPaths.subList(lo, hi + 1).toSet()
}

/**
 * Long-press and sweep vertically across a LazyColumn to select or deselect contiguous rows.
 */
fun Modifier.rangeDragSelectable(
    listState: LazyListState,
    enabled: Boolean = true,
    keyAtListIndex: (Int) -> String?,
    isSelected: (String) -> Boolean,
    onSetSelected: (String, Boolean) -> Unit,
    onTick: () -> Unit = {}
): Modifier = composed {
    if (!enabled) return@composed this
    val currentKeyLookup by rememberUpdatedState(keyAtListIndex)
    val currentIsSelected by rememberUpdatedState(isSelected)
    val currentOnSet by rememberUpdatedState(onSetSelected)
    val currentTick by rememberUpdatedState(onTick)

    pointerInput(listState, enabled) {
        var targetSelectState = true
        var lastToggledKey: String? = null
        val visitedInGesture = HashSet<String>()

        fun hitKeyAt(yPos: Float): String? {
            val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                yPos >= info.offset.toFloat() && yPos <= (info.offset + info.size).toFloat()
            } ?: return null
            return currentKeyLookup(hit.index)
        }

        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                visitedInGesture.clear()
                lastToggledKey = null
                val startKey = hitKeyAt(offset.y) ?: return@detectDragGesturesAfterLongPress
                targetSelectState = !currentIsSelected(startKey)
                visitedInGesture.add(startKey)
                lastToggledKey = startKey
                currentOnSet(startKey, targetSelectState)
                currentTick()
            },
            onDrag = { change, _ ->
                val hitKey = hitKeyAt(change.position.y) ?: return@detectDragGesturesAfterLongPress
                if (hitKey != lastToggledKey && visitedInGesture.add(hitKey)) {
                    lastToggledKey = hitKey
                    currentOnSet(hitKey, targetSelectState)
                    currentTick()
                }
            },
            onDragEnd = {
                visitedInGesture.clear()
                lastToggledKey = null
            },
            onDragCancel = {
                visitedInGesture.clear()
                lastToggledKey = null
            }
        )
    }
}
