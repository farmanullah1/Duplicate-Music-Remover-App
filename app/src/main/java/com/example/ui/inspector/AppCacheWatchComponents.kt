package com.example.ui.inspector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.Formatters
import com.example.data.inspector.AppCacheWatcher
import com.example.data.inspector.InstalledAppItem
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@Composable
internal fun AppCacheWatchCompactCard(
    onShowSnackbar: (String) -> Unit,
    diagnostics: DiagnosticsLogger? = null,
    modifier: Modifier = Modifier,
    initialApps: List<InstalledAppItem>? = null,
    initialHasUsageAccess: Boolean? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsageStats by remember(initialHasUsageAccess) {
        mutableStateOf(initialHasUsageAccess ?: AppCacheWatcher.hasUsageAccess(context))
    }
    var apps by remember(initialApps) { mutableStateOf(initialApps.orEmpty()) }
    var isLoading by remember(initialApps, hasUsageStats) {
        mutableStateOf(initialApps == null && hasUsageStats)
    }
    var thresholdMb by rememberSaveable { mutableIntStateOf(AppCacheWatcher.DEFAULT_THRESHOLD_MB) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showAllOversized by rememberSaveable { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    if (initialApps == null) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val granted = AppCacheWatcher.hasUsageAccess(context)
                    val changed = granted != hasUsageStats
                    hasUsageStats = granted
                    // Refresh caches when returning from App Info or after granting Usage Access
                    if (changed || granted) {
                        refreshTrigger++
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        LaunchedEffect(refreshTrigger, hasUsageStats) {
            if (!hasUsageStats) {
                isLoading = false
                apps = emptyList()
                return@LaunchedEffect
            }
            isLoading = true
            apps = AppCacheWatcher.loadInstalledApps(context, diagnostics)
            isLoading = false
        }
    }

    val report = remember(apps, thresholdMb) {
        AppCacheWatcher.evaluate(apps, thresholdMb)
    }
    val hasOversized = hasUsageStats && report.oversizedApps.isNotEmpty()
    val accent = when {
        !hasUsageStats -> MaterialTheme.colorScheme.primary
        hasOversized -> Warning
        else -> Success
    }

    SafaiCard(
        tonal = false,
        modifier = modifier
            .fillMaxWidth()
            .testTag("apk_cache_watch_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(
                    imageVector = when {
                        !hasUsageStats -> Icons.Rounded.CleaningServices
                        hasOversized -> Icons.Rounded.NotificationsActive
                        else -> Icons.Rounded.Verified
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cache_watch_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        !hasUsageStats -> stringResource(R.string.cache_watch_inspector_subtitle_denied)
                        isLoading -> stringResource(R.string.cache_watch_loading)
                        hasOversized -> stringResource(
                            R.string.cache_watch_banner_title,
                            report.oversizedApps.size,
                            report.thresholdMb
                        ) + " · " + Formatters.formatBytes(report.totalOversizedCacheBytes)
                        else -> stringResource(R.string.cache_watch_banner_clear, report.thresholdMb)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasOversized) Warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (hasUsageStats) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("apk_cache_watch_toggle")
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (expanded) {
                                    stringResource(R.string.cache_watch_inspector_show_less)
                                } else {
                                    stringResource(R.string.cache_watch_card_title)
                                }
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            val res = AppCacheWatcher.openUsageAccessSettings(context, diagnostics)
                            if (!res.success && res.message != null) {
                                onShowSnackbar(res.message)
                            }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("apk_cache_watch_grant_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.cache_watch_usage_grant_btn),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            AnimatedVisibility(visible = hasUsageStats && !isLoading && (expanded || hasOversized)) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (expanded) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(AppCacheWatcher.THRESHOLD_OPTIONS_MB.size) { idx ->
                                val mb = AppCacheWatcher.THRESHOLD_OPTIONS_MB[idx]
                                val selected = thresholdMb == mb
                                FilterChip(
                                    selected = selected,
                                    onClick = { thresholdMb = mb },
                                    label = { Text(stringResource(R.string.cache_watch_threshold_chip, mb), maxLines = 1) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("apk_cache_threshold_$mb")
                                )
                            }
                        }
                    }

                    val listToDisplay = if (expanded && showAllOversized) {
                        report.oversizedApps
                    } else {
                        report.oversizedApps.take(3)
                    }

                    if (listToDisplay.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .then(
                                    Modifier.padding(vertical = 2.dp)
                                )
                        ) {
                            listToDisplay.forEachIndexed { idx, app ->
                                CompactCacheWatchRow(
                                    app = app,
                                    onOpenAppInfo = {
                                        val res = AppCacheWatcher.openAppInfo(
                                            context = context,
                                            packageName = app.packageName,
                                            appLabel = app.appName,
                                            diagnostics = diagnostics
                                        )
                                        if (!res.success && res.message != null) {
                                            onShowSnackbar(res.message)
                                        }
                                    }
                                )
                                if (idx < listToDisplay.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        thickness = 0.8.dp,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                }
                            }
                        }
                        if (report.oversizedApps.size > 3) {
                            TextButton(
                                onClick = {
                                    expanded = true
                                    showAllOversized = !showAllOversized
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .heightIn(min = 48.dp)
                                    .testTag("apk_cache_watch_expand_all")
                            ) {
                                Text(
                                    text = if (showAllOversized && expanded) {
                                        stringResource(R.string.cache_watch_inspector_show_less)
                                    } else {
                                        stringResource(R.string.cache_watch_inspector_show_more, report.oversizedApps.size)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (expanded) {
                        Surface(
                            color = Success.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Success.copy(alpha = 0.3f)),
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.cache_watch_banner_clear_sub,
                                    Formatters.formatBytes(report.totalCacheBytes),
                                    report.evaluatedApps.size
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Spacing.xs)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactCacheWatchRow(
    app: InstalledAppItem,
    onOpenAppInfo: () -> Unit
) {
    val context = LocalContext.current
    val appIcon = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(56, 56).asImageBitmap()
        }.getOrNull()
    }
    val openCd = stringResource(R.string.cache_watch_open_app_info_cd, app.appName)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onOpenAppInfo() }
            .semantics(mergeDescendants = true) { contentDescription = openCd }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("apk_cache_watch_row_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (appIcon != null) {
            Image(
                bitmap = appIcon,
                contentDescription = app.appName,
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))
            )
        } else {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = app.appName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.cache_watch_cache_pill, Formatters.formatBytes(app.cacheBytes)),
                style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = Danger,
                maxLines = 1
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cache_watch_clear_btn),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
