package com.example

import com.example.data.db.ScanFolderSnapshotEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScanSessionEntity
import com.example.data.db.ScanSnapshotDao
import com.example.domain.usecase.ComputeStorageDiffUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StorageGrowthDiffTest {

    @Test
    fun buildSnapshotEntitiesCapsFolderRollupsAndIncludesCategories() {
        val folders = (1..50).associate { i ->
            "/storage/emulated/0/Folder_$i" to (i to i * 1_000L)
        }
        val categories = mapOf(
            "IMAGE" to (120 to 45_000_000L),
            "VIDEO" to (12 to 180_000_000L)
        )

        val entities = ComputeStorageDiffUseCase.buildSnapshotEntities(
            scanId = 7L,
            capturedAt = 123456789L,
            filesByFolder = folders,
            filesByCategory = categories
        )

        val folderRows = entities.filter { it.category == ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY }
        val categoryRows = entities.filter { it.folderPath == ComputeStorageDiffUseCase.CATEGORY_ROLLUP_KEY }

        assertEquals(40, folderRows.size)
        assertEquals("/storage/emulated/0/Folder_50", folderRows.first().folderPath)
        assertEquals(2, categoryRows.size)
    }

    @Test
    fun computeLatestComputesPositiveAndNegativeDeltasAcrossTwoScans() = runBlocking {
        val rows = listOf(
            // Scan 2 (current)
            ScanFolderSnapshotEntity(
                scanId = 2L,
                folderPath = "/storage/emulated/0/Download",
                category = ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY,
                fileCount = 30,
                totalBytes = 900_000L,
                capturedAt = 2_000L
            ),
            ScanFolderSnapshotEntity(
                scanId = 2L,
                folderPath = "/storage/emulated/0/DCIM/Camera",
                category = ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY,
                fileCount = 10,
                totalBytes = 200_000L,
                capturedAt = 2_000L
            ),
            ScanFolderSnapshotEntity(
                scanId = 2L,
                folderPath = ComputeStorageDiffUseCase.CATEGORY_ROLLUP_KEY,
                category = "IMAGE",
                fileCount = 40,
                totalBytes = 1_100_000L,
                capturedAt = 2_000L
            ),
            // Scan 1 (previous)
            ScanFolderSnapshotEntity(
                scanId = 1L,
                folderPath = "/storage/emulated/0/Download",
                category = ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY,
                fileCount = 20,
                totalBytes = 500_000L,
                capturedAt = 1_000L
            ),
            ScanFolderSnapshotEntity(
                scanId = 1L,
                folderPath = "/storage/emulated/0/DCIM/Camera",
                category = ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY,
                fileCount = 15,
                totalBytes = 350_000L,
                capturedAt = 1_000L
            ),
            ScanFolderSnapshotEntity(
                scanId = 1L,
                folderPath = ComputeStorageDiffUseCase.CATEGORY_ROLLUP_KEY,
                category = "IMAGE",
                fileCount = 35,
                totalBytes = 850_000L,
                capturedAt = 1_000L
            )
        )

        val useCase = ComputeStorageDiffUseCase(
            scanSnapshotDao = FakeScanSnapshotDao(rows),
            scanSessionDao = FakeScanSessionDao()
        )

        val diff = useCase.computeLatest()
        assertNotNull(diff)
        assertEquals(250_000L, diff!!.netBytesDelta)
        assertEquals(5, diff.netFilesDelta)
        assertEquals(2, diff.topGrowingFolders.size)
        assertEquals("/storage/emulated/0/Download", diff.topGrowingFolders.first().folderPath)
        assertEquals(400_000L, diff.topGrowingFolders.first().deltaBytes)
        assertEquals(-150_000L, diff.topGrowingFolders[1].deltaBytes)
    }

    @Test
    fun computeLatestReturnsNullWithFewerThanTwoScans() = runBlocking {
        val singleRow = listOf(
            ScanFolderSnapshotEntity(
                scanId = 1L,
                folderPath = "/storage/emulated/0/Download",
                category = ComputeStorageDiffUseCase.FOLDER_ROLLUP_CATEGORY,
                fileCount = 10,
                totalBytes = 100_000L,
                capturedAt = 1_000L
            )
        )
        val useCase = ComputeStorageDiffUseCase(
            scanSnapshotDao = FakeScanSnapshotDao(singleRow),
            scanSessionDao = FakeScanSessionDao()
        )
        assertNull(useCase.computeLatest())
    }

    private class FakeScanSnapshotDao(
        private val data: List<ScanFolderSnapshotEntity>
    ) : ScanSnapshotDao {
        override suspend fun insertAll(items: List<ScanFolderSnapshotEntity>) {}
        override suspend fun forScan(scanId: Long): List<ScanFolderSnapshotEntity> = data.filter { it.scanId == scanId }
        override suspend fun latestTwoScanIds(): List<Long> = data.map { it.scanId }.distinct().sortedDescending().take(2)
        override suspend fun pruneOld(keepCount: Int) {}
    }

    private class FakeScanSessionDao : ScanSessionDao {
        override suspend fun insert(s: ScanSessionEntity): Long = 1L
        override suspend fun update(s: ScanSessionEntity) {}
        override suspend fun latestSnapshot(): ScanSessionEntity? = null
        override fun latest(): Flow<ScanSessionEntity?> = flowOf(null)
        override fun history(): Flow<List<ScanSessionEntity>> = flowOf(emptyList())
        override fun totalFreed(): Flow<Long> = flowOf(0L)
        override fun totalMovedToTrash(): Flow<Long> = flowOf(0L)
    }
}
