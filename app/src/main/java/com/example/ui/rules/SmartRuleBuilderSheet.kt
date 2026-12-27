package com.example.ui.rules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRuleMatchResult
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartRuleBuilderContent(
    initialRule: SmartRuleEntity?,
    previewResult: SmartRuleMatchResult?,
    onPreviewRequested: (SmartRuleEntity) -> Unit,
    onSave: (SmartRuleEntity) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(initialRule?.id) {
        mutableStateOf(initialRule?.name ?: "")
    }
    var sourceType by remember(initialRule?.id) {
        mutableStateOf(
            runCatching { RuleSourceType.valueOf(initialRule?.sourceType ?: "") }
                .getOrDefault(RuleSourceType.DOWNLOADS)
        )
    }
    var minAgeDays by remember(initialRule?.id) {
        mutableIntStateOf(initialRule?.minAgeDays ?: 30)
    }
    var minSizeMb by remember(initialRule?.id) {
        mutableIntStateOf(initialRule?.minSizeMb ?: 0)
    }
    var keyword by remember(initialRule?.id) {
        mutableStateOf(initialRule?.nameContains ?: "")
    }
    var actionType by remember(initialRule?.id) {
        mutableStateOf(
            runCatching { RuleActionType.valueOf(initialRule?.actionType ?: "") }
                .getOrDefault(RuleActionType.RECYCLE_BIN)
        )
    }

    val draftRule = SmartRuleEntity(
        id = initialRule?.id ?: 0L,
        name = name.ifBlank { "${sourceType.label} > ${minAgeDays}d" },
        sourceType = sourceType.name,
        minAgeDays = minAgeDays,
        minSizeMb = minSizeMb,
        nameContains = keyword.trim(),
        actionType = actionType.name,
        enabled = initialRule?.enabled ?: true,
        includeInAutoClean = initialRule?.includeInAutoClean ?: false,
        createdAtMs = initialRule?.createdAtMs ?: System.currentTimeMillis()
    )

    LaunchedEffect(sourceType, minAgeDays, minSizeMb, keyword) {
        onPreviewRequested(draftRule)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = stringResource(if (initialRule == null) R.string.rules_builder_title_new else R.string.rules_builder_title_edit),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.rules_builder_name_label)) },
            placeholder = { Text("${sourceType.label} > ${minAgeDays}d") },
            singleLine = true,
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            modifier = Modifier.fillMaxWidth().testTag("rule_name_input")
        )

        Text(stringResource(R.string.rules_builder_source_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            RuleSourceType.entries.forEach { src ->
                val selected = src == sourceType
                FilterChip(
                    selected = selected,
                    onClick = { sourceType = src },
                    label = { Text(src.label, maxLines = 1) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("rule_source_${src.name}")
                )
            }
        }

        Text(stringResource(R.string.rules_builder_age_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(0, 7, 14, 30, 60, 90).forEach { days ->
                val selected = minAgeDays == days
                val label = if (days == 0) stringResource(R.string.rules_builder_any) else stringResource(R.string.rules_builder_days_plus, days)
                FilterChip(
                    selected = selected,
                    onClick = { minAgeDays = days },
                    label = { Text(label, maxLines = 1) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Text(stringResource(R.string.rules_builder_size_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(0, 5, 25, 100).forEach { mb ->
                val selected = minSizeMb == mb
                val label = if (mb == 0) stringResource(R.string.rules_builder_any) else stringResource(R.string.rules_builder_mb_plus, mb)
                FilterChip(
                    selected = selected,
                    onClick = { minSizeMb = mb },
                    label = { Text(label, maxLines = 1) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        OutlinedTextField(
            value = keyword,
            onValueChange = { keyword = it },
            label = { Text(stringResource(R.string.rules_builder_keyword_label)) },
            placeholder = { Text(stringResource(R.string.rules_builder_keyword_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            modifier = Modifier.fillMaxWidth().testTag("rule_keyword_input")
        )

        Text(stringResource(R.string.rules_builder_action_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            RuleActionType.entries.forEach { act ->
                val selected = act == actionType
                FilterChip(
                    selected = selected,
                    onClick = { actionType = act },
                    label = { Text(act.label, maxLines = 1) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().testTag("rule_preview_badge")
        ) {
            Row(
                modifier = Modifier.padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                val count = previewResult?.matchedFiles?.size ?: 0
                val bytes = previewResult?.totalBytes ?: 0L
                Text(
                    text = stringResource(R.string.rules_builder_preview_badge, count, Formatters.formatBytes(bytes)),
                    style = MonoMetricStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = { onSave(draftRule) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("rule_save_btn")
            ) {
                Text(stringResource(R.string.rules_builder_save_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
