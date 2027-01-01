package com.example.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.settings.AppSettings
import com.example.data.settings.CleanBadgeStyle
import com.example.data.settings.CleanViewMode
import com.example.data.settings.DateFormatPreset
import com.example.data.settings.FabPosition
import com.example.data.settings.HyperCustomizationDefaults
import com.example.data.settings.NavIconStyle
import com.example.data.settings.StorageChartStyle
import com.example.data.settings.StudioCustomizationDefaults
import com.example.data.settings.ThemeShareCodec
import com.example.data.settings.ThemeShareParseResult
import com.example.data.settings.ToolsLayoutMode
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

private val REAL_TOOLS_CATALOG: List<Pair<String, String>> = listOf(
    "vault" to "Private Vault",
    "exif_cleaner" to "EXIF Cleaner",
    "compressor" to "Compressor",
    "studio" to "Sound Studio",
    "recycle_bin" to "Recycle Bin",
    "corrupt_media" to "Corrupt Media",
    "smart_rules" to "Smart Rules",
    "folder_organizer" to "Folder Organizer",
    "cleanup_history" to "Cleanup History",
    "screenshot_hub" to "Screenshot Hub",
    "media_analyzer" to "Media Analyzer"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsTabPinCustomizerCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    val pinned = HyperCustomizationDefaults.normalizePinnedTabs(settings.pinnedNavTabs)

    SafaiCard(
        tonal = true,
        modifier = Modifier.fillMaxWidth().animateContentSize().testTag("settings_tab_pins_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.hc_tabs_title),
            subtitle = stringResource(R.string.hc_tabs_sub, pinned.size),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "tab_pins_header"
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.hc_tabs_pick_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HyperCustomizationDefaults.NAV_TAB_CATALOG.forEach { option ->
                    val isPinned = option.route in pinned
                    FilterChip(
                        selected = isPinned,
                        onClick = {
                            haptics.tap()
                            val next = if (isPinned) {
                                if (pinned.size <= HyperCustomizationDefaults.MIN_PINNED_TABS) {
                                    onShowSnackbar("Keep at least 3 tabs pinned")
                                    return@FilterChip
                                }
                                pinned - option.route
                            } else {
                                if (pinned.size >= HyperCustomizationDefaults.MAX_PINNED_TABS) {
                                    onShowSnackbar("Maximum 5 tabs allowed")
                                    return@FilterChip
                                }
                                pinned + option.route
                            }
                            onUpdateSettings {
                                it.copy(
                                    pinnedNavTabs = next,
                                    navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(next)
                                )
                            }
                        },
                        label = { Text(option.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(isPinned),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("pin_tab_${option.route}")
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.hc_tabs_order_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            pinned.forEachIndexed { idx, route ->
                val label = HyperCustomizationDefaults.NAV_TAB_CATALOG.firstOrNull { it.route == route }?.label ?: route
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${idx + 1}. $label", style = MaterialTheme.typography.bodyMedium)
                    Row {
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                haptics.tap()
                                val m = pinned.toMutableList()
                                m.add(idx - 1, m.removeAt(idx))
                                onUpdateSettings { it.copy(pinnedNavTabs = m, navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(m)) }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move $label up")
                        }
                        IconButton(
                            enabled = idx < pinned.lastIndex,
                            onClick = {
                                haptics.tap()
                                val m = pinned.toMutableList()
                                m.add(idx + 1, m.removeAt(idx))
                                onUpdateSettings { it.copy(pinnedNavTabs = m, navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(m)) }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move $label down")
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            Text(stringResource(R.string.hc_icon_style_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NavIconStyle.entries.forEach { style ->
                    val selected = settings.navIconStyle == style
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(navIconStyle = style) } },
                        label = { Text(style.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("nav_icon_style_${style.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            Text(stringResource(R.string.hc_fab_position_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FabPosition.entries.forEach { pos ->
                    val selected = settings.fabPosition == pos
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(fabPosition = pos) } },
                        label = { Text(pos.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("fab_pos_${pos.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            Text(stringResource(R.string.hc_start_screen_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HyperCustomizationDefaults.START_SCREEN_OPTIONS.forEach { opt ->
                    val selected = settings.startTabRoute == opt.route
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(startTabRoute = opt.route) } },
                        label = { Text(opt.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("start_screen_${opt.route}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreenLayoutsCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    SafaiCard(
        tonal = true,
        modifier = Modifier.fillMaxWidth().animateContentSize().testTag("settings_screen_layouts_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.hc_screens_title),
            subtitle = stringResource(R.string.hc_screens_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "screen_layouts_header"
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))

            // Home element visibility
            Text(stringResource(R.string.hc_home_toggles_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            ToggleLine("Show greeting name", settings.showHomeGreeting) { v -> onUpdateSettings { it.copy(showHomeGreeting = v) } }
            ToggleLine("Show date in header", settings.showHomeDate) { v -> onUpdateSettings { it.copy(showHomeDate = v) } }
            ToggleLine("Show storage bar", settings.showHomeStorageBar) { v -> onUpdateSettings { it.copy(showHomeStorageBar = v) } }
            ToggleLine("Show streak chip", settings.showHomeStreakChip) { v -> onUpdateSettings { it.copy(showHomeStreakChip = v) } }
            ToggleLine("Show tips banner", settings.showHomeTipsBanner) { v -> onUpdateSettings { it.copy(showHomeTipsBanner = v) } }
            ToggleLine("Show low-space alert", settings.showHomeLowSpaceAlert) { v -> onUpdateSettings { it.copy(showHomeLowSpaceAlert = v) } }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Tools Hub layout
            Text(stringResource(R.string.hc_tools_layout_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolsLayoutMode.entries.forEach { mode ->
                    val selected = settings.toolsLayoutMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(toolsLayoutMode = mode) } },
                        label = { Text(mode.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("tools_layout_${mode.name.lowercase()}")
                    )
                }
            }
            ToggleLine("Group tools by category", settings.toolsShowCategories) { v -> onUpdateSettings { it.copy(toolsShowCategories = v) } }

            Spacer(Modifier.height(4.dp))
            val orderedTools = remember(settings.toolsCustomOrder) {
                val byId = REAL_TOOLS_CATALOG.associateBy { it.first }
                val ranked = settings.toolsCustomOrder.mapNotNull { byId[it] }
                val missing = REAL_TOOLS_CATALOG.filter { t -> ranked.none { it.first == t.first } }
                ranked + missing
            }
            orderedTools.forEachIndexed { idx, (id, label) ->
                val isHidden = id in settings.hiddenToolsHubIds
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onUpdateSettings { s ->
                                    val next = if (id in s.hiddenToolsHubIds) s.hiddenToolsHubIds - id else s.hiddenToolsHubIds + id
                                    s.copy(hiddenToolsHubIds = next)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (isHidden) "Show $label" else "Hide $label",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                haptics.tap()
                                val nextIds = orderedTools.map { it.first }.toMutableList()
                                nextIds.add(idx - 1, nextIds.removeAt(idx))
                                onUpdateSettings { it.copy(toolsCustomOrder = nextIds) }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move $label up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            enabled = idx < orderedTools.lastIndex,
                            onClick = {
                                haptics.tap()
                                val nextIds = orderedTools.map { it.first }.toMutableList()
                                nextIds.add(idx + 1, nextIds.removeAt(idx))
                                onUpdateSettings { it.copy(toolsCustomOrder = nextIds) }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move $label down", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Clean / Duplicates / Photo Audit layout
            Text(stringResource(R.string.hc_clean_layout_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CleanViewMode.entries.forEach { mode ->
                    val selected = settings.cleanDefaultViewMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(cleanDefaultViewMode = mode) } },
                        label = { Text(mode.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CleanBadgeStyle.entries.forEach { badge ->
                    val selected = settings.cleanBadgeStyle == badge
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(cleanBadgeStyle = badge) } },
                        label = { Text(badge.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            ToggleLine("Show file path", settings.cleanShowPath) { v -> onUpdateSettings { it.copy(cleanShowPath = v) } }
            ToggleLine("Show dimensions", settings.cleanShowDimensions) { v -> onUpdateSettings { it.copy(cleanShowDimensions = v) } }
            ToggleLine("Show file date", settings.cleanShowDate) { v -> onUpdateSettings { it.copy(cleanShowDate = v) } }
            ToggleLine("Show audio/video bitrate", settings.cleanShowBitrate) { v -> onUpdateSettings { it.copy(cleanShowBitrate = v) } }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Storage & Explorer layout
            Text(stringResource(R.string.hc_storage_layout_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StorageChartStyle.entries.forEach { chart ->
                    val selected = settings.storageChartStyle == chart
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(storageChartStyle = chart) } },
                        label = { Text(chart.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("storage_chart_${chart.name.lowercase()}")
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Explorer Grid Columns", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4).forEach { cols ->
                    val selected = settings.explorerGridColumns == cols
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(explorerGridColumns = cols) } },
                        label = { Text("$cols cols") },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            ToggleLine("Show file extensions", settings.explorerShowExtensions) { v -> onUpdateSettings { it.copy(explorerShowExtensions = v) } }
            ToggleLine("Show hidden dotfiles", settings.explorerShowHidden) { v -> onUpdateSettings { it.copy(explorerShowHidden = v) } }
            ToggleLine("Show folder size badges", settings.explorerShowFolderSizes) { v -> onUpdateSettings { it.copy(explorerShowFolderSizes = v) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsFormatAndShareCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    val clipboard = LocalClipboardManager.current
    var pasteInput by remember { mutableStateOf("") }
    var parsePreview by remember { mutableStateOf<ThemeShareParseResult?>(null) }

    SafaiCard(
        tonal = true,
        modifier = Modifier.fillMaxWidth().animateContentSize().testTag("settings_format_share_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.hc_format_share_title),
            subtitle = stringResource(R.string.hc_format_share_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "format_share_header"
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            Text(stringResource(R.string.hc_date_format_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DateFormatPreset.entries.forEach { preset ->
                    val selected = settings.dateFormatPreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(dateFormatPreset = preset) } },
                        label = { Text(preset.label) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xs))
            Text(stringResource(R.string.hc_decimals_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2).forEach { dec ->
                    val selected = settings.byteDecimals == dec
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); onUpdateSettings { it.copy(byteDecimals = dec) } },
                        label = { Text("$dec dec") },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            ToggleLine("Confirm exit on back press", settings.confirmExitOnBack) { v -> onUpdateSettings { it.copy(confirmExitOnBack = v) } }
            ToggleLine("Enable pull-to-refresh", settings.pullToRefreshEnabled) { v -> onUpdateSettings { it.copy(pullToRefreshEnabled = v) } }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(stringResource(R.string.hc_share_code_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.hc_share_code_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    haptics.tap()
                    val code = ThemeShareCodec.exportCode(settings)
                    clipboard.setText(AnnotatedString(code))
                    onShowSnackbar("Theme share code copied")
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("copy_theme_code_btn")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hc_copy_code_btn))
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pasteInput,
                onValueChange = {
                    pasteInput = it
                    parsePreview = null
                },
                label = { Text(stringResource(R.string.hc_paste_code_hint)) },
                maxLines = 3,
                textStyle = MonoMetricStyle,
                modifier = Modifier.fillMaxWidth().testTag("paste_theme_code_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = pasteInput.isNotBlank(),
                    onClick = {
                        haptics.tap()
                        parsePreview = ThemeShareCodec.parseCode(pasteInput, settings)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("validate_theme_code_btn")
                ) {
                    Text(stringResource(R.string.hc_preview_code_btn))
                }
                if (parsePreview is ThemeShareParseResult.Valid) {
                    Button(
                        onClick = {
                            haptics.tap()
                            val valid = parsePreview as ThemeShareParseResult.Valid
                            onUpdateSettings { valid.settings }
                            pasteInput = ""
                            parsePreview = null
                            onShowSnackbar("Applied theme (${valid.keysApplied} settings)")
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("apply_theme_code_btn")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.hc_apply_code_btn))
                    }
                }
            }
            when (val res = parsePreview) {
                is ThemeShareParseResult.Valid -> {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${res.summary} (${res.keysApplied} settings ready)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                is ThemeShareParseResult.Invalid -> {
                    Spacer(Modifier.height(6.dp))
                    Text(res.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                null -> Unit
            }
        }
    }
}

@Composable
private fun ToggleLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
