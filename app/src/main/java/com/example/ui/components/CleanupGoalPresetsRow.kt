package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.settings.CleanupGoalPresetId
import com.example.ui.theme.CatImage
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics

@Composable
fun CleanupGoalPresetsRow(
    onFreeSpaceFast: () -> Unit,
    onCleanGallery: () -> Unit,
    onSocialSlim: () -> Unit,
    onSafeTidy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cleanup_goal_presets_section"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = stringResource(R.string.goal_presets_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            GoalPresetChip(
                id = CleanupGoalPresetId.FREE_SPACE_FAST,
                icon = Icons.Rounded.Bolt,
                tint = MaterialTheme.colorScheme.primary,
                title = stringResource(R.string.goal_preset_fast_title),
                subtitle = stringResource(R.string.goal_preset_fast_sub),
                onClick = {
                    haptics.tap()
                    onFreeSpaceFast()
                }
            )
            GoalPresetChip(
                id = CleanupGoalPresetId.CLEAN_GALLERY,
                icon = Icons.Rounded.PhotoFilter,
                tint = CatImage,
                title = stringResource(R.string.goal_preset_gallery_title),
                subtitle = stringResource(R.string.goal_preset_gallery_sub),
                onClick = {
                    haptics.tap()
                    onCleanGallery()
                }
            )
            GoalPresetChip(
                id = CleanupGoalPresetId.SOCIAL_SLIM,
                icon = Icons.Rounded.Forum,
                tint = Success,
                title = stringResource(R.string.goal_preset_social_title),
                subtitle = stringResource(R.string.goal_preset_social_sub),
                onClick = {
                    haptics.tap()
                    onSocialSlim()
                }
            )
            GoalPresetChip(
                id = CleanupGoalPresetId.SAFE_TIDY,
                icon = Icons.Rounded.VerifiedUser,
                tint = MaterialTheme.colorScheme.secondary,
                title = stringResource(R.string.goal_preset_safe_title),
                subtitle = stringResource(R.string.goal_preset_safe_sub),
                onClick = {
                    haptics.tap()
                    onSafeTidy()
                }
            )
        }
    }
}

@Composable
private fun GoalPresetChip(
    id: CleanupGoalPresetId,
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .heightIn(min = 56.dp)
            .testTag("goal_preset_${id.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
