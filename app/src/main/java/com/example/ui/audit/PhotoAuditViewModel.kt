package com.example.ui.audit

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ImageQualityDao
import com.example.data.db.ImageQualityEntity
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScreenshotOcrDao
import com.example.data.privacy.ExifAuditInfo
import com.example.data.privacy.ExifPrivacyStripper
import com.example.data.privacy.ExifStripSummary
import com.example.data.quality.BurstShotCluster
import com.example.data.quality.BurstShotDetector
import com.example.data.quality.CorruptMediaDetector
import com.example.data.quality.CorruptReason
import com.example.data.quality.OcrIndexProgress
import com.example.data.quality.PhotoQualityAnalyzer
import com.example.data.quality.PhotoQualityScore
import com.example.data.quality.ReceiptAndBlurDetector
import com.example.data.quality.ScreenshotOcrIndexer
import com.example.data.repository.CleanupHistoryRepository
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
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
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
    RECEIPTS_AND_DOCS("Receipts & Docs"),
    BLURRY_AND_DARK("Blurry & Dark"),
    OLD_SCREENSHOTS("Old Screenshots"),
    CORRUPT_MEDIA("Corrupt / 0-Byte"),
    ALL_PHOTOS("All Photos")
}

enum class SwipeDecision { KEEP, TRASH, VAULT }

