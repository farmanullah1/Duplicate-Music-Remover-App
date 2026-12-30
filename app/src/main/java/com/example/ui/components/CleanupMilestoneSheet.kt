package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MilestoneProgressCard(
    totalFreedBytes: Long,
    modifier: Modifier = Modifier
) {
    val eval = remember(totalFreedBytes) { SavingsMilestones.evaluate(totalFreedBytes) }
    val reduce = LocalReduceMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = eval.progressFraction,
        animationSpec = if (reduce) tween(0) else Motion.springBouncy(),
        label = "milestone_progress"
    )

    SafaiCard(tonal = true, modifier = modifier.testTag("milestone_progress_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.w22_total_space_reclaimed_c44c1),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedCounterText(
                    value = totalFreedBytes,
                    color = Gold400
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Gold400.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = "Savings Milestone",
                    tint = Gold400,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = eval.current?.title ?: "Starting Journey",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = if (eval.next != null) {
                    "${Formatters.formatBytes(eval.remainingToNextBytes)} to ${eval.next.title}"
                } else {
                    "All milestones unlocked!"
                },
                style = MonoMetricStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(6.dp))
        GlassProgressIndicator(progress = animatedProgress)

        if (eval.unlocked.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                eval.unlocked.takeLast(3).forEach { badge ->
                    SafetyBadgeChip(
                        text = badge.title,
                        icon = Icons.Rounded.AutoAwesome,
                        tint = Gold700
                    )
                }
            }
        }
    }
}

@Composable
fun CelebrationBurstOverlay(
    visible: Boolean,
    triggerKey: Any?,
    modifier: Modifier = Modifier
) {
    val reduce = LocalReduceMotion.current
    if (!visible || reduce) return
    val burst = remember(triggerKey) { Animatable(0f) }
    LaunchedEffect(triggerKey, visible) {
        if (visible) {
            burst.snapTo(0f)
            burst.animateTo(1f, animationSpec = tween(900, easing = FastOutSlowInEasing))
        }
    }
    val confettiPalette = listOf(
        MaterialTheme.colorScheme.primary,
        Gold400,
        Success,
        MaterialTheme.colorScheme.secondary,
        CatImage
    )
    Canvas(
        modifier = modifier.testTag("celebration_burst_overlay")
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val progress = burst.value
        if (progress > 0f && progress < 1f) {
            val particles = 20
            for (i in 0 until particles) {
                val angle = (i.toFloat() / particles) * 6.283185f
                val radius = (32f + (i % 3) * 28f) * progress * 2.1f
                val x = cx + cos(angle) * radius
                val y = cy + sin(angle) * radius
                val color = confettiPalette[i % confettiPalette.size].copy(alpha = 1f - progress)
                drawCircle(
                    color = color,
                    radius = (4.dp.toPx()) * (1f - progress * 0.5f),
                    center = Offset(x, y)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanupSummaryMilestoneSheet(
    freedThisRunBytes: Long,
    filesCleanedCount: Int,
    totalFreedBytes: Long,
    unlockedMilestone: SavingsMilestone?,
    onDismiss: () -> Unit
) {
    val haptics = rememberSafaiHaptics()
    val reduce = LocalReduceMotion.current
    val cardScale = remember { Animatable(if (reduce) 1f else 0.85f) }

    LaunchedEffect(freedThisRunBytes) {
        haptics.celebrate()
        if (!reduce) {
            cardScale.animateTo(1f, animationSpec = Motion.springBouncy())
        } else {
            cardScale.snapTo(1f)
        }
    }

    val eval = remember(totalFreedBytes) { SavingsMilestones.evaluate(totalFreedBytes) }

    GlassBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md)
        ) {
            CelebrationBurstOverlay(
                visible = true,
                triggerKey = freedThisRunBytes,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .scale(cardScale.value)
                    .testTag("cleanup_milestone_sheet"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                IconBadge(Icons.Rounded.CheckCircle, Success, size = 68.dp)

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.w22_cleanup_complete_2bae5),
                        style = MaterialTheme.typography.titleMedium,
                        color = Success,
                        fontWeight = FontWeight.Bold
                    )
                    AnimatedCounterText(
                        value = freedThisRunBytes,
                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (filesCleanedCount > 0) {
                        Text(
                            text = "$filesCleanedCount items handled safely",
                            style = MonoMetricStyle.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (unlockedMilestone != null) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = Gold400.copy(alpha = 0.16f),
                        border = BorderStroke(1.5.dp, Gold400.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            IconBadge(Icons.Rounded.EmojiEvents, Gold400, size = 44.dp)
                            Column {
                                Text(
                                    text = "Milestone Unlocked · ${unlockedMilestone.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = unlockedMilestone.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.w22_lifetime_savings_a97b2),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = Formatters.formatBytes(totalFreedBytes),
                                style = MonoMetricStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        GlassProgressIndicator(progress = eval.progressFraction)
                        Text(
                            text = if (eval.next != null) {
                                "${Formatters.formatBytes(eval.remainingToNextBytes)} left until ${eval.next.title}"
                            } else {
                                "Maximum milestone achieved!"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start
                        )
                    }
                }

                PrimaryButton(
                    text = "Done",
                    onClick = {
                        haptics.tap()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("milestone_done_btn")
                )
            }
        }
    }
}
