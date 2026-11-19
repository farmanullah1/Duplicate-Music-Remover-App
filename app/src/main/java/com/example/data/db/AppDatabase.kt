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
        VaultItemEntity::class
    ],
    version = 4,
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
    }
}
