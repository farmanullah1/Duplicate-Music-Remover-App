package com.example.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.repository.StatsRepository
import com.example.data.social.SocialApp
import com.example.data.social.SocialCategory
import com.example.data.social.SocialCategorySummary
import com.example.data.social.SocialMediaItem
import com.example.data.social.SocialMediaScanner
import com.example.data.social.SocialScanResult
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.TrashOutcome
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SocialAppFilter(val label: String, val app: SocialApp?) {
    ALL("All Apps", null),
    WHATSAPP("WhatsApp", SocialApp.WHATSAPP),
    TELEGRAM("Telegram", SocialApp.TELEGRAM),
    DEVICE_RECORDINGS("Recordings", SocialApp.DEVICE_RECORDINGS)
}

enum class SocialAgeFilter(val label: String, val minDays: Int) {
    ALL("Any Age", 0),
    OLDER_7D(">7d", 7),
    OLDER_30D(">30d", 30),
    OLDER_90D(">90d", 90)
}

enum class SocialAgeGroup(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    OLDER("Older")
}

private const val DAY_MS = 86_400_000L

fun classifySocialAgeGroup(modifiedMs: Long, nowMs: Long = System.currentTimeMillis()): SocialAgeGroup {
    val ageDays = ((nowMs - modifiedMs).coerceAtLeast(0L) / DAY_MS).toInt()
    return when {
        ageDays < 1 -> SocialAgeGroup.TODAY
        ageDays < 7 -> SocialAgeGroup.THIS_WEEK
        ageDays < 30 -> SocialAgeGroup.THIS_MONTH
        else -> SocialAgeGroup.OLDER
    }
}

fun filterSocialItemsByAge(
    items: List<SocialMediaItem>,
    ageFilter: SocialAgeFilter,
    nowMs: Long = System.currentTimeMillis()
): List<SocialMediaItem> {
    if (ageFilter == SocialAgeFilter.ALL) return items
    val cutoffMs = ageFilter.minDays.toLong() * DAY_MS
    return items.filter { (nowMs - it.modifiedMs).coerceAtLeast(0L) >= cutoffMs }
}

data class SocialCleanerUiState(
    val isScanning: Boolean = false,
    val result: SocialScanResult? = null,
    val appFilter: SocialAppFilter = SocialAppFilter.ALL,
    val ageFilter: SocialAgeFilter = SocialAgeFilter.ALL,
    val selectedCategory: SocialCategory? = null,
    val isPurging: Boolean = false,
    val statusMessage: String? = null
)

