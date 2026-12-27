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
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import com.example.ui.duplicates.DuplicatesViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

enum class ApkInspectorFilter(val label: String) {
    ALL("All"),
    OLD_DOWNLOADS("Downloads"),
    ARCHIVES("Archives"),
    DUPLICATE_DOWNLOADS("Duplicate DLs"),
    DUPLICATE_VERSIONS("Old APKs"),
    ALREADY_INSTALLED("Installed"),
    HIGH_RISK("High Risk"),
    CORRUPT("Corrupt APKs")
}

enum class DownloadAgeFilter(val label: String, val minDays: Int) {
    ANY("Any Age", 0),
    DAYS_7(">7d", 7),
    DAYS_30(">30d", 30),
    DAYS_90(">90d", 90)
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
    private val diagnostics: DiagnosticsLogger? = null,
    private val vaultRepository: VaultRepository? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _snapshot = MutableStateFlow<ApkDownloadSnapshot?>(null)
    val snapshot: StateFlow<ApkDownloadSnapshot?> = _snapshot.asStateFlow()

    private val _filter = MutableStateFlow(ApkInspectorFilter.ALL)
    val filter: StateFlow<ApkInspectorFilter> = _filter.asStateFlow()

    private val _ageFilter = MutableStateFlow(DownloadAgeFilter.ANY)
    val ageFilter: StateFlow<DownloadAgeFilter> = _ageFilter.asStateFlow()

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
                val raw = inspector.inspect(settings)
                val protected = settings.protectedFolders
                val filteredApks = if (protected.isEmpty()) raw.apks
                else raw.apks.filterNot { DuplicatesViewModel.isPathProtected(it.path, protected) }
                val filteredDownloads = if (protected.isEmpty()) raw.oldDownloads
                else raw.oldDownloads.filterNot { DuplicatesViewModel.isPathProtected(it.path, protected) }
                _snapshot.value = raw.copy(
                    apks = filteredApks,
                    oldDownloads = filteredDownloads,
                    duplicateApkBytes = filteredApks.filter { it.isSupersededDuplicate || it.isCorrupt }.sumOf { it.sizeBytes },
                    totalReclaimableBytes = filteredApks.sumOf { it.sizeBytes } + filteredDownloads.sumOf { it.sizeBytes },
                    archivesCount = filteredDownloads.count { it.isArchive },
                    duplicateDownloadsCount = filteredDownloads.count { it.isDuplicateDownload },
                    highRiskApkCount = filteredApks.count { it.riskLevel == com.example.data.inspector.ApkRiskLevel.HIGH },
                    installedApkCount = filteredApks.count {
                        it.installRelation == com.example.data.inspector.ApkInstallRelation.SAME_VERSION ||
                            it.installRelation == com.example.data.inspector.ApkInstallRelation.OLDER_THAN_INSTALLED
                    }
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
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

    fun setAgeFilter(ageFilter: DownloadAgeFilter) {
        _ageFilter.value = ageFilter
    }

    fun resetFilter() {
        _filter.value = ApkInspectorFilter.ALL
        _ageFilter.value = DownloadAgeFilter.ANY
    }

    fun toggleSelection(path: String) {
        val current = _selectedPaths.value.toMutableSet()
        if (path in current) current.remove(path) else current.add(path)
        _selectedPaths.value = current
    }

    fun setSelected(path: String, selected: Boolean) {
        _selectedPaths.value = if (selected) _selectedPaths.value + path else _selectedPaths.value - path
    }

    fun selectAllVisible(paths: Collection<String>) {
        _selectedPaths.value = paths.toSet()
    }

    fun selectAllSupersededAndCorrupt() {
        val snap = _snapshot.value ?: return
        val autoPaths = (
            snap.apks
                .filter { it.isSupersededDuplicate || it.isCorrupt }
                .map { it.path } +
                snap.oldDownloads
                    .filter { it.isDuplicateDownload }
                    .map { it.path }
            ).toSet()
        _selectedPaths.value = autoPaths
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun ignoreFolder(folderPath: String, onDone: () -> Unit = {}) {
        if (folderPath.isBlank()) return
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders + folderPath) }
            val protected = settingsRepository.flow.first().protectedFolders
            _snapshot.value?.let { raw ->
                val filteredApks = raw.apks.filterNot { DuplicatesViewModel.isPathProtected(it.path, protected) }
                val filteredDownloads = raw.oldDownloads.filterNot { DuplicatesViewModel.isPathProtected(it.path, protected) }
                _snapshot.value = raw.copy(
                    apks = filteredApks,
                    oldDownloads = filteredDownloads,
                    duplicateApkBytes = filteredApks.filter { it.isSupersededDuplicate || it.isCorrupt }.sumOf { it.sizeBytes },
                    totalReclaimableBytes = filteredApks.sumOf { it.sizeBytes } + filteredDownloads.sumOf { it.sizeBytes },
                    archivesCount = filteredDownloads.count { it.isArchive },
                    duplicateDownloadsCount = filteredDownloads.count { it.isDuplicateDownload },
                    highRiskApkCount = filteredApks.count { it.riskLevel == com.example.data.inspector.ApkRiskLevel.HIGH },
                    installedApkCount = filteredApks.count {
                        it.installRelation == com.example.data.inspector.ApkInstallRelation.SAME_VERSION ||
                            it.installRelation == com.example.data.inspector.ApkInstallRelation.OLDER_THAN_INSTALLED
                    }
                )
                val validPaths = (filteredApks.map { it.path } + filteredDownloads.map { it.path }).toSet()
                _selectedPaths.value = _selectedPaths.value.intersect(validPaths)
            }
            onDone()
        }
    }

    fun undoIgnoreFolder(folderPath: String) {
        if (folderPath.isBlank()) return
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders - folderPath) }
            refresh()
        }
    }

    fun lockSelectedInVault(onMessage: (String) -> Unit) {
        val vault = vaultRepository ?: return
        val paths = _selectedPaths.value.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                var locked = 0
                for (path in paths) {
                    if (vault.importFromPath(path, deleteOriginal = true) is VaultImportResult.Success) {
                        locked++
                    }
                }
                _selectedPaths.value = emptySet()
                statsRepository.refresh()
                refresh()
                onMessage(
                    if (locked > 0) "Locked $locked item(s) into Private Vault"
                    else "Could not move selected items to Private Vault"
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                onMessage(e.localizedMessage ?: "Vault lock failed")
            } finally {
                _isBusy.value = false
            }
        }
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

                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "DOWNLOADS_ORGANIZER",
                        summaryTitle = "Downloads & Archives (${allMedia.size} file${if (allMedia.size == 1) "" else "s"})",
                        candidates = allMedia.map { CleanupCandidate(file = it) }
                    )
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

                    if (summary.succeededCount > 0) {
                        _summary.value = InspectorSummary(
                            freedBytes = summary.movedToTrashBytes,
                            count = summary.succeededCount,
                            totalFreedBytes = statsSnap.totalFreedBytes,
                            unlockedMilestone = newly.lastOrNull()
                        )
                        onMessage("Moved ${summary.succeededCount} items to Recycle Bin")
                    } else if (summary.failedMessages.isNotEmpty()) {
                        diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "APK move had failures", summary.failedMessages.first())
                        onMessage("Could not move: ${summary.failedMessages.first()}")
                    }
                    refresh()
                    return@launch
                }

                val res = trashUseCase.trashFromGroups(mapOf(0L to allMedia))
                _selectedPaths.value = emptySet()
                statsRepository.refresh()

                if (res.succeeded.isNotEmpty()) {
                    runCatching {
                        cleanupHistoryRepository?.recordRun(
                            toolSource = "DOWNLOADS_ORGANIZER",
                            summaryTitle = "Downloads & Archives (${res.succeeded.size} file${if (res.succeeded.size == 1) "" else "s"})",
                            itemCount = res.succeeded.size,
                            bytesFreed = res.bytes,
                            trashIds = res.succeeded.map { it.id },
                            sampleNames = res.succeeded.take(4).map { it.name },
                            movedToTrashBytes = res.bytes,
                            actionType = CleanupAction.MOVE_TO_TRASH.name
                        )
                    }
                }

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
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed removing selected items", e)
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

fun ApkInspectItem.toMediaFile(): MediaFile = MediaFile(
    path = path,
    name = fileName,
    sizeBytes = sizeBytes,
    modifiedMs = modifiedMs,
    category = MediaCategory.APK,
    mime = "application/vnd.android.package-archive",
    extension = File(path).extension
)

fun OldDownloadItem.toMediaFile(): MediaFile = MediaFile(
    path = path,
    name = fileName,
    sizeBytes = sizeBytes,
    modifiedMs = modifiedMs,
    category = if (isArchive) MediaCategory.ARCHIVE else MediaCategory.OTHER,
    mime = null,
    extension = extension.lowercase()
)

