package com.example.ui.audit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ImageQualityDao
import com.example.data.db.ImageQualityEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.quality.PhotoQualityAnalyzer
import com.example.data.quality.PhotoQualityScore
import com.example.data.repository.StatsRepository
import com.example.data.repository.toMediaFile
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class AuditFilter(val label: String) {
    FLAGGED("Flagged"),
    OLD_SCREENSHOTS("Old Screenshots"),
    ALL_PHOTOS("All Photos")
}

enum class SwipeDecision { KEEP, TRASH, VAULT }

data class AuditCandidate(
    val file: MediaFile,
    val quality: PhotoQualityScore?,
    val isOldScreenshot: Boolean,
    val ageDays: Int,
    val issueTag: String
)

data class AuditHistoryStep(
    val candidate: AuditCandidate,
    val decision: SwipeDecision
)

data class AuditFinishSummary(
    val freedBytes: Long,
    val trashedCount: Int,
    val totalFreedBytes: Long,
    val unlockedMilestone: SavingsMilestone?
)

class PhotoAuditViewModel(
    private val scannedFileDao: ScannedFileDao,
    private val imageQualityDao: ImageQualityDao,
    private val settingsRepository: SettingsRepository,
    private val trashUseCase: TrashUseCase,
    private val vaultRepository: VaultRepository,
    private val statsRepository: StatsRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _filter = MutableStateFlow(AuditFilter.FLAGGED)
    val filter: StateFlow<AuditFilter> = _filter.asStateFlow()

    private var allCandidates: List<AuditCandidate> = emptyList()

    private val _deck = MutableStateFlow<List<AuditCandidate>>(emptyList())
    val deck: StateFlow<List<AuditCandidate>> = _deck.asStateFlow()

    private val _stagedTrash = MutableStateFlow<List<AuditCandidate>>(emptyList())
    val stagedTrash: StateFlow<List<AuditCandidate>> = _stagedTrash.asStateFlow()

    private val _vaultMovedCount = MutableStateFlow(0)
    val vaultMovedCount: StateFlow<Int> = _vaultMovedCount.asStateFlow()

    private val _keptCount = MutableStateFlow(0)
    val keptCount: StateFlow<Int> = _keptCount.asStateFlow()

    private val _history = MutableStateFlow<List<AuditHistoryStep>>(emptyList())
    val canUndo: StateFlow<Boolean> = _history
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _hasAnyHistory = MutableStateFlow(false)
    val hasAnyHistory: StateFlow<Boolean> = _hasAnyHistory.asStateFlow()

    private val _finishSummary = MutableStateFlow<AuditFinishSummary?>(null)
    val finishSummary: StateFlow<AuditFinishSummary?> = _finishSummary.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    init {
        loadCandidates()
    }

    fun loadCandidates() {
        viewModelScope.launch {
            _errorState.value = null
            _isLoading.value = true
            try {
                val settings = settingsRepository.flow.first()
                val items = withContext(Dispatchers.IO) {
                    analyzeScannedPhotos(settings)
                }
                allCandidates = items
                applyFilter(_filter.value)
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not analyze photos", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Photo Audit Error", e.localizedMessage ?: "Failed")
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun analyzeScannedPhotos(settings: AppSettings): List<AuditCandidate> {
        val entities = scannedFileDao.byCategory(MediaCategory.IMAGE.name)
        if (entities.isEmpty()) return emptyList()

        val cached = imageQualityDao.all().associateBy { it.path }
        val toUpsert = mutableListOf<ImageQualityEntity>()
        val now = System.currentTimeMillis()
        val screenshotCutoffDays = settings.screenshotsDays.coerceAtLeast(1)

        val list = mutableListOf<AuditCandidate>()
        // Inspect up to 180 recent photos for crisp responsiveness
        for (entity in entities.take(180)) {
            val file = File(entity.path)
            if (!file.exists()) continue

            val quality = PhotoQualityAnalyzer.analyzePath(entity.path)
            if (quality != null && cached[entity.path] == null) {
                toUpsert.add(
                    ImageQualityEntity(
                        path = entity.path,
                        sizeBytes = entity.sizeBytes,
                        modifiedMs = entity.modifiedMs,
                        sharpness = quality.sharpnessScore.toFloat(),
                        brightness = quality.brightnessPercent.toFloat()
                    )
                )
            }

            val ageDays = TimeUnit.MILLISECONDS.toDays((now - entity.modifiedMs).coerceAtLeast(0L)).toInt()
            val isScreenshot = entity.path.contains("Screenshot", ignoreCase = true) ||
                entity.name.startsWith("Screenshot", ignoreCase = true)
            val isOldScreenshot = isScreenshot && ageDays >= screenshotCutoffDays

            val isLowBlur = quality != null && (quality.isBlurry || quality.sharpnessScore < settings.blurThreshold / 2)
            val isTooDark = quality != null && (quality.isDark || quality.brightnessPercent < settings.darkBrightnessThreshold)
            val isBlown = quality != null && quality.isOverexposed

            val issueTag = when {
                isTooDark -> "Too Dark · ${quality?.brightnessPercent ?: 0}% light"
                isLowBlur -> "Soft / Blurry · ${quality?.sharpnessScore ?: 0}/100"
                isBlown -> "Overexposed Highlights"
                isOldScreenshot -> "Screenshot · ${ageDays}d old"
                else -> quality?.label ?: "Clear Shot"
            }

            list.add(
                AuditCandidate(
                    file = entity.toMediaFile(),
                    quality = quality,
                    isOldScreenshot = isOldScreenshot,
                    ageDays = ageDays,
                    issueTag = issueTag
                )
            )
        }

        if (toUpsert.isNotEmpty()) {
            runCatching { imageQualityDao.upsertAll(toUpsert) }
        }

        return list.sortedBy { it.quality?.score ?: 50 }
    }

    fun setFilter(newFilter: AuditFilter) {
        _filter.value = newFilter
        applyFilter(newFilter)
    }

    fun resetFilter() {
        setFilter(AuditFilter.FLAGGED)
    }

    private fun applyFilter(f: AuditFilter) {
        val processedPaths = _history.value.map { it.candidate.file.path }.toSet()
        val base = allCandidates.filter { it.file.path !in processedPaths }
        _deck.value = when (f) {
            AuditFilter.FLAGGED -> base.filter {
                it.isOldScreenshot ||
                    it.quality?.isBlurry == true ||
                    it.quality?.isDark == true ||
                    it.quality?.isOverexposed == true ||
                    (it.quality?.score ?: 100) < 48
            }.ifEmpty { base.take(25) }
            AuditFilter.OLD_SCREENSHOTS -> base.filter {
                it.isOldScreenshot || it.file.path.contains("Screenshot", ignoreCase = true)
            }
            AuditFilter.ALL_PHOTOS -> base
        }
    }

    fun swipeTop(decision: SwipeDecision, onFeedback: (String) -> Unit) {
        val currentDeck = _deck.value
        val top = currentDeck.firstOrNull() ?: return
        _deck.value = currentDeck.drop(1)

        when (decision) {
            SwipeDecision.KEEP -> {
                _keptCount.value += 1
                _history.value = _history.value + AuditHistoryStep(top, decision)
                _hasAnyHistory.value = true
            }
            SwipeDecision.TRASH -> {
                _stagedTrash.value = _stagedTrash.value + top
                _history.value = _history.value + AuditHistoryStep(top, decision)
                _hasAnyHistory.value = true
            }
            SwipeDecision.VAULT -> {
                viewModelScope.launch {
                    try {
                        when (val res = vaultRepository.importFromPath(top.file.path, deleteOriginal = true)) {
                            is VaultImportResult.Success -> {
                                _vaultMovedCount.value += 1
                                statsRepository.refresh()
                                onFeedback("Locked ${top.file.name} in Private Vault")
                            }
                            is VaultImportResult.Failure -> {
                                _deck.value = listOf(top) + _deck.value
                                _errorState.value = UiError(DiagnosticsSubsystem.VAULT, "Vault Lock Failed", res.reason, top.file.path, false)
                                onFeedback(res.reason)
                            }
                        }
                    } catch (e: Exception) {
                        _deck.value = listOf(top) + _deck.value
                        _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not lock photo", e)
                            ?: UiError(DiagnosticsSubsystem.VAULT, "Vault Error", e.localizedMessage ?: "Failed")
                        onFeedback(e.localizedMessage ?: "Failed")
                    }
                }
            }
        }
    }

    fun undoLast() {
        val hist = _history.value
        val last = hist.lastOrNull() ?: return
        _history.value = hist.dropLast(1)
        _hasAnyHistory.value = _history.value.isNotEmpty()

        when (last.decision) {
            SwipeDecision.KEEP -> _keptCount.value = (_keptCount.value - 1).coerceAtLeast(0)
            SwipeDecision.TRASH -> _stagedTrash.value = _stagedTrash.value.filterNot { it.file.path == last.candidate.file.path }
            SwipeDecision.VAULT -> Unit
        }
        _deck.value = listOf(last.candidate) + _deck.value
    }

    fun commitStagedTrash(onError: (String) -> Unit) {
        val staged = _stagedTrash.value
        if (staged.isEmpty()) return
        viewModelScope.launch {
            try {
                val res = trashUseCase.trashFromGroups(mapOf(0L to staged.map { it.file }))
                if (res.failed.isNotEmpty() && res.succeeded.isEmpty()) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, res.failed.first())
                    _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Move Failed", res.failed.first(), canRetry = false)
                    onError(res.failed.first())
                    return@launch
                }
                _stagedTrash.value = emptyList()
                _history.value = _history.value.filterNot { it.decision == SwipeDecision.TRASH }
                _hasAnyHistory.value = _history.value.isNotEmpty()
                statsRepository.refresh()

                val snap = statsRepository.snapshot()
                val settings = settingsRepository.flow.first()
                val newly = SavingsMilestones.newlyUnlocked(snap.totalFreedBytes, settings.unlockedMilestones)
                if (newly.isNotEmpty()) {
                    settingsRepository.update {
                        it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                    }
                }
                _finishSummary.value = AuditFinishSummary(
                    freedBytes = res.bytes,
                    trashedCount = res.succeeded.size,
                    totalFreedBytes = snap.totalFreedBytes,
                    unlockedMilestone = newly.lastOrNull()
                )
                loadCandidates()
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed moving audited photos", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Recycle Bin Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onError(err.message)
            }
        }
    }

    fun dismissFinishSummary() {
        _finishSummary.value = null
    }
}
