package com.example.domain.usecase

import com.example.data.db.ScanFolderSnapshotEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScanSnapshotDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FolderGrowthDelta(
    val folderPath: String,
    val displayName: String,
    val previousBytes: Long,
    val currentBytes: Long,
    val deltaBytes: Long,
    val fileCountDelta: Int
)

data class CategoryGrowthDelta(
    val category: String,
    val currentBytes: Long,
    val previousBytes: Long,
    val deltaBytes: Long
)

data class StorageGrowthDiff(
    val currentScanId: Long,
    val previousScanId: Long,
    val previousScanTimeMs: Long,
    val currentScanTimeMs: Long,
    val netBytesDelta: Long,
    val netFilesDelta: Int,
    val topGrowingFolders: List<FolderGrowthDelta>,
    val categoryDeltas: List<CategoryGrowthDelta>
)

data class BloatAnomaly(
    val folderPath: String,
    val displayName: String,
    val deltaBytes: Long,
    val growthPercent: Int,
    val currentBytes: Long
)

/**
 * Compares the two most recent scan snapshots to explain which folders and file categories
 * grew or shrank between scans.
 */
class ComputeStorageDiffUseCase(
    private val scanSnapshotDao: ScanSnapshotDao,
    private val scanSessionDao: ScanSessionDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun computeLatest(): StorageGrowthDiff? = withContext(ioDispatcher) {
        val scanIds = scanSnapshotDao.latestTwoScanIds()
        if (scanIds.size < 2) return@withContext null

        val currentId = scanIds[0]
        val previousId = scanIds[1]

        val currentRows = scanSnapshotDao.forScan(currentId)
        val previousRows = scanSnapshotDao.forScan(previousId)
        if (currentRows.isEmpty() || previousRows.isEmpty()) return@withContext null

        val currentByFolder = currentRows
            .filter { it.category == FOLDER_ROLLUP_CATEGORY }
            .associateBy { it.folderPath }
        val previousByFolder = previousRows
            .filter { it.category == FOLDER_ROLLUP_CATEGORY }
            .associateBy { it.folderPath }

        val allFolders = (currentByFolder.keys + previousByFolder.keys)
        val folderDeltas = allFolders.map { path ->
            val curr = currentByFolder[path]
            val prev = previousByFolder[path]
            val currBytes = curr?.totalBytes ?: 0L
            val prevBytes = prev?.totalBytes ?: 0L
            val currCount = curr?.fileCount ?: 0
            val prevCount = prev?.fileCount ?: 0
            FolderGrowthDelta(
                folderPath = path,
                displayName = File(path).name.ifBlank { path },
                previousBytes = prevBytes,
                currentBytes = currBytes,
                deltaBytes = currBytes - prevBytes,
                fileCountDelta = currCount - prevCount
            )
        }
            .filter { it.deltaBytes != 0L }
            .sortedByDescending { kotlin.math.abs(it.deltaBytes) }
            .take(6)

        val currentByCat = currentRows
            .filter { it.folderPath == CATEGORY_ROLLUP_KEY }
            .associateBy { it.category }
        val previousByCat = previousRows
            .filter { it.folderPath == CATEGORY_ROLLUP_KEY }
            .associateBy { it.category }

        val catDeltas = (currentByCat.keys + previousByCat.keys).map { cat ->
            val curr = currentByCat[cat]?.totalBytes ?: 0L
            val prev = previousByCat[cat]?.totalBytes ?: 0L
            CategoryGrowthDelta(
                category = cat,
                currentBytes = curr,
                previousBytes = prev,
                deltaBytes = curr - prev
            )
        }.filter { it.deltaBytes != 0L }.sortedByDescending { kotlin.math.abs(it.deltaBytes) }

        val totalCurrBytes = currentByCat.values.sumOf { it.totalBytes }
        val totalPrevBytes = previousByCat.values.sumOf { it.totalBytes }
        val totalCurrCount = currentByCat.values.sumOf { it.fileCount }
        val totalPrevCount = previousByCat.values.sumOf { it.fileCount }

        val currTime = currentRows.firstOrNull()?.capturedAt ?: System.currentTimeMillis()
        val prevTime = previousRows.firstOrNull()?.capturedAt ?: currTime

        StorageGrowthDiff(
            currentScanId = currentId,
            previousScanId = previousId,
            previousScanTimeMs = prevTime,
            currentScanTimeMs = currTime,
            netBytesDelta = totalCurrBytes - totalPrevBytes,
            netFilesDelta = totalCurrCount - totalPrevCount,
            topGrowingFolders = folderDeltas,
            categoryDeltas = catDeltas
        )
    }

    suspend fun detectLatestBloatSpikes(
        minDeltaBytes: Long = 500L * 1024L * 1024L,
        minGrowthRatio: Float = 0.25f
    ): List<BloatAnomaly> {
        val diff = computeLatest() ?: return emptyList()
        return detectBloatSpikes(diff, minDeltaBytes, minGrowthRatio)
    }

    companion object {
        const val FOLDER_ROLLUP_CATEGORY = "__FOLDER__"
        const val CATEGORY_ROLLUP_KEY = "__CATEGORY_TOTAL__"

        fun detectBloatSpikes(
            diff: StorageGrowthDiff,
            minDeltaBytes: Long = 500L * 1024L * 1024L,
            minGrowthRatio: Float = 0.25f
        ): List<BloatAnomaly> {
            return diff.topGrowingFolders.mapNotNull { folder ->
                if (folder.deltaBytes < minDeltaBytes) return@mapNotNull null
                val ratio = if (folder.previousBytes > 0L) {
                    folder.deltaBytes.toFloat() / folder.previousBytes.toFloat()
                } else {
                    1.0f
                }
                if (ratio < minGrowthRatio) return@mapNotNull null
                BloatAnomaly(
                    folderPath = folder.folderPath,
                    displayName = folder.displayName,
                    deltaBytes = folder.deltaBytes,
                    growthPercent = (ratio * 100f).toInt().coerceAtLeast(25),
                    currentBytes = folder.currentBytes
                )
            }.sortedByDescending { it.deltaBytes }
        }

        fun buildSnapshotEntities(
            scanId: Long,
            capturedAt: Long,
            filesByFolder: Map<String, Pair<Int, Long>>,
            filesByCategory: Map<String, Pair<Int, Long>>
        ): List<ScanFolderSnapshotEntity> {
            val out = mutableListOf<ScanFolderSnapshotEntity>()
            filesByFolder.entries
                .sortedByDescending { it.value.second }
                .take(40)
                .forEach { (folder, stats) ->
                    out.add(
                        ScanFolderSnapshotEntity(
                            scanId = scanId,
                            folderPath = folder,
                            category = FOLDER_ROLLUP_CATEGORY,
                            fileCount = stats.first,
                            totalBytes = stats.second,
                            capturedAt = capturedAt
                        )
                    )
                }
            filesByCategory.forEach { (cat, stats) ->
                out.add(
                    ScanFolderSnapshotEntity(
                        scanId = scanId,
                        folderPath = CATEGORY_ROLLUP_KEY,
                        category = cat,
                        fileCount = stats.first,
                        totalBytes = stats.second,
                        capturedAt = capturedAt
                    )
                )
            }
            return out
        }
    }
}
