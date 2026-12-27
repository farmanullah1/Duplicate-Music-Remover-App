package com.example.ui.rules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.SmartRuleMatchResult
import com.example.data.settings.AppSettings
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PendingRuleDigestCard(
    settings: AppSettings,
    isBusy: Boolean,
    onApproveSafe: () -> Unit,
    onReviewPermanent: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("rules_pending_digest_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = if (settings.pendingRuleDigestPermanentCount > 0) Warning else MaterialTheme.colorScheme.primary,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rules_digest_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            R.string.rules_digest_subtitle,
                            settings.pendingRuleDigestRuleCount.coerceAtLeast(1),
                            settings.pendingRuleDigestTotalCount,
                            Formatters.formatBytes(settings.pendingRuleDigestTotalBytes)
                        ),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (settings.pendingRuleDigestAtMs > 0L) {
                        Text(
                            text = stringResource(
                                R.string.rules_digest_updated,
                                Formatters.formatDate(settings.pendingRuleDigestAtMs)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (settings.pendingRuleDigestSafeCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Success,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.rules_digest_safe_line,
                            settings.pendingRuleDigestSafeCount,
                            Formatters.formatBytes(settings.pendingRuleDigestSafeBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (settings.pendingRuleDigestPermanentCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = Danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.rules_digest_perm_line,
                            settings.pendingRuleDigestPermanentCount,
                            Formatters.formatBytes(settings.pendingRuleDigestPermanentBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Danger
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (settings.pendingRuleDigestSafeCount > 0) {
                    Button(
                        onClick = onApproveSafe,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rules_digest_approve_safe_btn")
                    ) {
                        Text(stringResource(R.string.rules_digest_approve_safe), maxLines = 1)
                    }
                }
                if (settings.pendingRuleDigestPermanentCount > 0) {
                    OutlinedButton(
                        onClick = onReviewPermanent,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                        border = BorderStroke(1.dp, Danger.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rules_digest_review_perm_btn")
                    ) {
                        Text(stringResource(R.string.rules_digest_review_perm), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("rules_digest_dismiss_btn")
                ) {
                    Text(stringResource(R.string.action_dismiss), maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun RuleMatchedFilesContent(
    rule: SmartRuleEntity,
    matchResult: SmartRuleMatchResult,
    isBusy: Boolean,
    onRunRule: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)
    val nowMs = remember(matchResult) { System.currentTimeMillis() }
    val visibleFiles = remember(matchResult) { matchResult.matchedFiles.take(100) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconBadge(Icons.Rounded.Visibility, MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.rules_matches_sheet_title, matchResult.matchedFiles.size),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(
                        R.string.rules_matches_sheet_subtitle,
                        rule.name,
                        Formatters.formatBytes(matchResult.totalBytes),
                        action.label
                    ),
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(visibleFiles, key = { it.path }) { file ->
                val ageDays = ((nowMs - file.modifiedMs).coerceAtLeast(0L) / 86_400_000L).toInt()
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = file.folder.ifBlank { file.path },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatBytes(file.sizeBytes),
                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.rules_matches_age_days, ageDays),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (matchResult.matchedFiles.size > visibleFiles.size) {
            Text(
                text = stringResource(R.string.rules_matches_showing_cap, visibleFiles.size, matchResult.matchedFiles.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (onDismiss != null) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_close), maxLines = 1)
                }
            }
            Button(
                onClick = onRunRule,
                enabled = !isBusy && matchResult.matchedFiles.isNotEmpty(),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = if (action == RuleActionType.DELETE_PERMANENT) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .weight(if (onDismiss != null) 1.3f else 1f)
                    .heightIn(min = 48.dp)
                    .testTag("rule_matches_run_btn")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.action_clean_now), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleMatchedFilesSheet(
    rule: SmartRuleEntity,
    matchResult: SmartRuleMatchResult,
    isBusy: Boolean,
    onRunRule: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("rule_matches_sheet")
    ) {
        RuleMatchedFilesContent(
            rule = rule,
            matchResult = matchResult,
            isBusy = isBusy,
            onRunRule = onRunRule,
            onDismiss = onDismiss,
            modifier = Modifier
                .padding(Spacing.lg)
                .navigationBarsPadding()
        )
    }
}
