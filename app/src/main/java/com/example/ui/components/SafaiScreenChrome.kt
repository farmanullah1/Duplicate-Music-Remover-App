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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.StorageAccess
import com.example.core.UiError
import com.example.ui.nav.LocalHasCompactBottomBar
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
    actions: @Composable RowScope.() -> Unit = {}
) {
    val openQuickActions = LocalOpenQuickActions.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_bar_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = if (onNavigateBack == null) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    actions()
                    if (showQuickActionsButton && openQuickActions != null) {
                        IconButton(
                            onClick = openQuickActions,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("top_bar_quick_actions")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "Quick Actions Hub",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun SafaiScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    showQuickActionsButton: Boolean = true,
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
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("global_error_banner"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(Spacing.sm)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 2.dp).size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = error.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = error.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (!error.detail.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = error.detail,
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("error_banner_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss error",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            if ((onRetry != null && error.canRetry) || onOpenDiagnostics != null) {
                Spacer(Modifier.height(Spacing.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onRetry != null && error.canRetry) {
                        FilledTonalButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("error_banner_retry")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                    if (onOpenDiagnostics != null) {
                        TextButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("error_banner_diagnostics")
                        ) {
                            Text("View Log")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PreScanGuardDialog(
    report: HealthGuardReport,
    onGrantStorage: () -> Unit,
    onContinueAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBlocked = report.level == HealthGuardLevel.BLOCKED
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Icon(
                imageVector = if (isBlocked) Icons.Rounded.Security else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (isBlocked) MaterialTheme.colorScheme.error else Warning
            )
        },
        title = {
            Text(
                text = report.headline,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = report.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.storageMode == StorageAccess.Mode.MEDIA_ONLY) {
                    Text(
                        text = "All Files Access lets Safai verify APKs, archives, documents, and empty caches.",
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("guard_continue_btn")
                ) {
                    Text("Scan Anyway")
                }
            } else {
                Button(
                    onClick = onGrantStorage,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("guard_grant_btn")
                ) {
                    Text("Grant Access")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (!isBlocked) {
                    TextButton(
                        onClick = onGrantStorage,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("guard_grant_btn")
                    ) {
                        Text("Grant Full Access")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