data class AuditCandidate(
    val file: MediaFile,
    val quality: PhotoQualityScore?,
    val isOldScreenshot: Boolean,
    val isReceiptOrDoc: Boolean = false,
    val ageDays: Int,
    val issueTag: String,
    val corruptReason: CorruptReason? = null,
    val ocrText: String? = null,
    val ocrTags: List<String> = emptyList()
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
    private val diagnostics: DiagnosticsLogger? = null,
    private val exifPrivacyStripper: ExifPrivacyStripper? = null,
    private val screenshotOcrIndexer: ScreenshotOcrIndexer? = null,
    private val screenshotOcrDao: ScreenshotOcrDao? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val burstShotDetector: BurstShotDetector? = BurstShotDetector(),
    private val safeCleanupUseCase: SafeCleanupUseCase? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _filter = MutableStateFlow(AuditFilter.FLAGGED)
    val filter: StateFlow<AuditFilter> = _filter.asStateFlow()

    private val _ocrSearchQuery = MutableStateFlow("")
    val ocrSearchQuery: StateFlow<String> = _ocrSearchQuery.asStateFlow()

    private val _ocrProgress = MutableStateFlow<OcrIndexProgress?>(null)
    val ocrProgress: StateFlow<OcrIndexProgress?> = _ocrProgress.asStateFlow()

    val indexedOcrCount: StateFlow<Int> = (screenshotOcrDao?.countFlow() ?: MutableStateFlow(0))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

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

    private val _exifAuditResults = MutableStateFlow<List<ExifAuditInfo>?>(null)
    val exifAuditResults: StateFlow<List<ExifAuditInfo>?> = _exifAuditResults.asStateFlow()

    private val _isExifBusy = MutableStateFlow(false)
    val isExifBusy: StateFlow<Boolean> = _isExifBusy.asStateFlow()

    private val _exifScopeLabel = MutableStateFlow("Current Queue")
    val exifScopeLabel: StateFlow<String> = _exifScopeLabel.asStateFlow()

    private val _burstClusters = MutableStateFlow<List<BurstShotCluster>>(emptyList())
    val burstClusters: StateFlow<List<BurstShotCluster>> = _burstClusters.asStateFlow()

    private val _isBurstBusy = MutableStateFlow(false)
    val isBurstBusy: StateFlow<Boolean> = _isBurstBusy.asStateFlow()

    val totalScannedCount: Int get() = allCandidates.size

    fun clearError() {
        _errorState.value = null
    }

    fun clearExifInspection() {
        _exifAuditResults.value = null
    }

    fun inspectExifForDeck() {
        val stripper = exifPrivacyStripper ?: return
        val targets = (_deck.value.ifEmpty { allCandidates }).take(60).map { it.file.path }
        _exifScopeLabel.value = "Current Queue (${targets.size})"
        if (targets.isEmpty()) {
            _exifAuditResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isExifBusy.value = true
            try {
                val results = stripper.inspect(targets)
                _exifAuditResults.value = results.filter { it.sensitiveTagCount > 0 }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "EXIF inspect failed", e)
            } finally {
                _isExifBusy.value = false
            }
        }
    }

    fun inspectExifForAllScanned() {
        val stripper = exifPrivacyStripper ?: return
        val targets = allCandidates
            .filter { it.corruptReason == null }
            .map { it.file.path }
        _exifScopeLabel.value = "All Scanned Photos (${targets.size})"
        if (targets.isEmpty()) {
            _exifAuditResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isExifBusy.value = true
            try {
                val results = stripper.inspect(targets)
                _exifAuditResults.value = results.filter { it.sensitiveTagCount > 0 }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Bulk EXIF inspect failed", e)
            } finally {
                _isExifBusy.value = false
            }
        }
    }

    fun stripExifBatch(paths: List<String>, onDone: (ExifStripSummary) -> Unit) {
        val stripper = exifPrivacyStripper ?: return
        if (paths.isEmpty()) return
        viewModelScope.launch {
            _isExifBusy.value = true
            try {
                val summary = stripper.stripBatch(paths, keepBackupInRecycleBin = true)
                _exifAuditResults.value = null
                statsRepository.refresh()
                onDone(summary)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "EXIF strip failed", e)
                onDone(ExifStripSummary(0, 0, paths.size, emptyList(), listOf(e.localizedMessage ?: "Failed")))
            } finally {
                _isExifBusy.value = false
            }
        }
    }

    fun undoExifBackupRestore(backupIds: List<Long>, onRestored: (String) -> Unit) {
        if (backupIds.isEmpty()) return
        viewModelScope.launch {
            runCatching { trashUseCase.restore(backupIds) }
                .onSuccess { res ->
                    statsRepository.refresh()
                    onRestored("Restored ${res.restored} original photo(s) from Recycle Bin")
                }
                .onFailure { t ->
                    onRestored("Restore failed: ${t.localizedMessage ?: "Error"}")
                }
        }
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
                val clusters = withContext(Dispatchers.Default) {
                    val detector = burstShotDetector ?: return@withContext emptyList()
                    val candidateFiles = items.filter { it.corruptReason == null }.map { it.file }
                    val scoreMap = items.mapNotNull { cand -> cand.quality?.let { cand.file.path to it } }.toMap()
                    val fastDetector = BurstShotDetector { file ->
                        scoreMap[file.path] ?: PhotoQualityAnalyzer.analyzePath(file.path, context = appContext, uri = file.uri)
                    }
                    if (items.isNotEmpty()) {
                        fastDetector.detectClusters(candidateFiles).ifEmpty {
                            detector.detectClusters(candidateFiles)
                        }
                    } else {
                        emptyList()
                    }
                }
                _burstClusters.value = clusters
                applyFilter(_filter.value)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not analyze photos", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Photo Audit Error", e.localizedMessage ?: "Failed")
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun keepBestAndTrashRest(
        cluster: BurstShotCluster,
        onDone: (trashedCount: Int, freedBytes: Long, trashIds: List<Long>, errorMessage: String?) -> Unit
    ) {
        val toTrash = cluster.candidatesToTrash.map { it.file }
        if (toTrash.isEmpty()) {
            onDone(0, 0L, emptyList(), null)
            return
        }
        viewModelScope.launch {
            _isBurstBusy.value = true
            try {
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "BURST_CLEAN",
                        summaryTitle = "Burst Picker: kept ${cluster.bestShot.file.name}, trashed ${toTrash.size}",
                        candidates = toTrash.map { CleanupCandidate(file = it) }
                    )
                    if (summary.failedMessages.isNotEmpty() && summary.succeededCount == 0) {
                        diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, summary.failedMessages.first())
                        _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Burst Clean Failed", summary.failedMessages.first(), canRetry = false)
                        onDone(0, 0L, emptyList(), summary.failedMessages.first())
                        return@launch
                    }
                    statsRepository.refresh()
                    _burstClusters.value = _burstClusters.value.filterNot { it.burstGroupKey == cluster.burstGroupKey }
                    val trashedPaths = summary.trashedEntities.map { it.originalPath }.toSet()
                    allCandidates = allCandidates.filterNot { it.file.path in trashedPaths }
                    applyFilter(_filter.value)
                    onDone(summary.succeededCount, summary.movedToTrashBytes, summary.trashIds, null)
                    return@launch
                }

                val res = trashUseCase.trashFromGroups(mapOf(0L to toTrash))
                if (res.failed.isNotEmpty() && res.succeeded.isEmpty()) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, res.failed.first())
                    _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Burst Clean Failed", res.failed.first(), canRetry = false)
                    onDone(0, 0L, emptyList(), res.failed.first())
                    return@launch
                }
                val ids = res.succeeded.map { it.id }
                if (res.succeeded.isNotEmpty()) {
                    runCatching {
                        cleanupHistoryRepository?.recordRun(
                            toolSource = "BURST_CLEAN",
                            summaryTitle = "Burst Picker: kept ${cluster.bestShot.file.name}, trashed ${res.succeeded.size}",
                            itemCount = res.succeeded.size,
                            bytesFreed = res.bytes,
                            trashIds = ids,
                            sampleNames = res.succeeded.take(4).map { it.name },
                            movedToTrashBytes = res.bytes,
                            actionType = CleanupAction.MOVE_TO_TRASH.name
                        )
                    }
                }
                statsRepository.refresh()
                _burstClusters.value = _burstClusters.value.filterNot { it.burstGroupKey == cluster.burstGroupKey }
                val trashedPaths = res.succeeded.map { it.originalPath }.toSet()
                allCandidates = allCandidates.filterNot { it.file.path in trashedPaths }
                applyFilter(_filter.value)
                onDone(res.succeeded.size, res.bytes, ids, null)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val msg = e.localizedMessage ?: "Burst clean failed"
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed cleaning burst shots", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Burst Clean Error", msg)
                onDone(0, 0L, emptyList(), msg)
            } finally {
                _isBurstBusy.value = false
            }
        }
    }

    private suspend fun analyzeScannedPhotos(settings: AppSettings): List<AuditCandidate> {
        val entities = scannedFileDao.byCategory(MediaCategory.IMAGE.name)
        if (entities.isEmpty()) return emptyList()

        val cached = imageQualityDao.all().associateBy { it.path }
        val existingOcrMap = runCatching {
            screenshotOcrDao?.searchFlow("")?.first()?.associateBy { it.path }.orEmpty()
        }.getOrDefault(emptyMap())
        val toUpsert = mutableListOf<ImageQualityEntity>()
        val now = System.currentTimeMillis()
        val screenshotCutoffDays = settings.screenshotsDays.coerceAtLeast(1)

        val list = mutableListOf<AuditCandidate>()
        // Inspect up to 180 recent photos for crisp responsiveness
        for (entity in entities.take(180)) {
            val file = File(entity.path)
            val hasUri = !entity.uri.isNullOrBlank()
            if (!file.exists() && (!hasUri || appContext == null)) continue

            val mediaFile = entity.toMediaFile()
            val corruptFinding = CorruptMediaDetector.inspectFile(mediaFile, context = appContext)
            val quality = if (corruptFinding == null) {
                PhotoQualityAnalyzer.analyzePath(entity.path, context = appContext, uri = entity.uri)
            } else null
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
            val receiptResult = if (!isScreenshot && corruptFinding == null) {
                ReceiptAndBlurDetector.analyzePath(entity.path, context = appContext, uri = entity.uri)
            } else null
            val ocrEntry = existingOcrMap[entity.path]
            val ocrTags = ocrEntry?.detectedTagsCsv
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val isReceipt = receiptResult?.isReceiptOrDoc == true || "Receipt" in ocrTags || "Ticket" in ocrTags

            val isLowBlur = quality != null && (quality.isBlurry || quality.sharpnessScore < settings.blurThreshold / 2)
            val isTooDark = quality != null && (quality.isDark || quality.brightnessPercent < settings.darkBrightnessThreshold)
            val isBlown = quality != null && quality.isOverexposed

            val issueTag = when {
                corruptFinding != null -> corruptFinding.reason.label
                isReceipt -> receiptResult?.reason ?: "Receipt / Ticket (OCR)"
                isTooDark -> "Too Dark · ${quality?.brightnessPercent ?: 0}% light"
                isLowBlur -> "Soft / Blurry · ${quality?.sharpnessScore ?: 0}/100"
                isBlown -> "Overexposed Highlights"
                isOldScreenshot -> "Screenshot · ${ageDays}d old"
                else -> quality?.label ?: "Clear Shot"
            }

            list.add(
                AuditCandidate(
                    file = mediaFile,
                    quality = quality,
                    isOldScreenshot = isOldScreenshot,
                    isReceiptOrDoc = isReceipt,
                    ageDays = ageDays,
                    issueTag = issueTag,
                    corruptReason = corruptFinding?.reason,
                    ocrText = ocrEntry?.extractedText,
                    ocrTags = ocrTags
                )
            )
        }

        if (toUpsert.isNotEmpty()) {
            runCatching { imageQualityDao.upsertAll(toUpsert) }
        }

        return list.sortedBy { candidate ->
            if (candidate.corruptReason != null) -1 else candidate.quality?.score ?: 50
        }
    }

    fun setFilter(newFilter: AuditFilter) {
        _filter.value = newFilter
        applyFilter(newFilter)
    }

    fun resetFilter() {
        _ocrSearchQuery.value = ""
        setFilter(AuditFilter.FLAGGED)
    }

    fun setOcrSearchQuery(query: String) {
        _ocrSearchQuery.value = query
        applyFilter(_filter.value)
    }

    fun runOfflineOcrIndex(onComplete: (Int) -> Unit) {
        val indexer = screenshotOcrIndexer ?: return
        if (_ocrProgress.value != null) return
        viewModelScope.launch {
            try {
                val screenshotOrReceipt = allCandidates
                    .filter {
                        it.corruptReason == null && (
                            it.isOldScreenshot ||
                                it.isReceiptOrDoc ||
                                it.file.name.contains("Screenshot", ignoreCase = true) ||
                                it.file.path.contains("Screenshot", ignoreCase = true) ||
                                it.file.path.contains("Download", ignoreCase = true)
                            )
                    }
                    .ifEmpty { allCandidates.filter { it.corruptReason == null } }
                    .map { it.file.path to it.file.modifiedMs }

                val indexed = indexer.indexCandidates(screenshotOrReceipt, maxPerBatch = 60) { prog ->
                    _ocrProgress.value = prog
                }
                loadCandidates()
                onComplete(indexed)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Offline OCR indexing failed", e)
                onComplete(0)
            } finally {
                _ocrProgress.value = null
            }
        }
    }

    private fun applyFilter(f: AuditFilter) {
        val processedPaths = _history.value.map { it.candidate.file.path }.toSet()
        val base = allCandidates.filter { it.file.path !in processedPaths }
        val filtered = when (f) {
            AuditFilter.FLAGGED -> base.filter {
                it.corruptReason != null ||
                    it.isOldScreenshot ||
                    it.isReceiptOrDoc ||
                    it.quality?.isBlurry == true ||
                    it.quality?.isDark == true ||
                    it.quality?.isOverexposed == true ||
                    (it.quality?.score ?: 100) < 48
            }.ifEmpty { base.take(25) }
            AuditFilter.RECEIPTS_AND_DOCS -> base.filter { it.isReceiptOrDoc }
            AuditFilter.BLURRY_AND_DARK -> base.filter {
                it.quality?.isBlurry == true ||
                    it.quality?.isDark == true ||
                    it.quality?.isOverexposed == true
            }
            AuditFilter.OLD_SCREENSHOTS -> base.filter {
                it.isOldScreenshot || it.file.path.contains("Screenshot", ignoreCase = true)
            }
            AuditFilter.CORRUPT_MEDIA -> base.filter { it.corruptReason != null }
            AuditFilter.ALL_PHOTOS -> base
        }
        val query = _ocrSearchQuery.value.trim()
        _deck.value = if (query.isBlank()) {
            filtered
        } else {
            filtered.filter { cand ->
                cand.file.name.contains(query, ignoreCase = true) ||
                    cand.issueTag.contains(query, ignoreCase = true) ||
                    cand.ocrText?.contains(query, ignoreCase = true) == true ||
                    cand.ocrTags.any { it.contains(query, ignoreCase = true) }
            }
        }
    }

    fun stageAllFlagged(onStaged: (Int) -> Unit) {
        val currentDeck = _deck.value
        val toStage = when (_filter.value) {
            AuditFilter.RECEIPTS_AND_DOCS,
            AuditFilter.BLURRY_AND_DARK,
            AuditFilter.OLD_SCREENSHOTS,
            AuditFilter.CORRUPT_MEDIA -> currentDeck
            else -> currentDeck.filter {
                it.corruptReason != null ||
                    it.isOldScreenshot ||
                    it.isReceiptOrDoc ||
                    it.quality?.isBlurry == true ||
                    it.quality?.isDark == true ||
                    it.quality?.isOverexposed == true
            }
        }
        if (toStage.isEmpty()) {
            onStaged(0)
            return
        }
        val stagePaths = toStage.map { it.file.path }.toSet()
        _deck.value = currentDeck.filterNot { it.file.path in stagePaths }
        _stagedTrash.value = _stagedTrash.value + toStage
        _history.value = _history.value + toStage.map { AuditHistoryStep(it, SwipeDecision.TRASH) }
        _hasAnyHistory.value = true
        onStaged(toStage.size)
    }

    fun stageCandidates(paths: Set<String>, onStaged: (Int) -> Unit) {
        if (paths.isEmpty()) {
            onStaged(0)
            return
        }
        val currentDeck = _deck.value
        val toStage = currentDeck.filter { it.file.path in paths }
        if (toStage.isEmpty()) {
            onStaged(0)
            return
        }
        val stagedPaths = toStage.map { it.file.path }.toSet()
        _deck.value = currentDeck.filterNot { it.file.path in stagedPaths }
        _stagedTrash.value = _stagedTrash.value + toStage
        _history.value = _history.value + toStage.map { AuditHistoryStep(it, SwipeDecision.TRASH) }
        _hasAnyHistory.value = true
        onStaged(toStage.size)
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
                        if (e is kotlinx.coroutines.CancellationException) {
                            _deck.value = listOf(top) + _deck.value
                            throw e
                        }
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

    fun commitStagedTrash(
        onError: (String) -> Unit,
        onTrashed: (trashedCount: Int, freedBytes: Long, trashedIds: List<Long>) -> Unit = { _, _, _ -> }
    ) {
        val staged = _stagedTrash.value
        if (staged.isEmpty()) return
        viewModelScope.launch {
            try {
                val safePipeline = safeCleanupUseCase
                val movedCount: Int
                val movedBytes: Long
                val movedIds: List<Long>

                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "PHOTO_AUDIT",
                        summaryTitle = "Photo Audit (${staged.size} photo${if (staged.size == 1) "" else "s"})",
                        candidates = staged.map { CleanupCandidate(file = it.file) }
                    )
                    if (summary.failedMessages.isNotEmpty() && summary.succeededCount == 0) {
                        diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, summary.failedMessages.first())
                        _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Move Failed", summary.failedMessages.first(), canRetry = false)
                        onError(summary.failedMessages.first())
                        return@launch
                    }
                    movedCount = summary.succeededCount
                    movedBytes = summary.movedToTrashBytes
                    movedIds = summary.trashIds
                } else {
                    val res = trashUseCase.trashFromGroups(mapOf(0L to staged.map { it.file }))
                    if (res.failed.isNotEmpty() && res.succeeded.isEmpty()) {
                        diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, res.failed.first())
                        _errorState.value = UiError(DiagnosticsSubsystem.TRASH, "Move Failed", res.failed.first(), canRetry = false)
                        onError(res.failed.first())
                        return@launch
                    }
                    if (res.succeeded.isNotEmpty()) {
                        runCatching {
                            cleanupHistoryRepository?.recordRun(
                                toolSource = "PHOTO_AUDIT",
                                summaryTitle = "Photo Audit (${res.succeeded.size} photo${if (res.succeeded.size == 1) "" else "s"})",
                                itemCount = res.succeeded.size,
                                bytesFreed = res.bytes,
                                trashIds = res.succeeded.map { it.id },
                                sampleNames = res.succeeded.take(4).map { it.name },
                                movedToTrashBytes = res.bytes,
                                actionType = CleanupAction.MOVE_TO_TRASH.name
                            )
                        }
                    }
                    movedCount = res.succeeded.size
                    movedBytes = res.bytes
                    movedIds = res.succeeded.map { it.id }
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
                    freedBytes = movedBytes,
                    trashedCount = movedCount,
                    totalFreedBytes = snap.totalFreedBytes,
                    unlockedMilestone = newly.lastOrNull()
                )
                onTrashed(movedCount, movedBytes, movedIds)
                loadCandidates()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed moving audited photos", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Recycle Bin Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onError(err.message)
            }
        }
    }

    fun undoCommittedTrash(ids: List<Long>, onRestored: (String) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching { trashUseCase.restore(ids) }
                .onSuccess { res ->
                    statsRepository.refresh()
                    loadCandidates()
                    onRestored("Restored ${res.restored} photo(s)")
                }
                .onFailure { t ->
                    val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Restore audited photos failed", t)
                        ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", t.localizedMessage ?: "Failed")
                    _errorState.value = err
                    onRestored(err.message)
                }
        }
    }

    fun dismissFinishSummary() {
        _finishSummary.value = null
    }
}
