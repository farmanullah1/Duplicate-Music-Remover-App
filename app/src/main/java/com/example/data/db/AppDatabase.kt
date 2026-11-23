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
        ScreenshotOcrEntity::class
    ],
    version = 6,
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

    companion object {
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
    }
}
