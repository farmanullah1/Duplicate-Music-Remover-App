package com.example.data.rules

import com.example.core.ProtectedPathMatcher
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.cleaner.QuickFolderSource
import com.example.data.db.ScannedFileDao
import com.example.data.db.SmartRuleDao
import com.example.data.db.SmartRuleEntity
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.StatsRepository
import com.example.data.repository.toMediaFile
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialCategory
import com.example.data.social.SocialMediaScanner
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

enum class RuleSourceType(val label: String, val description: String) {
    SCREENSHOTS("Screenshots", "Device screenshot folders"),
    DOWNLOADS("Downloads", "Downloaded files & installers"),
    WHATSAPP_MEDIA("WhatsApp & Chat Media", "Chat images, videos, and status caches"),
    APK_INSTALLERS("APK Installers", "Android installer packages"),
    VOICE_NOTES("Voice Notes & Memos", "Chat audio notes & phone recordings"),
    ALL_SCANNED("All Scanned Files", "Every file indexed in the last scan")
}

enum class RuleActionType(val label: String) {
    RECYCLE_BIN("Move to Recycle Bin"),
    PRIVATE_VAULT("Move to Private Vault"),
    DELETE_PERMANENT("Delete Permanently")
}

data class SmartRuleMatchResult(
    val ruleId: Long,
    val matchedFiles: List<MediaFile>,
    val totalBytes: Long
)

data class RuleExecuteOutcome(
    val matchedCount: Int,
    val movedOrDeletedCount: Int,
    val bytesProcessed: Long,
    val failedCount: Int,
    val message: String
)

