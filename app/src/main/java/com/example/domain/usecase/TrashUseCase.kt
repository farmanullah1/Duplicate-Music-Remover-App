package com.example.domain.usecase

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import com.example.core.ProtectedPathMatcher
import com.example.data.db.DuplicateDao
import com.example.data.db.RecycleBinDao
import com.example.data.db.RecycleBinEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.RestoreConflictPolicy
import com.example.data.trash.RestoreResult
import com.example.data.trash.ScopedDeleteCoordinator
import com.example.data.trash.ScopedDeletePrompter
import com.example.data.trash.TrashOutcome
import com.example.domain.model.MatchType
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class BatchResult(
    val succeeded: List<RecycleBinEntity>,
    val failed: List<String>,
    val bytes: Long
)

class TrashUseCase(
    private val recycleBinManager: RecycleBinManager,
    private val fileOps: FileOps,
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val scanSessionDao: ScanSessionDao,
    private val recycleBinDao: RecycleBinDao,
    private val io: CoroutineDispatcher,
    private val onStorageChanged: suspend () -> Unit = {},
    private val context: Context? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val scopedDeletePrompter: ScopedDeletePrompter? = null
) {
    val progress = MutableStateFlow(0 to 0) // (done, total)

    suspend fun trashFromGroups(
        requests: Map<Long, List<MediaFile>>
    ): BatchResult = withContext(io) {
        val allFiles = requests.values.flatten()
        val total = allFiles.size
        progress.value = 0 to total

        val succeeded = mutableListOf<RecycleBinEntity>()
        val failed = mutableListOf<String>()
        var freedBytes = 0L
        val removedPaths = mutableListOf<String>()
        val protectedFolders = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
        val ungroupedKeepers = findImplicitDuplicateKeepers(
            requests.filterKeys { it <= 0L }.values.flatten()
        )

        var done = 0

        for ((groupId, filesToRemove) in requests) {
            try {
                if (groupId > 0L) {
                    val groupEntity = duplicateDao.getGroup(groupId)
                    val allMembers = duplicateDao.getMembers(groupId)

                    // Group-safety: ensure we never remove all members of a group
                    val remainingMembers = allMembers.filter { m -> filesToRemove.none { it.path == m.path } }
                    if (remainingMembers.isEmpty()) {
                        failed.add("Group #$groupId: At least one file must be kept")
                        done += filesToRemove.size
                        progress.value = done to total
                        continue
                    }

                    // For EXACT_CONTENT: verify that at least one keeper still exists on disk with matching size
                    if (groupEntity?.matchType == MatchType.EXACT_CONTENT.name) {
                        val expectedSize = filesToRemove.firstOrNull()?.sizeBytes ?: 0L
                        val keeperExists = remainingMembers.any { member ->
                            if (member.path.startsWith("content://")) {
                                true
                            } else {
                                val f = File(member.path)
                                f.exists() && (expectedSize == 0L || f.length() == expectedSize)
                            }
                        }
                        if (!keeperExists) {
                            failed.add("Group #$groupId: Keeper file is missing or modified on disk")
                            done += filesToRemove.size
                            progress.value = done to total
                            continue
                        }
                    }
                }

                for (file in filesToRemove) {
                    coroutineContext.ensureActive()
                    try {
                        if (ProtectedPathMatcher.isProtected(file.path, protectedFolders)) {
                            failed.add("${file.name}: Protected folder")
                            continue
                        }
                        if (groupId <= 0L) {
                            val guardedGroupId = ungroupedKeepers[file.path]
                            if (guardedGroupId != null) {
                                failed.add("Group #$guardedGroupId: At least one copy must be kept (${file.name})")
                                continue
                            }
                        }
                        // Safety check: verify file is unchanged before touching it
                        if (file.uri == null && !file.path.startsWith("content://")) {
                            val f = File(file.path)
                            if (!f.exists()) {
                                failed.add("${file.name}: Already gone")
                                scannedFileDao.delete(file.path)
                                duplicateDao.removeMemberByPath(file.path)
                                continue
                            }
                            if (f.length() != file.sizeBytes || f.lastModified() != file.modifiedMs) {
                                failed.add("${file.name}: Changed since the scan — rescan to review it again")
                                continue
                            }
                        }

                        val outcome = recycleBinManager.moveToTrash(file)
                        when (outcome) {
                            is TrashOutcome.Ok -> {
                                succeeded.add(outcome.entity)
                                freedBytes += file.sizeBytes
                                removedPaths.add(file.path)
                                scannedFileDao.delete(file.path)
                                duplicateDao.removeMemberByPath(file.path)
                            }
                            is TrashOutcome.RequiresUserConsent -> {
                                recycleBinManager.discardStaged(outcome)
                                failed.add("${file.name}: System delete confirmation required")
                            }
                            is TrashOutcome.Fail -> {
                                failed.add("${file.name}: ${outcome.reason}")
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        failed.add("${file.name}: ${e.localizedMessage ?: "Failed to clean"}")
                    } finally {
                        done++
                        progress.value = done to total
                    }
                }

                // If fewer than 2 members remain, mark the duplicate group resolved
                if (groupId > 0L) {
                    val remainingAfter = duplicateDao.getMembers(groupId)
                    if (remainingAfter.size < 2) {
                        duplicateDao.resolve(groupId)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failed.add("Group #$groupId: ${e.localizedMessage ?: "Error processing group"}")
            }
        }

        try {
            val latestSession = scanSessionDao.latestSnapshot()
            if (latestSession != null && freedBytes > 0L) {
                scanSessionDao.update(
                    latestSession.copy(movedToTrashBytes = latestSession.movedToTrashBytes + freedBytes)
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("TrashUseCase", "Failed to update scan session movedToTrashBytes", e)
        }

        try {
            fileOps.rescan(removedPaths)
        } catch (e: Exception) {
            android.util.Log.w("TrashUseCase", "Failed to rescan removed paths", e)
        }

        if (succeeded.isNotEmpty()) {
            runCatching { onStorageChanged() }
        }

        BatchResult(succeeded, failed, freedBytes)
    }

    suspend fun deletePermanently(files: List<MediaFile>): BatchResult = withContext(io) {
        val total = files.size
        progress.value = 0 to total

        val succeeded = mutableListOf<RecycleBinEntity>()
        val failed = mutableListOf<String>()
        var freedBytes = 0L
        val removedPaths = mutableListOf<String>()

        val protectedFolders = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
        val implicitKeepers = findImplicitDuplicateKeepers(files)
        var done = 0
        for (file in files) {
            coroutineContext.ensureActive()
            try {
                if (ProtectedPathMatcher.isProtected(file.path, protectedFolders)) {
                    failed.add("${file.name}: Protected folder")
                    continue
                }
                val guardedGroupId = implicitKeepers[file.path]
                if (guardedGroupId != null) {
                    failed.add("Group #$guardedGroupId: At least one copy must be kept (${file.name})")
                    continue
                }
                val isContentUri = file.uri != null || file.path.startsWith("content://")
                if (!isContentUri) {
                    val f = File(file.path)
                    if (!f.exists()) {
                        failed.add("${file.name}: Already gone")
                        scannedFileDao.delete(file.path)
                        duplicateDao.removeMemberByPath(file.path)
                        continue
                    }
                    if (f.length() != file.sizeBytes || f.lastModified() != file.modifiedMs) {
                        failed.add("${file.name}: Changed since the scan — rescan to review it again")
                        continue
                    }
                    if (!f.delete()) {
                        failed.add("${file.name}: Could not delete file")
                        continue
                    }
                } else {
                    val targetUri = Uri.parse(file.uri ?: file.path)
                    var deleted = false
                    var recoverableSender: IntentSender? = null
                    val ctx = context
                    if (ctx != null) {
                        try {
                            deleted = ctx.contentResolver.delete(targetUri, null, null) > 0
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (se: SecurityException) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && se is RecoverableSecurityException) {
                                recoverableSender = se.userAction.actionIntent.intentSender
                            }
                        }
                        if (!deleted && targetUri.scheme == "content" && scopedDeletePrompter != null) {
                            val sender = ScopedDeleteCoordinator.buildDeleteIntentSender(ctx, listOf(targetUri), recoverableSender)
                            if (sender != null) {
                                deleted = scopedDeletePrompter.requestDeleteConsent(sender, listOf(targetUri))
                            }
                        }
                    }
                    if (!deleted) {
                        failed.add("${file.name}: Could not delete scoped media URI")
                        continue
                    }
                }

                freedBytes += file.sizeBytes
                removedPaths.add(file.path)
                scannedFileDao.delete(file.path)
                duplicateDao.removeMemberByPath(file.path)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failed.add("${file.name}: ${e.localizedMessage ?: "Delete failed"}")
            } finally {
                done++
                progress.value = done to total
            }
        }

        try {
            val latestSession = scanSessionDao.latestSnapshot()
            if (latestSession != null) {
                scanSessionDao.update(latestSession.copy(freedBytes = latestSession.freedBytes + freedBytes))
            }
        } catch (e: Exception) {
            android.util.Log.w("TrashUseCase", "Failed to update scan session freedBytes after permanent delete", e)
        }

        try {
            fileOps.rescan(removedPaths)
        } catch (e: Exception) {
            android.util.Log.w("TrashUseCase", "Failed to rescan paths after permanent delete", e)
        }

        if (freedBytes > 0L) {
            runCatching { onStorageChanged() }
        }

        BatchResult(succeeded, failed, freedBytes)
    }

    suspend fun restore(
        ids: List<Long>,
        conflictPolicy: RestoreConflictPolicy = RestoreConflictPolicy.KEEP_BOTH_RENAME
    ): RestoreResult = withContext(io) {
        val result = recycleBinManager.restore(ids, conflictPolicy)
        if (result.restored > 0) {
            runCatching { onStorageChanged() }
        }
        result
    }

    private suspend fun findImplicitDuplicateKeepers(files: List<MediaFile>): Map<String, Long> {
        if (files.isEmpty()) return emptyMap()
        val batchPaths = files.mapTo(LinkedHashSet()) { it.path }
        val groupIds = batchPaths.toList()
            .chunked(500)
            .flatMap { chunk -> duplicateDao.openGroupIdsForPaths(chunk) }
            .distinct()
        if (groupIds.isEmpty()) return emptyMap()
        val keepers = mutableMapOf<String, Long>()
        for (gid in groupIds) {
            val members = duplicateDao.getMembers(gid)
            if (members.size >= 2 && members.all { it.path in batchPaths }) {
                val keeper = members.firstOrNull { it.recommendedKeep } ?: members.first()
                keepers.putIfAbsent(keeper.path, gid)
            }
        }
        return keepers
    }
}
