package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.CleanupHistoryEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RoomMigrationAllVersionsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun migrateFromEveryVersionOneThroughEightToNinePreservesSeededData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (startVersion in 1..8) {
            val dbFile = File(tempFolder.root, "safai_v${startVersion}.db")
            seedDatabaseAtVersion(dbFile, startVersion)

            val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .addMigrations(
                    AppDatabase.MIGRATION_1_2,
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9
                )
                .allowMainThreadQueries()
                .build()

            try {
                // Triggers Room's full migration chain and generated onValidateSchema() verification.
                val sqlite = migrated.openHelper.writableDatabase
                assertEquals("Version check for start=$startVersion", 9, sqlite.version)

                // v1 core entities
                val scanned = migrated.scannedFileDao().get("/storage/a.mp3")
                assertNotNull("scanned_files lost from v$startVersion", scanned)
                assertEquals("a.mp3", scanned!!.name)
                assertEquals(if (startVersion >= 5) 42L else null, scanned.docSimHash)
                assertEquals(if (startVersion >= 8) "vfh_1" else null, scanned.videoFrameHash)
                assertEquals(if (startVersion >= 8) "burst_1" else null, scanned.burstGroupKey)

                val group = migrated.duplicateDao().getGroup(1L)
                assertNotNull("duplicate_groups lost from v$startVersion", group)
                assertEquals(1, migrated.duplicateDao().getMembers(1L).size)
                assertEquals(1, migrated.exclusionDao().all().size)
                assertEquals(1, migrated.recycleBinDao().all().size)

                val session = migrated.scanSessionDao().latestSnapshot()
                assertNotNull("scan_sessions lost from v$startVersion", session)
                assertEquals(500L, session!!.freedBytes)
                assertEquals(0L, session.movedToTrashBytes)
                assertEquals(if (startVersion >= 6) 88 else null, session.healthScore)

                // v2
                if (startVersion >= 2) {
                    assertEquals(1, migrated.imageQualityDao().all().size)
                }

                // v4
                if (startVersion >= 4) {
                    val vaultItem = migrated.vaultDao().byId(1L)
                    assertNotNull("vault_items lost from v$startVersion", vaultItem)
                    assertEquals("doc.pdf", vaultItem!!.displayName)
                }

                // v5
                if (startVersion >= 5) {
                    assertEquals(1, migrated.scanSnapshotDao().forScan(1L).size)
                }

                // v6
                if (startVersion >= 6) {
                    val history = migrated.cleanupHistoryDao().byId(1L)
                    assertNotNull("cleanup_history lost from v$startVersion", history)
                    assertEquals("MOVE_TO_TRASH", history!!.actionType)
                    assertEquals(0L, history.movedToTrashBytes)
                    assertNull(history.operationKey)
                    assertNotNull(migrated.screenshotOcrDao().byPath("/storage/receipt.png"))

                    // Verify unique operationKey index allows multiple NULL rows and rejects duplicate keys.
                    val secondNullId = migrated.cleanupHistoryDao().insert(
                        CleanupHistoryEntity(
                            timestampMs = 200L,
                            toolSource = "LEGACY",
                            summaryTitle = "Second null key",
                            itemCount = 1,
                            bytesFreed = 10L,
                            operationKey = null
                        )
                    )
                    assertTrue(secondNullId > 0L)
                    val firstKeyId = migrated.cleanupHistoryDao().insert(
                        CleanupHistoryEntity(
                            timestampMs = 201L,
                            toolSource = "TEST",
                            summaryTitle = "Keyed",
                            itemCount = 1,
                            bytesFreed = 10L,
                            operationKey = "unique-op"
                        )
                    )
                    assertTrue(firstKeyId > 0L)
                    val dupKeyId = migrated.cleanupHistoryDao().insert(
                        CleanupHistoryEntity(
                            timestampMs = 202L,
                            toolSource = "TEST",
                            summaryTitle = "Keyed duplicate",
                            itemCount = 1,
                            bytesFreed = 10L,
                            operationKey = "unique-op"
                        )
                    )
                    assertEquals(-1L, dupKeyId)
                }

                // v7
                if (startVersion >= 7) {
                    assertEquals(1, migrated.folderSyncStampDao().all().size)
                    assertNotNull(migrated.scanCheckpointDao().getActive())
                    assertEquals(1, migrated.smartRuleDao().all().size)
                }
            } finally {
                migrated.close()
            }
        }
    }

    private fun seedDatabaseAtVersion(dbFile: File, version: Int) {
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            // Base v1 schema derived strictly from exported 5.json minus MIGRATION_1_2..MIGRATION_4_5.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scanned_files` (`path` TEXT NOT NULL, `name` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `modifiedMs` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `extension` TEXT NOT NULL, `durationMs` INTEGER, `bitrateKbps` INTEGER, `sampleRateHz` INTEGER, `title` TEXT, `artist` TEXT, `album` TEXT, `width` INTEGER, `height` INTEGER, `quickHash` TEXT, `fullHash` TEXT, `pHash` INTEGER, `uri` TEXT, `lastSeenScanId` INTEGER NOT NULL, PRIMARY KEY(`path`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `duplicate_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `matchType` TEXT NOT NULL, `score` REAL NOT NULL, `reclaimableBytes` INTEGER NOT NULL, `scanId` INTEGER NOT NULL, `resolved` INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_groups_category` ON `duplicate_groups` (`category`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `duplicate_members` (`groupId` INTEGER NOT NULL, `path` TEXT NOT NULL, `recommendedKeep` INTEGER NOT NULL, `reason` TEXT, PRIMARY KEY(`groupId`, `path`), FOREIGN KEY(`groupId`) REFERENCES `duplicate_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_members_groupId` ON `duplicate_members` (`groupId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_members_path` ON `duplicate_members` (`path`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exclusions` (`hashA` TEXT NOT NULL, `hashB` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`hashA`, `hashB`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `recycle_bin` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `originalPath` TEXT NOT NULL, `trashPath` TEXT NOT NULL, `name` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `deletedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scan_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER, `filesScanned` INTEGER NOT NULL, `groupsFound` INTEGER NOT NULL, `reclaimableBytes` INTEGER NOT NULL, `unreadableFiles` INTEGER NOT NULL, `junkBytes` INTEGER NOT NULL, `freedBytes` INTEGER NOT NULL)"
            )

            db.execSQL(
                "INSERT INTO `scanned_files` (`path`, `name`, `sizeBytes`, `modifiedMs`, `category`, `mime`, `extension`, `durationMs`, `bitrateKbps`, `sampleRateHz`, `title`, `artist`, `album`, `width`, `height`, `quickHash`, `fullHash`, `pHash`, `uri`, `lastSeenScanId`) VALUES ('/storage/a.mp3', 'a.mp3', 1024, 1000, 'AUDIO', 'audio/mpeg', 'mp3', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'qh', 'fh', NULL, NULL, 1)"
            )
            db.execSQL(
                "INSERT INTO `duplicate_groups` (`id`, `category`, `matchType`, `score`, `reclaimableBytes`, `scanId`, `resolved`) VALUES (1, 'AUDIO', 'EXACT_CONTENT', 1.0, 1024, 1, 0)"
            )
            db.execSQL(
                "INSERT INTO `duplicate_members` (`groupId`, `path`, `recommendedKeep`, `reason`) VALUES (1, '/storage/a.mp3', 1, 'Keep')"
            )
            db.execSQL("INSERT INTO `exclusions` (`hashA`, `hashB`, `createdAt`) VALUES ('h1', 'h2', 1000)")
            db.execSQL(
                "INSERT INTO `recycle_bin` (`id`, `originalPath`, `trashPath`, `name`, `sizeBytes`, `category`, `mime`, `deletedAt`) VALUES (1, '/storage/old.tmp', '/tmp/trash_1', 'old.tmp', 64, 'OTHER', NULL, 1000)"
            )
            db.execSQL(
                "INSERT INTO `scan_sessions` (`id`, `startedAt`, `finishedAt`, `filesScanned`, `groupsFound`, `reclaimableBytes`, `unreadableFiles`, `junkBytes`, `freedBytes`) VALUES (1, 100, 200, 10, 1, 1024, 0, 0, 500)"
            )

            if (version >= 2) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `image_quality` (`path` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `modifiedMs` INTEGER NOT NULL, `sharpness` REAL NOT NULL, `brightness` REAL NOT NULL, PRIMARY KEY(`path`))"
                )
                db.execSQL(
                    "INSERT INTO `image_quality` (`path`, `sizeBytes`, `modifiedMs`, `sharpness`, `brightness`) VALUES ('/storage/p.jpg', 200, 1000, 0.9, 0.5)"
                )
            }

            if (version >= 3) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_category` ON `scanned_files` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_sizeBytes` ON `scanned_files` (`sizeBytes`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_fullHash` ON `scanned_files` (`fullHash`)")
            }

            if (version >= 4) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vault_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `displayName` TEXT NOT NULL, `originalPath` TEXT NOT NULL, `vaultFileName` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `addedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `vault_items` (`id`, `displayName`, `originalPath`, `vaultFileName`, `sizeBytes`, `category`, `mime`, `addedAt`) VALUES (1, 'doc.pdf', '/storage/doc.pdf', 'v1.enc', 300, 'DOCUMENT', 'application/pdf', 1000)"
                )
            }

            if (version >= 5) {
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `docSimHash` INTEGER")
                db.execSQL("UPDATE `scanned_files` SET `docSimHash` = 42 WHERE `path` = '/storage/a.mp3'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scan_folder_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `scanId` INTEGER NOT NULL, `folderPath` TEXT NOT NULL, `category` TEXT NOT NULL, `fileCount` INTEGER NOT NULL, `totalBytes` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_scanId` ON `scan_folder_snapshots` (`scanId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_folderPath` ON `scan_folder_snapshots` (`folderPath`)")
                db.execSQL(
                    "INSERT INTO `scan_folder_snapshots` (`id`, `scanId`, `folderPath`, `category`, `fileCount`, `totalBytes`, `capturedAt`) VALUES (1, 1, '/storage', 'AUDIO', 1, 1024, 1000)"
                )
            }

            if (version >= 6) {
                db.execSQL("ALTER TABLE `scan_sessions` ADD COLUMN `healthScore` INTEGER")
                db.execSQL("ALTER TABLE `scan_sessions` ADD COLUMN `freeBytesSnapshot` INTEGER")
                db.execSQL("UPDATE `scan_sessions` SET `healthScore` = 88, `freeBytesSnapshot` = 9999 WHERE `id` = 1")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cleanup_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `toolSource` TEXT NOT NULL, `summaryTitle` TEXT NOT NULL, `itemCount` INTEGER NOT NULL, `bytesFreed` INTEGER NOT NULL, `trashIdsCsv` TEXT NOT NULL, `sampleNames` TEXT NOT NULL, `rolledBack` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleanup_history_timestampMs` ON `cleanup_history` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleanup_history_toolSource` ON `cleanup_history` (`toolSource`)")
                db.execSQL(
                    "INSERT INTO `cleanup_history` (`id`, `timestampMs`, `toolSource`, `summaryTitle`, `itemCount`, `bytesFreed`, `trashIdsCsv`, `sampleNames`, `rolledBack`) VALUES (1, 100, 'JUNK', 'Legacy run', 2, 500, '1', 'old.tmp', 0)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `screenshot_ocr_index` (`path` TEXT NOT NULL, `fileName` TEXT NOT NULL, `extractedText` TEXT NOT NULL, `detectedTagsCsv` TEXT NOT NULL, `fileModifiedMs` INTEGER NOT NULL, `indexedAt` INTEGER NOT NULL, PRIMARY KEY(`path`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_screenshot_ocr_index_indexedAt` ON `screenshot_ocr_index` (`indexedAt`)")
                db.execSQL(
                    "INSERT INTO `screenshot_ocr_index` (`path`, `fileName`, `extractedText`, `detectedTagsCsv`, `fileModifiedMs`, `indexedAt`) VALUES ('/storage/receipt.png', 'receipt.png', 'Total $12', 'receipt', 1000, 1000)"
                )
            }

            if (version >= 7) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `folder_sync_stamps` (`folderPath` TEXT NOT NULL, `folderModifiedMs` INTEGER NOT NULL, `fileCount` INTEGER NOT NULL, `lastSyncedScanId` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`folderPath`))"
                )
                db.execSQL(
                    "INSERT INTO `folder_sync_stamps` (`folderPath`, `folderModifiedMs`, `fileCount`, `lastSyncedScanId`, `updatedAtMs`) VALUES ('/storage', 1000, 1, 1, 1000)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scan_checkpoints` (`id` INTEGER NOT NULL, `scanId` INTEGER NOT NULL, `accessMode` TEXT NOT NULL, `phase` TEXT NOT NULL, `totalCandidates` INTEGER NOT NULL, `processedCount` INTEGER NOT NULL, `lastProcessedPath` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "INSERT INTO `scan_checkpoints` (`id`, `scanId`, `accessMode`, `phase`, `totalCandidates`, `processedCount`, `lastProcessedPath`, `updatedAtMs`, `isCompleted`) VALUES (1, 1, 'MEDIA_ONLY', 'DONE', 1, 1, '/storage/a.mp3', 1000, 1)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `smart_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `minAgeDays` INTEGER NOT NULL, `minSizeMb` INTEGER NOT NULL, `nameContains` TEXT NOT NULL, `actionType` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `includeInAutoClean` INTEGER NOT NULL, `lastMatchCount` INTEGER NOT NULL, `lastMatchedBytes` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_rules_enabled` ON `smart_rules` (`enabled`)")
                db.execSQL(
                    "INSERT INTO `smart_rules` (`id`, `name`, `sourceType`, `minAgeDays`, `minSizeMb`, `nameContains`, `actionType`, `enabled`, `includeInAutoClean`, `lastMatchCount`, `lastMatchedBytes`, `createdAtMs`) VALUES (1, 'Rule 1', 'DOWNLOADS', 7, 1, '', 'RECYCLE_BIN', 1, 0, 0, 0, 1000)"
                )
            }

            if (version >= 8) {
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `videoFrameHash` TEXT")
                db.execSQL("ALTER TABLE `scanned_files` ADD COLUMN `burstGroupKey` TEXT")
                db.execSQL("UPDATE `scanned_files` SET `videoFrameHash` = 'vfh_1', `burstGroupKey` = 'burst_1' WHERE `path` = '/storage/a.mp3'")
            }

            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            val hash = when (version) {
                5 -> "ae24898342e9e1caa89b4ffb63200a38"
                6 -> "b9b724926d4c2297f71662a98d56f05d"
                else -> "pre-export-v$version"
            }
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '$hash')")
            db.version = version
        }
    }
}
