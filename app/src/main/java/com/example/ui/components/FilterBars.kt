package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

data class QuickFilterOption<T>(
    val id: T,
    val label: String,
    val count: Int? = null
)

@Composable
fun safaiFilterChipColors(): SelectableChipColors = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun safaiFilterChipBorder(selected: Boolean): BorderStroke = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outlineVariant,
    selectedBorderColor = MaterialTheme.colorScheme.primary
)

@Composable
fun <T> FloatingFilterChipsBar(
    options: List<QuickFilterOption<T>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    showReset: Boolean = false,
    onReset: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val haptics = rememberSafaiHaptics()
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Recessed)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_filter_chips"),
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = style.containerColor,
        border = BorderStroke(style.borderWidth, style.borderColor)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showReset && onReset != null) {
                item(key = "__reset__") {
                    AssistChip(
                        onClick = {
                            haptics.tap()
                            onReset()
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset filters",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.w22_reset_526d6),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.primary,
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        border = AssistChipDefaults.assistChipBorder(
                            enabled = true,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("filter_reset_chip")
                    )
                }
            }
            items(options, key = { it.label }) { option ->
                val isSelected = option.id == selectedId
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptics.tap()
                        onSelect(option.id)
                    },
                    label = {
                        val suffix = if (option.count != null) " (${option.count})" else ""
                        Text(
                            text = "${option.label}$suffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(isSelected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                )
            }
            if (trailingContent != null) {
                item(key = "__trailing__") {
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun <T> UnifiedFilterBar(
    options: List<QuickFilterOption<T>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    showReset: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) = FloatingFilterChipsBar(
    options = options,
    selectedId = selectedId,
    onSelect = onSelect,
    modifier = modifier.testTag("unified_filter_bar"),
    showReset = showReset,
    onReset = onReset,
    trailingContent = trailingContent
)
