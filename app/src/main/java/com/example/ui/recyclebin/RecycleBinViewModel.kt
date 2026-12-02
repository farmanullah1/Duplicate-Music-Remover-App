package com.example.ui.recyclebin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.RecycleBinDao
import com.example.data.db.RecycleBinEntity
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.RestoreConflictPolicy
import com.example.data.trash.RestoreResult
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.SafeCleanupUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import android.net.Uri

data class RecycleBinUiState(
    val items: List<RecycleBinEntity> = emptyList(),
    val filteredItems: List<RecycleBinEntity> = emptyList(),
    val selectedCategory: MediaCategory? = null,
    val totalCount: Int = 0,
    val totalBytes: Long = 0L,
    val retentionDays: Int = 30,
    val selectedIds: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false,
    val isExporting: Boolean = false
)

class RecycleBinViewModel(
    private val recycleBinDao: RecycleBinDao,
    private val recycleBinManager: RecycleBinManager,
    private val settingsRepository: SettingsRepository,
    private val diagnostics: DiagnosticsLogger? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _isExporting = MutableStateFlow(false)
    private val _selectedCategory = MutableStateFlow<MediaCategory?>(null)
    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    val uiState: StateFlow<RecycleBinUiState> = combine(
        recycleBinDao.items(),
        recycleBinDao.count(),
        recycleBinDao.totalBytes(),
        settingsRepository.flow,
        _selectedIds,
        _isExporting,
        _selectedCategory
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val items = args[0] as List<RecycleBinEntity>
        val count = args[1] as Int
        val bytes = args[2] as Long
        val settings = args[3] as com.example.data.settings.AppSettings
        @Suppress("UNCHECKED_CAST")
        val selected = args[4] as Set<Long>
        val exporting = args[5] as Boolean
        val filterCat = args[6] as MediaCategory?
        val filtered = if (filterCat == null) items else items.filter { it.category == filterCat.name }
        RecycleBinUiState(
            items = items,
            filteredItems = filtered,
            selectedCategory = filterCat,
            totalCount = count,
            totalBytes = bytes,
            retentionDays = settings.trashRetentionDays,
            selectedIds = selected,
            isSelectionMode = selected.isNotEmpty(),
            isExporting = exporting
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        RecycleBinUiState()
    )

    fun setCategoryFilter(category: MediaCategory?) {
        _selectedCategory.value = category
    }

    fun resetFilters() {
        _selectedCategory.value = null
    }

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (id in current) current.remove(id) else current.add(id)
        _selectedIds.value = current
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun restore(
        ids: List<Long>,
        conflictPolicy: RestoreConflictPolicy = RestoreConflictPolicy.KEEP_BOTH_RENAME,
        onFinished: (RestoreResult) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val result = recycleBinManager.restore(ids, conflictPolicy)
                if (result.failed > 0 || result.skippedConflicts > 0) {
                    diagnostics?.logWarning(
                        DiagnosticsSubsystem.TRASH,
                        "${result.failed} failed, ${result.skippedConflicts} skipped conflict(s)",
                        "Restored ${result.restored} (renamed ${result.renamedConflicts})"
                    )
                }
                clearSelection()
                onFinished(result)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Restore failed", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Error", t.localizedMessage ?: "Failed")
                clearSelection()
                onFinished(RestoreResult(0, ids.size))
            }
        }
    }

    fun deletePermanent(ids: List<Long>, onFinished: () -> Unit) {
        viewModelScope.launch {
            try {
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    safePipeline.purgeRecycleBin(ids = ids, toolSource = "RECYCLE_BIN")
                } else {
                    recycleBinManager.deletePermanently(ids)
                }
                clearSelection()
                onFinished()
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Permanent deletion failed", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Delete Error", t.localizedMessage ?: "Failed")
                clearSelection()
                onFinished()
            }
        }
    }

    fun emptyBin(onFinished: () -> Unit) {
        viewModelScope.launch {
            try {
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    safePipeline.purgeRecycleBin(ids = null, toolSource = "RECYCLE_BIN")
                } else {
                    recycleBinManager.emptyBin()
                }
                clearSelection()
                onFinished()
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not empty Recycle Bin", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Empty Bin Error", t.localizedMessage ?: "Failed")
                clearSelection()
                onFinished()
            }
        }
    }

    fun exportToZip(destUri: Uri, ids: List<Long>?, onFinished: (Int, Long) -> Unit) {
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val result = recycleBinManager.exportToZip(destUri, ids)
                onFinished(result.first, result.second)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "ZIP backup export failed", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "ZIP Export Error", t.localizedMessage ?: "Failed")
                onFinished(0, 0L)
            } finally {
                _isExporting.value = false
            }
        }
    }
}
