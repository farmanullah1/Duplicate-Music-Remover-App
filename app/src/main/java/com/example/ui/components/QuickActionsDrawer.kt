package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.GlassTokens
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.ThemeMode
import com.example.ui.nav.Route
import com.example.ui.nav.matchesRoute
import com.example.ui.theme.LightText
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

val LocalOpenQuickActions = staticCompositionLocalOf<(() -> Unit)?> { null }

private data class QuickToolTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String
)

private val QUICK_TOOL_TILES = listOf(
    QuickToolTile("Dashboard", "Health & Smart Clean", Icons.Rounded.Home, Route.Home.path),
    QuickToolTile("Clean Hub", "All cleaners & triage", Icons.Rounded.CleaningServices, Route.Clean.path),
    QuickToolTile("Duplicates", "Exact, visual & acoustic", Icons.Rounded.ContentCopy, Route.Duplicates.path),
    QuickToolTile("Junk Cleaner", "Logs, cache & residuals", Icons.Rounded.DeleteSweep, Route.Junk.path),
    QuickToolTile("Quick Folders", "WhatsApp, Downloads", Icons.Rounded.FolderSpecial, Route.QuickFolders.path),
    QuickToolTile("Social Cleaner", "Statuses, sent & GIFs", Icons.Rounded.Forum, Route.SocialCleaner.path),
    QuickToolTile("APK Inspector", "Installers & stale downloads", Icons.Rounded.Android, Route.ApkInspector.path),
    QuickToolTile("Photo Audit", "Blurry & dark shots", Icons.Rounded.PhotoFilter, Route.PhotoAudit.path),
    QuickToolTile("Compressor", "Resize & compare quality", Icons.Rounded.Compress, Route.Compressor.path),
    QuickToolTile("Private Vault", "AES-256 encrypted safe", Icons.Rounded.Lock, Route.PrivateVault.path),
    QuickToolTile("Sound Studio", "Ringtones & waveform tools", Icons.Rounded.MusicNote, Route.AiMusicStudio.path),
    QuickToolTile("Storage Tree", "Folder breakdown & files", Icons.Rounded.PieChart, Route.Storage.path),
    QuickToolTile("Tools Hub", "Vault, rules & reports", Icons.Rounded.Widgets, Route.Tools.path)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionsModalSheet(
    visible: Boolean,
    currentRoute: String?,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    onChangeThemeMode: (ThemeMode) -> Unit,
    onChangeAccent: (AccentPalette) -> Unit,
    onOpenSettings: () -> Unit
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val goalTarget = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
    val goalFraction = (settings.weeklyGoalProgressBytes.toFloat() / goalTarget.toFloat()).coerceIn(0f, 1f)

    GlassBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.quick_hub_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.quick_hub_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_hub_settings_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.quick_hub_settings_cd),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Weekly savings goal + streak card
            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.quick_hub_goal_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (settings.cleanupStreakWeeks > 0) {
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${settings.cleanupStreakWeeks}w streak",
                                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${Formatters.formatBytes(settings.weeklyGoalProgressBytes)} / ${Formatters.formatBytes(goalTarget)}",
                                style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    GlassProgressIndicator(progress = goalFraction, height = 6.dp)
                }
            }

            // Instant Theme Mode + Palette strip
            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            ThemeMode.SYSTEM to "Auto",
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.DARK to "Dark"
                        ).forEach { (mode, label) ->
                            val selected = settings.themeMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onChangeThemeMode(mode) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.quick_hub_accent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            AccentPalette.entries.forEach { pal ->
                                val selected = settings.accentPalette == pal
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onChangeAccent(pal) }
                                        .testTag("quick_accent_${pal.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(pal.darkPrimaryHex)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            val swatchColor = Color(pal.darkPrimaryHex)
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "${pal.label} selected",
                                                tint = if (swatchColor.luminance() > 0.5f) LightText else Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tool shortcuts grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                items(QUICK_TOOL_TILES, key = { it.route }) { tile ->
                    val active = matchesRoute(currentRoute, tile.route)
                    Surface(
                        onClick = {
                            onDismiss()
                            if (!active) onNavigateRoute(tile.route)
                        },
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("quick_tile_${tile.route}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
