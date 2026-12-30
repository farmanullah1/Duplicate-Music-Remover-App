package com.example.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.ApprovedSafeRulesResult
import com.example.data.rules.RuleExecuteOutcome
import com.example.data.rules.RulePreviewDigest
import com.example.data.rules.SmartRuleMatchResult
import com.example.data.rules.SmartRulesRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

typealias SmartCleanRulesViewModel = SmartRulesViewModel

class SmartRulesViewModel(
    private val repository: SmartRulesRepository,
    private val diagnostics: DiagnosticsLogger? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val recycleBinManager: RecycleBinManager? = null
) : ViewModel() {

    val settings: StateFlow<AppSettings> = (settingsRepository?.flow ?: flowOf(AppSettings()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val rules: StateFlow<List<SmartRuleEntity>> = repository.rulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _previews = MutableStateFlow<Map<Long, SmartRuleMatchResult>>(emptyMap())
    val previews: StateFlow<Map<Long, SmartRuleMatchResult>> = _previews.asStateFlow()

    private val _draftPreview = MutableStateFlow<SmartRuleMatchResult?>(null)
    val draftPreview: StateFlow<SmartRuleMatchResult?> = _draftPreview.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    init {
        viewModelScope.launch {
            try {
                repository.ensureDefaultsSeeded()
                refreshPreviews()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Failed loading Smart Rules", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Smart Rules Error", e.localizedMessage ?: "Failed to load rules")
            }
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
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not preview Smart Rules", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Preview Failed", e.localizedMessage ?: "Failed to preview rules")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun previewDraft(rule: SmartRuleEntity) {
        viewModelScope.launch {
            try {
                _draftPreview.value = repository.previewRule(rule)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not preview rule draft", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Draft Preview Failed", e.localizedMessage ?: "Preview failed")
            }
        }
    }

    fun saveRule(rule: SmartRuleEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val savedId = repository.saveRule(rule)
                val saved = rule.copy(id = savedId)
                val preview = repository.previewRule(saved)
                _previews.value = _previews.value + (savedId to preview)
                onSaved()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Could not save Smart Rule", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Save Rule Failed", e.localizedMessage ?: "Failed to save rule")
            }
        }
    }

    fun toggleRule(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            try {
                repository.toggleRule(id, enabled)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Could not update rule state", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Update Failed", e.localizedMessage ?: "Failed to toggle rule")
            }
        }
    }

    fun setAutoCleanIncluded(id: Long, included: Boolean) {
        viewModelScope.launch {
            try {
                repository.setAutoCleanIncluded(id, included)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Could not update auto-clean rule setting", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Update Failed", e.localizedMessage ?: "Failed to update rule")
            }
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            try {
                repository.deleteRule(id)
                _previews.value = _previews.value - id
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Could not delete Smart Rule", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Delete Failed", e.localizedMessage ?: "Failed to delete rule")
            }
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
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Smart Rule execution failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Rule Execution Failed", e.localizedMessage ?: "Execution failed")
                _errorState.value = err
                onDone(
                    RuleExecuteOutcome(
                        matchedCount = 0,
                        movedOrDeletedCount = 0,
                        bytesProcessed = 0L,
                        failedCount = 1,
                        message = err.message
                    )
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setRequirePreviewApproval(required: Boolean) {
        val repo = settingsRepository ?: return
        viewModelScope.launch {
            repo.update { it.copy(autoCleanRequireRuleApproval = required) }
        }
    }

    fun setRequiresCharging(required: Boolean, context: android.content.Context? = null) {
        val repo = settingsRepository
        viewModelScope.launch {
            repo?.update { it.copy(smartCleanRequiresCharging = required) }
            if (context != null) {
                com.example.SafaiApp.rescheduleAutoClean(context, required)
            }
        }
    }

    fun runAutoCleanPreviewDigest(onDone: (RulePreviewDigest) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val digest = repository.buildAutoCleanDigest(persist = true)
                _previews.value = _previews.value + digest.previewsByRuleId
                onDone(digest)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not preview weekly rules", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Preview Failed", e.localizedMessage ?: "Failed to preview rules")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun approveSafeRulesDigest(digestId: Long, onDone: (ApprovedSafeRulesResult) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = repository.executeApprovedSafeRules(digestId)
                val refreshed = HashMap<Long, SmartRuleMatchResult>()
                for (rule in rules.value) {
                    refreshed[rule.id] = repository.previewRule(rule)
                }
                _previews.value = refreshed
                onDone(result)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Safe rule approval failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Approval Failed", e.localizedMessage ?: "Could not run safe rules")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun dismissPendingDigest(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.dismissPendingDigest()
            onDone()
        }
    }

    fun undoTrash(ids: List<Long>, onDone: (Int) -> Unit) {
        val manager = recycleBinManager ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val res = manager.restore(ids)
                onDone(res.restored)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Undo restore failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Undo Failed", e.localizedMessage ?: "Restore failed")
            }
        }
    }
}
