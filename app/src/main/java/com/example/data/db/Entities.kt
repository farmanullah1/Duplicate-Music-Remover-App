package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scanned_files",
    indices = [Index("category"), Index("sizeBytes"), Index("fullHash")]
)
data class ScannedFileEntity(
    @PrimaryKey val path: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val category: String,
    val mime: String?,
    val extension: String,
    val durationMs: Long?,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val title: String?,
    val artist: String?,
    val album: String?,
    val width: Int?,
    val height: Int?,
    val quickHash: String?,
    val fullHash: String?,
    val pHash: Long?,
    val docSimHash: Long? = null,
    val uri: String?,
    val lastSeenScanId: Long,
    val videoFrameHash: String? = null,
    val burstGroupKey: String? = null
)

@Entity(tableName = "duplicate_groups", indices = [Index("category")])
data class DuplicateGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val matchType: String,
    val score: Float,
    val reclaimableBytes: Long,
    val scanId: Long,
    val resolved: Boolean = false
)

@Entity(
    tableName = "duplicate_members",
    primaryKeys = ["groupId", "path"],
    foreignKeys = [
        ForeignKey(
            entity = DuplicateGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId"), Index("path")]
)
data class DuplicateMemberEntity(
    val groupId: Long,
    val path: String,
    val recommendedKeep: Boolean,
    val reason: String?
)

@Entity(tableName = "exclusions", primaryKeys = ["hashA", "hashB"])
data class ExclusionEntity(
    val hashA: String,
    val hashB: String,
    val createdAt: Long
)

@Entity(tableName = "recycle_bin")
data class RecycleBinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalPath: String,
    val trashPath: String,
    val name: String,
    val sizeBytes: Long,
    val category: String,
    val mime: String?,
    val deletedAt: Long
)

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long?,
    val filesScanned: Int,
    val groupsFound: Int,
    val reclaimableBytes: Long,
    val unreadableFiles: Int,
    val junkBytes: Long = 0,
    val freedBytes: Long = 0,
    val healthScore: Int? = null,
    val freeBytesSnapshot: Long? = null,
    val movedToTrashBytes: Long = 0
)

@Entity(tableName = "image_quality")
data class ImageQualityEntity(
    @PrimaryKey val path: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val sharpness: Float,
    val brightness: Float
)

@Entity(tableName = "vault_items")
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val originalPath: String,
    val vaultFileName: String,
    val sizeBytes: Long,
    val category: String,
    val mime: String?,
    val addedAt: Long
)

@Entity(
    tableName = "scan_folder_snapshots",
    indices = [Index("scanId"), Index("folderPath")]
)
data class ScanFolderSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scanId: Long,
    val folderPath: String,
    val category: String,
    val fileCount: Int,
    val totalBytes: Long,
    val capturedAt: Long
)

@Entity(
    tableName = "cleanup_history",
    indices = [
        Index("timestampMs"),
        Index("toolSource"),
        Index(value = ["operationKey"], unique = true)
    ]
)
data class CleanupHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val toolSource: String,
    val summaryTitle: String,
    val itemCount: Int,
    val bytesFreed: Long,
    val trashIdsCsv: String = "",
    val sampleNames: String = "",
    val rolledBack: Boolean = false,
    val movedToTrashBytes: Long = 0L,
    val actionType: String = "MOVE_TO_TRASH",
    val operationKey: String? = null
)

@Entity(
    tableName = "screenshot_ocr_index",
    indices = [Index("indexedAt")]
)
data class ScreenshotOcrEntity(
    @PrimaryKey val path: String,
    val fileName: String,
    val extractedText: String,
    val detectedTagsCsv: String,
    val fileModifiedMs: Long,
    val indexedAt: Long
)

@Entity(tableName = "folder_sync_stamps")
data class FolderSyncStampEntity(
    @PrimaryKey val folderPath: String,
    val folderModifiedMs: Long,
    val fileCount: Int,
    val lastSyncedScanId: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "scan_checkpoints")
data class ScanCheckpointEntity(
    @PrimaryKey val id: Int = 1,
    val scanId: Long,
    val accessMode: String,
    val phase: String,
    val totalCandidates: Int,
    val processedCount: Int,
    val lastProcessedPath: String,
    val updatedAtMs: Long,
    val isCompleted: Boolean = false
)

@Entity(
    tableName = "smart_rules",
    indices = [Index("enabled")]
)
data class SmartRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceType: String,
    val minAgeDays: Int,
    val minSizeMb: Int,
    val nameContains: String = "",
    val actionType: String,
    val enabled: Boolean = true,
    val includeInAutoClean: Boolean = false,
    val lastMatchCount: Int = 0,
    val lastMatchedBytes: Long = 0L,
    val createdAtMs: Long
)

data class CategoryTotal(val category: String, val count: Int, val bytes: Long)
