package com.example.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ScanCheckpointDao
import com.example.data.db.ScanCheckpointEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrDao
import com.example.data.db.ScreenshotOcrEntity
import com.example.data.repository.FileRepository
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.repository.toMediaFile
import com.example.core.StorageAccess
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.FontScalePreset
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.SettingsRepository
import com.example.data.settings.ThemeMode
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import com.example.data.ai.AiCleanupAdvice
import com.example.data.ai.ClutterSummarySnapshot
import com.example.data.ai.GeminiAdvisorService
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.domain.usecase.BatchResult
import com.example.domain.usecase.BloatAnomaly
import com.example.domain.usecase.ComputeHealthScoreUseCase
import com.example.domain.usecase.ComputeStorageDiffUseCase
import com.example.domain.usecase.SmartCleanUseCase
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.SmartSimulationReport
import com.example.domain.usecase.StorageGrowthDiff
import com.example.domain.usecase.TrashUseCase
import com.example.service.ScanService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class HomeUiState(
    val stats: HomeStats? = null,
    val scanState: ScanState = ScanState.Idle,
    val settings: AppSettings = AppSettings(),
    val isSmartCleanRunning: Boolean = false,
    val smartPlan: SmartPlan? = null
)

data class CleanupSummaryInfo(
    val freedThisRunBytes: Long,
    val filesCount: Int,
    val totalFreedBytes: Long,
    val unlockedMilestone: SavingsMilestone?
)

enum class GlobalSearchFilter(val label: String) {
    ALL("All"),
    IMAGE("Photos"),
    AUDIO("Audio"),
    VIDEO("Videos"),
    DOCUMENT("Docs"),
    APK("APKs"),
    LARGE(">10 MB")
}

sealed interface AiAdvisorUiState {
    data object Idle : AiAdvisorUiState
    data object Loading : AiAdvisorUiState
    data class Success(val advice: AiCleanupAdvice) : AiAdvisorUiState
    data class Error(val message: String) : AiAdvisorUiState
}

data class GlobalSearchToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val route: com.example.ui.nav.Route?,
    val keywords: List<String>
)

