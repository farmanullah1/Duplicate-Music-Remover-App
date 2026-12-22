package com.example.ui.components

import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.core.Formatters
import com.example.data.inspector.AppCacheWatchReport
import com.example.data.inspector.AppCacheWatcher
import com.example.ui.theme.CatApk
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

// Source-compatible aliases preserving existing callers & tests in com.example.ui.components
typealias InstalledAppItem = com.example.data.inspector.InstalledAppItem
typealias AppFootprintSort = com.example.data.inspector.AppFootprintSort

object AppStorageScanner {
    fun hasUsageAccess(context: Context): Boolean = AppCacheWatcher.hasUsageAccess(context)

    suspend fun loadInstalledApps(context: Context): List<InstalledAppItem> =
        AppCacheWatcher.loadInstalledApps(context)
}

@Composable
fun AppStorageFootprintCard(
    modifier: Modifier = Modifier,
    initialApps: List<InstalledAppItem>? = null,
    initialHasUsageAccess: Boolean? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var apps by remember(initialApps) { mutableStateOf(initialApps.orEmpty()) }
    var hasUsageStats by remember(initialHasUsageAccess) {
        mutableStateOf(initialHasUsageAccess ?: AppStorageScanner.hasUsageAccess(context))
    }
    var isLoading by remember(initialApps) { mutableStateOf(initialApps == null) }
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var thresholdMb by remember { mutableIntStateOf(AppCacheWatcher.DEFAULT_THRESHOLD_MB) }
    var highCacheOnly by remember { mutableStateOf(false) }
    var sortOption by remember {
        mutableStateOf(if (hasUsageStats) AppFootprintSort.CACHE else AppFootprintSort.TOTAL_SIZE)
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    if (initialApps == null) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val granted = AppStorageScanner.hasUsageAccess(context)
                    if (granted != hasUsageStats) {
                        hasUsageStats = granted
                        if (granted) sortOption = AppFootprintSort.CACHE
                        refreshTrigger++
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        LaunchedEffect(refreshTrigger) {
            isLoading = true
            hasUsageStats = AppStorageScanner.hasUsageAccess(context)
            apps = AppStorageScanner.loadInstalledApps(context)
            isLoading = false
        }
    }

    val watchReport = remember(apps, thresholdMb) {
        AppCacheWatcher.evaluate(apps, thresholdMb)
    }

    val filteredSortedApps = remember(watchReport, searchQuery, sortOption, highCacheOnly, hasUsageStats) {
        val base = if (hasUsageStats && highCacheOnly) watchReport.oversizedApps else watchReport.evaluatedApps
        val q = searchQuery.trim().lowercase()
        val matching = if (q.isEmpty()) base else base.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        when (sortOption) {
            AppFootprintSort.CACHE -> matching.sortedWith(
                compareByDescending<InstalledAppItem> { it.cacheBytes }
                    .thenByDescending { it.sizeBytes }
            )
            AppFootprintSort.TOTAL_SIZE -> matching.sortedByDescending { it.sizeBytes }
            AppFootprintSort.NAME -> matching.sortedBy { it.appName.lowercase() }
        }
    }

    val totalAppBytes = remember(filteredSortedApps) { filteredSortedApps.sumOf { it.sizeBytes } }
    val totalCacheBytes = remember(filteredSortedApps) { filteredSortedApps.sumOf { it.cacheBytes } }
    val displayList = remember(filteredSortedApps, expanded) {
        if (expanded) filteredSortedApps else filteredSortedApps.take(5)
    }

    SafaiCard(modifier = modifier.fillMaxWidth().testTag("app_storage_footprint_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = CatApk,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.cache_watch_footprint_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isLoading && filteredSortedApps.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        val badgeText = if (hasUsageStats && totalCacheBytes > 0L) {
                            stringResource(
                                R.string.cache_watch_badge_with_cache,
                                filteredSortedApps.size,
                                Formatters.formatBytes(totalCacheBytes)
                            )
                        } else {
                            stringResource(
                                R.string.cache_watch_badge_size_only,
                                filteredSortedApps.size,
                                Formatters.formatBytes(totalAppBytes)
                            )
                        }
                        Text(
                            text = badgeText,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (!hasUsageStats) {
                UsageAccessPromptBanner(
                    onGrantClick = {
                        val res = AppCacheWatcher.openUsageAccessSettings(context)
                        if (!res.success && res.message != null) {
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            } else {
                Text(
                    text = stringResource(R.string.cache_watch_usage_enabled_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isLoading) {
                    AppCacheWatchSummaryBanner(report = watchReport)
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        stringResource(R.string.cache_watch_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.cache_watch_clear_search_cd)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_footprint_search")
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasUsageStats) {
                    item(key = "high_cache_filter") {
                        FilterChip(
                            selected = highCacheOnly,
                            onClick = { highCacheOnly = !highCacheOnly },
                            label = {
                                Text(
                                    stringResource(R.string.cache_watch_filter_high_only, watchReport.oversizedApps.size),
                                    maxLines = 1
                                )
                            },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(highCacheOnly),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("app_filter_high_cache")
                        )
                    }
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
                                .testTag("app_cache_threshold_$mb")
                        )
                    }
                }
                items(AppFootprintSort.entries.size) { idx ->
                    val option = AppFootprintSort.entries[idx]
                    val selected = sortOption == option
                    FilterChip(
                        selected = selected,
                        onClick = { sortOption = option },
                        label = { Text(stringResource(R.string.cache_watch_sort_prefix, option.label), maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("app_sort_${option.name.lowercase()}")
                    )
                }
            }

            if (isLoading) {
                AppFootprintSkeleton()
            } else if (filteredSortedApps.isEmpty()) {
                val emptyText = when {
                    hasUsageStats && highCacheOnly && searchQuery.isBlank() ->
                        stringResource(R.string.cache_watch_empty_high_only, thresholdMb)
                    searchQuery.isBlank() -> stringResource(R.string.cache_watch_empty_none)
                    else -> stringResource(R.string.cache_watch_empty_filter)
                }
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    displayList.forEachIndexed { idx, app ->
                        AppFootprintRow(
                            app = app,
                            isHighCache = AppCacheWatcher.isOversized(app, thresholdMb),
                            onOpenAppInfo = {
                                val res = AppCacheWatcher.openAppInfo(context, app.packageName, app.appName)
                                if (!res.success && res.message != null) {
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        if (idx < displayList.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }

                if (filteredSortedApps.size > 5) {
                    OutlinedButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("app_footprint_expand_btn"),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (expanded) {
                                stringResource(R.string.cache_watch_show_top_5)
                            } else {
                                stringResource(R.string.cache_watch_show_all, filteredSortedApps.size)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageAccessPromptBanner(onGrantClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = Warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Warning.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.QueryStats,
                    contentDescription = null,
                    tint = Warning,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.cache_watch_usage_optional_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Button(
                onClick = onGrantClick,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("app_usage_access_btn")
            ) {
                Text(
                    stringResource(R.string.cache_watch_usage_grant_btn),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AppCacheWatchSummaryBanner(report: AppCacheWatchReport) {
    val hasOversized = report.oversizedApps.isNotEmpty()
    val tint = if (hasOversized) Warning else Success
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("app_cache_watch_banner")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (hasOversized) Icons.Rounded.NotificationsActive else Icons.Rounded.Verified,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasOversized) {
                        stringResource(
                            R.string.cache_watch_banner_title,
                            report.oversizedApps.size,
                            report.thresholdMb
                        )
                    } else {
                        stringResource(R.string.cache_watch_banner_clear, report.thresholdMb)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasOversized) {
                        stringResource(
                            R.string.cache_watch_banner_summary,
                            Formatters.formatBytes(report.totalOversizedCacheBytes),
                            Formatters.formatBytes(report.totalCacheBytes)
                        )
                    } else {
                        stringResource(
                            R.string.cache_watch_banner_clear_sub,
                            Formatters.formatBytes(report.totalCacheBytes),
                            report.evaluatedApps.size
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppFootprintSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
            .testTag("app_footprint_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSkeleton(modifier = Modifier.size(36.dp), shape = RoundedCornerShape(8.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassSkeleton(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp))
                    GlassSkeleton(modifier = Modifier.fillMaxWidth(0.4f).height(10.dp))
                }
                GlassSkeleton(modifier = Modifier.width(52.dp).height(14.dp))
            }
        }
    }
}

@Composable
private fun AppFootprintRow(
    app: InstalledAppItem,
    isHighCache: Boolean,
    onOpenAppInfo: () -> Unit
) {
    val context = LocalContext.current
    val appIcon = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(64, 64).asImageBitmap()
        }.getOrNull()
    }
    val cacheColor = if (isHighCache) Danger else Warning

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenAppInfo() }
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("app_row_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = app.appName,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = app.appName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val breakdownText = if (app.hasUsageStats) {
                    stringResource(
                        R.string.cache_watch_breakdown_usage,
                        Formatters.formatBytes(app.appBytes),
                        Formatters.formatBytes(app.dataBytes)
                    )
                } else {
                    stringResource(R.string.cache_watch_breakdown_apk, Formatters.formatBytes(app.sizeBytes))
                }
                Text(
                    text = breakdownText,
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = Formatters.formatBytes(app.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (app.hasUsageStats && app.cacheBytes > 0L) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = cacheColor.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("app_cache_watch_badge_${app.packageName}")
                    ) {
                        Text(
                            text = stringResource(
                                R.string.cache_watch_cache_pill,
                                Formatters.formatBytes(app.cacheBytes)
                            ),
                            style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = cacheColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenAppInfo,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = stringResource(R.string.cache_watch_open_app_info_cd, app.appName),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
