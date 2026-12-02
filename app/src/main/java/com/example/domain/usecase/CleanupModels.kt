package com.example.domain.usecase

import com.example.data.db.RecycleBinEntity
import com.example.domain.model.MediaFile

enum class CleanupAction {
    MOVE_TO_TRASH,
    DELETE_PERMANENT,
    TRASH_PURGE,
    COMPRESS_REPLACE,
    ZIP_ARCHIVE,
    EXIF_STRIP,
    SECURE_SHRED,
    MOVE_TO_VAULT
}

data class CleanupCandidate(
    val file: MediaFile,
    val groupId: Long = 0L,
    val isDirectory: Boolean = false,
    val skipModifiedCheck: Boolean = false
)

enum class CleanupItemStatus {
    SUCCESS,
    SKIPPED_PROTECTED,
    SKIPPED_STALE,
    SKIPPED_MISSING,
    SKIPPED_GROUP_GUARD,
    FAILED
}

data class CleanupItemOutcome(
    val path: String,
    val name: String,
    val status: CleanupItemStatus,
    val action: CleanupAction,
    val bytes: Long = 0L,
    val trashId: Long? = null,
    val reason: String? = null
)

data class CleanupSummary(
    val action: CleanupAction,
    val toolSource: String,
    val summaryTitle: String,
    val operationKey: String,
    val outcomes: List<CleanupItemOutcome> = emptyList(),
    val trashedEntities: List<RecycleBinEntity> = emptyList(),
    val movedToTrashBytes: Long = 0L,
    val permanentlyDeletedBytes: Long = 0L,
    val compressedSavingsBytes: Long = 0L,
    val actualAvailableSpaceDeltaBytes: Long = 0L,
    val skippedProtectedCount: Int = 0,
    val skippedStaleCount: Int = 0,
    val failedMessages: List<String> = emptyList(),
    val isDuplicateOperation: Boolean = false
) {
    val succeededCount: Int
        get() = outcomes.count { it.status == CleanupItemStatus.SUCCESS }

    val trashIds: List<Long>
        get() = trashedEntities.map { it.id }

    val sampleNames: List<String>
        get() = outcomes.asSequence()
            .filter { it.status == CleanupItemStatus.SUCCESS }
            .map { it.name }
            .distinct()
            .take(4)
            .toList()

    val netReclaimedDiskBytes: Long
        get() = (permanentlyDeletedBytes + compressedSavingsBytes).coerceAtLeast(0L)

    val totalProcessedBytes: Long
        get() = movedToTrashBytes + netReclaimedDiskBytes
}
