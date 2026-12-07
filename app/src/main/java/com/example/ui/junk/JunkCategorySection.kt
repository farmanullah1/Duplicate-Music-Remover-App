package com.example.ui.junk

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.di.AppContainer
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkKind
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
internal fun JunkCleanupTabContent(
    context: Context,
    appContainer: AppContainer,
    hasFullAccess: Boolean,
    isScanning: Boolean,
    scanningDir: String,
    categories: List<JunkCategoryResult>,
    selectedKinds: Set<JunkKind>,
    onRequestJunkScan: () -> Unit,
    onToggleCategory: (JunkKind) -> Unit,
    onCleanSingleCategory: (JunkKind, (Long) -> Unit) -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToApkInspector: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        if (!hasFullAccess) {
            PermissionCard(
                title = stringResource(R.string.perm_all_files_title),
                text = "To find and clean junk documents, temp files, cache, and empty folders, All Files Access is required.",
                buttonLabel = stringResource(R.string.perm_all_files_button),
                onClick = {
                    val res = com.example.core.SafeFileActions.openSystemIntent(
                        context = context,
                        primaryIntent = StorageAccess.allFilesIntent(context),
                        fallbackIntent = StorageAccess.appDetailsIntent(context),
                        diagnostics = appContainer.diagnosticsLogger,
                        errorMessage = "Could not open storage permission settings"
                    )
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                },
                modifier = Modifier.padding(Spacing.md)
            )
        } else if (categories.isEmpty() && !isScanning) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.CleaningServices,
                        illustrationRes = R.drawable.img_empty_clean,
                        title = stringResource(R.string.junk_scan_title),
                        message = stringResource(R.string.junk_scan_desc),
                        actionLabel = stringResource(R.string.junk_scan_button),
                        onAction = onRequestJunkScan,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    SafaiCard(
                        tonal = true,
                        onClick = onNavigateToQuickFolders,
                        modifier = Modifier.testTag("junk_quick_folders_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconBadge(Icons.Rounded.FolderDelete, CatAudio, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Quick Folder Cleaner",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "WhatsApp, Downloads & Screenshots",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
                item {
                    SafaiCard(
                        tonal = true,
                        onClick = onNavigateToApkInspector
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconBadge(Icons.Rounded.InstallMobile, Gold400, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Inspect APK Installers & Downloads",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Detect superseded versions & corrupt installers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
                item { Spacer(Modifier.height(Spacing.lg)) }
            }
        } else if (isScanning) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = "Analyzing storage for junk files…",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (scanningDir.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = scanningDir,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            val selectedBytes = categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
            val totalFoundBytes = categories.sumOf { it.totalBytes }
            val autoCategories = categories.filter { it.preselected }
            val reviewCategories = categories.filter { !it.preselected }

            val junkSummaryCard: @Composable () -> Unit = {
                SafaiCard(tonal = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Junk & Cache Detected",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            AnimatedCounterText(
                                value = totalFoundBytes,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            SafetyBadgeChip(
                                text = "Safe to clean · App data untouched",
                                tint = Success
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestJunkScan,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(Sizes.iconSm))
                            Spacer(Modifier.width(4.dp))
                            Text("Rescan", maxLines = 1)
                        }
                    }
                }
            }

            val categoriesLazyList: @Composable (Boolean) -> Unit = { includeHeroHeader ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    contentPadding = PaddingValues(bottom = if (selectedBytes > 0) 80.dp else Spacing.md)
                ) {
                    if (includeHeroHeader) {
                        item { junkSummaryCard() }
                    }

                    if (autoCategories.isNotEmpty()) {
                        items(autoCategories) { cat ->
                            JunkCategoryCard(
                                category = cat,
                                isSelected = cat.kind in selectedKinds,
                                onToggle = { onToggleCategory(cat.kind) },
                                onCleanCategory = if (cat.kind == JunkKind.EMPTY_FOLDER || cat.kind == JunkKind.EMPTY_FILE) {
                                    { kind ->
                                        onCleanSingleCategory(kind) {
                                            onShowSnackbar("Cleaned ${cat.items.size} ${if (kind == JunkKind.EMPTY_FOLDER) "empty folders" else "empty files"}")
                                        }
                                    }
                                } else null
                            )
                        }
                    }

                    if (reviewCategories.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(Spacing.xs))
                            Column {
                                Text(
                                    text = "Review Before Cleaning",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Nothing here is auto-checked — selected items move safely to your 30-day Recycle Bin.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(Spacing.xxs))
                        }

                        items(reviewCategories) { cat ->
                            JunkCategoryCard(
                                category = cat,
                                isSelected = cat.kind in selectedKinds,
                                onToggle = { onToggleCategory(cat.kind) }
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = stringResource(R.string.junk_honest_footer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.xs)
                        )
                        Spacer(Modifier.height(Spacing.xl))
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Spacing.md),
                primaryWeight = 0.38f,
                secondaryWeight = 0.62f,
                primaryPane = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = Spacing.sm, top = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        junkSummaryCard()
                        SafaiCard(tonal = true, onClick = onNavigateToQuickFolders) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconBadge(Icons.Rounded.FolderDelete, CatAudio, size = 36.dp)
                                    Column {
                                        Text("Quick Folder Cleaner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("WhatsApp, Downloads & Screenshots", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                        SafaiCard(tonal = true, onClick = onNavigateToApkInspector) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconBadge(Icons.Rounded.InstallMobile, Gold400, size = 36.dp)
                                    Column {
                                        Text("APK & Old Downloads", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("Detect superseded installers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                },
                secondaryPane = { categoriesLazyList(false) },
                compactContent = { categoriesLazyList(true) }
            )
        }
    }
}

@Composable
internal fun JunkCategoryCard(
    category: JunkCategoryResult,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onCleanCategory: ((JunkKind) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }

    val (title, icon, color) = when (category.kind) {
        JunkKind.TEMP_LOG -> Triple("Junk Documents & Temp Logs", Icons.Rounded.Description, CatDocument)
        JunkKind.THUMBNAILS -> Triple("Cached Thumbnails", Icons.Rounded.Image, CatImage)
        JunkKind.EMPTY_FILE -> Triple("Empty Zero-Byte Files", Icons.AutoMirrored.Rounded.InsertDriveFile, CatOther)
        JunkKind.EMPTY_FOLDER -> Triple("Empty Folders", Icons.Rounded.Folder, CatArchive)
        JunkKind.INCOMPLETE_DOWNLOAD -> Triple("Unfinished Downloads (>24h)", Icons.Rounded.Download, CatAudio)
        JunkKind.APP_CACHE -> Triple("App Cache", Icons.Rounded.Cached, MaterialTheme.colorScheme.primary)
        JunkKind.APK_INSTALLER -> Triple("Old APK Installers", Icons.Rounded.Android, CatApk)
        JunkKind.MESSAGING_MEDIA -> Triple("Old WhatsApp Media (>30d)", Icons.AutoMirrored.Rounded.Message, CatVideo)
        JunkKind.SCREENSHOTS -> Triple("Old Screenshots (>30d)", Icons.Rounded.Screenshot, CatImage)
        JunkKind.OLD_DOWNLOADS -> Triple("Old Downloads (>90d)", Icons.Rounded.FolderZip, CatArchive)
        JunkKind.ORPHANED_FOLDERS -> Triple("Orphaned App Folders (>14d)", Icons.Rounded.FolderOff, CatOther)
        else -> Triple(category.kind.name, Icons.Rounded.CleaningServices, CatOther)
    }

    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggle() })
                IconBadge(icon = icon, tint = color, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (category.kind) {
                            JunkKind.EMPTY_FOLDER -> "${category.items.size} empty folders"
                            JunkKind.EMPTY_FILE -> "${category.items.size} zero-byte files · ignores .nomedia"
                            JunkKind.INCOMPLETE_DOWNLOAD -> "${category.items.size} stale files · ${Formatters.formatBytes(category.totalBytes)}"
                            else -> "${category.items.size} items · ${Formatters.formatBytes(category.totalBytes)}"
                        },
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }
        }

        if (expanded && category.items.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(Spacing.xs))

            if (onCleanCategory != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (category.kind == JunkKind.EMPTY_FOLDER) {
                            "Safe to remove without deleting files"
                        } else {
                            "Zero-byte leftover files (.nomedia / .keep protected)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onCleanCategory(category.kind) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (category.kind == JunkKind.EMPTY_FOLDER) "Purge Folders" else "Purge Files",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                category.items.take(20).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (category.kind == JunkKind.EMPTY_FOLDER) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = CatArchive,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = File(item.path).name.ifEmpty { item.path },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (category.kind == JunkKind.EMPTY_FOLDER) {
                                if (item.nested > 0) "${item.nested} subdirs" else "empty"
                            } else {
                                Formatters.formatBytes(item.sizeBytes)
                            },
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (category.items.size > 20) {
                    Text(
                        text = "…and ${category.items.size - 20} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
