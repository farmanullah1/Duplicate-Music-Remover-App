package com.example.ui.home

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.IconBadge
import com.example.ui.theme.*

data class HomeToolMeta(
    val id: String,
    val title: String,
    val defaultSubtitle: String,
    val icon: ImageVector,
    val accentTint: Color? = null
)

fun homeToolMeta(id: String): HomeToolMeta = when (id) {
    "duplicates" -> HomeToolMeta("duplicates", "Duplicates", "Review exact & similar sets", Icons.Rounded.ContentCopy, null)
    "photo_audit" -> HomeToolMeta("photo_audit", "Photo Audit", "Swipe blurry & receipt shots", Icons.Rounded.PhotoFilter, CatImage)
    "junk" -> HomeToolMeta("junk", "Junk Clean", "Temp caches & orphaned folders", Icons.Rounded.CleaningServices, CatApk)
    "smart_rules" -> HomeToolMeta("smart_rules", "Smart Rules", "Custom auto-clean rules", Icons.Rounded.AutoFixHigh, CatDocument)
    "apk_inspector" -> HomeToolMeta("apk_inspector", "Downloads & Archives", "Inspect APKs, ZIPs & old files", Icons.Rounded.InstallMobile, Gold400)
    "social_cleaner" -> HomeToolMeta("social_cleaner", "Social Cleaner", "WhatsApp & Telegram junk", Icons.AutoMirrored.Rounded.Chat, CatVideo)
    "compressor" -> HomeToolMeta("compressor", "Media Compressor", "Shrink photos, video & audio", Icons.Rounded.Speed, null)
    "storage" -> HomeToolMeta("storage", "Storage & Apps", "Treemap, forecast & apps", Icons.Rounded.PieChart, CatDocument)
    "recycle_bin" -> HomeToolMeta("recycle_bin", "Recycle Bin", "Restore or shred staged files", Icons.Rounded.DeleteOutline, Danger)
    "quick_folders" -> HomeToolMeta("quick_folders", "Quick Folders", "WhatsApp, Downloads & Shots", Icons.Rounded.FolderDelete, CatAudio)
    "file_explorer" -> HomeToolMeta("file_explorer", "File Explorer", "Browse, batch move & share", Icons.Rounded.FolderOpen, CatArchive)
    else -> HomeToolMeta(id, id.replace('_', ' '), "", Icons.Rounded.Build, null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeToolCustomizerSheet(
    order: List<String>,
    hiddenTools: Set<String>,
    onUpdateTools: (List<String>, Set<String>) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberSafaiHaptics()
    GlassBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("customize_tools_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.lg)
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
                        text = stringResource(R.string.w22_customize_home_tools_c2fea),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.w22_reorder_cards_or_hide_tools_9cd8b),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        haptics.tap()
                        onResetDefaults()
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("customize_tools_reset_btn")
                ) {
                    Text(stringResource(R.string.w22_reset_526d6), maxLines = 1)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                itemsIndexed(order, key = { _, id -> id }) { index, id ->
                    val meta = homeToolMeta(id)
                    val isVisible = id !in hiddenTools
                    val tint = meta.accentTint ?: MaterialTheme.colorScheme.primary

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (isVisible) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customize_tool_row_$id")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            IconBadge(meta.icon, tint, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isVisible) "Visible on Home" else "Hidden from Home",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        haptics.tap()
                                        val mutable = order.toMutableList()
                                        val swapped = mutable[index - 1]
                                        mutable[index - 1] = id
                                        mutable[index] = swapped
                                        onUpdateTools(mutable, hiddenTools)
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tool_move_up_$id")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${meta.title} up")
                            }

                            IconButton(
                                onClick = {
                                    if (index < order.lastIndex) {
                                        haptics.tap()
                                        val mutable = order.toMutableList()
                                        val swapped = mutable[index + 1]
                                        mutable[index + 1] = id
                                        mutable[index] = swapped
                                        onUpdateTools(mutable, hiddenTools)
                                    }
                                },
                                enabled = index < order.lastIndex,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tool_move_down_$id")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${meta.title} down")
                            }

                            Switch(
                                checked = isVisible,
                                onCheckedChange = { show ->
                                    haptics.tap()
                                    val nextHidden = if (show) hiddenTools - id else hiddenTools + id
                                    onUpdateTools(order, nextHidden)
                                },
                                modifier = Modifier.testTag("tool_visibility_switch_$id")
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("customize_tools_done_btn")
            ) {
                Text(stringResource(R.string.w22_done_f9296))
            }
        }
    }
}
