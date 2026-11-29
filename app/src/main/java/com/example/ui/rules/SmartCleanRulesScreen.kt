package com.example.ui.rules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleExecuteOutcome
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRuleMatchResult
import com.example.data.rules.SmartRulesRepository
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatDocument
import com.example.ui.theme.Danger
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SmartRulesViewModel(
    private val repository: SmartRulesRepository
) : ViewModel() {

    val rules: StateFlow<List<SmartRuleEntity>> = repository.rulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _previews = MutableStateFlow<Map<Long, SmartRuleMatchResult>>(emptyMap())
    val previews: StateFlow<Map<Long, SmartRuleMatchResult>> = _previews.asStateFlow()

    private val _draftPreview = MutableStateFlow<SmartRuleMatchResult?>(null)
    val draftPreview: StateFlow<SmartRuleMatchResult?> = _draftPreview.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
            refreshPreviews()
        }
    }

    fun refreshPreviews() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val map = HashMap<Long, SmartRuleMatchResult>()
                for (rule in rules.value) {
                    map[rule.id] = repository.previewRule(rule)
                }
                _previews.value = map
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun previewDraft(rule: SmartRuleEntity) {
        viewModelScope.launch {
            _draftPreview.value = repository.previewRule(rule)
        }
    }

    fun saveRule(rule: SmartRuleEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val savedId = repository.saveRule(rule)
            val saved = rule.copy(id = savedId)
            val preview = repository.previewRule(saved)
            _previews.value = _previews.value + (savedId to preview)
            onSaved()
        }
    }

    fun toggleRule(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleRule(id, enabled)
        }
    }

    fun setAutoCleanIncluded(id: Long, included: Boolean) {
        viewModelScope.launch {
            repository.setAutoCleanIncluded(id, included)
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            repository.deleteRule(id)
            _previews.value = _previews.value - id
        }
    }

    fun executeRule(rule: SmartRuleEntity, onDone: (RuleExecuteOutcome) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val outcome = repository.executeRule(rule)
                val updated = repository.previewRule(rule)
                _previews.value = _previews.value + (rule.id to updated)
                onDone(outcome)
            } finally {
                _isBusy.value = false
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCleanRulesScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SmartRulesViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SmartRulesViewModel(c.smartRulesRepository)
        })
    }
) {
    val haptics = rememberSafaiHaptics()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val draftPreview by viewModel.draftPreview.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var editingRule by remember { mutableStateOf<SmartRuleEntity?>(null) }
    var showBuilderSheet by remember { mutableStateOf(false) }

    LaunchedEffect(rules.size) {
        if (rules.isNotEmpty() && previews.isEmpty()) {
            viewModel.refreshPreviews()
        }
    }

    SafaiScreenScaffold(
        title = "Smart Clean Rules",
        subtitle = "${rules.count { it.enabled }} active · dry-run preview before clean",
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.refreshPreviews()
                },
                enabled = !isBusy,
                modifier = Modifier.size(48.dp).testTag("rules_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh rule matches")
            }
        },
        modifier = modifier
    ) { contentModifier ->
        Box(modifier = contentModifier.fillMaxSize()) {
        if (rules.isEmpty() && !isBusy) {
            EmptyState(
                icon = Icons.Rounded.AutoFixHigh,
                title = "No Smart Rules Yet",
                message = "Create automated age, size, and folder cleanup rules with live match previews.",
                actionLabel = "Create Rule",
                onAction = {
                    editingRule = null
                    showBuilderSheet = true
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                contentPadding = PaddingValues(top = Spacing.xs, bottom = 96.dp)
            ) {
                item {
                    SafaiCard(tonal = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconBadge(Icons.Rounded.AutoFixHigh, CatDocument, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Rule Automation",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Every rule respects your Protected Folders allowlist and shows a live match preview before cleaning.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }

                items(rules, key = { it.id }) { rule ->
                    val match = previews[rule.id]
                    val matchCount = match?.matchedFiles?.size ?: rule.lastMatchCount
                    val matchBytes = match?.totalBytes ?: rule.lastMatchedBytes
                    val source = runCatching { RuleSourceType.valueOf(rule.sourceType) }.getOrDefault(RuleSourceType.DOWNLOADS)
                    val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)

                    SafaiCard(
                        tonal = false,
                        modifier = Modifier.fillMaxWidth().testTag("rule_card_${rule.id}"),
                        onClick = {
                            editingRule = rule
                            showBuilderSheet = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${source.label} · Age >= ${rule.minAgeDays}d · Min ${rule.minSizeMb} MB" +
                                        if (rule.nameContains.isNotBlank()) " · \"${rule.nameContains}\"" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { enabled ->
                                    haptics.tap()
                                    viewModel.toggleRule(rule.id, enabled)
                                }
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SafetyBadgeChip(
                                text = "Matches $matchCount file(s) · ${Formatters.formatBytes(matchBytes)}",
                                icon = Icons.Rounded.Visibility,
                                tint = if (matchCount > 0) MaterialTheme.colorScheme.primary else Success
                            )
                            SafetyBadgeChip(
                                text = action.label,
                                tint = if (action == RuleActionType.DELETE_PERMANENT) Danger else MaterialTheme.colorScheme.secondary
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilterChip(
                                selected = rule.includeInAutoClean,
                                onClick = {
                                    haptics.tap()
                                    viewModel.setAutoCleanIncluded(rule.id, !rule.includeInAutoClean)
                                },
                                label = { Text("Weekly Auto-Clean", fontSize = 11.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                colors = safaiFilterChipColors(),
                                border = safaiFilterChipBorder(rule.includeInAutoClean),
                                shape = RoundedCornerShape(10.dp)
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        haptics.warning()
                                        viewModel.deleteRule(rule.id)
                                        onShowSnackbar("Deleted rule \"${rule.name}\"")
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", tint = Danger, modifier = Modifier.size(18.dp))
                                }

                                Button(
                                    onClick = {
                                        haptics.snap()
                                        viewModel.executeRule(rule) { outcome ->
                                            onShowSnackbar("${outcome.message} (${Formatters.formatBytes(outcome.bytesProcessed)})")
                                        }
                                    },
                                    enabled = !isBusy && matchCount > 0,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.heightIn(min = 42.dp).testTag("rule_run_${rule.id}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run Now")
                                }
                            }
                        }
                    }
                }
            }
        }
            FloatingActionButton(
                onClick = {
                    haptics.tap()
                    editingRule = null
                    showBuilderSheet = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(Spacing.md)
                    .testTag("rules_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Smart Rule")
            }
        }
    }

    if (showBuilderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBuilderSheet = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            SmartRuleBuilderContent(
                initialRule = editingRule,
                previewResult = draftPreview,
                onPreviewRequested = { draft -> viewModel.previewDraft(draft) },
                onSave = { built ->
                    viewModel.saveRule(built) {
                        showBuilderSheet = false
                        onShowSnackbar("Saved Smart Rule \"${built.name}\"")
                    }
                },
                onCancel = { showBuilderSheet = false }
            )
        }
    }
}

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
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = if (initialRule == null) "New Smart Clean Rule" else "Edit Smart Rule",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Rule Name") },
            placeholder = { Text("${sourceType.label} > ${minAgeDays}d") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("rule_name_input")
        )

        Text("Target Source", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            RuleSourceType.entries.forEach { src ->
                val selected = src == sourceType
                FilterChip(
                    selected = selected,
                    onClick = { sourceType = src },
                    label = { Text(src.label) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("rule_source_${src.name}")
                )
            }
        }

        Text("Minimum Age", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(0 to "Any", 7 to "7d+", 14 to "14d+", 30 to "30d+", 60 to "60d+", 90 to "90d+").forEach { (days, label) ->
                val selected = minAgeDays == days
                FilterChip(
                    selected = selected,
                    onClick = { minAgeDays = days },
                    label = { Text(label) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        Text("Minimum File Size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(0 to "Any", 5 to "5 MB+", 25 to "25 MB+", 100 to "100 MB+").forEach { (mb, label) ->
                val selected = minSizeMb == mb
                FilterChip(
                    selected = selected,
                    onClick = { minSizeMb = mb },
                    label = { Text(label) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        OutlinedTextField(
            value = keyword,
            onValueChange = { keyword = it },
            label = { Text("Filename or path contains (optional)") },
            placeholder = { Text("e.g. backup, invoice, temp") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("rule_keyword_input")
        )

        Text("Cleanup Action", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            RuleActionType.entries.forEach { act ->
                val selected = act == actionType
                FilterChip(
                    selected = selected,
                    onClick = { actionType = act },
                    label = { Text(act.label) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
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
                    text = "Dry-run preview: Matches $count file(s) · ${Formatters.formatBytes(bytes)}",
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
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = { onSave(draftRule) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("rule_save_btn")
            ) {
                Text("Save Rule")
            }
        }
    }
}
