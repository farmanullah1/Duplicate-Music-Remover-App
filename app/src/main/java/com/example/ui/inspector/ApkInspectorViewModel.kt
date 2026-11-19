package com.example.ui.inspector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.inspector.ApkAndDownloadInspector
import com.example.data.inspector.ApkDownloadSnapshot
import com.example.data.inspector.ApkInspectItem
import com.example.data.inspector.OldDownloadItem
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

enum class ApkInspectorFilter(val label: String) {
    ALL("All"),
    DUPLICATE_VERSIONS("Old Versions"),
    CORRUPT("Corrupt"),
    OLD_DOWNLOADS("Old Downloads")
}

data class InspectorSummary(
    val freedBytes: Long,
    val count: Int,
    val totalFreedBytes: Long,
    val unlockedMilestone: SavingsMilestone?
)

class ApkInspectorViewModel(
    private val inspector: ApkAndDownloadInspector,
    private val settingsRepository: SettingsRepository,
    private val trashUseCase: TrashUseCase,
    private val statsRepository: StatsRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _snapshot = MutableStateFlow<ApkDownloadSnapshot?>(null)
    val snapshot: StateFlow<ApkDownloadSnapshot?> = _snapshot.asStateFlow()

    private val _filter = MutableStateFlow(ApkInspectorFilter.ALL)
    val filter: StateFlow<ApkInspectorFilter> = _filter.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _summary = MutableStateFlow<InspectorSummary?>(null)
    val summary: StateFlow<InspectorSummary?> = _summary.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _errorState.value = null
            _isLoading.value = true
            try {
                val settings = settingsRepository.flow.first()
                _snapshot.value = inspector.inspect(settings)
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not inspect APKs & Downloads", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Inspector Error", e.localizedMessage ?: "Failed")
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun setFilter(filter: ApkInspectorFilter) {
        _filter.value = filter
    }

    fun resetFilter() {
        _filter.value = ApkInspectorFilter.ALL
    }

    fun toggleSelection(path: String) {
        val current = _selectedPaths.value.toMutableSet()
        if (path in current) current.remove(path) else current.add(path)
        _selectedPaths.value = current
    }

    fun selectAllSupersededAndCorrupt() {
        val snap = _snapshot.value ?: return
        val autoPaths = snap.apks
            .filter { it.isSupersededDuplicate || it.isCorrupt }
            .map { it.path }
            .toSet()
        _selectedPaths.value = autoPaths
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun trashSelected(onMessage: (String) -> Unit) {
        val paths = _selectedPaths.value
        val snap = _snapshot.value ?: return
        if (paths.isEmpty()) return

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val apkMedia = snap.apks.filter { it.path in paths }.map { it.toMediaFile() }
                val dlMedia = snap.oldDownloads.filter { it.path in paths }.map { it.toMediaFile() }
                val allMedia = apkMedia + dlMedia
                if (allMedia.isEmpty()) return@launch

                val res = trashUseCase.trashFromGroups(mapOf(0L to allMedia))
                _selectedPaths.value = emptySet()
                statsRepository.refresh()

                val statsSnap = statsRepository.snapshot()
                val curSettings = settingsRepository.flow.first()
                val newly = SavingsMilestones.newlyUnlocked(statsSnap.totalFreedBytes, curSettings.unlockedMilestones)
                if (newly.isNotEmpty()) {
                    settingsRepository.update {
                        it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                    }
                }

                if (res.succeeded.isNotEmpty()) {
                    _summary.value = InspectorSummary(
                        freedBytes = res.bytes,
                        count = res.succeeded.size,
                        totalFreedBytes = statsSnap.totalFreedBytes,
                        unlockedMilestone = newly.lastOrNull()
                    )
                    onMessage("Moved ${res.succeeded.size} items to Recycle Bin")
                } else if (res.failed.isNotEmpty()) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "APK move had failures", res.failed.first())
                    onMessage("Could not move: ${res.failed.first()}")
                }
                refresh()
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed removing selected APKs", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Move Failed", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onMessage(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun dismissSummary() {
        _summary.value = null
    }
}

private fun ApkInspectItem.toMediaFile(): MediaFile = MediaFile(
    path = path,
    name = fileName,
    sizeBytes = sizeBytes,
    modifiedMs = modifiedMs,
    category = MediaCategory.APK,
    mime = "application/vnd.android.package-archive",
    extension = File(path).extension
)

private fun OldDownloadItem.toMediaFile(): MediaFile = MediaFile(
    path = path,
    name = fileName,
    sizeBytes = sizeBytes,
    modifiedMs = modifiedMs,
    category = MediaCategory.OTHER,
    mime = null,
    extension = extension.lowercase()
)
