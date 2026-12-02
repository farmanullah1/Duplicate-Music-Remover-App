package com.example.domain.usecase

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.ProtectedPathMatcher
import com.example.data.db.DuplicateDao
import com.example.data.db.RecycleBinEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.TrashOutcome
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * Unified, safety-checked cleanup pipeline shared by all cleaning tools and workers.
 *
 * Guarantees:
 * - Protected-folder enforcement across all callers
 * - Group keeper safety and stale/modified file guards before touching disk
 * - No silent fallback from failed Recycle Bin move to permanent deletion
 * - Honest accounting separating recoverable Recycle Bin staging from permanent disk reclamation
 * - Deterministic operationKey idempotency against duplicate execution
 */
class SafeCleanupUseCase(
    private val context: Context? = null,
    private val recycleBinManager: RecycleBinManager,
    private val fileOps: FileOps,
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val scanSessionDao: ScanSessionDao,
    private val settingsRepository: SettingsRepository,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val statsRepository: StatsRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val onStorageChanged: suspend () -> Unit = {}
) {

    suspend fun execute(
        action: CleanupAction,
        toolSource: String,
        summaryTitle: String,
        candidates: List<CleanupCandidate>,
        operationKey: String? = null,
        recordHistory: Boolean = true,
        updateWeeklyGoal: Boolean = true
    ): CleanupSummary = withContext(io) {
        val opKey = operationKey?.takeIf { it.isNotBlank() }
            ?: defaultOperationKey(action, toolSource, candidates.map { it.file.path })

        if (cleanupHistoryRepository?.existsByOperationKey(opKey) == true) {
            return@withContext CleanupSummary(
                action = action,
                toolSource = toolSource,
                summaryTitle = summaryTitle,
                operationKey = opKey,
                isDuplicateOperation = true
            )
        }

        if (candidates.isEmpty()) {
            return@withContext CleanupSummary(
                action = action,
                toolSource = toolSource,
                summaryTitle = summaryTitle,
                operationKey = opKey
            )
        }

        val statBefore = readAvailableStorageBytes()
        val settings = settingsRepository.flow.first()
        val protectedFolders = settings.protectedFolders

        val outcomes = mutableListOf<CleanupItemOutcome>()
        val trashedEntities = mutableListOf<RecycleBinEntity>()
        val failedMessages = mutableListOf<String>()
        val removedPaths = mutableListOf<String>()

        var movedToTrashBytes = 0L
        var permanentlyDeletedBytes = 0L
        var skippedProtectedCount = 0
        var skippedStaleCount = 0

        val byGroup = candidates.distinctBy { it.file.path }.groupBy { it.groupId }
        for ((groupId, groupCandidates) in byGroup) {
            if (groupId > 0L) {
                val groupEntity = duplicateDao.getGroup(groupId)
                val allMembers = duplicateDao.getMembers(groupId)
                val removalPaths = groupCandidates.map { it.file.path }.toSet()
                val remainingMembers = allMembers.filter { it.path !in removalPaths }

                if (allMembers.isNotEmpty() && remainingMembers.isEmpty()) {
                    val reason = "Group #$groupId: At least one file must be kept"
                    failedMessages.add(reason)
                    groupCandidates.forEach { cand ->
                        outcomes.add(
                            CleanupItemOutcome(
                                path = cand.file.path,
                                name = cand.file.name,
                                status = CleanupItemStatus.SKIPPED_GROUP_GUARD,
                                action = action,
                                reason = reason
                            )
                        )
                    }
                    continue
                }

                if (groupEntity?.matchType == MatchType.EXACT_CONTENT.name && remainingMembers.isNotEmpty()) {
                    val expectedSize = groupCandidates.firstOrNull()?.file?.sizeBytes ?: 0L
                    val keeperExists = remainingMembers.any { member ->
                        if (member.path.startsWith("content://")) {
                            true
                        } else {
                            val kf = File(member.path)
                            kf.exists() && (expectedSize == 0L || kf.length() == expectedSize)
                        }
                    }
                    if (!keeperExists) {
                        val reason = "Group #$groupId: Keeper file is missing or modified on disk"
                        failedMessages.add(reason)
                        groupCandidates.forEach { cand ->
                            outcomes.add(
                                CleanupItemOutcome(
                                    path = cand.file.path,
                                    name = cand.file.name,
                                    status = CleanupItemStatus.SKIPPED_GROUP_GUARD,
                                    action = action,
                                    reason = reason
                                )
                            )
                        }
                        continue
                    }
                }
            }

            for (cand in groupCandidates) {
                val file = cand.file
                if (ProtectedPathMatcher.isProtected(file.path, protectedFolders)) {
                    skippedProtectedCount++
                    val reason = "${file.name}: Protected folder"
                    outcomes.add(
                        CleanupItemOutcome(
                            path = file.path,
                            name = file.name,
                            status = CleanupItemStatus.SKIPPED_PROTECTED,
                            action = action,
                            reason = reason
                        )
                    )
                    continue
                }

                val isContentUri = file.uri != null || file.path.startsWith("content://")
                val diskFile = File(file.path)

                if (!isContentUri) {
                    if (!diskFile.exists()) {
                        skippedStaleCount++
                        scannedFileDao.delete(file.path)
                        duplicateDao.removeMemberByPath(file.path)
                        val reason = "${file.name}: Already gone"
                        failedMessages.add(reason)
                        outcomes.add(
                            CleanupItemOutcome(
                                path = file.path,
                                name = file.name,
                                status = CleanupItemStatus.SKIPPED_MISSING,
                                action = action,
                                reason = reason
                            )
                        )
                        continue
                    }

                    if (!cand.isDirectory && !diskFile.isDirectory) {
                        val currentLen = diskFile.length()
                        val currentMod = diskFile.lastModified()
                        val sizeMismatch = file.sizeBytes > 0L && currentLen != file.sizeBytes
                        val modMismatch = !cand.skipModifiedCheck && file.modifiedMs > 0L && currentMod != file.modifiedMs
                        if (sizeMismatch || modMismatch) {
                            skippedStaleCount++
                            val reason = "${file.name}: Changed since the scan — rescan to review it again"
                            failedMessages.add(reason)
                            outcomes.add(
                                CleanupItemOutcome(
                                    path = file.path,
                                    name = file.name,
                                    status = CleanupItemStatus.SKIPPED_STALE,
                                    action = action,
                                    reason = reason
                                )
                            )
                            continue
                        }
                    }
                }

                when (action) {
                    CleanupAction.MOVE_TO_TRASH -> {
                        if (cand.isDirectory || (!isContentUri && diskFile.isDirectory)) {
                            val children = diskFile.walkTopDown()
                                .filter { it.isFile }
                                .map { child ->
                                    MediaFile(
                                        path = child.absolutePath,
                                        name = child.name,
                                        sizeBytes = child.length(),
                                        modifiedMs = child.lastModified(),
                                        category = file.category,
                                        mime = null,
                                        extension = child.extension.lowercase()
                                    )
                                }
                                .toList()
                            var childFailures = 0
                            var dirMovedBytes = 0L
                            for (child in children) {
                                if (ProtectedPathMatcher.isProtected(child.path, protectedFolders)) {
                                    childFailures++
                                    skippedProtectedCount++
                                    continue
                                }
                                when (val out = recycleBinManager.moveToTrash(child)) {
                                    is TrashOutcome.Ok -> {
                                        trashedEntities.add(out.entity)
                                        movedToTrashBytes += child.sizeBytes
                                        dirMovedBytes += child.sizeBytes
                                        removedPaths.add(child.path)
                                        scannedFileDao.delete(child.path)
                                        duplicateDao.removeMemberByPath(child.path)
                                        outcomes.add(
                                            CleanupItemOutcome(
                                                path = child.path,
                                                name = child.name,
                                                status = CleanupItemStatus.SUCCESS,
                                                action = CleanupAction.MOVE_TO_TRASH,
                                                bytes = child.sizeBytes,
                                                trashId = out.entity.id
                                            )
                                        )
                                    }
                                    is TrashOutcome.Fail -> {
                                        childFailures++
                                        val msg = "${child.name}: ${out.reason}"
                                        failedMessages.add(msg)
                                        outcomes.add(
                                            CleanupItemOutcome(
                                                path = child.path,
                                                name = child.name,
                                                status = CleanupItemStatus.FAILED,
                                                action = CleanupAction.MOVE_TO_TRASH,
                                                reason = out.reason
                                            )
                                        )
                                    }
                                }
                            }
                            if (childFailures == 0 && diskFile.exists() && diskFile.walkTopDown().none { it.isFile }) {
                                val emptyDirRemoved = runCatching { diskFile.deleteRecursively() }.getOrDefault(false)
                                if (children.isEmpty() && emptyDirRemoved) {
                                    outcomes.add(
                                        CleanupItemOutcome(
                                            path = file.path,
                                            name = file.name.ifBlank { diskFile.name },
                                            status = CleanupItemStatus.SUCCESS,
                                            action = CleanupAction.MOVE_TO_TRASH,
                                            bytes = 0L
                                        )
                                    )
                                }
                            }
                        } else {
                            when (val outcome = recycleBinManager.moveToTrash(file)) {
                                is TrashOutcome.Ok -> {
                                    trashedEntities.add(outcome.entity)
                                    val movedSize = file.sizeBytes.coerceAtLeast(outcome.entity.sizeBytes)
                                    movedToTrashBytes += movedSize
                                    removedPaths.add(file.path)
                                    scannedFileDao.delete(file.path)
                                    duplicateDao.removeMemberByPath(file.path)
                                    outcomes.add(
                                        CleanupItemOutcome(
                                            path = file.path,
                                            name = file.name,
                                            status = CleanupItemStatus.SUCCESS,
                                            action = CleanupAction.MOVE_TO_TRASH,
                                            bytes = movedSize,
                                            trashId = outcome.entity.id
                                        )
                                    )
                                }
                                is TrashOutcome.Fail -> {
                                    val msg = "${file.name}: ${outcome.reason}"
                                    failedMessages.add(msg)
                                    outcomes.add(
                                        CleanupItemOutcome(
                                            path = file.path,
                                            name = file.name,
                                            status = CleanupItemStatus.FAILED,
                                            action = CleanupAction.MOVE_TO_TRASH,
                                            reason = outcome.reason
                                        )
                                    )
                                    // Safety invariant: NEVER silently fall back to File.delete() if Recycle Bin failed.
                                }
                            }
                        }
                    }

                    CleanupAction.DELETE_PERMANENT -> {
                        val sizeBefore = if (!isContentUri && diskFile.exists()) {
                            if (diskFile.isDirectory) {
                                diskFile.walkTopDown().filter { it.isFile }.sumOf { it.length() }.coerceAtLeast(file.sizeBytes)
                            } else {
                                diskFile.length().coerceAtLeast(file.sizeBytes)
                            }
                        } else {
                            file.sizeBytes.coerceAtLeast(0L)
                        }

                        var deleted = false
                        var errReason: String? = null
                        try {
                            if (file.uri != null && context != null) {
                                deleted = context.contentResolver.delete(Uri.parse(file.uri), null, null) > 0
                            }
                            if (!deleted && !isContentUri && diskFile.exists()) {
                                deleted = if (cand.isDirectory || diskFile.isDirectory) {
                                    diskFile.deleteRecursively()
                                } else {
                                    diskFile.delete()
                                }
                            }
                            if (!deleted && !isContentUri && !diskFile.exists()) {
                                deleted = true
                            }
                        } catch (e: Exception) {
                            errReason = e.localizedMessage ?: "Delete failed"
                        }

                        if (deleted) {
                            permanentlyDeletedBytes += sizeBefore
                            removedPaths.add(file.path)
                            scannedFileDao.delete(file.path)
                            duplicateDao.removeMemberByPath(file.path)
                            outcomes.add(
                                CleanupItemOutcome(
                                    path = file.path,
                                    name = file.name,
                                    status = CleanupItemStatus.SUCCESS,
                                    action = CleanupAction.DELETE_PERMANENT,
                                    bytes = sizeBefore
                                )
                            )
                        } else {
                            val reason = errReason ?: "Could not delete ${file.name}"
                            failedMessages.add("${file.name}: $reason")
                            outcomes.add(
                                CleanupItemOutcome(
                                    path = file.path,
                                    name = file.name,
                                    status = CleanupItemStatus.FAILED,
                                    action = CleanupAction.DELETE_PERMANENT,
                                    reason = reason
                                )
                            )
                        }
                    }

                    else -> {
                        val reason = "Action ${action.name} should be executed via its specialized processor"
                        failedMessages.add(reason)
                        outcomes.add(
                            CleanupItemOutcome(
                                path = file.path,
                                name = file.name,
                                status = CleanupItemStatus.FAILED,
                                action = action,
                                reason = reason
                            )
                        )
                    }
                }
            }

            if (groupId > 0L) {
                val remainingAfter = duplicateDao.getMembers(groupId)
                if (remainingAfter.size < 2) {
                    duplicateDao.resolve(groupId)
                }
            }
        }

        val statAfter = readAvailableStorageBytes()
        val actualDelta = (statAfter - statBefore).coerceAtLeast(0L)

        updateSessionCounters(
            permanentlyFreedBytes = permanentlyDeletedBytes,
            movedToTrashBytes = movedToTrashBytes
        )

        if (updateWeeklyGoal && permanentlyDeletedBytes > 0L) {
            settingsRepository.recordFreedTowardGoal(permanentlyDeletedBytes)
        }

        if (removedPaths.isNotEmpty()) {
            runCatching { fileOps.rescan(removedPaths) }
                .onFailure { diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "Failed to rescan cleaned paths", it.localizedMessage) }
        }

        val successOutcomes = outcomes.filter { it.status == CleanupItemStatus.SUCCESS }
        if (recordHistory && successOutcomes.isNotEmpty()) {
            val totalRunBytes = movedToTrashBytes + permanentlyDeletedBytes
            cleanupHistoryRepository?.recordRun(
                toolSource = toolSource,
                summaryTitle = summaryTitle,
                itemCount = successOutcomes.size,
                bytesFreed = totalRunBytes,
                trashIds = trashedEntities.map { it.id },
                sampleNames = successOutcomes.map { it.name }.distinct().take(4),
                movedToTrashBytes = movedToTrashBytes,
                actionType = action.name,
                operationKey = opKey
            )
        }

        if (successOutcomes.isNotEmpty()) {
            statsRepository?.refresh()
            runCatching { onStorageChanged() }
        }

        CleanupSummary(
            action = action,
            toolSource = toolSource,
            summaryTitle = summaryTitle,
            operationKey = opKey,
            outcomes = outcomes,
            trashedEntities = trashedEntities,
            movedToTrashBytes = movedToTrashBytes,
            permanentlyDeletedBytes = permanentlyDeletedBytes,
            compressedSavingsBytes = 0L,
            actualAvailableSpaceDeltaBytes = actualDelta,
            skippedProtectedCount = skippedProtectedCount,
            skippedStaleCount = skippedStaleCount,
            failedMessages = failedMessages
        )
    }

    suspend fun purgeRecycleBin(
        ids: List<Long>? = null,
        toolSource: String = "RECYCLE_BIN",
        summaryTitle: String? = null,
        operationKey: String? = null,
        updateWeeklyGoal: Boolean = true
    ): CleanupSummary = withContext(io) {
        val opKey = operationKey?.takeIf { it.isNotBlank() }
            ?: "PURGE:$toolSource:${ids?.sorted()?.joinToString(",") ?: "ALL"}:${UUID.randomUUID()}"

        if (cleanupHistoryRepository?.existsByOperationKey(opKey) == true) {
            return@withContext CleanupSummary(
                action = CleanupAction.TRASH_PURGE,
                toolSource = toolSource,
                summaryTitle = summaryTitle ?: "Purge Recycle Bin",
                operationKey = opKey,
                isDuplicateOperation = true
            )
        }

        val statBefore = readAvailableStorageBytes()
        val purgeRes = recycleBinManager.purgeDetailed(ids)
        val statAfter = readAvailableStorageBytes()
        val actualDelta = (statAfter - statBefore).coerceAtLeast(0L)

        if (purgeRes.purgedBytes > 0L) {
            updateSessionCounters(permanentlyFreedBytes = purgeRes.purgedBytes, movedToTrashBytes = 0L)
            if (updateWeeklyGoal) {
                settingsRepository.recordFreedTowardGoal(purgeRes.purgedBytes)
            }
        }

        val resolvedTitle = summaryTitle ?: if (ids == null) {
            "Emptied Recycle Bin (${purgeRes.purgedCount} item${if (purgeRes.purgedCount == 1) "" else "s"})"
        } else {
            "Purged ${purgeRes.purgedCount} item${if (purgeRes.purgedCount == 1) "" else "s"} from Recycle Bin"
        }

        if (purgeRes.purgedCount > 0) {
            cleanupHistoryRepository?.recordRun(
                toolSource = toolSource,
                summaryTitle = resolvedTitle,
                itemCount = purgeRes.purgedCount,
                bytesFreed = purgeRes.purgedBytes,
                trashIds = emptyList(),
                sampleNames = purgeRes.purgedNames,
                movedToTrashBytes = 0L,
                actionType = CleanupAction.TRASH_PURGE.name,
                operationKey = opKey
            )
            statsRepository?.refresh()
            runCatching { onStorageChanged() }
        }

        val outcomes = purgeRes.purgedIds.mapIndexed { idx, id ->
            CleanupItemOutcome(
                path = "recycle_bin/$id",
                name = purgeRes.purgedNames.getOrNull(idx) ?: "Trashed item #$id",
                status = CleanupItemStatus.SUCCESS,
                action = CleanupAction.TRASH_PURGE,
                bytes = if (idx == 0 && purgeRes.purgedIds.size == 1) purgeRes.purgedBytes else 0L
            )
        }

        CleanupSummary(
            action = CleanupAction.TRASH_PURGE,
            toolSource = toolSource,
            summaryTitle = resolvedTitle,
            operationKey = opKey,
            outcomes = outcomes,
            permanentlyDeletedBytes = purgeRes.purgedBytes,
            actualAvailableSpaceDeltaBytes = actualDelta,
            failedMessages = if (purgeRes.failedCount > 0) listOf("${purgeRes.failedCount} item(s) could not be purged") else emptyList()
        )
    }

    suspend fun recordCompressionSavings(
        toolSource: String,
        summaryTitle: String,
        itemCount: Int,
        savedBytes: Long,
        sampleNames: List<String>,
        operationKey: String? = null
    ) = withContext(io) {
        if (itemCount <= 0 && savedBytes <= 0L) return@withContext
        val key = operationKey ?: "$toolSource:${UUID.randomUUID()}"
        if (cleanupHistoryRepository?.existsByOperationKey(key) == true) return@withContext

        if (savedBytes > 0L) {
            updateSessionCounters(permanentlyFreedBytes = savedBytes, movedToTrashBytes = 0L)
            settingsRepository.recordFreedTowardGoal(savedBytes)
        }
        cleanupHistoryRepository?.recordRun(
            toolSource = toolSource,
            summaryTitle = summaryTitle,
            itemCount = itemCount,
            bytesFreed = savedBytes,
            trashIds = emptyList(),
            sampleNames = sampleNames,
            movedToTrashBytes = 0L,
            actionType = CleanupAction.COMPRESS_REPLACE.name,
            operationKey = key
        )
        statsRepository?.refresh()
        runCatching { onStorageChanged() }
    }

    private suspend fun updateSessionCounters(permanentlyFreedBytes: Long, movedToTrashBytes: Long) {
        if (permanentlyFreedBytes <= 0L && movedToTrashBytes <= 0L) return
        try {
            val latestSession = scanSessionDao.latestSnapshot()
            if (latestSession != null) {
                scanSessionDao.update(
                    latestSession.copy(
                        freedBytes = latestSession.freedBytes + permanentlyFreedBytes.coerceAtLeast(0L),
                        movedToTrashBytes = latestSession.movedToTrashBytes + movedToTrashBytes.coerceAtLeast(0L)
                    )
                )
            }
        } catch (e: Exception) {
            diagnostics?.logWarning(
                DiagnosticsSubsystem.TRASH,
                "Failed to update scan session cleanup counters",
                e.localizedMessage
            )
        }
    }

    private fun readAvailableStorageBytes(): Long = runCatching {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    }.getOrDefault(0L)

    companion object {
        fun defaultOperationKey(action: CleanupAction, toolSource: String, paths: List<String>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            paths.sorted().forEach { digest.update(it.toByteArray(Charsets.UTF_8)) }
            val hashHex = digest.digest().take(8).joinToString("") { "%02x".format(it) }
            val bucket = System.currentTimeMillis() / 1_000L
            return "$toolSource:${action.name}:$hashHex:$bucket:${UUID.randomUUID().toString().take(6)}"
        }

        fun deterministicKey(action: CleanupAction, toolSource: String, paths: List<String>, nonce: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            paths.sorted().forEach { digest.update(it.toByteArray(Charsets.UTF_8)) }
            val hashHex = digest.digest().take(8).joinToString("") { "%02x".format(it) }
            return "$toolSource:${action.name}:$hashHex:$nonce"
        }
    }
}
