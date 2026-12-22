package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ScannedFileDao {
    @Upsert
    suspend fun upsertAll(items: List<ScannedFileEntity>)

    @Query("SELECT * FROM scanned_files WHERE path = :path")
    suspend fun get(path: String): ScannedFileEntity?

    @Query("SELECT * FROM scanned_files")
    suspend fun all(): List<ScannedFileEntity>

    @Query("DELETE FROM scanned_files WHERE lastSeenScanId < :scanId")
    suspend fun deleteNotSeen(scanId: Long)

    @Query("DELETE FROM scanned_files WHERE path = :path")
    suspend fun delete(path: String)

    @Query("SELECT COUNT(*) FROM scanned_files")
    fun countFlow(): Flow<Int>

    @Query("SELECT category, COUNT(*) AS count, COALESCE(SUM(sizeBytes),0) AS bytes FROM scanned_files GROUP BY category")
    fun categoryTotals(): Flow<List<CategoryTotal>>

    @Query("SELECT * FROM scanned_files WHERE fullHash = :h LIMIT 1")
    suspend fun getByHash(h: String): ScannedFileEntity?

    @Query("UPDATE scanned_files SET title = :title, artist = :artist, album = :album WHERE path = :path")
    suspend fun updateMetadata(path: String, title: String?, artist: String?, album: String?)

    @Query("UPDATE scanned_files SET path = :newPath, name = :newName WHERE path = :oldPath")
    suspend fun updatePathAndName(oldPath: String, newPath: String, newName: String)

    @Query("SELECT * FROM scanned_files WHERE category = :category ORDER BY modifiedMs DESC")
    suspend fun byCategory(category: String): List<ScannedFileEntity>

    @Query("SELECT * FROM scanned_files WHERE extension = 'apk' OR LOWER(path) LIKE '%/download/%' ORDER BY modifiedMs ASC")
    suspend fun apksAndDownloads(): List<ScannedFileEntity>

    @Query("SELECT * FROM scanned_files WHERE name LIKE '%' || :query || '%' OR path LIKE '%' || :query || '%' OR COALESCE(artist,'') LIKE '%' || :query || '%' OR COALESCE(album,'') LIKE '%' || :query || '%' ORDER BY sizeBytes DESC LIMIT 200")
    fun searchFlow(query: String): Flow<List<ScannedFileEntity>>

    @Query("SELECT * FROM scanned_files ORDER BY sizeBytes DESC LIMIT 120")
    fun largestFlow(): Flow<List<ScannedFileEntity>>

    @Query("SELECT * FROM scanned_files ORDER BY sizeBytes DESC LIMIT :limit")
    suspend fun largest(limit: Int): List<ScannedFileEntity>

    @Query("UPDATE scanned_files SET lastSeenScanId = :scanId WHERE path IN (:paths)")
    suspend fun markSeenBatch(scanId: Long, paths: List<String>)

    @Query("SELECT * FROM scanned_files WHERE path IN (:paths)")
    suspend fun byPaths(paths: List<String>): List<ScannedFileEntity>

    @Query(
        "SELECT * FROM scanned_files " +
            "WHERE (:category IS NULL OR category = :category) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR path LIKE '%' || :query || '%') " +
            "ORDER BY sizeBytes DESC"
    )
    fun pagedByFilter(category: String?, query: String): androidx.paging.PagingSource<Int, ScannedFileEntity>

    @Query("SELECT * FROM scanned_files WHERE sizeBytes >= :minBytes ORDER BY sizeBytes DESC")
    fun pagedLargeFiles(minBytes: Long): androidx.paging.PagingSource<Int, ScannedFileEntity>
}

@Dao
interface DuplicateDao {
    @Insert
    suspend fun insertGroup(g: DuplicateGroupEntity): Long

    @Insert
    suspend fun insertMembers(m: List<DuplicateMemberEntity>)

