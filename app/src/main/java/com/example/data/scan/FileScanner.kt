package com.example.data.scan

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.example.core.FolderAccessEntry
import com.example.core.FolderAccessStatus
import com.example.core.PersistedSafGrant
import com.example.core.StorageAccess
import com.example.data.db.FolderSyncStampEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

data class FileStub(val path: String, val size: Long, val modified: Long)

data class FolderDeltaResult(
    val stubs: List<FileStub>,
    val stamps: List<FolderSyncStampEntity>,
    val skippedUnchangedFolders: Int,
    val folderAccessEntries: List<FolderAccessEntry> = emptyList()
)

class FileScanner(
    private val ctx: Context
) {
    fun roots(): List<File> {
        val out = mutableListOf<File>()
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching {
                val sm = ctx.getSystemService(StorageManager::class.java)
                sm?.storageVolumes?.forEach { v ->
                    v.directory?.let { out += it }
                }
            }
        }
        if (out.isEmpty()) {
            StorageAccess.primaryExternalRoot(ctx)?.let { out += it }
        }
        return out.filter { runCatching { it.canRead() }.getOrDefault(false) }.distinctBy { it.absolutePath }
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
    ): FolderDeltaResult = withContext(Dispatchers.IO) {
        val result = ArrayList<FileStub>(20_000)
        val newStamps = ArrayList<FolderSyncStampEntity>(512)
        val accessReportMap = LinkedHashMap<String, FolderAccessEntry>()
        val safGrants = StorageAccess.persistedSafGrants(ctx)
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
            val classification = classifyFolder(dir, p, settings, safGrants)
            if (classification != null && classification.status != FolderAccessStatus.SCANNED) {
                accessReportMap[p] = classification
                continue
            }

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

            val children = dir.listFiles()
            if (children == null) {
                accessReportMap[p] = FolderAccessEntry(
                    path = p,
                    displayName = dir.name.ifBlank { p },
                    status = if (isAndroidRestrictedPath(p)) FolderAccessStatus.RESTRICTED_BY_ANDROID else FolderAccessStatus.PERMISSION_DENIED
                )
                continue
            }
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
        FolderDeltaResult(
            stubs = result,
            stamps = newStamps,
            skippedUnchangedFolders = skippedFolders,
            folderAccessEntries = accessReportMap.values.toList()
        )
    }

    fun inspectFolderAccessStatuses(
        settings: AppSettings,
        rootOverride: String? = null,
        persistedGrants: List<PersistedSafGrant> = StorageAccess.persistedSafGrants(ctx)
    ): List<FolderAccessEntry> {
        val baseRoots = if (rootOverride != null) listOf(File(rootOverride)) else roots()
        val entries = LinkedHashMap<String, FolderAccessEntry>()
        for (root in baseRoots) {
            listOf("Android/data", "Android/obb", "Download", "DCIM", "Pictures").forEach { rel ->
                val dir = File(root, rel)
                val p = dir.absolutePath
                val entry = classifyFolder(dir, p, settings, persistedGrants)
                if (entry != null) {
                    entries[p] = entry
                } else if (dir.exists()) {
                    val readable = dir.canRead() && dir.listFiles() != null
                    entries[p] = FolderAccessEntry(
                        path = p,
                        displayName = rel,
                        status = if (readable) FolderAccessStatus.SCANNED else FolderAccessStatus.PERMISSION_DENIED
                    )
                }
            }
        }
        return entries.values.toList()
    }

    internal fun classifyFolder(
        dir: File,
        path: String,
        settings: AppSettings,
        persistedGrants: List<PersistedSafGrant> = StorageAccess.persistedSafGrants(ctx)
    ): FolderAccessEntry? {
        if (isAndroidRestrictedPath(path)) {
            val grant = StorageAccess.matchesPersistedSafPath(path, persistedGrants)
            return if (grant != null) {
                FolderAccessEntry(
                    path = path,
                    displayName = path.substringAfterLast("Android/").ifBlank { dir.name },
                    status = FolderAccessStatus.SAF_GRANTED,
                    safTreeUri = grant.uriString
                )
            } else {
                FolderAccessEntry(
                    path = path,
                    displayName = if (path.endsWith("/Android/obb") || path.endsWith("\\Android\\obb")) "Android/obb" else "Android/data",
                    status = FolderAccessStatus.RESTRICTED_BY_ANDROID
                )
            }
        }
        if (dir.name == "lost+found" || dir.name == "recycle_bin") {
            return FolderAccessEntry(path = path, displayName = dir.name, status = FolderAccessStatus.EXCLUDED)
        }
        if (settings.skipHiddenFolders && dir.name.startsWith(".")) {
            return FolderAccessEntry(path = path, displayName = dir.name, status = FolderAccessStatus.EXCLUDED)
        }
        if (settings.excludedFolders.any { path == it || path.startsWith("$it/") }) {
            return FolderAccessEntry(path = path, displayName = dir.name, status = FolderAccessStatus.EXCLUDED)
        }
        return null
    }

    fun shouldSkipDir(dir: File, p: String, s: AppSettings): Boolean {
        val normalized = p.replace('\\', '/')
        if (isAndroidRestrictedPath(normalized)) return true
        if (dir.name == "lost+found") return true
        if (dir.name == "recycle_bin") return true
        if (s.skipHiddenFolders && dir.name.startsWith(".")) return true
        if (s.excludedFolders.any { normalized == it || normalized.startsWith("$it/") }) return true
        return false
    }

    companion object {
        fun isAndroidRestrictedPath(path: String): Boolean {
            val normalized = path.replace('\\', '/').trimEnd('/')
            return normalized.endsWith("/Android/data") ||
                normalized.endsWith("/Android/obb") ||
                normalized == "Android/data" ||
                normalized == "Android/obb"
        }
    }
}