class HomeViewModel(
    context: Context,
    private val statsRepository: StatsRepository,
    private val settingsRepository: SettingsRepository,
    private val smartCleanUseCase: SmartCleanUseCase,
    private val scannedFileDao: ScannedFileDao? = null,
    private val trashUseCase: TrashUseCase? = null,
    private val vaultRepository: VaultRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val geminiAdvisorService: GeminiAdvisorService? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val computeStorageDiffUseCase: ComputeStorageDiffUseCase? = null,
    private val screenshotOcrDao: ScreenshotOcrDao? = null,
    private val scanCheckpointDao: ScanCheckpointDao? = null
) : ViewModel() {

    @SuppressLint("StaticFieldLeak")
    private val context: Context = context.applicationContext ?: context

    val stats: StateFlow<HomeStats?> = statsRepository.stats.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    val scanHistory: StateFlow<List<ScanSessionEntity>> = statsRepository.scanHistory().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val scanState: StateFlow<ScanState> = ScanStateHolder.state.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ScanState.Idle
    )

    val settings: StateFlow<AppSettings> = settingsRepository.flow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    val activeCheckpoint: StateFlow<ScanCheckpointEntity?> = (
        scanCheckpointDao?.observeActive() ?: kotlinx.coroutines.flow.flowOf(null)
    ).map { cp ->
        if (cp != null && !cp.isCompleted) cp else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _smartPlan = MutableStateFlow<SmartPlan?>(null)
    val smartPlan: StateFlow<SmartPlan?> = _smartPlan.asStateFlow()

    private val _isSmartCleaning = MutableStateFlow(false)
    val isSmartCleaning: StateFlow<Boolean> = _isSmartCleaning.asStateFlow()

    private val _scannedFolder = MutableStateFlow<String?>(null)
    val scannedFolder: StateFlow<String?> = _scannedFolder.asStateFlow()

    private val _hasExternalChanges = MutableStateFlow(false)
    val hasExternalChanges: StateFlow<Boolean> = _hasExternalChanges.asStateFlow()

    private val _cleanupSummary = MutableStateFlow<CleanupSummaryInfo?>(null)
    val cleanupSummary: StateFlow<CleanupSummaryInfo?> = _cleanupSummary.asStateFlow()

    private val _selectedScanProfile = MutableStateFlow(ScanProfile.FULL)
    val selectedScanProfile: StateFlow<ScanProfile> = _selectedScanProfile.asStateFlow()

    // Global Search State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(GlobalSearchFilter.ALL)
    val searchFilter: StateFlow<GlobalSearchFilter> = _searchFilter.asStateFlow()

    private val _searchActive = MutableStateFlow(false)
    val searchActive: StateFlow<Boolean> = _searchActive.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    private val _aiAdvisorState = MutableStateFlow<AiAdvisorUiState>(AiAdvisorUiState.Idle)
    val aiAdvisorState: StateFlow<AiAdvisorUiState> = _aiAdvisorState.asStateFlow()

    private val _storageDiff = MutableStateFlow<StorageGrowthDiff?>(null)
    val storageDiff: StateFlow<StorageGrowthDiff?> = _storageDiff.asStateFlow()

    val bloatAnomalies: StateFlow<List<BloatAnomaly>> = combine(_storageDiff, settings) { diff, s ->
        if (diff == null) {
            emptyList()
        } else {
            val thresholdBytes = s.bloatSpikeThresholdMb.coerceAtLeast(100) * 1024L * 1024L
            ComputeStorageDiffUseCase.detectBloatSpikes(diff, minDeltaBytes = thresholdBytes)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _simulationReport = MutableStateFlow<SmartSimulationReport?>(null)
    val simulationReport: StateFlow<SmartSimulationReport?> = _simulationReport.asStateFlow()

    private val _previewOcrEntry = MutableStateFlow<ScreenshotOcrEntity?>(null)
    val previewOcrEntry: StateFlow<ScreenshotOcrEntity?> = _previewOcrEntry.asStateFlow()

    private val computeHealthUseCase = ComputeHealthScoreUseCase()

    fun clearError() {
        _errorState.value = null
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val toolSearchMatches: StateFlow<List<GlobalSearchToolItem>> =
        _searchQuery.debounce(80)
            .combine(_searchActive) { q, active ->
                val trimmed = q.trim().lowercase()
                if (!active || trimmed.length < 2) emptyList()
                else TOOL_SEARCH_CATALOG.filter { item ->
                    item.title.lowercase().contains(trimmed) ||
                        item.subtitle.lowercase().contains(trimmed) ||
                        item.keywords.any { kw -> kw.contains(trimmed) || trimmed.contains(kw) }
                }.take(6)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val ocrSearchMatches: StateFlow<List<ScreenshotOcrEntity>> =
        _searchQuery.debounce(180)
            .flatMapLatest { q ->
                val trimmed = q.trim()
                val dao = screenshotOcrDao
                if (dao == null || trimmed.length < 2) {
                    kotlinx.coroutines.flow.flowOf(emptyList())
                } else {
                    dao.searchFlow(trimmed)
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<ScannedFileEntity>> =
        combine(_searchQuery.debounce(180), _searchFilter) { q, filter ->
            q.trim() to filter
        }.flatMapLatest { (q, filter) ->
            val dao = scannedFileDao
            if (dao == null) {
                kotlinx.coroutines.flow.flowOf(emptyList())
            } else {
                val baseFlow = if (q.isEmpty()) dao.largestFlow() else dao.searchFlow(q)
                baseFlow.combine(MutableStateFlow(filter)) { list, f ->
                    when (f) {
                        GlobalSearchFilter.ALL -> list
                        GlobalSearchFilter.IMAGE -> list.filter { it.category == MediaCategory.IMAGE.name }
                        GlobalSearchFilter.AUDIO -> list.filter { it.category == MediaCategory.AUDIO.name }
                        GlobalSearchFilter.VIDEO -> list.filter { it.category == MediaCategory.VIDEO.name }
                        GlobalSearchFilter.DOCUMENT -> list.filter { it.category == MediaCategory.DOCUMENT.name }
                        GlobalSearchFilter.APK -> list.filter { it.category == MediaCategory.APK.name || it.extension.equals("apk", true) }
                        GlobalSearchFilter.LARGE -> list.filter { it.sizeBytes >= 10L * 1024L * 1024L }
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val pagedSearchResults: kotlinx.coroutines.flow.Flow<PagingData<ScannedFileEntity>> =
        combine(_searchQuery.debounce(180), _searchFilter) { q, filter ->
            q.trim() to filter
        }.flatMapLatest { (q, filter) ->
            val dao = scannedFileDao
            if (dao == null) {
                kotlinx.coroutines.flow.flowOf(PagingData.empty())
            } else {
                Pager(
                    PagingConfig(pageSize = 50, prefetchDistance = 15, enablePlaceholders = false)
                ) {
                    if (filter == GlobalSearchFilter.LARGE && q.isEmpty()) {
                        dao.pagedLargeFiles(10L * 1024L * 1024L)
                    } else {
                        val catParam = when (filter) {
                            GlobalSearchFilter.IMAGE -> MediaCategory.IMAGE.name
                            GlobalSearchFilter.AUDIO -> MediaCategory.AUDIO.name
                            GlobalSearchFilter.VIDEO -> MediaCategory.VIDEO.name
                            GlobalSearchFilter.DOCUMENT -> MediaCategory.DOCUMENT.name
                            GlobalSearchFilter.APK -> MediaCategory.APK.name
                            GlobalSearchFilter.ALL, GlobalSearchFilter.LARGE -> null
                        }
                        dao.pagedByFilter(catParam, q)
                    }
                }.flow
            }
        }.cachedIn(viewModelScope)

    init {
        refreshStats()
        viewModelScope.launch {
            ScanStateHolder.state.collect { st ->
                if (st is ScanState.Finished) {
                    refreshStats()
                }
            }
        }
    }

    fun refreshStats() {
        statsRepository.refresh()
        viewModelScope.launch {
            _storageDiff.value = runCatching { computeStorageDiffUseCase?.computeLatest() }.getOrNull()
        }
    }

    fun setSearchActive(active: Boolean) {
        _searchActive.value = active
        if (!active) {
            _searchQuery.value = ""
            _searchFilter.value = GlobalSearchFilter.ALL
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSearchFilter(filter: GlobalSearchFilter) {
        _searchFilter.value = filter
    }

    fun resetSearchFilters() {
        _searchQuery.value = ""
        _searchFilter.value = GlobalSearchFilter.ALL
    }

    fun loadPreviewOcr(path: String?) {
        if (path == null) {
            _previewOcrEntry.value = null
            return
        }
        viewModelScope.launch {
            _previewOcrEntry.value = runCatching { screenshotOcrDao?.byPath(path) }.getOrNull()
        }
    }

    fun renameSearchItem(entity: ScannedFileEntity, newName: String, onResult: (String) -> Unit) {
        val repo = fileRepository ?: return
        viewModelScope.launch {
            val ok = repo.renameFile(entity.path, newName)
            if (ok) {
                statsRepository.refresh()
                onResult("Renamed to $newName")
            } else {
                val msg = "Could not rename ${entity.name}"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, entity.path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, entity.path, false)
                onResult(msg)
            }
        }
    }

    fun trashSearchItem(entity: ScannedFileEntity, onResult: (String) -> Unit) {
        trashSearchItemWithIds(entity) { msg, _ -> onResult(msg) }
    }

    fun trashSearchItemWithIds(entity: ScannedFileEntity, onResult: (String, List<Long>) -> Unit) {
        val tu = trashUseCase ?: return
        viewModelScope.launch {
            try {
                val res = tu.trashFromGroups(mapOf(0L to listOf(entity.toMediaFile())))
                if (res.failed.isNotEmpty() && res.succeeded.isEmpty()) {
                    val msg = "Could not move: ${res.failed.first()}"
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, msg, entity.path)
                    _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Move to Recycle Bin Failed", msg, entity.path, false)
                    onResult(msg, emptyList())
                } else {
                    statsRepository.refresh()
                    onResult("Moved ${entity.name} to Recycle Bin", res.succeeded.map { it.id })
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed moving ${entity.name}", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Recycle Bin Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onResult(err.message, emptyList())
            }
        }
    }

    fun trashPathsWithIds(paths: List<String>, onResult: (Int, List<Long>) -> Unit) {
        val tu = trashUseCase ?: return
        viewModelScope.launch {
            try {
                val mediaFiles = paths.mapNotNull { path ->
                    val f = File(path)
                    if (!f.exists() || !f.isFile) return@mapNotNull null
                    MediaFile(
                        path = f.absolutePath,
                        name = f.name,
                        sizeBytes = f.length(),
                        modifiedMs = f.lastModified(),
                        category = MediaCategory.OTHER,
                        mime = null,
                        extension = f.extension
                    )
                }
                if (mediaFiles.isEmpty()) {
                    onResult(0, emptyList())
                    return@launch
                }
                val res = tu.trashFromGroups(mapOf(0L to mediaFiles))
                statsRepository.refresh()
                if (res.failed.isNotEmpty() && res.succeeded.isEmpty()) {
                    _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Trash Failed", res.failed.first(), canRetry = false)
                }
                onResult(res.succeeded.size, res.succeeded.map { it.id })
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not trash selected files", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Recycle Bin Error", e.localizedMessage ?: "Failed")
                onResult(0, emptyList())
            }
        }
    }

    fun undoTrash(ids: List<Long>, onResult: (String) -> Unit) {
        val tu = trashUseCase ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching { tu.restore(ids) }
                .onSuccess { res ->
                    statsRepository.refresh()
                    onResult("Restored ${res.restored} file(s)")
                }
                .onFailure { t ->
                    val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Undo trash failed", t)
                        ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", t.localizedMessage ?: "Failed")
                    _errorState.value = err
                    onResult(err.message)
                }
        }
    }

    fun moveFilesToDirectory(
        paths: List<String>,
        targetDir: File,
        onFinished: (FileRepository.MoveResult) -> Unit
    ) {
        val repo = fileRepository ?: return
        viewModelScope.launch {
            try {
                val res = repo.moveFiles(paths, targetDir)
                statsRepository.refresh()
                if (res.failed.isNotEmpty() && res.movedPairs.isEmpty()) {
                    _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Move Failed", res.failed.first(), canRetry = false)
                }
                onFinished(res)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Batch move failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Move Failed", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onFinished(FileRepository.MoveResult(emptyList(), listOf(err.message)))
            }
        }
    }

    fun undoMove(movedPairs: List<Pair<String, String>>, onFinished: (Int) -> Unit) {
        val repo = fileRepository ?: return
        if (movedPairs.isEmpty()) return
        viewModelScope.launch {
            val restored = repo.undoMove(movedPairs)
            statsRepository.refresh()
            onFinished(restored)
        }
    }

    fun vaultSearchItem(entity: ScannedFileEntity, onResult: (String) -> Unit) {
        val vr = vaultRepository ?: return
        viewModelScope.launch {
            try {
                when (val res = vr.importFromPath(entity.path, deleteOriginal = true)) {
                    is VaultImportResult.Success -> {
                        statsRepository.refresh()
                        onResult("Locked ${entity.name} inside Private Vault")
                    }
                    is VaultImportResult.Failure -> {
                        diagnostics?.logWarning(DiagnosticsSubsystem.VAULT, res.reason, entity.path)
                        _errorState.value = UiError(DiagnosticsSubsystem.VAULT, "Vault Lock Failed", res.reason, entity.path, false)
                        onResult(res.reason)
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not lock ${entity.name}", e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, "Vault Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onResult(err.message)
            }
        }
    }

    fun selectScanProfile(profile: ScanProfile) {
        _selectedScanProfile.value = profile
    }

    fun requestScan(profile: ScanProfile = _selectedScanProfile.value) {
        _errorState.value = null
        _scannedFolder.value = null
        _hasExternalChanges.value = false
        ScanService.start(context, null, forceFull = false, profile = profile)
    }

    fun runScanPreset(preset: com.example.data.settings.ScanPreset) {
        _errorState.value = null
        _scannedFolder.value = null
        _hasExternalChanges.value = false
        ScanService.start(context, null, forceFull = false, profile = _selectedScanProfile.value, presetId = preset.id)
    }

    fun saveScanPreset(preset: com.example.data.settings.ScanPreset, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.saveScanPreset(preset)
            onSaved()
        }
    }

    fun deleteScanPreset(presetId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.deleteScanPreset(presetId)
            onDeleted()
        }
    }

    fun forceFullScan(profile: ScanProfile = ScanProfile.FULL) {
        _errorState.value = null
        _scannedFolder.value = null
        _hasExternalChanges.value = false
        ScanService.start(context, null, forceFull = true, profile = profile)
    }

    fun resumeInterruptedScan() {
        _errorState.value = null
        _scannedFolder.value = null
        ScanService.start(context, null, forceFull = false, profile = _selectedScanProfile.value)
    }

    fun discardCheckpoint() {
        val dao = scanCheckpointDao ?: return
        viewModelScope.launch {
            runCatching { dao.clear() }
        }
    }

    fun dismissLowSpaceAlertFor24h() {
        viewModelScope.launch {
            val untilMs = System.currentTimeMillis() + 86_400_000L
            settingsRepository.update { it.copy(lowSpaceAlertDismissedUntilMs = untilMs) }
        }
    }

    fun dismissPermissionUpgradePrompt(lastScanAtMs: Long) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(dismissedUpgradePromptScanAtMs = lastScanAtMs) }
        }
    }

    fun scanFolder(folderPath: String, profile: ScanProfile = _selectedScanProfile.value) {
        _errorState.value = null
        _scannedFolder.value = folderPath
        _hasExternalChanges.value = false
        ScanService.start(context, folderPath, forceFull = false, profile = profile)
    }

    fun cancelScan() {
        ScanService.cancel(context)
    }

    fun checkExternalChanges(lastScanAt: Long?) {
        if (lastScanAt == null) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val uri = MediaStore.Files.getContentUri("external")
                val projection = arrayOf("MAX(${MediaStore.Files.FileColumns.DATE_MODIFIED})")
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val maxSec = cursor.getLong(0)
                        val maxMs = maxSec * 1000L
                        if (maxMs > lastScanAt) {
                            _hasExternalChanges.value = true
                        }
                    }
                }
            }.onFailure { err ->
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "Media change check skipped", err.localizedMessage)
            }
        }
    }

    fun readScanIssues(): List<String> {
        val f = File(context.filesDir, "scan_issues.log")
        if (!f.exists()) return emptyList()
        return runCatching { f.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    }

    fun prepareSmartPlan() {
        viewModelScope.launch {
            _isSmartCleaning.value = true
            try {
                val plan = smartCleanUseCase.plan()
                _smartPlan.value = plan
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not prepare Smart Clean plan", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Smart Clean Error", e.localizedMessage ?: "Failed to build plan")
                _errorState.value = err
            } finally {
                _isSmartCleaning.value = false
            }
        }
    }

    fun analyzeWithAi() {
        val advisor = geminiAdvisorService
        if (advisor == null) {
            _aiAdvisorState.value = AiAdvisorUiState.Error("AI Advisor service is unavailable.")
            return
        }
        viewModelScope.launch {
            _aiAdvisorState.value = AiAdvisorUiState.Loading
            try {
                val snap = statsRepository.snapshot()
                val history = scanHistory.value
                val health = computeHealthUseCase.compute(snap, history)
                val largest = scannedFileDao?.largest(6)?.map { it.name } ?: emptyList()
                val latestSession = history.firstOrNull()
                val clutter = ClutterSummarySnapshot(
                    freeBytes = snap.freeBytes,
                    totalBytes = snap.totalBytes,
                    duplicateGroups = snap.openGroups,
                    duplicateReclaimableBytes = snap.reclaimableBytes,
                    junkBytes = latestSession?.junkBytes ?: 0L,
                    recycleBinBytes = snap.trashBytes,
                    quickFoldersBytes = _smartPlan.value?.staleQuickFolderItems?.sumOf { it.file.sizeBytes } ?: 0L,
                    apkLeftoverBytes = snap.categoryTotals[MediaCategory.APK]?.bytes ?: 0L,
                    healthScore = health.score,
                    sampleLargeNames = largest
                )
                advisor.analyzeStorageClutter(clutter)
                    .onSuccess { advice ->
                        _aiAdvisorState.value = AiAdvisorUiState.Success(advice)
                    }
                    .onFailure { err ->
                        _aiAdvisorState.value = AiAdvisorUiState.Error(
                            err.localizedMessage ?: "Could not generate cleanup plan right now."
                        )
                    }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "AI storage advice failed", e.localizedMessage)
                _aiAdvisorState.value = AiAdvisorUiState.Error(
                    e.localizedMessage ?: "Failed to analyze storage clutter."
                )
            }
        }
    }

    fun setSavingsGoalBytes(goalBytes: Long) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(storageSavingsGoalBytes = goalBytes.coerceAtLeast(100_000_000L)) }
        }
    }

    fun executeSmartClean(
        selectedPaths: Set<String>? = null,
        onFinished: (BatchResult) -> Unit
    ) {
        val plan = _smartPlan.value ?: return
        viewModelScope.launch {
            _isSmartCleaning.value = true
            try {
                val allDefaultPaths = buildSet {
                    plan.exactDuplicateFiles.forEach { add(it.path) }
                    plan.junk.forEach { cat -> cat.items.forEach { add(it.path) } }
                    plan.oldApks.forEach { add(it.path) }
                    plan.staleQuickFolderItems.forEach { add(it.file.path) }
                    plan.socialCacheItems.forEach { add(it.file.absolutePath) }
                }
                val pathsToClean = selectedPaths ?: allDefaultPaths
                val selectedJunkCount = plan.junk.sumOf { cat -> cat.items.count { it.path in pathsToClean } }
                val result = smartCleanUseCase.execute(plan, pathsToClean)
                _smartPlan.value = null
                statsRepository.refresh()
                val snap = statsRepository.snapshot()
                val currentSettings = settingsRepository.flow.first()
                val newly = SavingsMilestones.newlyUnlocked(snap.totalFreedBytes, currentSettings.unlockedMilestones)
                if (newly.isNotEmpty()) {
                    settingsRepository.update {
                        it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                    }
                }
                if (result.failed.isNotEmpty()) {
                    diagnostics?.logWarning(
                        DiagnosticsSubsystem.TRASH,
                        "Smart Clean completed with ${result.failed.size} skipped item(s)",
                        result.failed.first()
                    )
                }
                if (result.bytes > 0L || result.succeeded.isNotEmpty()) {
                    _cleanupSummary.value = CleanupSummaryInfo(
                        freedThisRunBytes = result.bytes,
                        filesCount = result.succeeded.size + selectedJunkCount,
                        totalFreedBytes = snap.totalFreedBytes,
                        unlockedMilestone = newly.lastOrNull()
                    )
                }
                onFinished(result)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Smart Clean encountered an error", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Smart Clean Failed", e.localizedMessage ?: "Unknown error")
                _errorState.value = err
                _smartPlan.value = null
                onFinished(BatchResult(emptyList(), listOf(err.message), 0L))
            } finally {
                _isSmartCleaning.value = false
            }
        }
    }

    fun dismissCleanupSummary() {
        _cleanupSummary.value = null
    }

    fun simulateSmartPlan(selectedPaths: Set<String>) {
        val plan = _smartPlan.value ?: return
        _simulationReport.value = smartCleanUseCase.simulate(plan, selectedPaths)
    }

    fun dismissSimulation() {
        _simulationReport.value = null
    }

    fun clearSmartPlan() {
        _smartPlan.value = null
        _simulationReport.value = null
    }

    fun toggleDarkLight(currentlyDark: Boolean) {
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(
                    themeMode = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(themeMode = mode) }
        }
    }

    fun setLightSurfaceStyle(style: LightSurfaceStyle) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(lightSurfaceStyle = style) }
        }
    }

    fun setNightHours(startHour: Int, endHour: Int) {
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(nightStartHour = startHour.coerceIn(0, 23), nightEndHour = endHour.coerceIn(0, 23))
            }
        }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(accentPalette = palette) }
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(amoledBlack = enabled) }
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(dynamicColor = enabled) }
        }
    }

    fun setAutoDarkOnBatterySaver(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(autoDarkOnBatterySaver = enabled) }
        }
    }

    fun setFontScalePreset(preset: FontScalePreset) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(fontScalePreset = preset) }
        }
    }

    fun setHighContrastMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(highContrastMode = enabled) }
        }
    }

    fun dismissTip(tipId: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(dismissedTips = it.dismissedTips + tipId) }
        }
    }

    fun updateHomeTools(order: List<String>, hidden: Set<String>) {
        viewModelScope.launch {
            settingsRepository.updateHomeTools(order, hidden)
        }
    }

    fun resetHomeTools() {
        viewModelScope.launch {
            settingsRepository.updateHomeTools(com.example.data.settings.DEFAULT_HOME_TOOL_ORDER, emptySet())
        }
    }

    fun setWeeklyDigestEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(weeklyDigestEnabled = enabled) }
        }
    }

    fun completeSafetyTour() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(safetyTourCompleted = true) }
        }
    }

    companion object {
        val TOOL_SEARCH_CATALOG = listOf(
            GlobalSearchToolItem("smart_clean", "Smart Clean & Dry-Run", "Auto-pick duplicates, caches & old APKs", null, listOf("smart", "clean", "simulate", "dry run", "wizard")),
            GlobalSearchToolItem("smart_rules", "Smart Clean Rules", "Custom age, size & folder cleanup rules", com.example.ui.nav.Route.SmartRules, listOf("rule", "rules", "custom", "auto", "filter", "automation")),
            GlobalSearchToolItem("photo_audit", "Photo Audit & OCR", "Swipe blurry photos, receipts & search OCR text", com.example.ui.nav.Route.PhotoAudit, listOf("photo", "blur", "receipt", "ocr", "screenshot", "otp", "exif", "gps")),
            GlobalSearchToolItem("downloads_archives", "Downloads & Archives", "Inspect APKs, ZIP archives & stale downloads", com.example.ui.nav.Route.ApkInspector, listOf("apk", "download", "zip", "archive", "rar", "7z", "iso", "installer")),
            GlobalSearchToolItem("cleanup_history", "Activity & Rollback Log", "Review cleanup history & restore runs", com.example.ui.nav.Route.CleanupHistory, listOf("history", "timeline", "undo", "rollback", "activity", "log", "pdf", "csv", "report")),
            GlobalSearchToolItem("duplicates", "Duplicates Finder", "Compare exact, similar photos & audio", com.example.ui.nav.Route.Duplicates, listOf("duplicate", "copy", "similar", "music", "audio", "pdf")),
            GlobalSearchToolItem("private_vault", "Private Vault", "AES-256 encrypted storage & backup", com.example.ui.nav.Route.PrivateVault, listOf("vault", "lock", "encrypt", "pin", "backup", "restore", "secret")),
            GlobalSearchToolItem("junk", "Junk & Cache Cleaner", "Orphaned app folders & empty dirs", com.example.ui.nav.Route.Junk, listOf("junk", "cache", "temp", "orphan", "empty")),
            GlobalSearchToolItem("compressor", "Media Compressor", "Resize photos & HEVC video shrinker", com.example.ui.nav.Route.Compressor, listOf("compress", "shrink", "hevc", "video", "resize")),
            GlobalSearchToolItem("social_cleaner", "Social Media Cleaner", "Voice notes, memes, WhatsApp & Telegram junk", com.example.ui.nav.Route.SocialCleaner, listOf("whatsapp", "telegram", "social", "status", "voice", "meme", "recordings")),
            GlobalSearchToolItem("storage", "Storage & Explorer", "Treemap heatmap, forecast & folder tree", com.example.ui.nav.Route.Storage, listOf("storage", "treemap", "folder", "explorer", "disk")),
            GlobalSearchToolItem("recycle_bin", "Recycle Bin", "Restore trashed files or export ZIP", com.example.ui.nav.Route.RecycleBin, listOf("recycle", "trash", "restore", "bin")),
            GlobalSearchToolItem("quick_folders", "Quick Folders", "Scan Downloads, DCIM & Screenshots quickly", com.example.ui.nav.Route.QuickFolders, listOf("quick", "screenshots", "downloads"))
        )

        fun shouldShowPermissionUpgradePrompt(
            currentMode: StorageAccess.Mode,
            stats: HomeStats?,
            settings: AppSettings
        ): Boolean {
            val lastScanAt = stats?.lastScanAt ?: return false
            return currentMode == StorageAccess.Mode.FULL &&
                settings.lastScanAccessMode == StorageAccess.Mode.MEDIA_ONLY.name &&
                settings.dismissedUpgradePromptScanAtMs < lastScanAt
        }
    }
}
