package com.example.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScannedFileEntity::class,
        DuplicateGroupEntity::class,
        DuplicateMemberEntity::class,
        ExclusionEntity::class,
        RecycleBinEntity::class,
        ScanSessionEntity::class,
        ImageQualityEntity::class,
        VaultItemEntity::class,
        ScanFolderSnapshotEntity::class,
        CleanupHistoryEntity::class,
        ScreenshotOcrEntity::class,
        FolderSyncStampEntity::class,
        ScanCheckpointEntity::class,
        SmartRuleEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scannedFileDao(): ScannedFileDao
    abstract fun duplicateDao(): DuplicateDao
    abstract fun exclusionDao(): ExclusionDao
    abstract fun recycleBinDao(): RecycleBinDao
    abstract fun scanSessionDao(): ScanSessionDao
    abstract fun imageQualityDao(): ImageQualityDao
    abstract fun vaultDao(): VaultDao
    abstract fun scanSnapshotDao(): ScanSnapshotDao
    abstract fun cleanupHistoryDao(): CleanupHistoryDao
    abstract fun screenshotOcrDao(): ScreenshotOcrDao
    abstract fun folderSyncStampDao(): FolderSyncStampDao
    abstract fun scanCheckpointDao(): ScanCheckpointDao
    abstract fun smartRuleDao(): SmartRuleDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `image_quality` (
                        `path` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `modifiedMs` INTEGER NOT NULL,
                        `sharpness` REAL NOT NULL,
                        `brightness` REAL NOT NULL,
                        PRIMARY KEY(`path`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_category` ON `scanned_files` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_sizeBytes` ON `scanned_files` (`sizeBytes`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_fullHash` ON `scanned_files` (`fullHash`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `originalPath` TEXT NOT NULL,
                        `vaultFileName` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `mime` TEXT,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `docSimHash` INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scan_folder_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `scanId` INTEGER NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `fileCount` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `capturedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_scanId` ON `scan_folder_snapshots` (`scanId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_folderPath` ON `scan_folder_snapshots` (`folderPath`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `scan_sessions` ADD COLUMN `healthScore` INTEGER")
                db.execSQL("ALTER TABLE `scan_sessions` ADD COLUMN `freeBytesSnapshot` INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cleanup_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `toolSource` TEXT NOT NULL,
                        `summaryTitle` TEXT NOT NULL,
                        `itemCount` INTEGER NOT NULL,
                        `bytesFreed` INTEGER NOT NULL,
                        `trashIdsCsv` TEXT NOT NULL,
                        `sampleNames` TEXT NOT NULL,
                        `rolledBack` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleanup_history_timestampMs` ON `cleanup_history` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleanup_history_toolSource` ON `cleanup_history` (`toolSource`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `screenshot_ocr_index` (
                        `path` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `extractedText` TEXT NOT NULL,
                        `detectedTagsCsv` TEXT NOT NULL,
                        `fileModifiedMs` INTEGER NOT NULL,
                        `indexedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`path`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_screenshot_ocr_index_indexedAt` ON `screenshot_ocr_index` (`indexedAt`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `folder_sync_stamps` (
                        `folderPath` TEXT NOT NULL,
                        `folderModifiedMs` INTEGER NOT NULL,
                        `fileCount` INTEGER NOT NULL,
                        `lastSyncedScanId` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`folderPath`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scan_checkpoints` (
                        `id` INTEGER NOT NULL,
                        `scanId` INTEGER NOT NULL,
                        `accessMode` TEXT NOT NULL,
                        `phase` TEXT NOT NULL,
                        `totalCandidates` INTEGER NOT NULL,
                        `processedCount` INTEGER NOT NULL,
                        `lastProcessedPath` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `smart_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `minAgeDays` INTEGER NOT NULL,
                        `minSizeMb` INTEGER NOT NULL,
                        `nameContains` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `includeInAutoClean` INTEGER NOT NULL,
                        `lastMatchCount` INTEGER NOT NULL,
                        `lastMatchedBytes` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_rules_enabled` ON `smart_rules` (`enabled`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `videoFrameHash` TEXT")
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `burstGroupKey` TEXT")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `scan_sessions` ADD COLUMN `movedToTrashBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cleanup_history` ADD COLUMN `movedToTrashBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cleanup_history` ADD COLUMN `actionType` TEXT NOT NULL DEFAULT 'MOVE_TO_TRASH'")
                db.execSQL("ALTER TABLE `cleanup_history` ADD COLUMN `operationKey` TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cleanup_history_operationKey` ON `cleanup_history` (`operationKey`)")
            }
        }
    }
}
