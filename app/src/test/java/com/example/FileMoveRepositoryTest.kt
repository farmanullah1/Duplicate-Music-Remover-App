package com.example

import com.example.data.db.CategoryTotal
import com.example.data.db.DuplicateDao
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.DuplicateMemberEntity
import com.example.data.db.ExclusionDao
import com.example.data.db.ExclusionEntity
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScannedFileEntity
import com.example.data.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileMoveRepositoryTest {

    private class FakeScannedFileDao : ScannedFileDao {
        val updates = mutableListOf<Triple<String, String, String>>()
        override suspend fun upsertAll(items: List<ScannedFileEntity>) {}
        override suspend fun get(path: String): ScannedFileEntity? = null
        override suspend fun all(): List<ScannedFileEntity> = emptyList()
        override suspend fun deleteNotSeen(scanId: Long) {}
        override suspend fun delete(path: String) {}
        override fun countFlow(): Flow<Int> = flowOf(0)
        override fun categoryTotals(): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override suspend fun getByHash(h: String): ScannedFileEntity? = null
        override suspend fun updateMetadata(path: String, title: String?, artist: String?, album: String?) {}
        override suspend fun updatePathAndName(oldPath: String, newPath: String, newName: String) {
            updates.add(Triple(oldPath, newPath, newName))
        }
        override suspend fun byCategory(category: String): List<ScannedFileEntity> = emptyList()
        override suspend fun apksAndDownloads(): List<ScannedFileEntity> = emptyList()
        override fun searchFlow(query: String): Flow<List<ScannedFileEntity>> = flowOf(emptyList())
        override fun largestFlow(): Flow<List<ScannedFileEntity>> = flowOf(emptyList())
        override suspend fun largest(limit: Int): List<ScannedFileEntity> = emptyList()
        override suspend fun markSeenBatch(scanId: Long, paths: List<String>) {}
        override suspend fun byPaths(paths: List<String>): List<ScannedFileEntity> = emptyList()
        override fun pagedByFilter(category: String?, query: String): androidx.paging.PagingSource<Int, ScannedFileEntity> =
            throw UnsupportedOperationException("Not used in move test")
        override fun pagedLargeFiles(minBytes: Long): androidx.paging.PagingSource<Int, ScannedFileEntity> =
            throw UnsupportedOperationException("Not used in move test")
    }

    private class FakeDuplicateDao : DuplicateDao {
        val memberUpdates = mutableListOf<Pair<String, String>>()
        override suspend fun insertGroup(g: DuplicateGroupEntity): Long = 1L
        override suspend fun insertMembers(m: List<DuplicateMemberEntity>) {}
        override suspend fun updateMemberPath(oldPath: String, newPath: String) {
            memberUpdates.add(oldPath to newPath)
        }
        override suspend fun clearAll() {}
        override fun groups(): Flow<List<DuplicateGroupEntity>> = flowOf(emptyList())
        override suspend fun getGroup(id: Long): DuplicateGroupEntity? = null
        override suspend fun getMembers(groupId: Long): List<DuplicateMemberEntity> = emptyList()
        override suspend fun openGroupIdsForPaths(paths: List<String>): List<Long> = emptyList()
        override fun allMembers(): Flow<List<DuplicateMemberEntity>> = flowOf(emptyList())
        override suspend fun resolve(id: Long) {}
        override suspend fun unresolve(id: Long) {}
        override suspend fun removeMemberByPath(path: String) {}
        override fun openGroupCount(): Flow<Int> = flowOf(0)
        override fun reclaimable(): Flow<Long> = flowOf(0L)
    }

    private class FakeExclusionDao : ExclusionDao {
        override suspend fun add(e: ExclusionEntity) {}
        override suspend fun all(): List<ExclusionEntity> = emptyList()
        override fun count(): Flow<Int> = flowOf(0)
        override fun allFlow(): Flow<List<ExclusionEntity>> = flowOf(emptyList())
        override suspend fun remove(e: ExclusionEntity) {}
        override suspend fun clear() {}
        override suspend fun remove(hashA: String, hashB: String) {}
    }

    @Test
    fun moveFilesAndUndoMoveUpdatesFilesAndDaosCleanly() = runBlocking {
        val tempRoot = Files.createTempDirectory("safai_move_test").toFile()
        try {
            val srcDir = File(tempRoot, "src").apply { mkdirs() }
            val destDir = File(tempRoot, "dest").apply { mkdirs() }
            val fileA = File(srcDir, "report.pdf").apply { writeText("hello safai") }
            val existingConflict = File(destDir, "note.txt").apply { writeText("existing") }
            val fileB = File(srcDir, "note.txt").apply { writeText("moved note") }

            val scannedDao = FakeScannedFileDao()
            val dupDao = FakeDuplicateDao()
            val repo = FileRepository(
                scannedFileDao = scannedDao,
                duplicateDao = dupDao,
                exclusionDao = FakeExclusionDao(),
                ioDispatcher = Dispatchers.Unconfined,
                defaultDispatcher = Dispatchers.Unconfined
            )

            val moveResult = repo.moveFiles(listOf(fileA.absolutePath, fileB.absolutePath), destDir)
            assertEquals(2, moveResult.movedPairs.size)
            assertTrue(moveResult.failed.isEmpty())
            assertFalse(fileA.exists())
            assertFalse(fileB.exists())
            assertTrue(File(destDir, "report.pdf").exists())
            // Conflict resolved cleanly with _1 suffix while preserving existing file
            assertTrue(existingConflict.exists())
            assertEquals("existing", existingConflict.readText())
            assertTrue(File(destDir, "note_1.txt").exists())
            assertEquals(2, scannedDao.updates.size)
            assertEquals(2, dupDao.memberUpdates.size)

            val restoredCount = repo.undoMove(moveResult.movedPairs)
            assertEquals(2, restoredCount)
            assertTrue(fileA.exists())
            assertEquals("hello safai", fileA.readText())
            assertTrue(fileB.exists())
            assertEquals("moved note", fileB.readText())
            assertFalse(File(destDir, "report.pdf").exists())
            assertFalse(File(destDir, "note_1.txt").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
