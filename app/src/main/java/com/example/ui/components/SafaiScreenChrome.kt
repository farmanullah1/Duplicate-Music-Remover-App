package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.StorageAccess
import com.example.core.UiError
import com.example.ui.nav.LocalHasCompactBottomBar
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning

@Composable
fun SafaiTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    showQuickActionsButton: Boolean = true,
    showSearchButton: Boolean = true,
    showSettingsButton: Boolean = true,
    overflowActions: List<TopBarOverflowAction> = emptyList(),
    consolidateGlobalActionsToOverflow: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {}
) = GlassTopBar(
    title = title,
    modifier = modifier,
    subtitle = subtitle,
    onNavigateBack = onNavigateBack,
    showQuickActionsButton = showQuickActionsButton,
    showSearchButton = showSearchButton,
    showSettingsButton = showSettingsButton,
    overflowActions = overflowActions,
    consolidateGlobalActionsToOverflow = consolidateGlobalActionsToOverflow,
    actions = actions
)

@Composable
fun SafaiScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    showQuickActionsButton: Boolean = true,
    showSearchButton: Boolean = true,
    showSettingsButton: Boolean = true,
    overflowActions: List<TopBarOverflowAction> = emptyList(),
    consolidateGlobalActionsToOverflow: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    error: UiError? = null,
    onRetryError: (() -> Unit)? = null,
    onDismissError: (() -> Unit)? = null,
    onOpenDiagnostics: (() -> Unit)? = null,
    topContent: (@Composable ColumnScope.() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable (Modifier) -> Unit
) {
    val hasCompactBottomBar = LocalHasCompactBottomBar.current

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SafaiTopBar(
                title = title,
                subtitle = subtitle,
                onNavigateBack = onNavigateBack,
                showQuickActionsButton = showQuickActionsButton,
                showSearchButton = showSearchButton,
                showSettingsButton = showSettingsButton,
                overflowActions = overflowActions,
                consolidateGlobalActionsToOverflow = consolidateGlobalActionsToOverflow,
                actions = actions
            )

            if (topContent != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = topContent
                )
            }

            AnimatedVisibility(
                visible = error != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                if (error != null) {
                    ErrorBanner(
                        error = error,
                        onRetry = onRetryError,
                        onDismiss = onDismissError ?: {},
                        onOpenDiagnostics = onOpenDiagnostics,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AmbientGlowBackdrop()
                content(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (!hasCompactBottomBar && bottomBar == null) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            } else {
                                Modifier
                            }
                        )
                )
            }

            if (bottomBar != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!hasCompactBottomBar) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            } else {
                                Modifier
                            }
                        )
                ) {
                    bottomBar()
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(
    error: UiError,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiagnostics: (() -> Unit)? = null
) = GlassErrorState(
    error = error,
    onRetry = onRetry,
    onDismiss = onDismiss,
    modifier = modifier,
    onOpenDiagnostics = onOpenDiagnostics
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreScanGuardDialog(
    report: HealthGuardReport,
    onGrantStorage: () -> Unit,
    onContinueAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBlocked = report.level == HealthGuardLevel.BLOCKED
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = if (isBlocked) Icons.Rounded.Security else Icons.Rounded.WarningAmber,
        title = report.headline,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = report.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.storageMode == StorageAccess.Mode.MEDIA_ONLY) {
                    Text(
                        text = stringResource(R.string.guard_all_files_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (!isBlocked) {
                Button(
                    onClick = onContinueAnyway,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("guard_continue_btn")
                ) {
                    Text(stringResource(R.string.guard_scan_anyway), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Button(
                    onClick = onGrantStorage,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("guard_grant_btn")
                ) {
                    Text(stringResource(R.string.guard_grant_access), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        dismissButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (!isBlocked) {
                    TextButton(
                        onClick = onGrantStorage,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("guard_grant_btn")
                    ) {
                        Text(stringResource(R.string.guard_grant_full_access), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), maxLines = 1)
                }
            }
        }
    )
}
