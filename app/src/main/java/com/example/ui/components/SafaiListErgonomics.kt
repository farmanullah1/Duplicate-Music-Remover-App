package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import java.io.File
import kotlin.math.roundToInt

/**
 * Sticky section header for LazyColumn lists with TalkBack heading semantics,
 * count pill, and optional quick action.
 */
@Composable
fun SafaiStickyHeader(
    title: String,
    count: Int? = null,
    subtitle: String? = null,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (count != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = count.toString(),
                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!trailingActionLabel.isNullOrBlank() && onTrailingAction != null) {
                    TextButton(
                        onClick = onTrailingAction,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = trailingActionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * Compact 1-tap "Ignore Folder" pill that adds a file's parent folder to Safai's
 * protected allowlist while providing accessible TalkBack labels.
 */
@Composable
fun OneTapIgnoreFolderButton(
    folderPath: String,
    onIgnoreFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val folderName = remember(folderPath) {
        File(folderPath).name.ifBlank { folderPath }
    }
    if (compact) {
        IconButton(
            onClick = { onIgnoreFolder(folderPath) },
            modifier = modifier
                .size(48.dp)
                .semantics {
                    contentDescription = "Ignore folder $folderName from future cleanup"
                }
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                .clickable { onIgnoreFolder(folderPath) }
                .semantics {
                    contentDescription = "Ignore folder $folderName"
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Ignore $folderName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Enables drag-to-multiselect after a long press on any LazyColumn row, toggling keys
 * cleanly as the user's pointer sweeps vertically over visible rows.
 */
fun Modifier.dragMultiselect(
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

/**
 * Right-edge fast-scroll position pill that tracks large paged/grouped LazyColumns.
 */
@Composable
fun FastScrollThumb(
    listState: LazyListState,
    totalItemsCount: Int,
    modifier: Modifier = Modifier
) {
    val showThumb by remember(listState, totalItemsCount) {
        derivedStateOf {
            totalItemsCount > 18 && (listState.isScrollInProgress || listState.firstVisibleItemIndex > 2)
        }
    }

    AnimatedVisibility(
        visible = showThumb,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .width(12.dp)
                .padding(vertical = Spacing.md, horizontal = 2.dp)
        ) {
            val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
            val maxScrollIndex = (totalItemsCount - visibleCount).coerceAtLeast(1)
            val fraction = (listState.firstVisibleItemIndex.toFloat() / maxScrollIndex.toFloat()).coerceIn(0f, 1f)
            val trackPx = constraints.maxHeight - 120
            val offsetY = (trackPx.coerceAtLeast(0) * fraction).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset(0, offsetY) }
                    .width(6.dp)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
            )
        }
    }
}

/**
 * Tablet and external-keyboard shortcuts:
 * - Ctrl+F: focus search
 * - Ctrl+A: select all visible items
 * - Ctrl+Z: undo last selection or cleanup
 * - Up / Down: move focus to previous/next item
 * - Enter: open or inspect focused item
 * - Delete / Backspace: delete/stage current selection
 * - Escape: clear selection or close search
 * - ?: open keyboard shortcuts cheat sheet
 */
fun Modifier.safaiKeyboardShortcuts(
    onFind: (() -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onMoveFocus: ((Int) -> Unit)? = null,
    onOpenFocused: (() -> Unit)? = null,
    onDeleteSelection: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
    onShowShortcuts: (() -> Unit)? = null,
    isTextInputActive: () -> Boolean = { false }
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    val textInputFocused = isTextInputActive()
    when {
        event.isCtrlPressed && event.key == Key.F && onFind != null -> {
            onFind()
            true
        }
        !textInputFocused && event.isCtrlPressed && event.key == Key.A && onSelectAll != null -> {
            onSelectAll()
            true
        }
        !textInputFocused && event.isCtrlPressed && event.key == Key.Z && onUndo != null -> {
            onUndo()
            true
        }
        !textInputFocused && event.key == Key.DirectionUp && onMoveFocus != null -> {
            onMoveFocus(-1)
            true
        }
        !textInputFocused && event.key == Key.DirectionDown && onMoveFocus != null -> {
            onMoveFocus(1)
            true
        }
        !textInputFocused && (event.key == Key.Enter || event.key == Key.NumPadEnter) && onOpenFocused != null -> {
            onOpenFocused()
            true
        }
        !textInputFocused && (event.key == Key.Delete || event.key == Key.Backspace) && onDeleteSelection != null -> {
            onDeleteSelection()
            true
        }
        event.key == Key.Escape && onEscape != null -> {
            onEscape()
            true
        }
        !textInputFocused && event.isShiftPressed && event.key == Key.Slash && onShowShortcuts != null -> {
            onShowShortcuts()
            true
        }
        else -> false
    }
}
