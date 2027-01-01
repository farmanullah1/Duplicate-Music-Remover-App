package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.data.settings.AppSettings
import com.example.di.LocalAppContainer
import com.example.ui.components.*
import com.example.ui.theme.*

enum class ToolsHubCategory(val labelRes: Int) {
    ALL(R.string.tools_filter_all),
    PRIVACY(R.string.tools_cat_privacy),
    CLEANUP(R.string.tools_cat_cleanup),
    ORGANIZE(R.string.tools_cat_organize),
    MEDIA(R.string.tools_cat_media)
}

data class ToolsHubItem(
    val id: String,
    val testTag: String,
    val title: String,
    val subtitle: String,
    val metric: String,
    val category: ToolsHubCategory,
    val icon: ImageVector,
    val tint: Color,
    val artworkRes: Int? = null,
    val onClick: () -> Unit
)

internal fun filterToolsHubItems(
    items: List<ToolsHubItem>,
    query: String,
    category: ToolsHubCategory
): List<ToolsHubItem> {
    val q = query.trim().lowercase()
    return items.filter { item ->
        val matchesCategory = category == ToolsHubCategory.ALL || item.category == category
        val matchesQuery = q.isEmpty() ||
            item.title.lowercase().contains(q) ||
            item.subtitle.lowercase().contains(q) ||
            item.id.lowercase().contains(q)
        matchesCategory && matchesQuery
    }
}

@Composable
fun ToolsHubScreen(
    onNavigateToPrivateVault: () -> Unit,
    onNavigateToCompressor: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToSmartRules: () -> Unit,
    onNavigateToCleanupHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToCorruptMedia: () -> Unit = {},
    onNavigateToFolderOrganizer: () -> Unit = {},
    onNavigateToExifCleaner: () -> Unit = {},
    onNavigateToScreenshotHub: () -> Unit = {},
    onNavigateToMediaAnalyzer: () -> Unit = {},
    onNavigateToRoute: (com.example.ui.nav.Route) -> Unit = {}
) {
    val container = LocalAppContainer.current
    val vm: ToolsHubViewModel = viewModel(
        factory = remember(container) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ToolsHubViewModel(
                        statsRepository = container.statsRepository,
                        settingsRepository = container.settingsRepository,
                        vaultRepository = container.vaultRepository,
                        smartRulesRepository = container.smartRulesRepository
                    ) as T
            }
        }
    )
    val uiState by vm.uiState.collectAsStateWithLifecycle()

    ToolsHubContent(
        stats = uiState.stats,
        settings = uiState.settings,
        vaultCount = uiState.vaultCount,
        activeRulesCount = uiState.activeRulesCount,
        onNavigateToPrivateVault = onNavigateToPrivateVault,
        onNavigateToCompressor = onNavigateToCompressor,
        onNavigateToStudio = onNavigateToStudio,
        onNavigateToRecycleBin = onNavigateToRecycleBin,
        onNavigateToSmartRules = onNavigateToSmartRules,
        onNavigateToCleanupHistory = onNavigateToCleanupHistory,
        onNavigateToSettings = onNavigateToSettings,
        onNavigateToCorruptMedia = onNavigateToCorruptMedia,
        onNavigateToFolderOrganizer = onNavigateToFolderOrganizer,
        onNavigateToExifCleaner = onNavigateToExifCleaner,
        onNavigateToScreenshotHub = onNavigateToScreenshotHub,
        onNavigateToMediaAnalyzer = onNavigateToMediaAnalyzer,
        onNavigateToRoute = onNavigateToRoute,
        onToggleFavorite = { vm.toggleFavoriteTool(it) },
        modifier = modifier
    )
}

