package com.example.data.scan

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.example.data.db.FolderSyncStampEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.settings.AppSettings
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

data class FileStub(val path: String, val size: Long, val modified: Long)

data class FolderDeltaResult(
    val stubs: List<FileStub>,
    val stamps: List<FolderSyncStampEntity>,
    val skippedUnchangedFolders: Int
)

class FileScanner(
    private val ctx: Context
) {
    fun roots(): List<File> {
        val out = mutableListOf<File>()
        if (Build.VERSION.SDK_INT >= 30) {
            val sm = ctx.getSystemService(StorageManager::class.java)
            sm?.storageVolumes?.forEach { v ->
                v.directory?.let { out += it }
            }
        }
        if (out.isEmpty()) {
            out += Environment.getExternalStorageDirectory()
        }
        return out.filter { it.canRead() }.distinctBy { it.absolutePath }
    }

    suspend fun enumerate(
        settings: AppSettings,
        rootOverride: String? = null,
        onTick: (count: Int, dir: String) -> Unit
    ): List<FileStub> = enumerateDelta(
        settings = settings,
        cachedStamps = emptyMap(),
        cachedFilesByFolder = emptyMap(),
        scanId = 0L,
        rootOverride = rootOverride,
        onTick = onTick
    ).stubs

    suspend fun enumerateDelta(
        settings: AppSettings,
        cachedStamps: Map<String, FolderSyncStampEntity>,
        cachedFilesByFolder: Map<String, List<ScannedFileEntity>>,
        scanId: Long,
        rootOverride: String? = null,
        onTick: (count: Int, dir: String) -> Unit
    ): FolderDeltaResult {
        val result = ArrayList<FileStub>(20_000)
        val newStamps = ArrayList<FolderSyncStampEntity>(512)
        val childDirsByParent = HashMap<String, MutableList<String>>()
        for (folderPath in cachedStamps.keys) {
            val parent = File(folderPath).parent ?: continue
            childDirsByParent.getOrPut(parent) { ArrayList() }.add(folderPath)
        }

        val startRoots = if (rootOverride != null) listOf(File(rootOverride)) else roots()
        val stack = ArrayDeque<File>().apply { addAll(startRoots) }
        var skippedFolders = 0
        val now = System.currentTimeMillis()

        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            val p = dir.absolutePath
            if (shouldSkipDir(dir, p, settings)) continue

            val dirMtime = dir.lastModified()
            val stamp = cachedStamps[p]
            val cachedKids = cachedFilesByFolder[p]
            val knownSubDirs = childDirsByParent[p].orEmpty()
            // Fast delta-sync: if directory mtime and cached file count match and cached files still exist,
            // reuse cached stubs without re-listing large directories on FUSE storage.
            if (stamp != null &&
                dirMtime > 0L &&
                stamp.folderModifiedMs == dirMtime &&
                cachedKids != null &&
                cachedKids.size == stamp.fileCount &&
                knownSubDirs.all { File(it).isDirectory }
            ) {
                var validCache = true
                if (cachedKids.isNotEmpty()) {
                    val sampleFirst = File(cachedKids.first().path)
                    val sampleLast = File(cachedKids.last().path)
                    validCache = sampleFirst.exists() && sampleLast.exists()
                }
                if (validCache) {
                    skippedFolders++
                    for (c in cachedKids) {
                        result += FileStub(c.path, c.sizeBytes, c.modifiedMs)
                    }
                    newStamps += stamp.copy(lastSyncedScanId = scanId, updatedAtMs = now)
                    for (subPath in knownSubDirs) {
                        stack.addLast(File(subPath))
                    }
                    if (result.size % 500 < cachedKids.size.coerceAtLeast(1)) {
                        onTick(result.size, p)
                    }
                    continue
                }
            }

            val children = dir.listFiles() ?: continue
            var directFilesCount = 0
            for (f in children) {
                if (f.isDirectory) {
                    if (!Files.isSymbolicLink(f.toPath())) stack.addLast(f)
                } else if (f.isFile) {
                    directFilesCount++
                    result += FileStub(f.absolutePath, f.length(), f.lastModified())
                }
            }
            newStamps += FolderSyncStampEntity(
                folderPath = p,
                folderModifiedMs = dirMtime,
                fileCount = directFilesCount,
                lastSyncedScanId = scanId,
                updatedAtMs = now
            )
            if (result.size % 500 < children.size) onTick(result.size, p)
        }
        return FolderDeltaResult(
            stubs = result,
            stamps = newStamps,
            skippedUnchangedFolders = skippedFolders
        )
    }

    fun shouldSkipDir(dir: File, p: String, s: AppSettings): Boolean {
        if (p.endsWith("/Android/data") || p.endsWith("/Android/obb")) return true
        if (dir.name == "lost+found") return true
        if (dir.name == "recycle_bin") return true
        if (s.skipHiddenFolders && dir.name.startsWith(".")) return true
        if (s.excludedFolders.any { p == it || p.startsWith("$it/") }) return true
        return false
    }
}
