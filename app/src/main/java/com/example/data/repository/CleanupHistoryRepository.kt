package com.example.data.repository

import com.example.data.db.CleanupHistoryDao
import com.example.data.db.CleanupHistoryEntity
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class RollbackResult(
    val restoredCount: Int,
    val missingOrPurgedCount: Int,
    val message: String
)

class CleanupHistoryRepository(
    private val dao: CleanupHistoryDao,
    private val trashUseCase: TrashUseCase,
    private val ioDispatcher: CoroutineDispatcher
) {
    val historyFlow: Flow<List<CleanupHistoryEntity>> = dao.recentFlow()
    val netFreedFlow: Flow<Long> = dao.netFreedFlow()
    val netDiskReclaimedFlow: Flow<Long> = dao.netDiskReclaimedFlow()

    suspend fun existsByOperationKey(operationKey: String): Boolean = withContext(ioDispatcher) {
        operationKey.isNotBlank() && dao.byOperationKey(operationKey) != null
    }

    suspend fun recordRun(
        toolSource: String,
        summaryTitle: String,
        itemCount: Int,
        bytesFreed: Long,
        trashIds: List<Long> = emptyList(),
        sampleNames: List<String> = emptyList(),
        movedToTrashBytes: Long = 0L,
        actionType: String = if (trashIds.isNotEmpty()) "MOVE_TO_TRASH" else "DELETE_PERMANENT",
        operationKey: String? = null
    ): Long = withContext(ioDispatcher) {
        if (itemCount <= 0 && bytesFreed <= 0L && movedToTrashBytes <= 0L) return@withContext -1L
        val normalizedKey = operationKey?.takeIf { it.isNotBlank() }
        if (normalizedKey != null && dao.byOperationKey(normalizedKey) != null) {
            return@withContext -1L
        }
        dao.insert(
            CleanupHistoryEntity(
                timestampMs = System.currentTimeMillis(),
                toolSource = toolSource,
                summaryTitle = summaryTitle,
                itemCount = itemCount,
                bytesFreed = bytesFreed,
                trashIdsCsv = trashIds.joinToString(","),
                sampleNames = sampleNames.take(4).joinToString(", "),
                rolledBack = false,
                movedToTrashBytes = movedToTrashBytes,
                actionType = actionType,
                operationKey = normalizedKey
            )
        )
    }

    suspend fun rollbackRun(historyId: Long): RollbackResult = withContext(ioDispatcher) {
        val entry = dao.byId(historyId)
            ?: return@withContext RollbackResult(0, 0, "Cleanup record not found")
        if (entry.rolledBack) {
            return@withContext RollbackResult(0, 0, "This cleanup run was already restored")
        }
        val ids = entry.trashIdsCsv
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
        if (ids.isEmpty()) {
            return@withContext RollbackResult(
                restoredCount = 0,
                missingOrPurgedCount = entry.itemCount,
                message = "Direct cache/junk removals cannot be restored after deletion"
            )
        }
        val res = trashUseCase.restore(ids)
        dao.markRolledBack(historyId)
        val missing = (ids.size - res.restored).coerceAtLeast(0)
        val msg = if (res.restored > 0) {
            "Restored ${res.restored} file(s) back to original folders"
        } else {
            "Items were already restored or purged from Recycle Bin"
        }
        RollbackResult(
            restoredCount = res.restored,
            missingOrPurgedCount = missing,
            message = msg
        )
    }
}
