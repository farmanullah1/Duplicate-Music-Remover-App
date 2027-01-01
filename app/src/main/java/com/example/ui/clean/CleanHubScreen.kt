package com.example.ui.clean

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.di.LocalAppContainer
import com.example.domain.model.MediaCategory
import com.example.ui.components.*
import com.example.ui.theme.*

private data class CleanHubToolItem(
    val id: String,
    val testTag: String,
    val title: String,
    val subtitle: String,
    val metric: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun CleanHubScreen(
    onSmartClean: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    onNavigateToPhotoAudit: () -> Unit,
    onNavigateToJunk: () -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToSocialCleaner: () -> Unit,
    onNavigateToApkInspector: () -> Unit,
    onNavigateToScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val vm: CleanHubViewModel = viewModel(
        factory = remember(container) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CleanHubViewModel(statsRepository = container.statsRepository) as T
            }
        }
    )
    val uiState by vm.uiState.collectAsStateWithLifecycle()

    CleanHubContent(
        stats = uiState.stats,
        isScanning = uiState.isScanning,
        onSmartClean = onSmartClean,
        onNavigateToDuplicates = onNavigateToDuplicates,
        onNavigateToPhotoAudit = onNavigateToPhotoAudit,
        onNavigateToJunk = onNavigateToJunk,
        onNavigateToQuickFolders = onNavigateToQuickFolders,
        onNavigateToSocialCleaner = onNavigateToSocialCleaner,
        onNavigateToApkInspector = onNavigateToApkInspector,
        onNavigateToScan = onNavigateToScan,
        modifier = modifier
    )
}