    @Query("UPDATE duplicate_members SET path = :newPath WHERE path = :oldPath")
    suspend fun updateMemberPath(oldPath: String, newPath: String)

    @Query("DELETE FROM duplicate_groups")
    suspend fun clearAll()

    @Query("SELECT * FROM duplicate_groups WHERE resolved = 0 ORDER BY reclaimableBytes DESC")
    fun groups(): Flow<List<DuplicateGroupEntity>>

    @Query("SELECT * FROM duplicate_groups WHERE id = :id LIMIT 1")
    suspend fun getGroup(id: Long): DuplicateGroupEntity?

    @Query("SELECT * FROM duplicate_members WHERE groupId = :groupId")
    suspend fun getMembers(groupId: Long): List<DuplicateMemberEntity>

    @Query(
        """
        SELECT DISTINCT dm.groupId FROM duplicate_members dm
        INNER JOIN duplicate_groups dg ON dg.id = dm.groupId
        WHERE dg.resolved = 0 AND dm.path IN (:paths)
        """
    )
    suspend fun openGroupIdsForPaths(paths: List<String>): List<Long>

    @Query("SELECT * FROM duplicate_members")
    fun allMembers(): Flow<List<DuplicateMemberEntity>>

    @Query("UPDATE duplicate_groups SET resolved = 1 WHERE id = :id")
    suspend fun resolve(id: Long)

    @Query("UPDATE duplicate_groups SET resolved = 0 WHERE id = :id")
    suspend fun unresolve(id: Long)

    @Query("DELETE FROM duplicate_members WHERE path = :path")
    suspend fun removeMemberByPath(path: String)

    @Query("SELECT COUNT(*) FROM duplicate_groups WHERE resolved = 0")
    fun openGroupCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(reclaimableBytes),0) FROM duplicate_groups WHERE resolved = 0")
    fun reclaimable(): Flow<Long>

    @Transaction
    suspend fun replaceAll(groups: List<Pair<DuplicateGroupEntity, List<DuplicateMemberEntity>>>) {
        clearAll()
        groups.forEach { (g, m) ->
            val id = insertGroup(g)
            insertMembers(m.map { it.copy(groupId = id) })
        }
    }
}

@Dao
interface ExclusionDao {
    @Upsert
    suspend fun add(e: ExclusionEntity)

    @Query("SELECT * FROM exclusions")
    suspend fun all(): List<ExclusionEntity>

    @Query("SELECT COUNT(*) FROM exclusions")
    fun count(): Flow<Int>

    @Query("SELECT * FROM exclusions ORDER BY createdAt DESC")
    fun allFlow(): Flow<List<ExclusionEntity>>

    @Delete
    suspend fun remove(e: ExclusionEntity)

    @Query("DELETE FROM exclusions")
    suspend fun clear()

    @Query("DELETE FROM exclusions WHERE (hashA = :hashA AND hashB = :hashB) OR (hashA = :hashB AND hashB = :hashA)")
    suspend fun remove(hashA: String, hashB: String)
}

@Dao
interface RecycleBinDao {
    @Insert
    suspend fun insert(e: RecycleBinEntity): Long

    @Query("SELECT * FROM recycle_bin ORDER BY deletedAt DESC")
    fun items(): Flow<List<RecycleBinEntity>>