class SmartRulesRepository(
    private val smartRuleDao: SmartRuleDao,
    private val scannedFileDao: ScannedFileDao,
    private val quickFolderScanner: QuickFolderScanner,
    private val socialMediaScanner: SocialMediaScanner,
    private val settingsRepository: SettingsRepository,
    private val trashUseCase: TrashUseCase,
    private val vaultRepository: VaultRepository,
    private val cleanupHistoryRepository: CleanupHistoryRepository,
    private val statsRepository: StatsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) {
    val rulesFlow: Flow<List<SmartRuleEntity>> = smartRuleDao.allFlow()

    suspend fun ensureDefaultsSeeded() = withContext(ioDispatcher) {
        if (smartRuleDao.all().isNotEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val defaults = listOf(
            SmartRuleEntity(
                name = "Old APK Installers > 14d",
                sourceType = RuleSourceType.APK_INSTALLERS.name,
                minAgeDays = 14,
                minSizeMb = 0,
                nameContains = "",
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = true,
                includeInAutoClean = false,
                createdAtMs = now
            ),
            SmartRuleEntity(
                name = "Large Downloads > 30d (25 MB+)",
                sourceType = RuleSourceType.DOWNLOADS.name,
                minAgeDays = 30,
                minSizeMb = 25,
                nameContains = "",
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = true,
                includeInAutoClean = false,
                createdAtMs = now - 1000L
            ),
            SmartRuleEntity(
                name = "Stale Screenshots > 60d",
                sourceType = RuleSourceType.SCREENSHOTS.name,
                minAgeDays = 60,
                minSizeMb = 0,
                nameContains = "",
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = false,
                includeInAutoClean = false,
                createdAtMs = now - 2000L
            )
        )
        defaults.forEach { smartRuleDao.insert(it) }
    }

    suspend fun saveRule(rule: SmartRuleEntity): Long = withContext(ioDispatcher) {
        if (rule.id == 0L) {
            smartRuleDao.insert(rule)
        } else {
            smartRuleDao.update(rule)
            rule.id
        }
    }

    suspend fun toggleRule(id: Long, enabled: Boolean) = withContext(ioDispatcher) {
        smartRuleDao.setEnabled(id, enabled)
    }

    suspend fun setAutoCleanIncluded(id: Long, included: Boolean) = withContext(ioDispatcher) {
        val current = smartRuleDao.byId(id) ?: return@withContext
        smartRuleDao.update(current.copy(includeInAutoClean = included))
    }

    suspend fun deleteRule(id: Long) = withContext(ioDispatcher) {
        smartRuleDao.deleteById(id)
    }

    suspend fun enabledAutoCleanRules(): List<SmartRuleEntity> = withContext(ioDispatcher) {
        smartRuleDao.enabledRules().filter { it.includeInAutoClean }
    }

    suspend fun previewRule(
        rule: SmartRuleEntity,
        rootOverride: File? = null
    ): SmartRuleMatchResult = withContext(ioDispatcher) {
        val settings = settingsRepository.flow.first()
        val now = System.currentTimeMillis()
        val source = runCatching { RuleSourceType.valueOf(rule.sourceType) }.getOrDefault(RuleSourceType.DOWNLOADS)

        val candidates = collectCandidates(source, rootOverride)
        val minAgeMs = rule.minAgeDays.coerceAtLeast(0).toLong() * 86_400_000L
        val minSizeBytes = rule.minSizeMb.coerceAtLeast(0).toLong() * 1024L * 1024L
        val keyword = rule.nameContains.trim()

        val matched = candidates
            .distinctBy { it.path }
            .filter { file ->
                val diskFile = File(file.path)
                if (!diskFile.exists() || !diskFile.isFile) return@filter false
                if (ProtectedPathMatcher.isProtected(file.path, settings.protectedFolders)) return@filter false
                val ageMs = (now - file.modifiedMs).coerceAtLeast(0L)
                if (minAgeMs > 0L && ageMs < minAgeMs) return@filter false
                if (minSizeBytes > 0L && file.sizeBytes < minSizeBytes) return@filter false
                if (keyword.isNotEmpty()) {
                    val hits = file.name.contains(keyword, ignoreCase = true) ||
                        file.path.contains(keyword, ignoreCase = true)
                    if (!hits) return@filter false
                }
                true
            }
            .sortedByDescending { it.sizeBytes }

        val totalBytes = matched.sumOf { it.sizeBytes }
        if (rule.id > 0L) {
            smartRuleDao.updateMatchStats(rule.id, matched.size, totalBytes)
        }
        SmartRuleMatchResult(
            ruleId = rule.id,
            matchedFiles = matched,
            totalBytes = totalBytes
        )
    }

    suspend fun executeRule(
        rule: SmartRuleEntity,
        rootOverride: File? = null
    ): RuleExecuteOutcome = withContext(ioDispatcher) {
        val preview = previewRule(rule, rootOverride)
        if (preview.matchedFiles.isEmpty()) {
            return@withContext RuleExecuteOutcome(
                matchedCount = 0,
                movedOrDeletedCount = 0,
                bytesProcessed = 0L,
                failedCount = 0,
                message = "No files currently match \"${rule.name}\""
            )
        }

        val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)
        val safePipeline = safeCleanupUseCase
        when (action) {
            RuleActionType.RECYCLE_BIN -> {
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "SMART_RULE",
                        summaryTitle = "${rule.name} (${preview.matchedFiles.size} item${if (preview.matchedFiles.size == 1) "" else "s"})",
                        candidates = preview.matchedFiles.map { CleanupCandidate(file = it) }
                    )
                    if (rule.id > 0L) {
                        smartRuleDao.updateMatchStats(rule.id, summary.failedMessages.size, 0L)
                    }
                    return@withContext RuleExecuteOutcome(
                        matchedCount = preview.matchedFiles.size,
                        movedOrDeletedCount = summary.succeededCount,
                        bytesProcessed = summary.movedToTrashBytes,
                        failedCount = summary.failedMessages.size,
                        message = "Moved ${summary.succeededCount} file(s) to Recycle Bin"
                    )
                }

                val res = trashUseCase.trashFromGroups(mapOf(0L to preview.matchedFiles))
                val count = res.succeeded.size
                if (count > 0) {
                    cleanupHistoryRepository.recordRun(
                        toolSource = "SMART_RULE",
                        summaryTitle = "${rule.name} ($count item${if (count == 1) "" else "s"})",
                        itemCount = count,
                        bytesFreed = res.bytes,
                        trashIds = res.succeeded.map { it.id },
                        sampleNames = res.succeeded.map { it.name }.take(4),
                        movedToTrashBytes = res.bytes,
                        actionType = CleanupAction.MOVE_TO_TRASH.name
                    )
                    statsRepository.refresh()
                }
                if (rule.id > 0L) {
                    smartRuleDao.updateMatchStats(rule.id, res.failed.size, 0L)
                }
                RuleExecuteOutcome(
                    matchedCount = preview.matchedFiles.size,
                    movedOrDeletedCount = count,
                    bytesProcessed = res.bytes,
                    failedCount = res.failed.size,
                    message = "Moved $count file(s) to Recycle Bin"
                )
            }
            RuleActionType.PRIVATE_VAULT -> {
                var moved = 0
                var failed = 0
                var bytes = 0L
                val names = mutableListOf<String>()
                for (f in preview.matchedFiles) {
                    when (vaultRepository.importFromPath(f.path, deleteOriginal = true)) {
                        is VaultImportResult.Success -> {
                            moved++
                            bytes += f.sizeBytes
                            if (names.size < 4) names.add(f.name)
                        }
                        is VaultImportResult.Failure -> failed++
                    }
                }
                if (moved > 0) {
                    cleanupHistoryRepository.recordRun(
                        toolSource = "SMART_RULE_VAULT",
                        summaryTitle = "${rule.name} -> Vault ($moved item${if (moved == 1) "" else "s"})",
                        itemCount = moved,
                        bytesFreed = bytes,
                        sampleNames = names,
                        movedToTrashBytes = 0L,
                        actionType = CleanupAction.MOVE_TO_VAULT.name
                    )
                    statsRepository.refresh()
                }
                if (rule.id > 0L) {
                    smartRuleDao.updateMatchStats(rule.id, failed, 0L)
                }
                RuleExecuteOutcome(
                    matchedCount = preview.matchedFiles.size,
                    movedOrDeletedCount = moved,
                    bytesProcessed = bytes,
                    failedCount = failed,
                    message = "Encrypted $moved file(s) into Private Vault"
                )
            }
            RuleActionType.DELETE_PERMANENT -> {
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.DELETE_PERMANENT,
                        toolSource = "SMART_RULE",
                        summaryTitle = "${rule.name} (Permanent, ${preview.matchedFiles.size})",
                        candidates = preview.matchedFiles.map { CleanupCandidate(file = it) }
                    )
                    if (rule.id > 0L) {
                        smartRuleDao.updateMatchStats(rule.id, summary.failedMessages.size, 0L)
                    }
                    return@withContext RuleExecuteOutcome(
                        matchedCount = preview.matchedFiles.size,
                        movedOrDeletedCount = summary.succeededCount,
                        bytesProcessed = summary.permanentlyDeletedBytes,
                        failedCount = summary.failedMessages.size,
                        message = "Permanently deleted ${summary.succeededCount} file(s)"
                    )
                }

                val res = trashUseCase.deletePermanently(preview.matchedFiles)
                val deleted = (preview.matchedFiles.size - res.failed.size).coerceAtLeast(0)
                if (deleted > 0) {
                    cleanupHistoryRepository.recordRun(
                        toolSource = "SMART_RULE",
                        summaryTitle = "${rule.name} (Permanent, $deleted item${if (deleted == 1) "" else "s"})",
                        itemCount = deleted,
                        bytesFreed = res.bytes,
                        sampleNames = preview.matchedFiles.take(4).map { it.name },
                        movedToTrashBytes = 0L,
                        actionType = CleanupAction.DELETE_PERMANENT.name
                    )
                    if (res.bytes > 0L) settingsRepository.recordFreedTowardGoal(res.bytes)
                    statsRepository.refresh()
                }
                if (rule.id > 0L) {
                    smartRuleDao.updateMatchStats(rule.id, res.failed.size, 0L)
                }
                RuleExecuteOutcome(
                    matchedCount = preview.matchedFiles.size,
                    movedOrDeletedCount = deleted,
                    bytesProcessed = res.bytes,
                    failedCount = res.failed.size,
                    message = "Permanently deleted $deleted file(s)"
                )
            }
        }
    }

    private suspend fun collectCandidates(
        source: RuleSourceType,
        rootOverride: File?
    ): List<MediaFile> {
        return when (source) {
            RuleSourceType.SCREENSHOTS -> {
                val qf = quickFolderScanner.scan(rootOverride).items
                    .filter { it.source == QuickFolderSource.SCREENSHOTS }
                    .map { it.file }
                val db = if (rootOverride == null) {
                    scannedFileDao.all()
                        .filter { it.path.contains("/Screenshots", ignoreCase = true) }
                        .map { it.toMediaFile() }
                } else emptyList()
                qf + db
            }
            RuleSourceType.DOWNLOADS -> {
                val qf = quickFolderScanner.scan(rootOverride).items
                    .filter { it.source == QuickFolderSource.DOWNLOADS }
                    .map { it.file }
                val db = if (rootOverride == null) {
                    scannedFileDao.all()
                        .filter { it.path.contains("/Download", ignoreCase = true) }
                        .map { it.toMediaFile() }
                } else emptyList()
                qf + db
            }
            RuleSourceType.WHATSAPP_MEDIA -> {
                val qf = quickFolderScanner.scan(rootOverride).items
                    .filter { it.source == QuickFolderSource.WHATSAPP }
                    .map { it.file }
                val social = socialMediaScanner.scan(rootOverride).categories.values
                    .flatMap { it.items }
                    .filter { it.category != SocialCategory.VOICE_NOTES }
                    .map { item ->
                        MediaFile(
                            path = item.file.absolutePath,
                            name = item.file.name,
                            sizeBytes = item.sizeBytes,
                            modifiedMs = item.modifiedMs,
                            category = when (item.file.extension.lowercase()) {
                                "mp4", "mkv", "mov", "3gp", "webm" -> MediaCategory.VIDEO
                                "jpg", "jpeg", "png", "webp", "gif" -> MediaCategory.IMAGE
                                "mp3", "m4a", "opus", "ogg", "aac" -> MediaCategory.AUDIO
                                else -> MediaCategory.OTHER
                            },
                            mime = null,
                            extension = item.file.extension.lowercase()
                        )
                    }
                qf + social
            }
            RuleSourceType.APK_INSTALLERS -> {
                val qf = quickFolderScanner.scan(rootOverride).items
                    .filter { it.file.extension.lowercase() in setOf("apk", "apks", "xapk") }
                    .map { it.file }
                val db = if (rootOverride == null) {
                    scannedFileDao.all()
                        .filter { it.extension.lowercase() in setOf("apk", "apks", "xapk") }
                        .map { it.toMediaFile() }
                } else emptyList()
                qf + db
            }
            RuleSourceType.VOICE_NOTES -> {
                val voices = socialMediaScanner.scan(rootOverride).categories[SocialCategory.VOICE_NOTES]
                    ?.items.orEmpty()
                voices.map { item ->
                    MediaFile(
                        path = item.file.absolutePath,
                        name = item.file.name,
                        sizeBytes = item.sizeBytes,
                        modifiedMs = item.modifiedMs,
                        category = MediaCategory.AUDIO,
                        mime = null,
                        extension = item.file.extension.lowercase()
                    )
                }
            }
            RuleSourceType.ALL_SCANNED -> {
                if (rootOverride != null) {
                    quickFolderScanner.scan(rootOverride).items.map { it.file }
                } else {
                    scannedFileDao.all().map { it.toMediaFile() }
                }
            }
        }
    }
}
