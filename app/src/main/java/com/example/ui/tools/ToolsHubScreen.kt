package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.data.settings.AppSettings
import com.example.di.LocalAppContainer
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.flow.map

private data class ToolsHubItem(
    val id: String,
    val testTag: String,
    val title: String,
    val subtitle: String,
    val metric: String,
    val icon: ImageVector,
    val tint: Color,
    val artworkRes: Int? = null,
    val onClick: () -> Unit
)

@Composable
fun ToolsHubScreen(
    onNavigateToPrivateVault: () -> Unit,
    onNavigateToCompressor: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToSmartRules: () -> Unit,
    onNavigateToCleanupHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = LocalAppContainer.current
    val stats by container.statsRepository.stats.collectAsStateWithLifecycle(initialValue = null)
    val settings by container.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val vaultCount by container.database.vaultDao().count().collectAsStateWithLifecycle(initialValue = 0)
    val activeRulesCount by container.database.smartRuleDao().allFlow()
        .map { rules -> rules.count { it.enabled } }
        .collectAsStateWithLifecycle(initialValue = 0)

    ToolsHubContent(
        stats = stats,
        settings = settings,
        vaultCount = vaultCount,
        activeRulesCount = activeRulesCount,
        onNavigateToPrivateVault = onNavigateToPrivateVault,
        onNavigateToCompressor = onNavigateToCompressor,
        onNavigateToStudio = onNavigateToStudio,
        onNavigateToRecycleBin = onNavigateToRecycleBin,
        onNavigateToSmartRules = onNavigateToSmartRules,
        onNavigateToCleanupHistory = onNavigateToCleanupHistory,
        onNavigateToSettings = onNavigateToSettings,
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
    modifier: Modifier = Modifier
) {
    val trashCount = stats?.trashCount ?: 0
    val trashBytes = stats?.trashBytes ?: 0L
    val totalSaved = stats?.totalFreedBytes ?: 0L

    val utilities = listOf(
        ToolsHubItem(
            id = "vault",
            testTag = "tools_hub_vault_card",
            title = stringResource(R.string.vault_title),
            subtitle = "AES-256 encrypted local safe with biometric lock",
            metric = if (vaultCount > 0) "$vaultCount protected" else "Biometric lock",
            icon = Icons.Rounded.Lock,
            tint = Violet400,
            artworkRes = R.drawable.img_vault_shield,
            onClick = onNavigateToPrivateVault
        ),
        ToolsHubItem(
            id = "compressor",
            testTag = "tools_hub_compressor_card",
            title = "Media Compressor",
            subtitle = "Shrink photos & videos with side-by-side preview",
            metric = "Save up to 75%",
            icon = Icons.Rounded.Compress,
            tint = CatImage,
            onClick = onNavigateToCompressor
        ),
        ToolsHubItem(
            id = "studio",
            testTag = "tools_hub_studio_card",
            title = "Ringtone & Sound Studio",
            subtitle = "Interactive synth moods, presets & WAV ringtones",
            metric = "Offline DSP",
            icon = Icons.Rounded.MusicNote,
            tint = CatAudio,
            artworkRes = R.drawable.img_sound_studio,
            onClick = onNavigateToStudio
        ),
        ToolsHubItem(
            id = "recycle_bin",
            testTag = "tools_hub_recycle_card",
            title = stringResource(R.string.recycle_bin_title),
            subtitle = "Restore cleaned items or export a ZIP backup",
            metric = if (trashCount > 0) "$trashCount items · ${Formatters.formatBytes(trashBytes)}" else "Empty",
            icon = Icons.Rounded.DeleteOutline,
            tint = Warning,
            onClick = onNavigateToRecycleBin
        ),
        ToolsHubItem(
            id = "smart_rules",
            testTag = "tools_hub_rules_card",
            title = "Smart Clean Rules",
            subtitle = "Automate safe age, folder & size cleanup rules",
            metric = "$activeRulesCount active rules",
            icon = Icons.Rounded.AutoFixHigh,
            tint = Teal400,
            onClick = onNavigateToSmartRules
        ),
        ToolsHubItem(
            id = "cleanup_history",
            testTag = "tools_hub_history_card",
            title = "Cleanup History & Reports",
            subtitle = "Audit freed space, undo moves & export reports",
            metric = "${Formatters.formatBytes(totalSaved)} freed",
            icon = Icons.Rounded.History,
            tint = Success,
            onClick = onNavigateToCleanupHistory
        )
    )

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_tools),
        subtitle = "Vault, Studio, Compression & Automation",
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
                    .testTag("tools_hub_grid"),
                contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    GlassCard(
                        onClick = onNavigateToSettings,
                        level = GlassSurfaceLevel.Card,
                        modifier = Modifier.testTag("tools_hub_privacy_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            val cardContext = LocalContext.current
                            val cardDensity = LocalDensity.current
                            val privacyThumbReq = remember(cardContext, cardDensity.density) {
                                val px = with(cardDensity) { 52.dp.roundToPx().coerceAtLeast(72) }
                                ImageRequest.Builder(cardContext)
                                    .data(R.drawable.img_onboarding_privacy)
                                    .size(px)
                                    .crossfade(true)
                                    .build()
                            }
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(52.dp)
                            ) {
                                AsyncImage(
                                    model = privacyThumbReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (settings.cloudAiEnabled) "Privacy Center · Cloud AI Enabled" else "Privacy Center · 100% Offline",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Manage SAF folder grants, Cloud AI consent, diagnostics logs & appearance",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open Settings & Privacy Center",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(title = "Utilities & Automation")
                }

                items(utilities, key = { it.id }) { tool ->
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
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    AsyncImage(
                                        model = artReq,
                                        contentDescription = null,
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
                                contentDescription = "Open ${tool.title}",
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