@Composable
fun ToolsHubContent(
    stats: HomeStats?,
    settings: AppSettings,
    vaultCount: Int,
    activeRulesCount: Int,
    onNavigateToPrivateVault: () -> Unit,
    onNavigateToCompressor: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToSmartRules: () -> Unit,
    onNavigateToCleanupHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToCorruptMedia: () -> Unit = {},
    onNavigateToFolderOrganizer: () -> Unit = {},
    onNavigateToExifCleaner: () -> Unit = {},
    onNavigateToScreenshotHub: () -> Unit = {},
    onNavigateToMediaAnalyzer: () -> Unit = {},
    onNavigateToRoute: (com.example.ui.nav.Route) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {}
) {
    val trashCount = stats?.trashCount ?: 0
    val trashBytes = stats?.trashBytes ?: 0L
    val totalSaved = stats?.totalFreedBytes ?: 0L
    val favoriteIds = settings.favoriteToolIds

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ToolsHubCategory.ALL) }
    var collapsedCategories by remember { mutableStateOf(setOf<ToolsHubCategory>()) }
    var showSpotlightSheet by remember { mutableStateOf(false) }

    val vaultTitle = stringResource(R.string.vault_title)
    val vaultSub = stringResource(R.string.tools_hub_vault_subtitle)
    val vaultMetric = if (vaultCount > 0) stringResource(R.string.tools_hub_vault_metric, vaultCount) else stringResource(R.string.tools_hub_vault_metric_empty)
    val exifTitle = stringResource(R.string.exif_screen_title)
    val exifSub = stringResource(R.string.exif_hub_subtitle)
    val exifMetric = stringResource(R.string.exif_hub_metric)
    val compTitle = stringResource(R.string.tools_hub_compressor_title)
    val compSub = stringResource(R.string.tools_hub_compressor_subtitle)
    val compMetric = stringResource(R.string.tools_hub_compressor_metric)
    val studioTitle = stringResource(R.string.tools_hub_studio_title)
    val studioSub = stringResource(R.string.tools_hub_studio_subtitle)
    val studioMetric = stringResource(R.string.tools_hub_studio_metric)
    val binTitle = stringResource(R.string.recycle_bin_title)
    val binSub = stringResource(R.string.tools_hub_recycle_subtitle)
    val binMetric = if (trashCount > 0) stringResource(R.string.tools_hub_recycle_metric, trashCount, Formatters.formatBytes(trashBytes)) else stringResource(R.string.tools_hub_recycle_metric_empty)
    val corruptTitle = stringResource(R.string.corrupt_screen_title)
    val corruptSub = stringResource(R.string.corrupt_hub_subtitle)
    val corruptMetric = stringResource(R.string.corrupt_hub_metric)
    val rulesTitle = stringResource(R.string.tools_hub_rules_title)
    val rulesSub = stringResource(R.string.tools_hub_rules_subtitle)
    val rulesMetric = stringResource(R.string.tools_hub_rules_metric, activeRulesCount)
    val orgTitle = stringResource(R.string.organizer_screen_title)
    val orgSub = stringResource(R.string.organizer_hub_subtitle)
    val orgMetric = stringResource(R.string.organizer_hub_metric)
    val histTitle = stringResource(R.string.tools_hub_history_title)
    val histSub = stringResource(R.string.tools_hub_history_subtitle)
    val histMetric = stringResource(R.string.tools_hub_history_metric, Formatters.formatBytes(totalSaved))
    val shotTitle = stringResource(R.string.w23_shot_hub_title)
    val shotSub = stringResource(R.string.w23_shot_hub_subtitle)
    val shotMetric = stringResource(R.string.w23_shot_hub_hub_metric)
    val analyzerTitle = stringResource(R.string.w23_analyzer_title)
    val analyzerSub = stringResource(R.string.w23_analyzer_subtitle)
    val analyzerMetric = stringResource(R.string.w23_analyzer_hub_metric)

    val utilities = remember(
        vaultTitle, vaultSub, vaultMetric,
        exifTitle, exifSub, exifMetric,
        compTitle, compSub, compMetric,
        studioTitle, studioSub, studioMetric,
        binTitle, binSub, binMetric,
        corruptTitle, corruptSub, corruptMetric,
        rulesTitle, rulesSub, rulesMetric,
        orgTitle, orgSub, orgMetric,
        histTitle, histSub, histMetric, shotTitle, shotSub, shotMetric, analyzerTitle, analyzerSub, analyzerMetric,
        onNavigateToPrivateVault, onNavigateToExifCleaner, onNavigateToCompressor,
        onNavigateToStudio, onNavigateToRecycleBin, onNavigateToCorruptMedia,
        onNavigateToSmartRules, onNavigateToFolderOrganizer, onNavigateToCleanupHistory,
        onNavigateToScreenshotHub, onNavigateToMediaAnalyzer
    ) {
        listOf(
            ToolsHubItem(
                id = "vault",
                testTag = "tools_hub_vault_card",
                title = vaultTitle,
                subtitle = vaultSub,
                metric = vaultMetric,
                category = ToolsHubCategory.PRIVACY,
                icon = Icons.Rounded.Lock,
                tint = Violet400,
                artworkRes = R.drawable.img_vault_shield,
                onClick = onNavigateToPrivateVault
            ),
            ToolsHubItem(
                id = "exif_cleaner",
                testTag = "tools_hub_exif_card",
                title = exifTitle,
                subtitle = exifSub,
                metric = exifMetric,
                category = ToolsHubCategory.PRIVACY,
                icon = Icons.Rounded.LocationOff,
                tint = Teal400,
                onClick = onNavigateToExifCleaner
            ),
            ToolsHubItem(
                id = "compressor",
                testTag = "tools_hub_compressor_card",
                title = compTitle,
                subtitle = compSub,
                metric = compMetric,
                category = ToolsHubCategory.MEDIA,
                icon = Icons.Rounded.Compress,
                tint = CatImage,
                onClick = onNavigateToCompressor
            ),
            ToolsHubItem(
                id = "studio",
                testTag = "tools_hub_studio_card",
                title = studioTitle,
                subtitle = studioSub,
                metric = studioMetric,
                category = ToolsHubCategory.MEDIA,
                icon = Icons.Rounded.MusicNote,
                tint = CatAudio,
                artworkRes = R.drawable.img_sound_studio,
                onClick = onNavigateToStudio
            ),
            ToolsHubItem(
                id = "recycle_bin",
                testTag = "tools_hub_recycle_card",
                title = binTitle,
                subtitle = binSub,
                metric = binMetric,
                category = ToolsHubCategory.CLEANUP,
                icon = Icons.Rounded.DeleteOutline,
                tint = Warning,
                onClick = onNavigateToRecycleBin
            ),
            ToolsHubItem(
                id = "corrupt_media",
                testTag = "tools_hub_corrupt_card",
                title = corruptTitle,
                subtitle = corruptSub,
                metric = corruptMetric,
                category = ToolsHubCategory.CLEANUP,
                icon = Icons.Rounded.BrokenImage,
                tint = Danger,
                onClick = onNavigateToCorruptMedia
            ),
            ToolsHubItem(
                id = "smart_rules",
                testTag = "tools_hub_rules_card",
                title = rulesTitle,
                subtitle = rulesSub,
                metric = rulesMetric,
                category = ToolsHubCategory.ORGANIZE,
                icon = Icons.Rounded.AutoFixHigh,
                tint = Teal400,
                onClick = onNavigateToSmartRules
            ),
            ToolsHubItem(
                id = "folder_organizer",
                testTag = "tools_hub_organizer_card",
                title = orgTitle,
                subtitle = orgSub,
                metric = orgMetric,
                category = ToolsHubCategory.ORGANIZE,
                icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                tint = CatDocument,
                onClick = onNavigateToFolderOrganizer
            ),
            ToolsHubItem(
                id = "cleanup_history",
                testTag = "tools_hub_history_card",
                title = histTitle,
                subtitle = histSub,
                metric = histMetric,
                category = ToolsHubCategory.ORGANIZE,
                icon = Icons.Rounded.History,
                tint = Success,
                onClick = onNavigateToCleanupHistory
            ),
            ToolsHubItem(
                id = "screenshot_hub",
                testTag = "tools_hub_screenshot_card",
                title = shotTitle,
                subtitle = shotSub,
                metric = shotMetric,
                category = ToolsHubCategory.CLEANUP,
                icon = Icons.Rounded.DocumentScanner,
                tint = Teal400,
                onClick = onNavigateToScreenshotHub
            ),
            ToolsHubItem(
                id = "media_analyzer",
                testTag = "tools_hub_analyzer_card",
                title = analyzerTitle,
                subtitle = analyzerSub,
                metric = analyzerMetric,
                category = ToolsHubCategory.MEDIA,
                icon = Icons.Rounded.GraphicEq,
                tint = CatVideo,
                onClick = onNavigateToMediaAnalyzer
            )
        )
    }

    val toolsLayoutMode = LocalToolsLayoutMode.current
    val toolsHidden = settings.hiddenToolsHubIds
    val toolsOrder = settings.toolsCustomOrder
    val filteredItems = remember(utilities, searchQuery, selectedCategory, toolsHidden, toolsOrder) {
        val visible = utilities.filter { it.id !in toolsHidden }
        val filtered = filterToolsHubItems(visible, searchQuery, selectedCategory)
        if (toolsOrder.isEmpty()) filtered else {
            val rank = toolsOrder.withIndex().associate { it.value to it.index }
            filtered.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        }
    }
    val favoriteItems = remember(filteredItems, favoriteIds) {
        filteredItems.filter { it.id in favoriteIds }
    }
    val groupedMode = settings.toolsShowCategories && selectedCategory == ToolsHubCategory.ALL && searchQuery.isBlank()

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_tools),
        subtitle = stringResource(R.string.tools_hub_subtitle),
        actions = {
            IconButton(
                onClick = { showSpotlightSheet = true },
                modifier = Modifier.size(48.dp).testTag("tools_open_spotlight_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.w23_spotlight_open_cd)
                )
            }
        },
        modifier = modifier
    ) { contentModifier ->
        if (showSpotlightSheet) {
            com.example.ui.search.SpotlightSearchSheet(
                onDismiss = { showSpotlightSheet = false },
                onNavigateToRoute = onNavigateToRoute
            )
        }
        Box(
            modifier = contentModifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = when (toolsLayoutMode) {
                    com.example.data.settings.ToolsLayoutMode.LIST -> GridCells.Fixed(1)
                    com.example.data.settings.ToolsLayoutMode.GRID_2 -> GridCells.Fixed(2)
                    com.example.data.settings.ToolsLayoutMode.GRID_3 -> GridCells.Fixed(3)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = Sizes.maxContent)
                    .padding(horizontal = Spacing.md)
                    .testTag("tools_hub_grid"),
                contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val cardContext = LocalContext.current
                    val cardDensity = LocalDensity.current
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_tools_hero_minimal)
                    } else null
                    val toolsHeroReq = remember(cardContext, cardDensity.density) {
                        val wPx = with(cardDensity) { 420.dp.roundToPx().coerceAtLeast(480) }
                        val hPx = with(cardDensity) { 128.dp.roundToPx().coerceAtLeast(160) }
                        ImageRequest.Builder(cardContext)
                            .data(R.drawable.img_tools_hero_minimal)
                            .size(wPx, hPx)
                            .crossfade(true)
                            .build()
                    }
                    GlassCard(
                        onClick = onNavigateToSettings,
                        level = GlassSurfaceLevel.Card,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.testTag("tools_hub_privacy_card")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 104.dp)
                        ) {
                            AsyncImage(
                                model = toolsHeroReq,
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
                                                Color(0xFF281E0B).copy(alpha = 0.46f),
                                                Color(0xFF1C1508).copy(alpha = 0.16f)
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md)
                                    .align(Alignment.CenterStart),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SafetyBadgeChip(
                                        text = if (settings.cloudAiEnabled) {
                                            stringResource(R.string.tools_hub_privacy_cloud_on)
                                        } else {
                                            stringResource(R.string.tools_hub_privacy_offline)
                                        },
                                        icon = Icons.Rounded.VerifiedUser,
                                        tint = Color.White
                                    )
                                    Text(
                                        text = stringResource(R.string.tools_hub_privacy_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.90f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            stringResource(R.string.tools_hub_stat_tools, utilities.size),
                                            stringResource(R.string.tools_hub_stat_pinned, favoriteIds.size),
                                            stringResource(R.string.tools_hub_stat_rules, activeRulesCount)
                                        ).forEach { chip ->
                                            Surface(
                                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                                color = Color.White.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                                            ) {
                                                Text(
                                                    text = chip,
                                                    style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = stringResource(R.string.tools_hub_privacy_open_cd),
                                    tint = Color.White.copy(alpha = 0.90f)
                                )
                            }
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.tools_search_placeholder),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.history_search_clear_cd)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_hub_search_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            ToolsHubCategory.entries.forEach { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = { selectedCategory = category },
                                    label = { Text(stringResource(category.labelRes), maxLines = 1) },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tools_cat_chip_${category.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (favoriteItems.isNotEmpty()) {
                    item(key = "header_favorites", span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(title = stringResource(R.string.tools_favorites_title))
                    }
                    items(favoriteItems, key = { "fav_${it.id}" }) { tool ->
                        ToolHubCard(
                            tool = tool,
                            isFavorite = true,
                            onToggleFavorite = { onToggleFavorite(tool.id) }
                        )
                    }
                }

                if (filteredItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Rounded.SearchOff,
                            title = stringResource(R.string.tools_empty_search_title),
                            message = stringResource(R.string.tools_empty_search_body),
                            actionLabel = stringResource(R.string.tools_filter_all),
                            onAction = {
                                searchQuery = ""
                                selectedCategory = ToolsHubCategory.ALL
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Spacing.lg)
                        )
                    }
                } else if (groupedMode) {
                    val orderedGroups = listOf(
                        ToolsHubCategory.PRIVACY,
                        ToolsHubCategory.CLEANUP,
                        ToolsHubCategory.ORGANIZE,
                        ToolsHubCategory.MEDIA
                    )
                    orderedGroups.forEach { cat ->
                        val catItems = filteredItems.filter { it.category == cat && it.id !in favoriteIds }
                        if (catItems.isNotEmpty()) {
                            val isCollapsed = cat in collapsedCategories
                            item(key = "group_hdr_${cat.name}", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            collapsedCategories = if (isCollapsed) {
                                                collapsedCategories - cat
                                            } else {
                                                collapsedCategories + cat
                                            }
                                        }
                                        .padding(top = Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${stringResource(cat.labelRes)} (${catItems.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                        contentDescription = stringResource(cat.labelRes),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!isCollapsed) {
                                items(catItems, key = { it.id }) { tool ->
                                    ToolHubCard(
                                        tool = tool,
                                        isFavorite = tool.id in favoriteIds,
                                        onToggleFavorite = { onToggleFavorite(tool.id) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(title = stringResource(R.string.tools_hub_section_title))
                    }
                    items(filteredItems, key = { it.id }) { tool ->
                        ToolHubCard(
                            tool = tool,
                            isFavorite = tool.id in favoriteIds,
                            onToggleFavorite = { onToggleFavorite(tool.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolHubCard(
    tool: ToolsHubItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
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
            val artRes = tool.artworkRes
            if (artRes != null) {
                val toolContext = LocalContext.current
                val toolDensity = LocalDensity.current
                val artReq = remember(toolContext, toolDensity.density, artRes) {
                    val px = with(toolDensity) { 46.dp.roundToPx().coerceAtLeast(64) }
                    ImageRequest.Builder(toolContext)
                        .data(artRes)
                        .size(px)
                        .crossfade(true)
                        .build()
                }
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(46.dp)
                        .glassSpecularRim(
                            cornerRadius = GlassTokens.RecessedCornerRadius,
                            topColor = Color.White.copy(alpha = 0.45f),
                            bottomColor = Color.Transparent,
                            topSheenAlpha = 0.14f
                        )
                ) {
                    val artPreviewPainter = if (LocalInspectionMode.current) {
                        painterResource(artRes)
                    } else null
                    AsyncImage(
                        model = artReq,
                        contentDescription = null,
                        placeholder = artPreviewPainter,
                        error = artPreviewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                IconBadge(icon = tool.icon, tint = tool.tint, size = 46.dp)
            }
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
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tools_fav_btn_${tool.id}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (isFavorite) {
                        stringResource(R.string.tools_unpin_cd, tool.title)
                    } else {
                        stringResource(R.string.tools_pin_cd, tool.title)
                    },
                    tint = if (isFavorite) Gold400 else MaterialTheme.colorScheme.onSurfaceVariant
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