    @Query("SELECT * FROM recycle_bin WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<RecycleBinEntity>

    @Query("SELECT * FROM recycle_bin WHERE deletedAt < :olderThan")
    suspend fun olderThan(olderThan: Long): List<RecycleBinEntity>

    @Query("SELECT * FROM recycle_bin WHERE deletedAt < :olderThan")
    suspend fun stale(olderThan: Long): List<RecycleBinEntity>

    @Query("SELECT * FROM recycle_bin")
    suspend fun all(): List<RecycleBinEntity>

    @Query("DELETE FROM recycle_bin WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("SELECT COALESCE(SUM(sizeBytes),0) FROM recycle_bin")
    fun totalBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM recycle_bin")
    fun count(): Flow<Int>
}

@Dao
interface ScanSessionDao {
    @Insert
    suspend fun insert(s: ScanSessionEntity): Long

    @Update
    suspend fun update(s: ScanSessionEntity)

    @Query("SELECT * FROM scan_sessions ORDER BY startedAt DESC LIMIT 1")
    fun latest(): Flow<ScanSessionEntity?>

    @Query("SELECT * FROM scan_sessions ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestSnapshot(): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions ORDER BY startedAt DESC LIMIT 30")
    fun history(): Flow<List<ScanSessionEntity>>

    @Query("SELECT COALESCE(SUM(freedBytes),0) FROM scan_sessions")
    fun totalFreed(): Flow<Long>

    @Query("SELECT COALESCE(SUM(movedToTrashBytes),0) FROM scan_sessions")
    fun totalMovedToTrash(): Flow<Long>
}

@Dao
interface ImageQualityDao {
    @Upsert
    suspend fun upsertAll(items: List<ImageQualityEntity>)

    @Query("SELECT * FROM image_quality")
    suspend fun all(): List<ImageQualityEntity>

    @Query("DELETE FROM image_quality WHERE path = :path")
    suspend fun delete(path: String)
}

@Dao
interface VaultDao {
    @Insert
    suspend fun insert(item: VaultItemEntity): Long

    @Query("SELECT * FROM vault_items ORDER BY addedAt DESC")
    fun itemsFlow(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): VaultItemEntity?

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM vault_items")
    fun totalBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM vault_items")
    fun count(): Flow<Int>
}

@Dao
interface ScanSnapshotDao {
    @Insert
    suspend fun insertAll(items: List<ScanFolderSnapshotEntity>)

    @Query("SELECT * FROM scan_folder_snapshots WHERE scanId = :scanId ORDER BY totalBytes DESC")
    suspend fun forScan(scanId: Long): List<ScanFolderSnapshotEntity>

    @Query("SELECT DISTINCT scanId FROM scan_folder_snapshots ORDER BY scanId DESC LIMIT 2")
    suspend fun latestTwoScanIds(): List<Long>

    @Query("DELETE FROM scan_folder_snapshots WHERE scanId NOT IN (SELECT DISTINCT scanId FROM scan_folder_snapshots ORDER BY scanId DESC LIMIT :keepCount)")
    suspend fun pruneOld(keepCount: Int = 8)
}

@Dao
interface CleanupHistoryDao {
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insert(entry: CleanupHistoryEntity): Long

    @Query("SELECT * FROM cleanup_history ORDER BY timestampMs DESC LIMIT 100")
    fun recentFlow(): Flow<List<CleanupHistoryEntity>>

    @Query("SELECT * FROM cleanup_history ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun recent(limit: Int = 100): List<CleanupHistoryEntity>

    @Query("SELECT * FROM cleanup_history WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): CleanupHistoryEntity?

    @Query("SELECT * FROM cleanup_history WHERE operationKey = :operationKey LIMIT 1")
    suspend fun byOperationKey(operationKey: String): CleanupHistoryEntity?

    @Query("UPDATE cleanup_history SET rolledBack = 1 WHERE id = :id")
    suspend fun markRolledBack(id: Long)

    @Query("SELECT COALESCE(SUM(bytesFreed), 0) FROM cleanup_history WHERE rolledBack = 0")
    fun netFreedFlow(): Flow<Long>

    @Query("SELECT COALESCE(SUM(MAX(bytesFreed - movedToTrashBytes, 0)), 0) FROM cleanup_history WHERE rolledBack = 0")
    fun netDiskReclaimedFlow(): Flow<Long>

    @Query("SELECT COALESCE(SUM(movedToTrashBytes), 0) FROM cleanup_history WHERE rolledBack = 0")
    fun stagedTrashHistoryFlow(): Flow<Long>

    @Query("DELETE FROM cleanup_history")
    suspend fun clearAll()
}

@Dao
interface ScreenshotOcrDao {
    @Upsert
    suspend fun upsertAll(entries: List<ScreenshotOcrEntity>)

    @Query("SELECT path FROM screenshot_ocr_index")
    suspend fun indexedPaths(): List<String>

    @Query("SELECT * FROM screenshot_ocr_index ORDER BY fileModifiedMs DESC")
    suspend fun all(): List<ScreenshotOcrEntity>

    @Query("SELECT * FROM screenshot_ocr_index WHERE LOWER(extractedText) LIKE '%' || LOWER(:query) || '%' OR LOWER(detectedTagsCsv) LIKE '%' || LOWER(:query) || '%' OR LOWER(fileName) LIKE '%' || LOWER(:query) || '%' ORDER BY fileModifiedMs DESC LIMIT 150")
    fun searchFlow(query: String): Flow<List<ScreenshotOcrEntity>>

    @Query("SELECT * FROM screenshot_ocr_index WHERE LOWER(extractedText) LIKE '%' || LOWER(:query) || '%' OR LOWER(detectedTagsCsv) LIKE '%' || LOWER(:query) || '%' ORDER BY fileModifiedMs DESC LIMIT 150")
    suspend fun search(query: String): List<ScreenshotOcrEntity>

    @Query("SELECT * FROM screenshot_ocr_index WHERE path = :path LIMIT 1")
    suspend fun byPath(path: String): ScreenshotOcrEntity?

    @Query("SELECT COUNT(*) FROM screenshot_ocr_index")
    fun countFlow(): Flow<Int>

    @Query("DELETE FROM screenshot_ocr_index WHERE path = :path")
    suspend fun deleteByPath(path: String)
}

@Dao
interface FolderSyncStampDao {
    @Upsert
    suspend fun upsertAll(stamps: List<FolderSyncStampEntity>)

    @Query("SELECT * FROM folder_sync_stamps")
    suspend fun all(): List<FolderSyncStampEntity>

    @Query("DELETE FROM folder_sync_stamps")
    suspend fun clearAll()
}

@Dao
interface ScanCheckpointDao {
    @Upsert
    suspend fun upsert(checkpoint: ScanCheckpointEntity)

    @Query("SELECT * FROM scan_checkpoints WHERE id = 1 LIMIT 1")
    fun observeActive(): Flow<ScanCheckpointEntity?>

    @Query("SELECT * FROM scan_checkpoints WHERE id = 1 LIMIT 1")
    suspend fun getActive(): ScanCheckpointEntity?

    @Query("UPDATE scan_checkpoints SET isCompleted = 1, updatedAtMs = :nowMs WHERE id = 1")
    suspend fun markCompleted(nowMs: Long)

    @Query("DELETE FROM scan_checkpoints")
    suspend fun clear()
}

@Dao
interface SmartRuleDao {
    @Insert
    suspend fun insert(rule: SmartRuleEntity): Long

    @Update
    suspend fun update(rule: SmartRuleEntity)

    @Query("SELECT * FROM smart_rules ORDER BY createdAtMs DESC")
    fun allFlow(): Flow<List<SmartRuleEntity>>

    @Query("SELECT COUNT(*) FROM smart_rules WHERE enabled = 1")
    fun enabledCountFlow(): Flow<Int>

    @Query("SELECT * FROM smart_rules ORDER BY createdAtMs DESC")
    suspend fun all(): List<SmartRuleEntity>

    @Query("SELECT * FROM smart_rules WHERE enabled = 1")
    suspend fun enabledRules(): List<SmartRuleEntity>

    @Query("SELECT * FROM smart_rules WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): SmartRuleEntity?

    @Query("UPDATE smart_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE smart_rules SET lastMatchCount = :count, lastMatchedBytes = :bytes WHERE id = :id")
    suspend fun updateMatchStats(id: Long, count: Int, bytes: Long)

    @Query("DELETE FROM smart_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
