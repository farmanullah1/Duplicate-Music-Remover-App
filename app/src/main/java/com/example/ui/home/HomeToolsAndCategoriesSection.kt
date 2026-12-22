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
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.heroBrushFor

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
                            val subtitleText = when (toolId) {
                                "duplicates" -> "${stats?.openGroups ?: 0} sets to review"
                                "recycle_bin" -> "${stats?.trashCount ?: 0} files staged safely"
                                else -> meta.defaultSubtitle
                            }
                            val isMonoSubtitle = toolId == "duplicates" || toolId == "recycle_bin"
                            SafaiCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 120.dp)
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
                                IconBadge(meta.icon, tint)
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            brush = heroBrushFor(palette, isDark),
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
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.tab_studio),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.home_sound_studio_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.tab_studio),
                    tint = Color.White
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
                                com.example.ui.components.GlassCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 92.dp),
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
