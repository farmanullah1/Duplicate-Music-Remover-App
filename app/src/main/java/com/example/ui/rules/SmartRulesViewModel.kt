package com.example.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleExecuteOutcome
import com.example.data.rules.SmartRuleMatchResult
import com.example.data.rules.SmartRulesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

typealias SmartCleanRulesViewModel = SmartRulesViewModel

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
