package com.example.ui.clean

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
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

    val tools = listOf(
        CleanHubToolItem(
            id = "duplicates",
            testTag = "clean_hub_duplicates_card",
            title = stringResource(R.string.clean_hub_duplicates_title),
            subtitle = stringResource(R.string.clean_hub_duplicates_subtitle),
            metric = if (duplicateGroups > 0) {
                stringResource(R.string.clean_hub_duplicates_metric, duplicateGroups, Formatters.formatBytes(reclaimable))
            } else {
                stringResource(R.string.clean_hub_duplicates_metric_empty)
            },
            icon = Icons.Rounded.ContentCopy,
            tint = CatAudio,
            onClick = { onNavigateToDuplicates(null) }
        ),
        CleanHubToolItem(
            id = "photo_audit",
            testTag = "clean_hub_audit_card",
            title = stringResource(R.string.photo_audit_title),
            subtitle = stringResource(R.string.clean_hub_audit_subtitle),
            metric = if (imageCount > 0) {
                stringResource(R.string.clean_hub_audit_metric, imageCount)
            } else {
                stringResource(R.string.clean_hub_audit_metric_empty)
            },
            icon = Icons.Rounded.PhotoFilter,
            tint = CatImage,
            onClick = onNavigateToPhotoAudit
        ),
        CleanHubToolItem(
            id = "junk",
            testTag = "clean_hub_junk_card",
            title = stringResource(R.string.clean_hub_junk_title),
            subtitle = stringResource(R.string.clean_hub_junk_subtitle),
            metric = stringResource(R.string.clean_hub_junk_metric),
            icon = Icons.Rounded.DeleteSweep,
            tint = CatArchive,
            onClick = onNavigateToJunk
        ),
        CleanHubToolItem(
            id = "quick_folders",
            testTag = "clean_hub_folders_card",
            title = stringResource(R.string.clean_hub_folders_title),
            subtitle = stringResource(R.string.clean_hub_folders_subtitle),
            metric = stringResource(R.string.clean_hub_folders_metric),
            icon = Icons.Rounded.FolderSpecial,
            tint = Teal400,
            onClick = onNavigateToQuickFolders
        ),
        CleanHubToolItem(
            id = "social",
            testTag = "clean_hub_social_card",
            title = stringResource(R.string.clean_hub_social_title),
            subtitle = stringResource(R.string.clean_hub_social_subtitle),
            metric = stringResource(R.string.clean_hub_social_metric),
            icon = Icons.Rounded.Forum,
            tint = Success,
            onClick = onNavigateToSocialCleaner
        ),
        CleanHubToolItem(
            id = "apk",
            testTag = "clean_hub_apk_card",
            title = stringResource(R.string.apk_inspector_title),
            subtitle = stringResource(R.string.clean_hub_apk_subtitle),
            metric = if (apkCount > 0) {
                stringResource(R.string.clean_hub_apk_metric, apkCount)
            } else {
                stringResource(R.string.clean_hub_apk_metric_empty)
            },
            icon = Icons.Rounded.Android,
            tint = CatApk,
            onClick = onNavigateToApkInspector
        )
    )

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
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    GlassCard(
                        level = GlassSurfaceLevel.Card,
                        brush = heroBrushFor(palette, isDark),
                        modifier = Modifier.testTag("clean_hub_hero_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            val bannerContext = LocalContext.current
                            val bannerDensity = LocalDensity.current
                            val bannerRequest = remember(bannerContext, bannerDensity.density) {
                                val wPx = with(bannerDensity) { 400.dp.roundToPx().coerceAtLeast(360) }
                                val hPx = with(bannerDensity) { 92.dp.roundToPx().coerceAtLeast(120) }
                                ImageRequest.Builder(bannerContext)
                                    .data(R.drawable.img_smart_clean_banner)
                                    .size(wPx, hPx)
                                    .crossfade(true)
                                    .build()
                            }
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = bannerRequest,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        Color.Black.copy(alpha = 0.62f),
                                                        Color.Black.copy(alpha = 0.25f)
                                                    )
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = Spacing.sm),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            SafetyBadgeChip(
                                                text = stringResource(R.string.clean_hub_recycle_safe_badge),
                                                icon = Icons.Rounded.VerifiedUser,
                                                tint = Color.White
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatBytes(reclaimable),
                                            style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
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
                                color = Color.White.copy(alpha = 0.85f)
                            )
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
                                Text(
                                    text = tool.metric,
                                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = tool.tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
