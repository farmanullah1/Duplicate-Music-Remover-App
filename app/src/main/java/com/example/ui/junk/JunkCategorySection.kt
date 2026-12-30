package com.example.ui.junk

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JunkCleanupTabContent(
    context: Context,
    appContainer: AppContainer,
    hasFullAccess: Boolean,
    safGrantCount: Int = 0,
    isScanning: Boolean,
    scanningDir: String,
    categories: List<JunkCategoryResult>,
    selectedKinds: Set<JunkKind>,
    onRequestJunkScan: () -> Unit,
    onAddSafFolder: () -> Unit = {},
    onToggleCategory: (JunkKind) -> Unit,
    onApplyPreset: (JunkSelectionPreset) -> Unit = {},
    onCleanSingleCategory: (JunkKind, (Long) -> Unit) -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToApkInspector: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        if (!hasFullAccess && safGrantCount == 0 && categories.isEmpty() && !isScanning) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                item {
                    SafaiCard(
                        tonal = true,
                        modifier = Modifier.testTag("junk_saf_banner_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            IconBadge(Icons.Rounded.CreateNewFolder, MaterialTheme.colorScheme.primary, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.saf_junk_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.saf_junk_banner_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        Button(
                            onClick = onAddSafFolder,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("junk_add_saf_folder_btn")
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.saf_add_folder_btn), maxLines = 1)
                        }
                    }
                }
                item {
                    PermissionCard(
                        title = stringResource(R.string.perm_all_files_title),
                        text = stringResource(R.string.junk_all_files_desc),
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
                        }
                    )
                }
            }
        } else if (categories.isEmpty() && !isScanning) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.CleaningServices,
                        illustrationRes = R.drawable.img_empty_junk,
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
                                        text = stringResource(R.string.junk_quick_folders_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.junk_quick_folders_sub),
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
                                        text = stringResource(R.string.junk_apk_inspector_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.junk_apk_inspector_sub),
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("junk_scanning_skeleton"),
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item {
                    SafaiCard(tonal = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.junk_analyzing_storage),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (scanningDir.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = scanningDir,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                items(3) {
                    SafaiCard(tonal = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            GlassSkeleton(
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassSkeleton(modifier = Modifier.fillMaxWidth(0.65f).height(16.dp))
                                GlassSkeleton(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
                            }
                        }
                    }
                }
            }
        } else {
            val selectedBytes = remember(categories, selectedKinds) {
                categories.filter { it.kind in selectedKinds }.sumOf { it.totalBytes }
            }
            val totalFoundBytes = remember(categories) {
                categories.sumOf { it.totalBytes }
            }
            val breakdown = remember(categories, selectedKinds) {
                computeJunkSelectionBreakdown(categories, selectedKinds)
            }
            val ultraSafeSet = remember(categories) { selectKindsForPreset(categories, JunkSelectionPreset.ULTRA_SAFE) }
            val standardSet = remember(categories) { selectKindsForPreset(categories, JunkSelectionPreset.STANDARD) }
            val allSet = remember(categories) { selectKindsForPreset(categories, JunkSelectionPreset.ALL) }
            val autoCategories = remember(categories) { categories.filter { it.preselected } }
            val reviewCategories = remember(categories) { categories.filter { !it.preselected } }

            val presetChipsRow: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedKinds.isNotEmpty() && selectedKinds == ultraSafeSet,
                        onClick = { onApplyPreset(JunkSelectionPreset.ULTRA_SAFE) },
                        label = { Text(stringResource(R.string.junk_preset_ultra_safe), maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("junk_preset_ultra_safe")
                    )
                    FilterChip(
                        selected = selectedKinds.isNotEmpty() && selectedKinds == standardSet,
                        onClick = { onApplyPreset(JunkSelectionPreset.STANDARD) },
                        label = { Text(stringResource(R.string.junk_preset_standard), maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("junk_preset_standard")
                    )
                    FilterChip(
                        selected = selectedKinds.isNotEmpty() && selectedKinds == allSet,
                        onClick = { onApplyPreset(JunkSelectionPreset.ALL) },
                        label = { Text(stringResource(R.string.junk_preset_all), maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("junk_preset_all")
                    )
                    if (selectedKinds.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = { onApplyPreset(JunkSelectionPreset.NONE) },
                            label = { Text(stringResource(R.string.junk_preset_none), maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("junk_preset_none")
                        )
                    }
                }
            }

            val junkSummaryCard: @Composable () -> Unit = {
                SafaiCard(tonal = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.junk_detected_title),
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                            ) {
                                SafetyBadgeChip(
                                    text = stringResource(R.string.junk_safe_badge),
                                    tint = Success
                                )
                                if (safGrantCount > 0) {
                                    SafetyBadgeChip(
                                        text = stringResource(R.string.saf_grants_count_badge, safGrantCount),
                                        icon = Icons.Rounded.FolderOpen,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            OutlinedButton(
                                onClick = onRequestJunkScan,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(Sizes.iconSm))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_rescan), maxLines = 1)
                            }
                            if (!hasFullAccess || safGrantCount > 0) {
                                TextButton(
                                    onClick = onAddSafFolder,
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("junk_summary_add_saf_btn")
                                ) {
                                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.saf_add_folder_btn), maxLines = 1)
                                }
                            }
                        }
                    }

                    if (breakdown.totalBytes > 0L) {
                        Spacer(Modifier.height(Spacing.sm))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(Spacing.xs))
                        val recycleFrac = (breakdown.recycleBinBytes.toFloat() / breakdown.totalBytes.toFloat()).coerceIn(0f, 1f)
                        val permFrac = (1f - recycleFrac).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .testTag("junk_breakdown_bar")
                        ) {
                            if (recycleFrac > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .weight(recycleFrac)
                                        .fillMaxHeight()
                                        .background(Success)
                                )
                            }
                            if (permFrac > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .weight(permFrac)
                                        .fillMaxHeight()
                                        .background(Warning)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.junk_breakdown_recycle,
                                    Formatters.formatBytes(breakdown.recycleBinBytes)
                                ),
                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                color = Success
                            )
                            Text(
                                text = stringResource(
                                    R.string.junk_breakdown_permanent,
                                    Formatters.formatBytes(breakdown.permanentBytes)
                                ),
                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                color = Warning
                            )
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
                        item { presetChipsRow() }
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
                                    text = stringResource(R.string.junk_review_before_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.junk_review_before_desc),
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
                        presetChipsRow()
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
                                        Text(stringResource(R.string.junk_quick_folders_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.junk_quick_folders_sub), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        Text(stringResource(R.string.junk_apk_short_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.junk_apk_short_sub), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        JunkKind.TEMP_LOG -> Triple(stringResource(R.string.junk_cat_temp_log), Icons.Rounded.Description, CatDocument)
        JunkKind.THUMBNAILS -> Triple(stringResource(R.string.junk_cat_thumbnails), Icons.Rounded.Image, CatImage)
        JunkKind.EMPTY_FILE -> Triple(stringResource(R.string.junk_cat_empty_file), Icons.AutoMirrored.Rounded.InsertDriveFile, CatOther)
        JunkKind.EMPTY_FOLDER -> Triple(stringResource(R.string.junk_cat_empty_folder), Icons.Rounded.Folder, CatArchive)
        JunkKind.INCOMPLETE_DOWNLOAD -> Triple(stringResource(R.string.junk_cat_incomplete_dl), Icons.Rounded.Download, CatAudio)
        JunkKind.APP_CACHE -> Triple(stringResource(R.string.junk_cat_app_cache), Icons.Rounded.Cached, MaterialTheme.colorScheme.primary)
        JunkKind.APK_INSTALLER -> Triple(stringResource(R.string.junk_cat_apk), Icons.Rounded.Android, CatApk)
        JunkKind.MESSAGING_MEDIA -> Triple(stringResource(R.string.junk_cat_messaging), Icons.AutoMirrored.Rounded.Message, CatVideo)
        JunkKind.SCREENSHOTS -> Triple(stringResource(R.string.junk_cat_screenshots), Icons.Rounded.Screenshot, CatImage)
        JunkKind.OLD_DOWNLOADS -> Triple(stringResource(R.string.junk_cat_old_dl), Icons.Rounded.FolderZip, CatArchive)
        JunkKind.ORPHANED_FOLDERS -> Triple(stringResource(R.string.junk_cat_orphaned), Icons.Rounded.FolderOff, CatOther)
        else -> Triple(category.kind.name, Icons.Rounded.CleaningServices, CatOther)
    }

    val deletableCount = remember(category.items) { category.items.count { it.canDelete } }
    val readOnlyCount = category.items.size - deletableCount
    val allReadOnly = category.items.isNotEmpty() && deletableCount == 0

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
                Checkbox(
                    checked = isSelected && !allReadOnly,
                    onCheckedChange = { onToggle() },
                    enabled = !allReadOnly
                )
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
                    contentDescription = if (expanded) stringResource(R.string.action_collapse) else stringResource(R.string.action_expand)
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
                            stringResource(R.string.junk_empty_folder_hint)
                        } else {
                            stringResource(R.string.junk_empty_file_hint)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onCleanCategory(category.kind) },
                        enabled = !allReadOnly,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (category.kind == JunkKind.EMPTY_FOLDER) stringResource(R.string.junk_purge_folders) else stringResource(R.string.junk_purge_files),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
            }

            if (readOnlyCount > 0) {
                Text(
                    text = stringResource(R.string.saf_readonly_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = Warning,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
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
                                color = if (item.canDelete) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (item.isSaf) {
                                SafInlineBadge(
                                    label = stringResource(R.string.saf_badge_label),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!item.canDelete) {
                                SafInlineBadge(
                                    label = stringResource(R.string.saf_readonly_badge),
                                    tint = Warning
                                )
                            }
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
                        text = stringResource(R.string.junk_more_items, category.items.size - 20),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun SafInlineBadge(
    label: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}
