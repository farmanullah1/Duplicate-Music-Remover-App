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
import kotlinx.coroutines.ensureActive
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
    val message: String,
    val trashIds: List<Long> = emptyList(),
    val isDuplicateOperation: Boolean = false
)

data class RulePreviewDigest(
    val digestId: Long,
    val generatedAtMs: Long,
    val matchedRuleCount: Int,
    val safeRuleCount: Int,
    val safeFileCount: Int,
    val safeBytes: Long,
    val permanentRuleCount: Int,
    val permanentFileCount: Int,
    val permanentBytes: Long,
    val previewsByRuleId: Map<Long, SmartRuleMatchResult> = emptyMap()
) {
    val totalFileCount: Int get() = safeFileCount + permanentFileCount
    val totalBytes: Long get() = safeBytes + permanentBytes
    val hasMatches: Boolean get() = totalFileCount > 0
}

data class ApprovedSafeRulesResult(
    val executedRules: Int,
    val movedCount: Int,
    val bytesMoved: Long,
    val failedCount: Int,
    val trashIds: List<Long>,
    val remainingPermanentRuleCount: Int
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
    val enabledCount: Flow<Int> = smartRuleDao.enabledCountFlow()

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
                val isContent = file.uri != null || file.path.startsWith("content://")
                val diskFile = File(file.path)
                if (!isContent && (!diskFile.exists() || !diskFile.isFile)) return@filter false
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

    suspend fun buildAutoCleanDigest(
        nowMs: Long = System.currentTimeMillis(),
        persist: Boolean = true,
        rootOverride: File? = null
    ): RulePreviewDigest = withContext(ioDispatcher) {
        val rules = enabledAutoCleanRules()
        var matchedRuleCount = 0
        var safeRuleCount = 0
        var safeFileCount = 0
        var safeBytes = 0L
        var permanentRuleCount = 0
        var permanentFileCount = 0
        var permanentBytes = 0L
        val previewMap = LinkedHashMap<Long, SmartRuleMatchResult>(rules.size)

        for (rule in rules) {
            ensureActive()
            val preview = previewRule(rule, rootOverride)
            previewMap[rule.id] = preview
            if (preview.matchedFiles.isEmpty()) continue
            when (runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)) {
                RuleActionType.RECYCLE_BIN -> {
                    matchedRuleCount++
                    safeRuleCount++
                    safeFileCount += preview.matchedFiles.size
                    safeBytes += preview.totalBytes
                }
                RuleActionType.DELETE_PERMANENT -> {
                    matchedRuleCount++
                    permanentRuleCount++
                    permanentFileCount += preview.matchedFiles.size
                    permanentBytes += preview.totalBytes
                }
                RuleActionType.PRIVATE_VAULT -> {
                    // Vault-move rules are never batched into quick delete approval.
                }
            }
        }

        val digestId = if (safeFileCount + permanentFileCount > 0) nowMs.coerceAtLeast(1L) else 0L
        val digest = RulePreviewDigest(
            digestId = digestId,
            generatedAtMs = nowMs,
            matchedRuleCount = matchedRuleCount,
            safeRuleCount = safeRuleCount,
            safeFileCount = safeFileCount,
            safeBytes = safeBytes,
            permanentRuleCount = permanentRuleCount,
            permanentFileCount = permanentFileCount,
            permanentBytes = permanentBytes,
            previewsByRuleId = previewMap
        )

        if (persist) {
            settingsRepository.update { s ->
                if (digest.hasMatches) {
                    s.copy(
                        pendingRuleDigestId = digest.digestId,
                        pendingRuleDigestAtMs = digest.generatedAtMs,
                        pendingRuleDigestRuleCount = digest.matchedRuleCount,
                        pendingRuleDigestSafeCount = digest.safeFileCount,
                        pendingRuleDigestSafeBytes = digest.safeBytes,
                        pendingRuleDigestPermanentCount = digest.permanentFileCount,
                        pendingRuleDigestPermanentBytes = digest.permanentBytes
                    )
                } else {
                    s.clearedRuleDigest()
                }
            }
        }
        digest
    }

    suspend fun executeApprovedSafeRules(
        digestId: Long,
        rootOverride: File? = null
    ): ApprovedSafeRulesResult = withContext(ioDispatcher) {
        val rules = enabledAutoCleanRules()
        var executedRules = 0
        var movedCount = 0
        var bytesMoved = 0L
        var failedCount = 0
        val allTrashIds = mutableListOf<Long>()
        val safeDigestId = digestId.coerceAtLeast(1L)

        for (rule in rules) {
            ensureActive()
            val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)
            if (action != RuleActionType.RECYCLE_BIN) continue
            val outcome = executeRule(
                rule = rule,
                rootOverride = rootOverride,
                operationKey = "auto_rule_digest:$safeDigestId:${rule.id}"
            )
            if (outcome.isDuplicateOperation) continue
            if (outcome.movedOrDeletedCount > 0) {
                executedRules++
                movedCount += outcome.movedOrDeletedCount
                bytesMoved += outcome.bytesProcessed
                allTrashIds.addAll(outcome.trashIds)
            }
            failedCount += outcome.failedCount
        }

        var remainingPermRules = 0
        var remainingPermFiles = 0
        var remainingPermBytes = 0L
        for (rule in rules) {
            ensureActive()
            if (rule.actionType != RuleActionType.DELETE_PERMANENT.name) continue
            val preview = previewRule(rule, rootOverride)
            if (preview.matchedFiles.isNotEmpty()) {
                remainingPermRules++
                remainingPermFiles += preview.matchedFiles.size
                remainingPermBytes += preview.totalBytes
            }
        }

        settingsRepository.update { s ->
            if (remainingPermFiles > 0) {
                s.copy(
                    pendingRuleDigestId = if (s.pendingRuleDigestId > 0L) s.pendingRuleDigestId else safeDigestId,
                    pendingRuleDigestRuleCount = remainingPermRules,
                    pendingRuleDigestSafeCount = 0,
                    pendingRuleDigestSafeBytes = 0L,
                    pendingRuleDigestPermanentCount = remainingPermFiles,
                    pendingRuleDigestPermanentBytes = remainingPermBytes
                )
            } else {
                s.clearedRuleDigest()
            }
        }

        ApprovedSafeRulesResult(
            executedRules = executedRules,
            movedCount = movedCount,
            bytesMoved = bytesMoved,
            failedCount = failedCount,
            trashIds = allTrashIds,
            remainingPermanentRuleCount = remainingPermRules
        )
    }

    suspend fun dismissPendingDigest() = withContext(ioDispatcher) {
        settingsRepository.update { it.clearedRuleDigest() }
    }

    suspend fun executeRule(
        rule: SmartRuleEntity,
        rootOverride: File? = null,
        operationKey: String? = null
    ): RuleExecuteOutcome = withContext(ioDispatcher) {
        val normalizedOpKey = operationKey?.takeIf { it.isNotBlank() }
        if (normalizedOpKey != null && cleanupHistoryRepository.existsByOperationKey(normalizedOpKey)) {
            return@withContext RuleExecuteOutcome(
                matchedCount = 0,
                movedOrDeletedCount = 0,
                bytesProcessed = 0L,
                failedCount = 0,
                message = "Rule \"${rule.name}\" was already executed for this digest",
                isDuplicateOperation = true
            )
        }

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
                        candidates = preview.matchedFiles.map { CleanupCandidate(file = it) },
                        operationKey = normalizedOpKey
                    )
                    if (rule.id > 0L) {
                        smartRuleDao.updateMatchStats(rule.id, summary.failedMessages.size, 0L)
                    }
                    return@withContext RuleExecuteOutcome(
                        matchedCount = preview.matchedFiles.size,
                        movedOrDeletedCount = summary.succeededCount,
                        bytesProcessed = summary.movedToTrashBytes,
                        failedCount = summary.failedMessages.size,
                        message = "Moved ${summary.succeededCount} file(s) to Recycle Bin",
                        trashIds = summary.trashIds,
                        isDuplicateOperation = summary.isDuplicateOperation
                    )
                }

                val res = trashUseCase.trashFromGroups(mapOf(0L to preview.matchedFiles))
                val count = res.succeeded.size
                val ids = res.succeeded.map { it.id }
                if (count > 0) {
                    cleanupHistoryRepository.recordRun(
                        toolSource = "SMART_RULE",
                        summaryTitle = "${rule.name} ($count item${if (count == 1) "" else "s"})",
                        itemCount = count,
                        bytesFreed = res.bytes,
                        trashIds = ids,
                        sampleNames = res.succeeded.map { it.name }.take(4),
                        movedToTrashBytes = res.bytes,
                        actionType = CleanupAction.MOVE_TO_TRASH.name,
                        operationKey = normalizedOpKey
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
                    message = "Moved $count file(s) to Recycle Bin",
                    trashIds = ids
                )
            }
            RuleActionType.PRIVATE_VAULT -> {
                val protectedFolders = settingsRepository.flow.first().protectedFolders
                var moved = 0
                var failed = 0
                var bytes = 0L
                val names = mutableListOf<String>()
                for (f in preview.matchedFiles) {
                    ensureActive()
                    if (ProtectedPathMatcher.isProtected(f.path, protectedFolders)) {
                        failed++
                        continue
                    }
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
                        actionType = CleanupAction.MOVE_TO_VAULT.name,
                        operationKey = normalizedOpKey
                    )
                    settingsRepository.update { it.copy(lastVaultItemAddedAtMs = System.currentTimeMillis()) }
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
                        candidates = preview.matchedFiles.map { CleanupCandidate(file = it) },
                        operationKey = normalizedOpKey
                    )
                    if (rule.id > 0L) {
                        smartRuleDao.updateMatchStats(rule.id, summary.failedMessages.size, 0L)
                    }
                    return@withContext RuleExecuteOutcome(
                        matchedCount = preview.matchedFiles.size,
                        movedOrDeletedCount = summary.succeededCount,
                        bytesProcessed = summary.permanentlyDeletedBytes,
                        failedCount = summary.failedMessages.size,
                        message = "Permanently deleted ${summary.succeededCount} file(s)",
                        isDuplicateOperation = summary.isDuplicateOperation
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
                        actionType = CleanupAction.DELETE_PERMANENT.name,
                        operationKey = normalizedOpKey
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
                    .filter { it.canDelete && it.source == QuickFolderSource.SCREENSHOTS }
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
                    .filter { it.canDelete && it.source == QuickFolderSource.DOWNLOADS }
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
                    .filter { it.canDelete && it.source == QuickFolderSource.WHATSAPP }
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
                    .filter { it.canDelete && it.file.extension.lowercase() in setOf("apk", "apks", "xapk") }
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
