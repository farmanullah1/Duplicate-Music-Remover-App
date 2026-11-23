package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.nav.LocalWindowWidthSizeClass
import com.example.ui.theme.Spacing

@Composable
fun rememberIsWideLayout(): Boolean {
    val widthClass = LocalWindowWidthSizeClass.current
    return widthClass != WindowWidthSizeClass.Compact
}

/**
 * Canonical adaptive master-detail / dual-pane container.
 * Uses a single stacked view on Compact handsets and balanced side-by-side panes on Medium/Expanded tablets and foldables.
 */
@Composable
fun TwoPaneSplitLayout(
    modifier: Modifier = Modifier,
    primaryWeight: Float = 0.48f,
    secondaryWeight: Float = 0.52f,
    primaryPane: @Composable () -> Unit,
    secondaryPane: @Composable () -> Unit,
    compactContent: @Composable () -> Unit
) {
    val widthClass = LocalWindowWidthSizeClass.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useSplit = widthClass == WindowWidthSizeClass.Expanded ||
            (widthClass == WindowWidthSizeClass.Medium && maxWidth >= 600.dp)

        if (useSplit) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(primaryWeight)
                        .fillMaxHeight()
                ) {
                    primaryPane()
                }
                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .weight(secondaryWeight)
                        .fillMaxHeight()
                        .padding(horizontal = Spacing.sm)
                ) {
                    secondaryPane()
                }
            }
        } else {
            compactContent()
        }
    }
}
