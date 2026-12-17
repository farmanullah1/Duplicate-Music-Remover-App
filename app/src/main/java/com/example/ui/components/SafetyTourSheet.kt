package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Motion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

private data class SafetyTourStep(
    @param:StringRes val titleRes: Int,
    @param:StringRes val badgeRes: Int,
    @param:StringRes val descriptionRes: Int,
    @param:StringRes val detailBulletRes: Int,
    val icon: ImageVector,
    val accentRole: String
)

private val SAFETY_TOUR_STEPS = listOf(
    SafetyTourStep(
        titleRes = R.string.tour_step_1_title,
        badgeRes = R.string.tour_step_1_badge,
        descriptionRes = R.string.tour_step_1_desc,
        detailBulletRes = R.string.tour_step_1_bullet,
        icon = Icons.Rounded.VerifiedUser,
        accentRole = "primary"
    ),
    SafetyTourStep(
        titleRes = R.string.tour_step_2_title,
        badgeRes = R.string.tour_step_2_badge,
        descriptionRes = R.string.tour_step_2_desc,
        detailBulletRes = R.string.tour_step_2_bullet,
        icon = Icons.Rounded.RestoreFromTrash,
        accentRole = "success"
    ),
    SafetyTourStep(
        titleRes = R.string.tour_step_3_title,
        badgeRes = R.string.tour_step_3_badge,
        descriptionRes = R.string.tour_step_3_desc,
        detailBulletRes = R.string.tour_step_3_bullet,
        icon = Icons.Rounded.Preview,
        accentRole = "secondary"
    ),
    SafetyTourStep(
        titleRes = R.string.tour_step_4_title,
        badgeRes = R.string.tour_step_4_badge,
        descriptionRes = R.string.tour_step_4_desc,
        detailBulletRes = R.string.tour_step_4_bullet,
        icon = Icons.Rounded.Security,
        accentRole = "warning"
    )
)

@Composable
fun SafetyTourSheet(
    onFinish: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = SAFETY_TOUR_STEPS[stepIndex]

    val tint: Color = when (step.accentRole) {
        "success" -> Success
        "warning" -> Warning
        "secondary" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(GlassTokens.SheetCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("safety_tour_sheet")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SafetyBadgeChip(
                        text = stringResource(step.badgeRes),
                        icon = Icons.Rounded.Shield,
                        tint = tint,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("safety_tour_skip_btn")
                    ) {
                        Text(stringResource(R.string.action_skip))
                    }
                }

                val reduceMotion = LocalReduceMotion.current
                AnimatedContent(
                    targetState = stepIndex,
                    transitionSpec = {
                        val dur = if (reduceMotion) 0 else Motion.Short
                        fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                    },
                    label = "safety_tour_step"
                ) { idx ->
                    val current = SAFETY_TOUR_STEPS[idx]
                    val currentTint = when (current.accentRole) {
                        "success" -> Success
                        "warning" -> Warning
                        "secondary" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                .background(currentTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = current.icon,
                                contentDescription = null,
                                tint = currentTint,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = stringResource(current.titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(current.descriptionRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = currentTint,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = stringResource(current.detailBulletRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Step indicator dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SAFETY_TOUR_STEPS.indices.forEach { idx ->
                        val active = idx == stepIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(8.dp)
                                .width(if (active) 22.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stepIndex > 0) {
                        OutlinedButton(
                            onClick = { stepIndex-- },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("safety_tour_prev_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_back))
                        }
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }

                    val isLast = stepIndex == SAFETY_TOUR_STEPS.lastIndex
                    Button(
                        onClick = {
                            if (isLast) onFinish() else stepIndex++
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("safety_tour_next_btn")
                    ) {
                        Text(stringResource(if (isLast) R.string.tour_finish else R.string.action_next))
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isLast) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
