package com.example.ui.history

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.CleanupHistoryEntity
import com.example.data.report.StorageReportExporter
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.RollbackResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class HistoryToolFilter(val sourceKey: String?, val label: String) {
    ALL(null, "All Runs"),
    SMART_CLEAN("SMART_CLEAN", "Smart Clean"),
    DOWNLOADS("DOWNLOADS_ORGANIZER", "Downloads"),
    PHOTO_AUDIT("PHOTO_AUDIT", "Photo Audit"),
    DUPLICATES("DUPLICATES", "Duplicates")
}

class CleanupHistoryViewModel(
    private val repository: CleanupHistoryRepository,
    private val diagnostics: DiagnosticsLogger? = null,
    private val storageReportExporter: StorageReportExporter? = null
) : ViewModel() {

    val history: StateFlow<List<CleanupHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val netFreedBytes: StateFlow<Long> = repository.netFreedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val netDiskReclaimedBytes: StateFlow<Long> = repository.netDiskReclaimedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _selectedFilter = MutableStateFlow(HistoryToolFilter.ALL)
    val selectedFilter: StateFlow<HistoryToolFilter> = _selectedFilter.asStateFlow()

    private val _rollingBackId = MutableStateFlow<Long?>(null)
    val rollingBackId: StateFlow<Long?> = _rollingBackId.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun setFilter(filter: HistoryToolFilter) {
        _selectedFilter.value = filter
    }

    fun clearError() {
        _errorState.value = null
    }

    fun rollbackRun(entryId: Long, onResult: (RollbackResult) -> Unit) {
        if (_rollingBackId.value != null) return
        viewModelScope.launch {
            _rollingBackId.value = entryId
            try {
                val res = repository.rollbackRun(entryId)
                onResult(res)
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Rollback failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Rollback Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onResult(RollbackResult(0, 0, err.message))
            } finally {
                _rollingBackId.value = null
            }
        }
    }

    fun exportReport(context: Context, uri: Uri, isPdf: Boolean, onDone: (String) -> Unit) {
        val exporter = storageReportExporter ?: run {
            onDone("Report exporter unavailable")
            return
        }
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = exporter.buildSnapshot()
                val res = if (isPdf) {
                    exporter.writePdfToUri(context, uri, snapshot)
                } else {
                    exporter.writeCsvToUri(context, uri, snapshot)
                }
                res.onSuccess {
                    onDone(if (isPdf) "Exported PDF storage report" else "Exported CSV storage report")
                }.onFailure { err ->
                    val uiErr = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Report export failed", err)
                        ?: UiError(DiagnosticsSubsystem.STORAGE, "Export Failed", err.localizedMessage ?: "Export failed")
                    _errorState.value = uiErr
                    onDone(uiErr.message)
                }
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareReport(context: Context, isPdf: Boolean, onReady: (File?, String) -> Unit) {
        val exporter = storageReportExporter ?: run {
            onReady(null, "Report exporter unavailable")
            return
        }
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = exporter.buildSnapshot()
                val file = exporter.createShareFile(context, isPdf, snapshot)
                onReady(file, if (isPdf) "application/pdf" else "text/csv")
            } catch (e: Exception) {
                val uiErr = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Report share failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Share Failed", e.localizedMessage ?: "Share failed")
                _errorState.value = uiErr
                onReady(null, uiErr.message)
            } finally {
                _isExporting.value = false
            }
        }
    }
}
