package com.example.ui.recyclebin

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.StringResolver
import com.example.core.UiError
import com.example.data.db.RecycleBinDao
import com.example.data.db.RecycleBinEntity
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.RestoreConflictPolicy
import com.example.data.trash.RestoreResult
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.SafeCleanupUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

const val RECYCLE_EXPIRING_SOON_DAYS = 3

enum class RecycleBinSort {
    EXPIRING_SOON,
    NEWEST,
    LARGEST,
    NAME
}

fun computeRecycleDaysLeft(
    deletedAtMs: Long,
    retentionDays: Int,
    nowMs: Long = System.currentTimeMillis()
): Int {
    val elapsedMs = (nowMs - deletedAtMs).coerceAtLeast(0L)
    val daysAgo = TimeUnit.MILLISECONDS.toDays(elapsedMs).toInt()
    return (retentionDays - daysAgo).coerceAtLeast(0)
}

fun filterAndSortRecycleItems(
    items: List<RecycleBinEntity>,
    retentionDays: Int,
    selectedCategory: MediaCategory?,
    searchQuery: String,
    sort: RecycleBinSort,
    expiringOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): List<RecycleBinEntity> {
    val normalizedQuery = searchQuery.trim().lowercase()
    val filtered = items.filter { item ->
        val matchesCat = selectedCategory == null || item.category == selectedCategory.name
        val matchesQuery = normalizedQuery.isEmpty() ||
            item.name.lowercase().contains(normalizedQuery) ||
            item.originalPath.lowercase().contains(normalizedQuery)
        val matchesExpiry = !expiringOnly ||
            computeRecycleDaysLeft(item.deletedAt, retentionDays, nowMs) <= RECYCLE_EXPIRING_SOON_DAYS
        matchesCat && matchesQuery && matchesExpiry
    }
    return when (sort) {
        RecycleBinSort.EXPIRING_SOON -> filtered.sortedWith(
            compareBy<RecycleBinEntity> { computeRecycleDaysLeft(it.deletedAt, retentionDays, nowMs) }
                .thenBy { it.deletedAt }
        )
        RecycleBinSort.NEWEST -> filtered.sortedByDescending { it.deletedAt }
        RecycleBinSort.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
        RecycleBinSort.NAME -> filtered.sortedBy { it.name.lowercase() }
    }
}

private data class RecycleBinFilterState(
    val selectedCategory: MediaCategory? = null,
    val searchQuery: String = "",
    val sort: RecycleBinSort = RecycleBinSort.EXPIRING_SOON,
    val expiringOnly: Boolean = false
)

data class RecycleBinUiState(
    val items: List<RecycleBinEntity> = emptyList(),
    val filteredItems: List<RecycleBinEntity> = emptyList(),
    val selectedCategory: MediaCategory? = null,
    val searchQuery: String = "",
    val sort: RecycleBinSort = RecycleBinSort.EXPIRING_SOON,
    val expiringOnly: Boolean = false,
    val expiringCount: Int = 0,
    val expiringBytes: Long = 0L,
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
    private val safeCleanupUseCase: SafeCleanupUseCase? = null,
    private val stringResolver: StringResolver? = null
) : ViewModel() {

    private fun text(@StringRes resId: Int, fallback: String): String =
        stringResolver?.get(resId) ?: fallback

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _isExporting = MutableStateFlow(false)
    private val _filterState = MutableStateFlow(RecycleBinFilterState())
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
        _filterState
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val items = args[0] as List<RecycleBinEntity>
        val count = args[1] as Int
        val bytes = args[2] as Long
        val settings = args[3] as com.example.data.settings.AppSettings
        @Suppress("UNCHECKED_CAST")
        val selected = args[4] as Set<Long>
        val exporting = args[5] as Boolean
        val filter = args[6] as RecycleBinFilterState
        val nowMs = System.currentTimeMillis()

        val expiringItems = items.filter {
            computeRecycleDaysLeft(it.deletedAt, settings.trashRetentionDays, nowMs) <= RECYCLE_EXPIRING_SOON_DAYS
        }
        val filtered = filterAndSortRecycleItems(
            items = items,
            retentionDays = settings.trashRetentionDays,
            selectedCategory = filter.selectedCategory,
            searchQuery = filter.searchQuery,
            sort = filter.sort,
            expiringOnly = filter.expiringOnly,
            nowMs = nowMs
        )
        RecycleBinUiState(
            items = items,
            filteredItems = filtered,
            selectedCategory = filter.selectedCategory,
            searchQuery = filter.searchQuery,
            sort = filter.sort,
            expiringOnly = filter.expiringOnly,
            expiringCount = expiringItems.size,
            expiringBytes = expiringItems.sumOf { it.sizeBytes },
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
        _filterState.update { it.copy(selectedCategory = category) }
    }

    fun setSearchQuery(query: String) {
        _filterState.update { it.copy(searchQuery = query) }
    }

    fun setSort(sort: RecycleBinSort) {
        _filterState.update { it.copy(sort = sort) }
    }

    fun setExpiringOnly(enabled: Boolean) {
        _filterState.update { it.copy(expiringOnly = enabled) }
    }

    fun resetFilters() {
        _filterState.value = RecycleBinFilterState()
    }

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (id in current) current.remove(id) else current.add(id)
        _selectedIds.value = current
    }

    fun selectAllVisible(ids: List<Long>) {
        _selectedIds.value = ids.toSet()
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
                if (t is CancellationException) throw t
                val msg = text(R.string.vm_recycle_restore_failed, "Restore failed")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, msg, t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, text(R.string.vm_recycle_restore_error_title, "Restore Error"), t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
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
                if (t is CancellationException) throw t
                val msg = text(R.string.vm_recycle_delete_failed, "Permanent deletion failed")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, msg, t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, text(R.string.vm_recycle_delete_error_title, "Delete Error"), t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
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
                if (t is CancellationException) throw t
                val msg = text(R.string.vm_recycle_empty_failed, "Could not empty Recycle Bin")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, msg, t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, text(R.string.vm_recycle_empty_error_title, "Empty Bin Error"), t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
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
                if (t is CancellationException) throw t
                val msg = text(R.string.vm_recycle_zip_failed, "ZIP backup export failed")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, msg, t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, text(R.string.vm_recycle_zip_error_title, "ZIP Export Error"), t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
                onFinished(0, 0L)
            } finally {
                _isExporting.value = false
            }
        }
    }
}
