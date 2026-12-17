package com.example.ui.components

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.ui.theme.CatApk
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val sizeBytes: Long,
    val isSystemApp: Boolean,
    val appBytes: Long = sizeBytes,
    val dataBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val hasUsageStats: Boolean = false
)

enum class AppFootprintSort(val label: String) {
    CACHE("Cache"),
    TOTAL_SIZE("Total Size"),
    NAME("Name")
}

object AppStorageScanner {

    fun hasUsageAccess(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    suspend fun loadInstalledApps(context: Context): List<InstalledAppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val usageAllowed = hasUsageAccess(context)
        val storageStatsManager = if (usageAllowed) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null
        val userHandle = Process.myUserHandle()

        try {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }

            val seenPackages = HashSet<String>()
            val appInfos = mutableListOf<ApplicationInfo>()
            for (ri in resolved) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                if (seenPackages.add(ai.packageName)) {
                    appInfos.add(ai)
                }
            }

            // Fallback in environments where launcher query returns empty
            if (appInfos.isEmpty()) {
                val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(PackageManager.GET_META_DATA)
                }
                for (ai in installed) {
                    if (seenPackages.add(ai.packageName)) {
                        appInfos.add(ai)
                    }
                }
            }

            val result = ArrayList<InstalledAppItem>(appInfos.size)
            for (app in appInfos) {
                val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                val label = runCatching { pm.getApplicationLabel(app).toString() }
                    .getOrDefault(app.packageName)

                val apkFile = runCatching { File(app.sourceDir) }.getOrNull()
                val apkSize = if (apkFile != null && apkFile.exists()) apkFile.length() else 0L

                var appBytes = apkSize
                var dataBytes = 0L
                var cacheBytes = 0L
                var gotStats = false

                if (usageAllowed && storageStatsManager != null) {
                    runCatching {
                        val uuid = app.storageUuid ?: StorageManager.UUID_DEFAULT
                        val stats = storageStatsManager.queryStatsForPackage(uuid, app.packageName, userHandle)
                        appBytes = stats.appBytes
                        dataBytes = (stats.dataBytes - stats.cacheBytes).coerceAtLeast(0L)
                        cacheBytes = stats.cacheBytes.coerceAtLeast(0L)
                        gotStats = true
                    }
                }

                val totalBytes = if (gotStats) {
                    appBytes + dataBytes + cacheBytes
                } else {
                    apkSize
                }

                result.add(
                    InstalledAppItem(
                        packageName = app.packageName,
                        appName = label,
                        sizeBytes = totalBytes,
                        isSystemApp = isSystem,
                        appBytes = appBytes,
                        dataBytes = dataBytes,
                        cacheBytes = cacheBytes,
                        hasUsageStats = gotStats
                    )
                )
            }
            result.sortedByDescending { if (it.hasUsageStats) it.cacheBytes else it.sizeBytes }
        } catch (_: Exception) {
            emptyList()
        }
    }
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
    var sortOption by remember {
        mutableStateOf(if (hasUsageStats) AppFootprintSort.CACHE else AppFootprintSort.TOTAL_SIZE)
    }
    var refreshTrigger by remember { mutableStateOf(0) }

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

    val filteredSortedApps = remember(apps, searchQuery, sortOption) {
        val base = apps.filter { !it.isSystemApp || it.cacheBytes >= 5L * 1024L * 1024L }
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
                        text = "App Storage & Cache Inspector",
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
                            "${filteredSortedApps.size} Apps · ${Formatters.formatBytes(totalCacheBytes)} cache"
                        } else {
                            "${filteredSortedApps.size} Apps · ${Formatters.formatBytes(totalAppBytes)}"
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
                                text = "Showing APK sizes only — grant Usage Access to inspect real app cache & data bloat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = {
                                val res = SafeFileActions.openSystemIntent(
                                    context = context,
                                    primaryIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                                    fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                )
                                if (!res.success && res.message != null) {
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("app_usage_access_btn")
                        ) {
                            Text("Grant Usage Access", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Text(
                    text = "Inspect app binary, data, and cache sizes. Tap any app to clear its cache in system settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter installed apps...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear app search")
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
                items(AppFootprintSort.entries.size) { idx ->
                    val option = AppFootprintSort.entries[idx]
                    val selected = sortOption == option
                    FilterChip(
                        selected = selected,
                        onClick = { sortOption = option },
                        label = { Text("Sort: ${option.label}", maxLines = 1) },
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
                            GlassSkeleton(
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassSkeleton(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp))
                                GlassSkeleton(modifier = Modifier.fillMaxWidth(0.4f).height(10.dp))
                            }
                            GlassSkeleton(modifier = Modifier.width(52.dp).height(14.dp))
                        }
                    }
                }
            } else if (filteredSortedApps.isEmpty()) {
                Text(
                    text = if (searchQuery.isBlank()) "No launcher applications found." else "No installed apps match \"$searchQuery\".",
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
                            onOpenAppInfo = {
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", app.packageName, null)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Unable to open settings for ${app.appName}: ${e.localizedMessage ?: "Unsupported"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                            text = if (expanded) "Show Top 5 Only" else "Show All (${filteredSortedApps.size} Apps)",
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
private fun AppFootprintRow(
    app: InstalledAppItem,
    onOpenAppInfo: () -> Unit
) {
    val context = LocalContext.current
    val appIcon = remember(app.packageName) {
        try {
            val pm = context.packageManager
            pm.getApplicationIcon(app.packageName).toBitmap(64, 64).asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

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
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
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
                    "App ${Formatters.formatBytes(app.appBytes)} · Data ${Formatters.formatBytes(app.dataBytes)}"
                } else {
                    "APK ${Formatters.formatBytes(app.sizeBytes)}"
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
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatBytes(app.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (app.hasUsageStats && app.cacheBytes > 0L) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = Warning.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Cache ${Formatters.formatBytes(app.cacheBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = Warning,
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
                    contentDescription = "Manage ${app.appName} storage",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