class SocialCleanerViewModel(
    private val scanner: SocialMediaScanner,
    private val recycleBinManager: RecycleBinManager,
    private val statsRepository: StatsRepository? = null,
    private val trashUseCase: TrashUseCase? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SocialCleanerUiState())
    val uiState: StateFlow<SocialCleanerUiState> = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun scan() {
        viewModelScope.launch {
            _errorState.value = null
            _uiState.update { it.copy(isScanning = true, statusMessage = "Scanning WhatsApp & Telegram media...") }
            try {
                val scanResult = scanner.scan()
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        result = scanResult,
                        statusMessage = null
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Social media scan failed", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Social Scan Error", e.localizedMessage ?: "Unknown error")
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        statusMessage = "Scan completed with warning: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun setAppFilter(filter: SocialAppFilter) {
        _uiState.update { it.copy(appFilter = filter) }
    }

    fun setAgeFilter(filter: SocialAgeFilter) {
        _uiState.update { it.copy(ageFilter = filter) }
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                appFilter = SocialAppFilter.ALL,
                ageFilter = SocialAgeFilter.ALL,
                selectedCategory = null
            )
        }
    }

    fun selectCategory(cat: SocialCategory?) {
        _uiState.update { it.copy(selectedCategory = cat) }
    }

    fun filteredSummaryFor(cat: SocialCategory): SocialCategorySummary {
        val summary = _uiState.value.result?.categories?.get(cat)
            ?: return SocialCategorySummary(cat, 0L, 0, emptyList())
        val targetApp = _uiState.value.appFilter.app
        val byApp = if (targetApp == null) summary.items else summary.items.filter { it.app == targetApp }
        val items = filterSocialItemsByAge(byApp, _uiState.value.ageFilter)
        return SocialCategorySummary(
            category = cat,
            totalBytes = items.sumOf { it.sizeBytes },
            itemCount = items.size,
            items = items
        )
    }

    fun cleanCategory(cat: SocialCategory, onDone: (Long) -> Unit) {
        cleanCategoryWithIds(cat) { freed, _ -> onDone(freed) }
    }

    private fun toMediaFile(item: SocialMediaItem, category: SocialCategory = item.category): MediaFile {
        val mediaCategory = when (category) {
            SocialCategory.VOICE_NOTES -> MediaCategory.AUDIO
            SocialCategory.FORWARDED_MEMES -> {
                if (item.file.extension.lowercase() in setOf("mp4", "mkv", "mov", "3gp", "webm")) {
                    MediaCategory.VIDEO
                } else {
                    MediaCategory.IMAGE
                }
            }
            SocialCategory.SENT_DUPLICATES -> MediaCategory.IMAGE
            SocialCategory.STATUS_CACHE -> MediaCategory.VIDEO
            SocialCategory.STICKERS_GIFS -> MediaCategory.OTHER
        }
        return MediaFile(
            path = item.file.absolutePath,
            name = item.file.name,
            sizeBytes = item.sizeBytes,
            modifiedMs = item.modifiedMs,
            category = mediaCategory,
            mime = null,
            extension = item.file.extension
        )
    }

    fun cleanCategoryWithIds(cat: SocialCategory, onDone: (Long, List<Long>) -> Unit) {
        val summary = filteredSummaryFor(cat)
        if (summary.items.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isPurging = true) }
            try {
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val candidates = summary.items.map { CleanupCandidate(file = toMediaFile(it, cat)) }
                    val res = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "SOCIAL_CLEANER",
                        summaryTitle = "Social Cleaner · ${cat.title} (${candidates.size})",
                        candidates = candidates
                    )
                    statsRepository?.refresh()
                    val updatedResult = scanner.scan()
                    _uiState.update {
                        it.copy(
                            isPurging = false,
                            result = updatedResult,
                            selectedCategory = null
                        )
                    }
                    onDone(res.movedToTrashBytes, res.trashIds)
                    return@launch
                }

                var totalFreed = 0L
                val trashedIds = mutableListOf<Long>()

                for (item in summary.items) {
                    if (!item.file.exists()) continue
                    val bytes = item.sizeBytes
                    val mediaFile = toMediaFile(item, cat)
                    when (val outcome = recycleBinManager.moveToTrash(mediaFile)) {
                        is TrashOutcome.Ok -> {
                            totalFreed += bytes
                            trashedIds.add(outcome.entity.id)
                        }
                        is TrashOutcome.RequiresUserConsent -> recycleBinManager.discardStaged(outcome)
                        is TrashOutcome.Fail -> Unit
                    }
                }

                statsRepository?.refresh()
                val updatedResult = scanner.scan()
                _uiState.update {
                    it.copy(
                        isPurging = false,
                        result = updatedResult,
                        selectedCategory = null
                    )
                }
                onDone(totalFreed, trashedIds)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed purging social files", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", e.localizedMessage ?: "Failed")
                _uiState.update { it.copy(isPurging = false) }
                onDone(0L, emptyList())
            }
        }
    }

    fun cleanSingleFile(item: SocialMediaItem, onDone: () -> Unit) {
        cleanSingleFileWithIds(item) { onDone() }
    }

    fun cleanSingleFileWithIds(item: SocialMediaItem, onDone: (List<Long>) -> Unit) {
        viewModelScope.launch {
            try {
                if (item.file.exists()) {
                    val mediaFile = toMediaFile(item)
                    val safePipeline = safeCleanupUseCase
                    val ids = if (safePipeline != null) {
                        val res = safePipeline.execute(
                            action = CleanupAction.MOVE_TO_TRASH,
                            toolSource = "SOCIAL_CLEANER",
                            summaryTitle = "Social Cleaner · ${item.file.name}",
                            candidates = listOf(CleanupCandidate(file = mediaFile))
                        )
                        res.trashIds
                    } else {
                        when (val outcome = recycleBinManager.moveToTrash(mediaFile)) {
                            is TrashOutcome.Ok -> listOf(outcome.entity.id)
                            is TrashOutcome.RequiresUserConsent -> {
                                recycleBinManager.discardStaged(outcome)
                                emptyList()
                            }
                            is TrashOutcome.Fail -> emptyList()
                        }
                    }
                    statsRepository?.refresh()
                    val updatedResult = scanner.scan()
                    _uiState.update { it.copy(result = updatedResult) }
                    onDone(ids)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not clean ${item.file.name}", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", e.localizedMessage ?: "Failed")
            }
        }
    }

    fun undoTrash(ids: List<Long>, onDone: (Int) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val restored = if (trashUseCase != null) {
                    trashUseCase.restore(ids).restored
                } else {
                    recycleBinManager.restore(ids).restored
                }
                statsRepository?.refresh()
                val updatedResult = scanner.scan()
                _uiState.update { it.copy(result = updatedResult) }
                onDone(restored)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not restore social files", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", e.localizedMessage ?: "Failed")
                onDone(0)
            }
        }
    }

    fun moveSingleToVault(
        item: SocialMediaItem,
        vaultRepository: com.example.data.vault.VaultRepository,
        onDone: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                when (val res = vaultRepository.importFromPath(item.file.absolutePath, deleteOriginal = true)) {
                    is com.example.data.vault.VaultImportResult.Success -> {
                        statsRepository?.refresh()
                        val updatedResult = scanner.scan()
                        _uiState.update { it.copy(result = updatedResult) }
                        onDone(true, "Moved ${item.file.name} to Private Vault")
                    }
                    is com.example.data.vault.VaultImportResult.Failure -> {
                        onDone(false, res.reason)
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                onDone(false, e.localizedMessage ?: "Vault move failed")
            }
        }
    }
}
