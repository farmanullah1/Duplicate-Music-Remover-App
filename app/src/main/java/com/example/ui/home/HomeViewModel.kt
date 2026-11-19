package com.example.ui.home

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ScanSessionEntity
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScannedFileEntity
import com.example.data.repository.FileRepository
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.repository.toMediaFile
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
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.domain.usecase.BatchResult
import com.example.domain.usecase.SmartCleanUseCase
import com.example.domain.usecase.SmartPlan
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

class HomeViewModel(
    private val context: Context,
    private val statsRepository: StatsRepository,
    private val settingsRepository: SettingsRepository,
    private val smartCleanUseCase: SmartCleanUseCase,
    private val scannedFileDao: ScannedFileDao? = null,
    private val trashUseCase: TrashUseCase? = null,
    private val vaultRepository: VaultRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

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

    // Global Search State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(GlobalSearchFilter.ALL)
    val searchFilter: StateFlow<GlobalSearchFilter> = _searchFilter.asStateFlow()

    private val _searchActive = MutableStateFlow(false)
    val searchActive: StateFlow<Boolean> = _searchActive.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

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

    init {
        statsRepository.refresh()
    }

    fun refreshStats() {
        statsRepository.refresh()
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
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not lock ${entity.name}", e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, "Vault Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onResult(err.message)
            }
        }
    }

    fun requestScan() {
        _errorState.value = null
        _scannedFolder.value = null
        _hasExternalChanges.value = false
        ScanService.start(context, null)
    }

    fun scanFolder(folderPath: String) {
        _errorState.value = null
        _scannedFolder.value = folderPath
        _hasExternalChanges.value = false
        ScanService.start(context, folderPath)
    }

    fun cancelScan() {
        val intent = Intent(context, ScanService::class.java).apply {
            action = ScanService.ACTION_CANCEL
        }
        ContextCompat.startForegroundService(context, intent)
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
                val err = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not prepare Smart Clean plan", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Smart Clean Error", e.localizedMessage ?: "Failed to build plan")
                _errorState.value = err
            } finally {
                _isSmartCleaning.value = false
            }
        }
    }

    fun executeSmartClean(onFinished: (BatchResult) -> Unit) {
        val plan = _smartPlan.value ?: return
        viewModelScope.launch {
            _isSmartCleaning.value = true
            try {
                val allPaths = plan.exactDuplicateFiles.map { it.path }.toSet()
                val junkCount = plan.junk.sumOf { it.items.size }
                val result = smartCleanUseCase.execute(plan, allPaths)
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
                        filesCount = result.succeeded.size + junkCount,
                        totalFreedBytes = snap.totalFreedBytes,
                        unlockedMilestone = newly.lastOrNull()
                    )
                }
                onFinished(result)
            } catch (e: Exception) {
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

    fun clearSmartPlan() {
        _smartPlan.value = null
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
}
