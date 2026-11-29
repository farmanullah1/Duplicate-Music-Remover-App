package com.example.ui.junk

import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScannedFileEntity
import com.example.data.junk.JunkScanner
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class CleanResult(
    val freedBytes: Long,
    val details: List<Pair<String, Long>>,
    val filesCount: Int = 0,
    val totalFreedBytes: Long = 0L,
    val unlockedMilestone: SavingsMilestone? = null
)

class JunkViewModel(
    private val junkScanner: JunkScanner,
    private val fileOps: FileOps,
    private val trashUseCase: TrashUseCase,
    private val recycleBinManager: RecycleBinManager,
    private val scanSessionDao: ScanSessionDao,
    private val settingsRepository: SettingsRepository,
    private val statsRepository: StatsRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val scannedFileDao: ScannedFileDao? = null
) : ViewModel() {

    val settings = settingsRepository.flow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _currentScanningDir = MutableStateFlow("")
    val currentScanningDir: StateFlow<String> = _currentScanningDir.asStateFlow()

    private val _junkCategories = MutableStateFlow<List<JunkCategoryResult>>(emptyList())
    val junkCategories: StateFlow<List<JunkCategoryResult>> = _junkCategories.asStateFlow()

    private val _selectedKinds = MutableStateFlow<Set<JunkKind>>(emptySet())
    val selectedKinds: StateFlow<Set<JunkKind>> = _selectedKinds.asStateFlow()

    private val _largeFiles = MutableStateFlow<List<JunkItem>>(emptyList())
    val largeFiles: StateFlow<List<JunkItem>> = _largeFiles.asStateFlow()

    private val _selectedLargeFiles = MutableStateFlow<Set<String>>(emptySet())
    val selectedLargeFiles: StateFlow<Set<String>> = _selectedLargeFiles.asStateFlow()

    private val _cleanResult = MutableStateFlow<CleanResult?>(null)
    val cleanResult: StateFlow<CleanResult?> = _cleanResult.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    private val _largeThresholdMb = MutableStateFlow(100)

    @OptIn(ExperimentalCoroutinesApi::class)
    val pagedLargeFiles: Flow<PagingData<ScannedFileEntity>> = _largeThresholdMb
        .flatMapLatest { mb ->
            val dao = scannedFileDao
            if (dao == null) {
                flowOf(PagingData.empty())
            } else {
                Pager(
                    PagingConfig(pageSize = 60, prefetchDistance = 20, enablePlaceholders = false)
                ) {
                    dao.pagedLargeFiles(mb.toLong() * 1024L * 1024L)
                }.flow
            }
        }
        .cachedIn(viewModelScope)

    fun clearError() {
        _errorState.value = null
    }

    fun scanJunk() {
        viewModelScope.launch {
            _errorState.value = null
            _isScanning.value = true
            try {
                val currentSettings = settingsRepository.flow.first()
                val results = junkScanner.scan(currentSettings) { dir ->
                    _currentScanningDir.value = dir
                }
                _junkCategories.value = results
                _selectedKinds.value = results.filter { it.preselected }.map { it.kind }.toSet()
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Junk scan failed", t)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Junk Scan Error", t.localizedMessage ?: "Scan failed")
            } finally {
                _isScanning.value = false
                _currentScanningDir.value = ""
            }
        }
    }

    fun loadLargeFiles(minSizeMb: Int) {
        _largeThresholdMb.value = minSizeMb
        viewModelScope.launch {
            try {
                val list = junkScanner.findLargeFiles(minSizeMb)
                _largeFiles.value = list
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not load large files", t)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Large Files Error", t.localizedMessage ?: "Failed to load")
            }
        }
    }

    fun toggleCategory(kind: JunkKind) {
        val current = _selectedKinds.value.toMutableSet()
        if (kind in current) current.remove(kind) else current.add(kind)
        _selectedKinds.value = current
    }

    fun clearSelectedKinds() {
        _selectedKinds.value = emptySet()
    }

    fun toggleLargeFileSelection(path: String) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (path in current) current.remove(path) else current.add(path)
        _selectedLargeFiles.value = current
    }

    fun setLargeFileSelected(path: String, selected: Boolean) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (selected) current.add(path) else current.remove(path)
        _selectedLargeFiles.value = current
    }

    fun selectAllLargeFiles(paths: Collection<String>) {
        val current = _selectedLargeFiles.value.toMutableSet()
        current.addAll(paths)
        _selectedLargeFiles.value = current
    }

    fun setLargeFilesSelected(paths: Collection<String>, selected: Boolean) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (selected) current.addAll(paths) else current.removeAll(paths.toSet())
        _selectedLargeFiles.value = current
    }

    fun clearSelectedLargeFiles() {
        _selectedLargeFiles.value = emptySet()
    }

    fun ignoreFolder(folderPath: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders + folderPath) }
            _largeFiles.value = _largeFiles.value.filterNot { it.path.startsWith("$folderPath/") || it.path == folderPath }
            _selectedLargeFiles.value = _selectedLargeFiles.value.filterNot { it.startsWith("$folderPath/") }.toSet()
            onDone()
        }
    }

    fun undoIgnoreFolder(folderPath: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders - folderPath) }
            loadLargeFiles(_largeThresholdMb.value)
        }
    }

    fun cleanSelectedJunk(onFinished: (CleanResult) -> Unit) {
        viewModelScope.launch {
            try {
                val statBefore = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
                val categories = _junkCategories.value
                val selected = _selectedKinds.value

                val details = mutableListOf<Pair<String, Long>>()
                var totalFreed = 0L
                var cleanedCount = 0

                val recycleBinKinds = setOf(
                    JunkKind.APK_INSTALLER,
                    JunkKind.MESSAGING_MEDIA,
                    JunkKind.SCREENSHOTS,
                    JunkKind.OLD_DOWNLOADS,
                    JunkKind.ORPHANED_FOLDERS
                )

                for (cat in categories) {
                    if (cat.kind in selected) {
                        var catFreed = 0L
                        if (cat.kind in recycleBinKinds) {
                            // Safe move to recycle bin (expanding directories recursively into MediaFile entries)
                            val mediaFiles = cat.items.flatMap { item ->
                                val f = File(item.path)
                                val catType = when (cat.kind) {
                                    JunkKind.APK_INSTALLER -> MediaCategory.APK
                                    JunkKind.SCREENSHOTS -> MediaCategory.IMAGE
                                    JunkKind.OLD_DOWNLOADS -> MediaCategory.DOCUMENT
                                    JunkKind.MESSAGING_MEDIA, JunkKind.ORPHANED_FOLDERS -> MediaCategory.OTHER
                                    else -> MediaCategory.OTHER
                                }
                                if (item.isDir && f.isDirectory) {
                                    f.walkTopDown()
                                        .filter { it.isFile }
                                        .map { child ->
                                            MediaFile(
                                                path = child.absolutePath,
                                                name = child.name,
                                                sizeBytes = child.length(),
                                                modifiedMs = child.lastModified(),
                                                category = catType,
                                                mime = null,
                                                extension = child.extension
                                            )
                                        }
                                        .toList()
                                } else {
                                    listOf(
                                        MediaFile(
                                            path = item.path,
                                            name = f.name,
                                            sizeBytes = item.sizeBytes,
                                            modifiedMs = item.modifiedMs,
                                            category = catType,
                                            mime = null,
                                            extension = item.path.substringAfterLast('.', "")
                                        )
                                    )
                                }
                            }
                            val res = trashUseCase.trashFromGroups(mapOf(0L to mediaFiles))
                            if (cat.kind == JunkKind.ORPHANED_FOLDERS) {
                                cat.items.forEach { dirItem ->
                                    val d = File(dirItem.path)
                                    if (d.exists() && d.isDirectory && d.walkTopDown().none { it.isFile }) {
                                        runCatching { d.deleteRecursively() }
                                    }
                                }
                            }
                            cleanedCount += res.succeeded.size
                            catFreed = res.bytes
                        } else {
                            // Direct removal for temporary, cache, and empty files/folders
                            for (item in cat.items) {
                                try {
                                    val f = File(item.path)
                                    if (f.exists()) {
                                        val s = item.sizeBytes
                                        val deleted = if (item.isDir) f.deleteRecursively() else f.delete()
                                        if (deleted) {
                                            catFreed += s
                                            cleanedCount++
                                        }
                                    }
                                } catch (e: Exception) {
                                    diagnostics?.logWarning(
                                        DiagnosticsSubsystem.TRASH,
                                        "Skipped locked junk item: ${File(item.path).name}",
                                        e.localizedMessage
                                    )
                                }
                            }
                        }
                        totalFreed += catFreed
                        details.add(cat.kind.name to catFreed)
                    }
                }

                val statAfter = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
                val measuredFreed = (statAfter - statBefore).coerceAtLeast(totalFreed)

                val session = scanSessionDao.latestSnapshot()
                if (session != null) {
                    scanSessionDao.update(session.copy(freedBytes = session.freedBytes + measuredFreed))
                }
                statsRepository?.refresh()
                val lifetimeFreed = statsRepository?.snapshot()?.totalFreedBytes ?: (session?.freedBytes ?: measuredFreed)
                val curSettings = settingsRepository.flow.first()
                val newly = SavingsMilestones.newlyUnlocked(lifetimeFreed, curSettings.unlockedMilestones)
                if (newly.isNotEmpty()) {
                    settingsRepository.update {
                        it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                    }
                }

                val result = CleanResult(
                    freedBytes = measuredFreed,
                    details = details,
                    filesCount = cleanedCount,
                    totalFreedBytes = lifetimeFreed,
                    unlockedMilestone = newly.lastOrNull()
                )
                _cleanResult.value = result
                scanJunk() // Refresh remaining
                onFinished(result)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Junk cleanup failed", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Cleanup Error", t.localizedMessage ?: "Failed")
                onFinished(CleanResult(0L, emptyList()))
            }
        }
    }

    fun cleanSingleCategory(kind: JunkKind, onFinished: (Long) -> Unit) {
        viewModelScope.launch {
            try {
                val cat = _junkCategories.value.firstOrNull { it.kind == kind } ?: return@launch
                var freed = 0L
                for (item in cat.items) {
                    try {
                        val f = File(item.path)
                        if (f.exists()) {
                            val s = item.sizeBytes
                            val deleted = if (item.isDir) f.deleteRecursively() else f.delete()
                            if (deleted) freed += s
                        }
                    } catch (e: Exception) {
                        diagnostics?.logWarning(
                            DiagnosticsSubsystem.TRASH,
                            "Skipped locked item: ${File(item.path).name}",
                            e.localizedMessage
                        )
                    }
                }
                _junkCategories.value = _junkCategories.value.filter { it.kind != kind }
                val currentSel = _selectedKinds.value.toMutableSet()
                currentSel.remove(kind)
                _selectedKinds.value = currentSel
                onFinished(freed)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed cleaning ${kind.name}", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Category Clean Error", t.localizedMessage ?: "Failed")
                onFinished(0L)
            }
        }
    }

    fun dismissCleanResult() {
        _cleanResult.value = null
    }

    fun renameLargeFile(path: String, newName: String, thresholdMb: Int, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = if (fileRepository != null) {
                fileRepository.renameFile(path, newName)
            } else {
                val f = File(path)
                val target = f.parentFile?.let { File(it, newName) }
                f.exists() && target != null && !target.exists() && f.renameTo(target)
            }
            if (ok) {
                loadLargeFiles(thresholdMb)
                onResult("Renamed to $newName")
            } else {
                val msg = "Could not rename file to $newName"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, path, false)
                onResult(msg)
            }
        }
    }

    fun trashLargeFiles(paths: Set<String>, onFinished: () -> Unit) {
        trashLargeFilesWithIds(paths) { _, _ -> onFinished() }
    }

    fun trashLargeFilesWithIds(paths: Set<String>, onFinished: (Int, List<Long>) -> Unit) {
        viewModelScope.launch {
            try {
                val knownByPath = _largeFiles.value.associateBy { it.path }
                val mediaFiles = paths.mapNotNull { path ->
                    val known = knownByPath[path]
                    val f = File(path)
                    if (!f.exists() && known == null) return@mapNotNull null
                    MediaFile(
                        path = path,
                        name = f.name,
                        sizeBytes = known?.sizeBytes ?: f.length(),
                        modifiedMs = known?.modifiedMs ?: f.lastModified(),
                        category = MediaCategory.OTHER,
                        mime = null,
                        extension = path.substringAfterLast('.', "")
                    )
                }
                val res = trashUseCase.trashFromGroups(mapOf(0L to mediaFiles))
                if (res.failed.isNotEmpty()) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "Some large files could not be moved", res.failed.first())
                }
                _selectedLargeFiles.value = emptySet()
                statsRepository?.refresh()
                loadLargeFiles(settings.value.largeFileThresholdMb)
                onFinished(res.succeeded.size, res.succeeded.map { it.id })
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not move large files", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Move Failed", t.localizedMessage ?: "Failed")
                onFinished(0, emptyList())
            }
        }
    }

    fun undoTrash(ids: List<Long>, onFinished: (Int) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val restored = trashUseCase.restore(ids).restored
                statsRepository?.refresh()
                loadLargeFiles(settings.value.largeFileThresholdMb)
                onFinished(restored)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not restore files", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", t.localizedMessage ?: "Failed")
                onFinished(0)
            }
        }
    }
}
