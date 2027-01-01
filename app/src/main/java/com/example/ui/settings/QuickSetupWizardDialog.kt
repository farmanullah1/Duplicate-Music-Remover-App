package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.settings.AppSettings
import com.example.data.settings.NavBarStyle
import com.example.data.settings.QuickSetupDefaults
import com.example.data.settings.StarterProfile
import com.example.data.settings.StarterProfileId
import com.example.data.settings.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing

@Composable
fun QuickSetupEntryCard(
    onStartWizard: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        level = GlassSurfaceLevel.Card,
        onClick = onStartWizard,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_quick_setup_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconBadge(
                icon = Icons.Rounded.AutoFixHigh,
                tint = MaterialTheme.colorScheme.primary,
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.qs_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.qs_card_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onStartWizard,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("settings_quick_setup_btn")
            ) {
                Text(
                    text = stringResource(R.string.qs_card_btn),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun QuickSetupWizardDialog(
    initialSettings: AppSettings,
    onApply: (AppSettings, StarterProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedProfileId by rememberSaveable { mutableStateOf(StarterProfileId.BALANCED) }
    var themeMode by rememberSaveable { mutableStateOf(initialSettings.themeMode) }
    var spacingScale by rememberSaveable { mutableStateOf(QuickSetupDefaults.byId(StarterProfileId.BALANCED).spacingScaleOverride) }
    var navBarStyle by rememberSaveable { mutableStateOf(QuickSetupDefaults.byId(StarterProfileId.BALANCED).navBarStyle) }
    var confirmExit by rememberSaveable { mutableStateOf(initialSettings.confirmExitOnBack) }
    var lowSpaceAlert by rememberSaveable { mutableStateOf(initialSettings.showHomeLowSpaceAlert) }
    var cleanupReminder by rememberSaveable { mutableStateOf(initialSettings.cleanupReminder) }

    val selectedProfile = remember(selectedProfileId) { QuickSetupDefaults.byId(selectedProfileId) }
    val stepTitle = when (step) {
        0 -> stringResource(R.string.qs_step1_title)
        1 -> stringResource(R.string.qs_step2_title)
        else -> stringResource(R.string.qs_step3_title)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.AutoFixHigh,
        title = stringResource(R.string.qs_dialog_title),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.qs_step_label, step + 1, 3) + " · " + stepTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(Spacing.xxs))

                when (step) {
                    0 -> {
                        QuickSetupDefaults.PROFILES.forEach { profile ->
                            val isSelected = profile.id == selectedProfileId
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable {
                                        selectedProfileId = profile.id
                                        spacingScale = profile.spacingScaleOverride
                                        navBarStyle = profile.navBarStyle
                                    }
                                    .testTag("qs_profile_${profile.id.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Icon(
                                        imageVector = profileIcon(profile.id),
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(profile.titleRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(profile.descRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Text(
                            text = stringResource(R.string.qs_theme_mode_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to "System",
                                ThemeMode.LIGHT to "Light",
                                ThemeMode.DARK to "Dark"
                            ).forEach { (mode, label) ->
                                val selected = themeMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = { themeMode = mode },
                                    label = { Text(label) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("qs_theme_${mode.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.qs_spacing_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf(
                                0.88f to stringResource(R.string.qs_spacing_compact),
                                1.0f to stringResource(R.string.qs_spacing_balanced),
                                1.15f to stringResource(R.string.qs_spacing_roomy)
                            ).forEach { (value, label) ->
                                val selected = kotlin.math.abs(spacingScale - value) < 0.04f
                                FilterChip(
                                    selected = selected,
                                    onClick = { spacingScale = value },
                                    label = { Text(label) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("qs_spacing_$label")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.qs_nav_style_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            NavBarStyle.entries.forEach { style ->
                                val selected = navBarStyle == style
                                FilterChip(
                                    selected = selected,
                                    onClick = { navBarStyle = style },
                                    label = { Text(style.label) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("qs_nav_${style.name.lowercase()}")
                                )
                            }
                        }
                    }

                    else -> {
                        QuickSetupToggleRow(
                            title = stringResource(R.string.qs_safety_confirm_exit),
                            subtitle = stringResource(R.string.qs_safety_confirm_exit_desc),
                            checked = confirmExit,
                            onCheckedChange = { confirmExit = it },
                            testTag = "qs_toggle_confirm_exit"
                        )
                        QuickSetupToggleRow(
                            title = stringResource(R.string.qs_safety_low_space),
                            subtitle = stringResource(R.string.qs_safety_low_space_desc),
                            checked = lowSpaceAlert,
                            onCheckedChange = { lowSpaceAlert = it },
                            testTag = "qs_toggle_low_space"
                        )
                        QuickSetupToggleRow(
                            title = stringResource(R.string.qs_safety_reminder),
                            subtitle = stringResource(R.string.qs_safety_reminder_desc),
                            checked = cleanupReminder,
                            onCheckedChange = { cleanupReminder = it },
                            testTag = "qs_toggle_reminder"
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (step == 0) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("qs_cancel_btn")
                ) {
                    Text(stringResource(R.string.qs_cancel_btn))
                }
            } else {
                TextButton(
                    onClick = { step -= 1 },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("qs_back_btn")
                ) {
                    Text(stringResource(R.string.qs_back_btn))
                }
            }
        },
        confirmButton = {
            if (step < 2) {
                Button(
                    onClick = { step += 1 },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("qs_next_btn")
                ) {
                    Text(stringResource(R.string.qs_next_btn))
                }
            } else {
                Button(
                    onClick = {
                        val updated = QuickSetupDefaults.applyStarterProfile(
                            base = initialSettings,
                            profile = selectedProfile,
                            themeMode = themeMode,
                            spacingScaleOverride = spacingScale,
                            navBarStyle = navBarStyle,
                            confirmExitOnBack = confirmExit,
                            showHomeLowSpaceAlert = lowSpaceAlert,
                            cleanupReminder = cleanupReminder
                        )
                        onApply(updated, selectedProfile)
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("qs_apply_btn")
                ) {
                    Text(stringResource(R.string.qs_apply_btn))
                }
            }
        }
    )
}

@Composable
private fun QuickSetupToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun profileIcon(id: StarterProfileId): ImageVector = when (id) {
    StarterProfileId.BALANCED -> Icons.Rounded.Balance
    StarterProfileId.MINIMAL_CALM -> Icons.Rounded.Spa
    StarterProfileId.GALLERY_CURATOR -> Icons.Rounded.PhotoLibrary
    StarterProfileId.POWER_USER -> Icons.Rounded.Tune
}