@Composable
fun CleanHubContent(
    stats: HomeStats?,
    isScanning: Boolean,
    onSmartClean: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    onNavigateToPhotoAudit: () -> Unit,
    onNavigateToJunk: () -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToSocialCleaner: () -> Unit,
    onNavigateToApkInspector: () -> Unit,
    onNavigateToScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reclaimable = stats?.reclaimableBytes ?: 0L
    val duplicateGroups = stats?.openGroups ?: 0
    val imageCount = stats?.categoryTotals?.get(MediaCategory.IMAGE)?.count ?: 0
    val apkCount = stats?.categoryTotals?.get(MediaCategory.APK)?.count ?: 0
    val hasScanned = stats?.lastScanAt != null
    val isDark = LocalIsDarkTheme.current
    val palette = LocalAccentPalette.current

    val totalScannedFiles = remember(stats) {
        stats?.categoryTotals?.values?.sumOf { it.count } ?: 0
    }

    val dupTitle = stringResource(R.string.clean_hub_duplicates_title)
    val dupSub = stringResource(R.string.clean_hub_duplicates_subtitle)
    val dupMetric = if (duplicateGroups > 0) {
        stringResource(R.string.clean_hub_duplicates_metric, duplicateGroups, Formatters.formatBytes(reclaimable))
    } else stringResource(R.string.clean_hub_duplicates_metric_empty)
    val auditTitle = stringResource(R.string.photo_audit_title)
    val auditSub = stringResource(R.string.clean_hub_audit_subtitle)
    val auditMetric = if (imageCount > 0) stringResource(R.string.clean_hub_audit_metric, imageCount) else stringResource(R.string.clean_hub_audit_metric_empty)
    val junkTitle = stringResource(R.string.clean_hub_junk_title)
    val junkSub = stringResource(R.string.clean_hub_junk_subtitle)
    val junkMetric = stringResource(R.string.clean_hub_junk_metric)
    val foldersTitle = stringResource(R.string.clean_hub_folders_title)
    val foldersSub = stringResource(R.string.clean_hub_folders_subtitle)
    val foldersMetric = stringResource(R.string.clean_hub_folders_metric)
    val socialTitle = stringResource(R.string.clean_hub_social_title)
    val socialSub = stringResource(R.string.clean_hub_social_subtitle)
    val socialMetric = stringResource(R.string.clean_hub_social_metric)
    val apkTitle = stringResource(R.string.apk_inspector_title)
    val apkSub = stringResource(R.string.clean_hub_apk_subtitle)
    val apkMetric = if (apkCount > 0) stringResource(R.string.clean_hub_apk_metric, apkCount) else stringResource(R.string.clean_hub_apk_metric_empty)

    val tools = remember(
        dupMetric, auditMetric, apkMetric, dupTitle, auditTitle, junkTitle, foldersTitle, socialTitle, apkTitle,
        onNavigateToDuplicates, onNavigateToPhotoAudit, onNavigateToJunk, onNavigateToQuickFolders, onNavigateToSocialCleaner, onNavigateToApkInspector
    ) {
        listOf(
            CleanHubToolItem("duplicates", "clean_hub_duplicates_card", dupTitle, dupSub, dupMetric, Icons.Rounded.ContentCopy, CatAudio) { onNavigateToDuplicates(null) },
            CleanHubToolItem("photo_audit", "clean_hub_audit_card", auditTitle, auditSub, auditMetric, Icons.Rounded.PhotoFilter, CatImage, onNavigateToPhotoAudit),
            CleanHubToolItem("junk", "clean_hub_junk_card", junkTitle, junkSub, junkMetric, Icons.Rounded.DeleteSweep, CatArchive, onNavigateToJunk),
            CleanHubToolItem("quick_folders", "clean_hub_folders_card", foldersTitle, foldersSub, foldersMetric, Icons.Rounded.FolderSpecial, Teal400, onNavigateToQuickFolders),
            CleanHubToolItem("social", "clean_hub_social_card", socialTitle, socialSub, socialMetric, Icons.Rounded.Forum, Success, onNavigateToSocialCleaner),
            CleanHubToolItem("apk", "clean_hub_apk_card", apkTitle, apkSub, apkMetric, Icons.Rounded.Android, CatApk, onNavigateToApkInspector)
        )
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_clean),
        subtitle = if (hasScanned) {
            stringResource(R.string.clean_hub_subtitle_scanned)
        } else {
            stringResource(R.string.clean_hub_subtitle_unscanned)
        },
        modifier = modifier
    ) { contentModifier ->
        Box(
            modifier = contentModifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = Sizes.maxContent)
                    .padding(horizontal = Spacing.md)
                    .testTag("clean_hub_grid"),
                contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val bannerContext = LocalContext.current
                    val bannerDensity = LocalDensity.current
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_clean_hero_minimal)
                    } else null
                    val bannerRequest = remember(bannerContext, bannerDensity.density) {
                        val wPx = with(bannerDensity) { 420.dp.roundToPx().coerceAtLeast(480) }
                        val hPx = with(bannerDensity) { 210.dp.roundToPx().coerceAtLeast(240) }
                        ImageRequest.Builder(bannerContext)
                            .data(R.drawable.img_clean_hero_minimal)
                            .size(wPx, hPx)
                            .crossfade(true)
                            .build()
                    }
                    GlassCard(
                        level = GlassSurfaceLevel.Card,
                        brush = heroBrushFor(palette, isDark),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.testTag("clean_hub_hero_card")
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = bannerRequest,
                                contentDescription = null,
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF1E1708).copy(alpha = 0.78f),
                                                Color(0xFF281E0B).copy(alpha = 0.44f),
                                                Color(0xFF1C1508).copy(alpha = 0.16f)
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SafetyBadgeChip(
                                        text = stringResource(R.string.clean_hub_recycle_safe_badge),
                                        icon = Icons.Rounded.VerifiedUser,
                                        tint = Color.White
                                    )
                                    Text(
                                        text = Formatters.formatBytes(reclaimable),
                                        style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.home_smart_clean_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = stringResource(R.string.home_smart_clean_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hasScanned) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            stringResource(R.string.clean_hub_stat_files, totalScannedFiles),
                                            stringResource(R.string.clean_hub_stat_sets, duplicateGroups),
                                            stringResource(R.string.clean_hub_stat_apks, apkCount)
                                        ).forEach { chipLabel ->
                                            Surface(
                                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                                color = Color.White.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                                            ) {
                                                Text(
                                                    text = chipLabel,
                                                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassButton(
                                        text = if (isScanning) {
                                            stringResource(R.string.clean_hub_scanning_btn)
                                        } else {
                                            stringResource(R.string.home_smart_clean_button)
                                        },
                                        icon = Icons.Rounded.AutoAwesome,
                                        onClick = onSmartClean,
                                        enabled = !isScanning,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("clean_hub_smart_clean_btn")
                                    )
                                    if (!hasScanned) {
                                        GlassButton(
                                            text = stringResource(R.string.home_scan_button),
                                            icon = Icons.Rounded.Radar,
                                            onClick = onNavigateToScan,
                                            tone = GlassButtonTone.Outlined,
                                            modifier = Modifier.testTag("clean_hub_scan_btn")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    CleanupGoalPresetsRow(
                        onFreeSpaceFast = onSmartClean,
                        onCleanGallery = onNavigateToPhotoAudit,
                        onSocialSlim = onNavigateToSocialCleaner,
                        onSafeTidy = { onNavigateToDuplicates(null) }
                    )
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(title = stringResource(R.string.clean_hub_section_title))
                }

                items(tools, key = { it.id }) { tool ->
                    GlassCard(
                        onClick = tool.onClick,
                        level = GlassSurfaceLevel.Card,
                        modifier = Modifier.testTag(tool.testTag)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            IconBadge(icon = tool.icon, tint = tool.tint, size = 46.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tool.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tool.tint)
                                    )
                                    Text(
                                        text = tool.metric,
                                        style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        color = tool.tint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.hub_open_item_cd, tool.title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
