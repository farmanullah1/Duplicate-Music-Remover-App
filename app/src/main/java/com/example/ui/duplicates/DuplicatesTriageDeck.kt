package com.example.ui.duplicates

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MemberUi
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.SafaiCard
import com.example.ui.components.ThumbnailImage
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DuplicateDeckDecision {
    STAGE_EXTRAS,
    SKIP_KEEP_ALL,
    NOT_DUPLICATE
}

/**
 * Interactive rapid swipe-to-triage card deck for duplicate groups.
 * Swipe left to stage extra copies for Trash, swipe right to keep all & skip,
 * or use the accessible 48.dp action buttons below the deck.
 */
@Composable
fun DuplicatesTriageDeck(
    groups: List<DuplicateGroupUi>,
    fileKeepOverrides: Map<String, Boolean>,
    totalCount: Int,
    reviewedCount: Int,
    canUndoDeck: Boolean,
    onDecision: (DuplicateGroupUi, DuplicateDeckDecision) -> Unit,
    onUndoDeck: () -> Unit,
    onCompareGroup: (Long) -> Unit,
    onResetDeck: () -> Unit,
    onSwitchToList: () -> Unit,
    modifier: Modifier = Modifier,
    showPath: Boolean = true,
    showDimensions: Boolean = true,
    showDate: Boolean = true,
    showBitrate: Boolean = true
) {
    val haptics = rememberSafaiHaptics()
    val reduceMotion = LocalReduceMotion.current
    val semantic = com.example.ui.theme.LocalSemanticColors.current
    val badgeStyle = com.example.ui.theme.LocalCleanBadgeStyle.current
    val scope = rememberCoroutineScope()
    val top = groups.firstOrNull()
    val next = groups.getOrNull(1)

    if (top == null) {
        EmptyState(
            icon = Icons.Rounded.CheckCircle,
            title = stringResource(R.string.dup_deck_complete_title),
            message = stringResource(R.string.dup_deck_complete_body, reviewedCount),
            actionLabel = if (reviewedCount > 0) stringResource(R.string.dup_deck_review_again) else stringResource(R.string.dup_mode_list),
            onAction = {
                if (reviewedCount > 0) onResetDeck() else onSwitchToList()
            },
            modifier = modifier.fillMaxSize()
        )
        return
    }

    val swipeMapping = com.example.ui.theme.LocalSwipeDirectionMapping.current
    val playSound = com.example.ui.theme.rememberSafaiSound()
    val inverted = swipeMapping == com.example.data.settings.SwipeDirectionMapping.INVERTED
    val offsetX = remember(top.id) { Animatable(0f) }
    val swipeThreshold = 220f
    LaunchedEffect(top.id) {
        offsetX.snapTo(0f)
    }

    fun triggerSwipe(decision: DuplicateDeckDecision) {
        scope.launch {
            val targetX = when (decision) {
                DuplicateDeckDecision.STAGE_EXTRAS -> if (inverted) 900f else -900f
                DuplicateDeckDecision.SKIP_KEEP_ALL -> if (inverted) -900f else 900f
                DuplicateDeckDecision.NOT_DUPLICATE -> 0f
            }
            if (!reduceMotion && targetX != 0f) {
                offsetX.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow))
            }
            when (decision) {
                DuplicateDeckDecision.STAGE_EXTRAS -> {
                    haptics.warning()
                    playSound(false)
                }
                DuplicateDeckDecision.SKIP_KEEP_ALL -> {
                    haptics.confirm()
                    playSound(true)
                }
                DuplicateDeckDecision.NOT_DUPLICATE -> {
                    haptics.tap()
                    playSound(false)
                }
            }
            onDecision(top, decision)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        val progress = if (totalCount > 0) (reviewedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.dup_deck_progress, reviewedCount, totalCount),
                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassProgressIndicator(progress = progress, height = 5.dp)
            }
            if (canUndoDeck) {
                FilledTonalIconButton(
                    onClick = {
                        haptics.tap()
                        onUndoDeck()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dup_deck_undo_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.dup_undo_cd)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (next != null) {
                DuplicateTriageCard(
                    group = next,
                    fileKeepOverrides = fileKeepOverrides,
                    onCompare = {},
                    showPath = showPath,
                    showDimensions = showDimensions,
                    showDate = showDate,
                    showBitrate = showBitrate,
                    badgeStyle = badgeStyle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val lift = (abs(offsetX.value) / swipeThreshold).coerceIn(0f, 1f)
                            scaleX = 0.94f + 0.06f * lift
                            scaleY = 0.94f + 0.06f * lift
                            alpha = 0.65f + 0.35f * lift
                        }
                )
            }

            val swipeHintCd = stringResource(R.string.dup_deck_swipe_hint_cd)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .graphicsLayer {
                        rotationZ = (offsetX.value / 42f).coerceIn(-12f, 12f)
                    }
                    .pointerInput(top.id, inverted) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    when {
                                        offsetX.value <= -swipeThreshold -> triggerSwipe(
                                            if (inverted) DuplicateDeckDecision.SKIP_KEEP_ALL else DuplicateDeckDecision.STAGE_EXTRAS
                                        )
                                        offsetX.value >= swipeThreshold -> triggerSwipe(
                                            if (inverted) DuplicateDeckDecision.STAGE_EXTRAS else DuplicateDeckDecision.SKIP_KEEP_ALL
                                        )
                                        else -> offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                            }
                        )
                    }
                    .semantics { contentDescription = swipeHintCd }
                    .testTag("dup_deck_top_card")
            ) {
                DuplicateTriageCard(
                    group = top,
                    fileKeepOverrides = fileKeepOverrides,
                    onCompare = { onCompareGroup(top.id) },
                    showPath = showPath,
                    showDimensions = showDimensions,
                    showDate = showDate,
                    showBitrate = showBitrate,
                    badgeStyle = badgeStyle,
                    modifier = Modifier.fillMaxWidth()
                )

                val badgeAlpha = (abs(offsetX.value) / 140f).coerceIn(0f, 1f)
                if (badgeAlpha > 0.08f) {
                    val isTrash = offsetX.value < 0f
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = (if (isTrash) semantic.trash else semantic.keep).copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(if (isTrash) Alignment.TopEnd else Alignment.TopStart)
                            .padding(Spacing.md)
                            .alpha(badgeAlpha)
                    ) {
                        Text(
                            text = stringResource(if (isTrash) R.string.dup_deck_stamp_trash else R.string.dup_deck_stamp_keep),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Hint + Accessible Action Controls (all >= 48.dp touch targets)
        Text(
            text = stringResource(R.string.dup_deck_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { triggerSwipe(DuplicateDeckDecision.STAGE_EXTRAS) },
                colors = ButtonDefaults.buttonColors(containerColor = semantic.trash, contentColor = Color.White),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("dup_deck_stage_btn")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.dup_deck_trash_extras), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FilledTonalButton(
                onClick = { triggerSwipe(DuplicateDeckDecision.NOT_DUPLICATE) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dup_deck_not_dup_btn")
            ) {
                Icon(
                    Icons.Rounded.ThumbDownOffAlt,
                    contentDescription = stringResource(R.string.dup_deck_not_dup_cd),
                    modifier = Modifier.size(18.dp)
                )
            }

            OutlinedButton(
                onClick = { triggerSwipe(DuplicateDeckDecision.SKIP_KEEP_ALL) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("dup_deck_skip_btn")
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.dup_deck_keep_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuplicateTriageCard(
    group: DuplicateGroupUi,
    fileKeepOverrides: Map<String, Boolean>,
    onCompare: () -> Unit,
    showPath: Boolean = true,
    showDimensions: Boolean = true,
    showDate: Boolean = true,
    showBitrate: Boolean = true,
    badgeStyle: com.example.data.settings.CleanBadgeStyle = com.example.data.settings.CleanBadgeStyle.PILL,
    modifier: Modifier = Modifier
) {
    val semantic = com.example.ui.theme.LocalSemanticColors.current
    val keeper = group.files.firstOrNull { fileKeepOverrides[it.file.path] ?: it.recommendedKeep }
        ?: group.files.first()
    val extras = group.files.filter { it.file.path != keeper.file.path }
    val primaryExtra = extras.firstOrNull()

    SafaiCard(
        tonal = false,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    CategoryBadge(group.category)
                    ConfidenceBadge(group.score)
                }
                Text(
                    text = stringResource(R.string.dup_deck_save_amount, Formatters.formatBytes(group.reclaimableBytes)),
                    style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                TriageMemberTile(
                    label = stringResource(R.string.dup_deck_keeper_badge),
                    member = keeper,
                    accent = semantic.keep,
                    badgeStyle = badgeStyle,
                    showPath = showPath,
                    showDimensions = showDimensions,
                    showDate = showDate,
                    showBitrate = showBitrate,
                    modifier = Modifier.weight(1f)
                )
                if (primaryExtra != null) {
                    TriageMemberTile(
                        label = stringResource(R.string.dup_deck_copy_badge, extras.size),
                        member = primaryExtra,
                        accent = semantic.trash,
                        badgeStyle = badgeStyle,
                        showPath = showPath,
                        showDimensions = showDimensions,
                        showDate = showDate,
                        showBitrate = showBitrate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (extras.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    extras.drop(1).take(3).forEach { extra ->
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "${extra.file.name} · ${Formatters.formatBytes(extra.file.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (extras.size > 4) {
                        Text(
                            text = stringResource(R.string.dup_deck_more_copies, extras.size - 4),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                    .clickable(onClick = onCompare)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.dup_deck_open_compare),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TriageMemberTile(
    label: String,
    member: MemberUi,
    accent: Color,
    badgeStyle: com.example.data.settings.CleanBadgeStyle = com.example.data.settings.CleanBadgeStyle.PILL,
    showPath: Boolean = true,
    showDimensions: Boolean = true,
    showDate: Boolean = true,
    showBitrate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val metaLine = buildString {
        append(Formatters.formatBytes(member.file.sizeBytes))
        if (showPath) {
            append(" · ")
            append(File(member.file.folder).name.ifBlank { "Root" })
        }
        if (showDimensions && member.file.width != null && member.file.height != null) {
            append(" · ${member.file.width}×${member.file.height}")
        }
        if (showBitrate && member.file.bitrateKbps != null && member.file.bitrateKbps > 0) {
            append(" · ${member.file.bitrateKbps} kbps")
        }
        if (showDate && member.file.modifiedMs > 0L) {
            append(" · ${Formatters.formatDate(member.file.modifiedMs)}")
        }
    }
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                ThumbnailImage(
                    file = member.file,
                    size = 128.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                when (badgeStyle) {
                    com.example.data.settings.CleanBadgeStyle.PILL -> {
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = accent.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    com.example.data.settings.CleanBadgeStyle.OUTLINE -> {
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = label,
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    com.example.data.settings.CleanBadgeStyle.DOT -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .size(12.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(accent)
                        )
                    }
                }
            }
            Text(
                text = member.file.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaLine,
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (member.recommendedKeep) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.dup_deck_recommended_label),
                        fontSize = 10.sp,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
