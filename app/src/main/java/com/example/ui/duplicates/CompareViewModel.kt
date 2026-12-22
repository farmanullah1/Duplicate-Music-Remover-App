package com.example.ui.duplicates

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.repository.FileRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.BatchResult
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class CompareUiState(
    val groups: List<DuplicateGroupUi> = emptyList(),
    val currentIndex: Int = 0,
    val fileKeepOverrides: Map<String, Boolean> = emptyMap(),
    val protectedFolders: Set<String> = emptySet(),
    val aiPicking: Boolean = false,
    val aiRationale: String? = null
) {
    val currentGroup: DuplicateGroupUi? get() = groups.getOrNull(currentIndex)
}

class CompareViewModel(
    context: Context,
    private val fileRepository: FileRepository,
    private val trashUseCase: TrashUseCase,
    private val targetGroupId: Long,
    private val diagnostics: DiagnosticsLogger? = null,
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    val playerCoordinator = PlayerCoordinator(context.applicationContext ?: context).apply {
        startTicker(viewModelScope)
    }

    private val _currentIndex = MutableStateFlow(0)
    private val _fileKeepOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _aiState = MutableStateFlow<Pair<Boolean, Map<Long, String>>>(false to emptyMap())
    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    private val settingsFlow: Flow<AppSettings> = settingsRepository?.flow ?: flowOf(AppSettings())

    val uiState: StateFlow<CompareUiState> = combine(
        fileRepository.groupsUi(),
        _currentIndex,
        _fileKeepOverrides,
        _aiState,
        settingsFlow
    ) { groups, index, overrides, aiPair, settings ->
        val safeIndex = index.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
        val currGroup = groups.getOrNull(safeIndex)
        CompareUiState(
            groups = groups,
            currentIndex = safeIndex,
            fileKeepOverrides = overrides,
            protectedFolders = settings.protectedFolders,
            aiPicking = aiPair.first,
            aiRationale = currGroup?.let { aiPair.second[it.id] }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        CompareUiState()
    )

    init {
        viewModelScope.launch {
            val groups = fileRepository.groupsUi().first()
            if (targetGroupId != -1L) {
                val idx = groups.indexOfFirst { it.id == targetGroupId }
                if (idx != -1) {
                    _currentIndex.value = idx
                    setupPlayerForGroup(groups[idx])
                }
            } else if (groups.isNotEmpty()) {
                setupPlayerForGroup(groups[0])
            }
        }
    }

    fun selectGroupIndex(index: Int) {
        val groups = uiState.value.groups
        if (index in groups.indices) {
            _currentIndex.value = index
            setupPlayerForGroup(groups[index])
        }
    }

    private fun setupPlayerForGroup(group: DuplicateGroupUi) {
        if (group.category == MediaCategory.AUDIO) {
            val uris = group.files.map {
                if (it.file.uri != null) Uri.parse(it.file.uri)
                else Uri.fromFile(File(it.file.path))
            }
            playerCoordinator.setSources(uris)
        } else {
            playerCoordinator.pause()
        }
    }

    fun toggleFileKeep(filePath: String): Boolean {
        val state = uiState.value
        val group = state.currentGroup ?: return false
        val protected = state.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        val isTargetProtected = DuplicatesViewModel.isPathProtected(filePath, protected)
        val currentKeep = overrides[filePath] ?: if (isTargetProtected) true else {
            group.files.find { it.file.path == filePath }?.recommendedKeep ?: true
        }

        if (currentKeep) {
            if (isTargetProtected) return false
            val keepCount = group.files.count { m ->
                if (m.file.path == filePath) false
                else overrides[m.file.path] ?: if (DuplicatesViewModel.isPathProtected(m.file.path, protected)) true else m.recommendedKeep
            }
            if (keepCount == 0) return false
            overrides[filePath] = false
        } else {
            overrides[filePath] = true
        }

        _fileKeepOverrides.value = overrides
        return true
    }

    fun aiPickBestForCurrentGroup(
        geminiAdvisorService: com.example.data.ai.GeminiAdvisorService,
        onResult: (String) -> Unit
    ) {
        val group = uiState.value.currentGroup ?: return
        if (group.category != MediaCategory.IMAGE || group.files.size < 2) return
        viewModelScope.launch {
            _aiState.value = true to _aiState.value.second
            val res = geminiAdvisorService.pickBestBurstKeeper(group.files.map { it.file })
            res.onSuccess { rec ->
                val protected = uiState.value.protectedFolders
                val overrides = _fileKeepOverrides.value.toMutableMap()
                group.files.forEach { member ->
                    overrides[member.file.path] = (member.file.path == rec.bestPath) ||
                        DuplicatesViewModel.isPathProtected(member.file.path, protected)
                }
                _fileKeepOverrides.value = overrides
                val updated = _aiState.value.second.toMutableMap().apply {
                    put(group.id, "${rec.confidenceLabel} confidence: ${rec.rationale}")
                }
                _aiState.value = false to updated
                val chosenName = group.files.firstOrNull { it.file.path == rec.bestPath }?.file?.name ?: "best photo"
                onResult("AI selected \"$chosenName\" to keep")
            }.onFailure { err ->
                _aiState.value = false to _aiState.value.second
                val msg = err.localizedMessage ?: "AI photo evaluation failed"
                _errorState.value = UiError(DiagnosticsSubsystem.SCAN, "AI Photo Picker Failed", msg, canRetry = false)
                onResult(msg)
            }
        }
    }

    fun updateMetadata(path: String, title: String?, artist: String?, album: String?, onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                fileRepository.updateFileMetadata(path, title, artist, album)
                onComplete()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Failed updating tags", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Metadata Error", t.localizedMessage ?: "Failed")
                onComplete()
            }
        }
    }

    fun updateBatchFullAudioMetadata(
        updates: Map<String, com.example.ui.components.EntryMetadataState>,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            try {
                fileRepository.batchUpdateFullAudioMetadata(updates)
                onComplete()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Batch tag update failed", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Metadata Error", t.localizedMessage ?: "Failed")
                onComplete()
            }
        }
    }

    fun markNotDuplicate(onFinished: () -> Unit) {
        val group = uiState.value.currentGroup ?: return
        viewModelScope.launch {
            try {
                fileRepository.markNotDuplicate(group)
                onFinished()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Could not ignore duplicate group", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Ignore Pair Failed", t.localizedMessage ?: "Failed")
            }
        }
    }

    fun cleanGroup(onFinished: (BatchResult) -> Unit) {
        val group = uiState.value.currentGroup ?: return
        viewModelScope.launch {
            try {
                val state = uiState.value
                val overrides = state.fileKeepOverrides
                val protected = state.protectedFolders
                var filesToRemove = group.files.filter { m ->
                    !DuplicatesViewModel.isPathProtected(m.file.path, protected) && !(overrides[m.file.path] ?: m.recommendedKeep)
                }.map { it.file }

                if (filesToRemove.isEmpty() && group.files.size > 1) {
                    val keeper = group.files.firstOrNull { DuplicatesViewModel.isPathProtected(it.file.path, protected) }
                        ?: group.files.firstOrNull { it.recommendedKeep }
                        ?: group.files.first()
                    filesToRemove = group.files.filter {
                        it.file.path != keeper.file.path && !DuplicatesViewModel.isPathProtected(it.file.path, protected)
                    }.map { it.file }
                }

                if (filesToRemove.isNotEmpty()) {
                    val result = trashUseCase.trashFromGroups(mapOf(group.id to filesToRemove))
                    onFinished(result)
                } else {
                    onFinished(BatchResult(emptyList(), listOf("No duplicate copies found to clean"), 0L))
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed to clean duplicate set", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", t.localizedMessage ?: "Failed")
                _errorState.value = err
                onFinished(BatchResult(emptyList(), listOf(err.message), 0L))
            }
        }
    }

    override fun onCleared() {
        playerCoordinator.release()
        super.onCleared()
    }
}
