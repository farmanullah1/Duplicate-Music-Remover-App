package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.Formatters
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.CustomizationDefaults
import com.example.domain.model.MediaCategory
import com.example.ui.components.CleanupTimelineCard
import com.example.ui.components.IconBadge
import com.example.ui.components.MilestoneProgressCard
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmartTipBanner
import com.example.ui.nav.Route
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SafaiHaptics
import com.example.ui.theme.Spacing
import com.example.ui.theme.glassSpecularRim

internal fun LazyListScope.addHomeToolsAndHistorySecondary(
    stats: HomeStats?,
    scanHistory: List<ScanSessionEntity>,
    settings: AppSettings,
    categoriesExpanded: Boolean,
    isDark: Boolean,
    palette: AccentPalette,
    haptics: SafaiHaptics,
    onToggleCategories: () -> Unit,
    onDismissTip: (String) -> Unit,
    onShowCustomizer: () -> Unit,
    onResetHomeTools: () -> Unit,
    onOpenExplorer: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    onNavigateToJunk: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToCompressor: () -> Unit,
    onNavigateToSocialCleaner: () -> Unit,
    onNavigateToPhotoAudit: () -> Unit,
    onNavigateToPrivateVault: () -> Unit,
    onNavigateToApkInspector: () -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToRoute: (Route) -> Unit,
    sectionFilter: String? = null
) {
    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_QUICK_TOOLS) {
    item {
        SmartTipBanner(
            visible = "tip_home_sharpest" !in settings.dismissedTips,
            title = "Pro Tip · Auto-Spot Blurry Shots",
            message = "Tap Keep Sharpest Photo inside Duplicates to score image clarity and remove soft or dark copies safely.",
            actionLabel = "Try",
            onAction = { onNavigateToDuplicates("IMAGE") },
            onDismiss = { onDismissTip("tip_home_sharpest") }
        )
    }

    item {
        val visibleTools = remember(settings.homeToolOrder, settings.hiddenHomeTools) {
            settings.homeToolOrder.filter { it !in settings.hiddenHomeTools }
        }
        SectionHeader(
            title = stringResource(R.string.home_tools_header),
            action = {
                TextButton(
                    onClick = {
                        haptics.tap()
                        onShowCustomizer()
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_customize_tools_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.home_tools_customize), maxLines = 1)
                }
            }
        )
        if (visibleTools.isEmpty()) {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_tools_all_hidden),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onResetHomeTools,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.home_tools_restore), maxLines = 1)
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                visibleTools.chunked(2).forEach { rowIds ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        rowIds.forEach { toolId ->
                            val meta = homeToolMeta(toolId)
                            val tint = meta.accentTint ?: when (toolId) {
                                "compressor" -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.primary
                            }
                            val photoCount = stats?.categoryTotals?.get(MediaCategory.IMAGE)?.count ?: 0
                            val apkCount = stats?.categoryTotals?.get(MediaCategory.APK)?.count ?: 0
                            val indexedCount = stats?.categoryTotals?.values?.sumOf { it.count } ?: 0
                            val subtitleText = when (toolId) {
                                "duplicates" -> if ((stats?.reclaimableBytes ?: 0L) > 0L) {
                                    stringResource(
                                        R.string.home_tool_dups_detail,
                                        stats?.openGroups ?: 0,
                                        Formatters.formatBytes(stats?.reclaimableBytes ?: 0L)
                                    )
                                } else {
                                    "${stats?.openGroups ?: 0} sets to review"
                                }
                                "recycle_bin" -> if ((stats?.trashBytes ?: 0L) > 0L) {
                                    stringResource(
                                        R.string.home_tool_bin_detail,
                                        stats?.trashCount ?: 0,
                                        Formatters.formatBytes(stats?.trashBytes ?: 0L)
                                    )
                                } else {
                                    "${stats?.trashCount ?: 0} files staged safely"
                                }
                                "photo_audit" -> if (photoCount > 0) stringResource(R.string.home_tool_photos_count, photoCount) else meta.defaultSubtitle
                                "apk_inspector" -> if (apkCount > 0) stringResource(R.string.home_tool_apks_count, apkCount) else meta.defaultSubtitle
                                "storage" -> if (indexedCount > 0) stringResource(R.string.home_tool_storage_indexed, indexedCount) else meta.defaultSubtitle
                                else -> meta.defaultSubtitle
                            }
                            val isMonoSubtitle = toolId in setOf("duplicates", "recycle_bin", "photo_audit", "apk_inspector", "storage")
                            SafaiCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 122.dp)
                                    .testTag("tool_$toolId"),
                                onClick = {
                                    haptics.tap()
                                    when (toolId) {
                                        "duplicates" -> onNavigateToDuplicates(null)
                                        "photo_audit" -> onNavigateToPhotoAudit()
                                        "junk" -> onNavigateToJunk()
                                        "smart_rules" -> onNavigateToRoute(Route.SmartRules)
                                        "apk_inspector" -> onNavigateToApkInspector()
                                        "social_cleaner" -> onNavigateToSocialCleaner()
                                        "compressor" -> onNavigateToCompressor()
                                        "storage" -> onNavigateToStorage()
                                        "recycle_bin" -> onNavigateToRecycleBin()
                                        "quick_folders" -> onNavigateToQuickFolders()
                                        "file_explorer" -> onOpenExplorer()
                                    }
                                },
                                tonal = true
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    IconBadge(meta.icon, tint)
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitleText,
                                    style = if (isMonoSubtitle) MonoMetricStyle.copy(fontSize = 11.sp) else MaterialTheme.typography.labelSmall,
                                    color = if (toolId == "duplicates" && (stats?.openGroups ?: 0) > 0) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (rowIds.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    item {
        SafaiCard(
            tonal = true,
            onClick = {
                haptics.tap()
                onNavigateToPrivateVault()
            },
            modifier = Modifier.testTag("tool_private_vault")
        ) {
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
                    val shieldContext = LocalContext.current
                    val shieldDensity = LocalDensity.current
                    val shieldRequest = remember(shieldContext, shieldDensity.density) {
                        val px = with(shieldDensity) { 48.dp.roundToPx().coerceAtLeast(64) }
                        ImageRequest.Builder(shieldContext)
                            .data(R.drawable.img_vault_shield)
                            .size(px)
                            .crossfade(true)
                            .build()
                    }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(48.dp)
                    ) {
                        AsyncImage(
                            model = shieldRequest,
                            contentDescription = stringResource(R.string.vault_title),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.vault_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            SafetyBadgeChip(
                                text = stringResource(R.string.home_private_vault_badge),
                                icon = Icons.Rounded.Lock,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_private_vault_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.vault_title),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    item {
        SafaiCard(
            tonal = true,
            onClick = {
                haptics.tap()
                onNavigateToStudio()
            }
        ) {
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
                    val studioContext = LocalContext.current
                    val studioDensity = LocalDensity.current
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_sound_studio)
                    } else null
                    val studioRequest = remember(studioContext, studioDensity.density) {
                        val px = with(studioDensity) { 48.dp.roundToPx().coerceAtLeast(64) }
                        ImageRequest.Builder(studioContext)
                            .data(R.drawable.img_sound_studio)
                            .size(px)
                            .crossfade(true)
                            .build()
                    }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .size(48.dp)
                            .glassSpecularRim(
                                cornerRadius = GlassTokens.RecessedCornerRadius,
                                topColor = Color.White.copy(alpha = 0.25f),
                                bottomColor = Color.Transparent,
                                topSheenAlpha = 0.10f
                            )
                    ) {
                        AsyncImage(
                            model = studioRequest,
                            contentDescription = stringResource(R.string.tab_studio),
                            placeholder = previewPainter,
                            error = previewPainter,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tab_studio),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.home_sound_studio_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.tab_studio),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    }

    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_CATEGORIES) {
    item {
        val totalIndexed = stats?.categoryTotals?.values?.sumOf { it.count } ?: 0
        SafaiCard(tonal = true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                    .clickable(onClick = onToggleCategories)
                    .padding(vertical = 2.dp)
                    .testTag("home_categories_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.home_categories_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (totalIndexed > 0) stringResource(R.string.home_categories_indexed, totalIndexed)
                        else stringResource(R.string.home_categories_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (categoriesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (categoriesExpanded) R.string.action_collapse else R.string.action_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = categoriesExpanded) {
                val categories = listOf(
                    MediaCategory.AUDIO to (stringResource(R.string.cat_audio) to CatAudio),
                    MediaCategory.IMAGE to (stringResource(R.string.cat_image) to CatImage),
                    MediaCategory.VIDEO to (stringResource(R.string.cat_video) to CatVideo),
                    MediaCategory.DOCUMENT to (stringResource(R.string.cat_document) to CatDocument),
                    MediaCategory.ARCHIVE to (stringResource(R.string.cat_archive) to CatArchive),
                    MediaCategory.APK to (stringResource(R.string.cat_apk) to CatApk)
                )

                Column(
                    modifier = Modifier.padding(top = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    categories.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            row.forEach { (cat, info) ->
                                val catData = stats?.categoryTotals?.get(cat)
                                val totalIndexedBytes = stats?.categoryTotals?.values?.sumOf { it.bytes }?.coerceAtLeast(1L) ?: 1L
                                val catFrac = ((catData?.bytes ?: 0L).toFloat() / totalIndexedBytes.toFloat()).coerceIn(0f, 1f)
                                com.example.ui.components.GlassCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 98.dp),
                                    onClick = { onNavigateToDuplicates(cat.name) },
                                    level = com.example.ui.theme.GlassSurfaceLevel.Recessed,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.sm)
                                ) {
                                    Text(
                                        text = info.first,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = info.second,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(Spacing.xxs))
                                    Text(
                                        text = Formatters.formatBytes(catData?.bytes ?: 0L),
                                        style = MonoMetricStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${catData?.count ?: 0} files",
                                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(info.second.copy(alpha = 0.16f))
                                    ) {
                                        if (catFrac > 0.01f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(catFrac.coerceAtLeast(0.06f))
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(info.second)
                                            )
                                        }
                                    }
                                }
                            }
                            repeat((3 - row.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_INSIGHTS) {
    item {
        CleanupTimelineCard(
            history = scanHistory,
            totalFreedBytes = stats?.totalFreedBytes ?: 0L,
            onOpenActivityTimeline = {
                haptics.tap()
                onNavigateToRoute(Route.CleanupHistory)
            }
        )
    }

    item {
        MilestoneProgressCard(totalFreedBytes = stats?.totalFreedBytes ?: 0L)
    }
    }

    if (sectionFilter == null) {
        item { Spacer(Modifier.height(Spacing.xl)) }
    }
}
