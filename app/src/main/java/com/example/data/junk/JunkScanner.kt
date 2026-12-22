package com.example.data.junk

import android.content.Context
import com.example.core.ProtectedPathMatcher
import com.example.core.SafTreeWalker
import com.example.core.StorageAccess
import com.example.data.scan.FileScanner
import com.example.data.settings.AppSettings
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.PriorityQueue
import kotlin.coroutines.coroutineContext

class JunkScanner(
    private val ctx: Context,
    private val scanner: FileScanner,
    private val io: CoroutineDispatcher
) {

    private val protectedFolderNames = setOf(
        "DCIM", "Download", "Music", "Pictures", "Movies", "Documents",
        "Alarms", "Notifications", "Ringtones", "Podcasts", "Android", "Recordings"
    )

    private val tempExtensions = setOf(
        "tmp", "temp", "log", "bak", "old", "chk", "dmp", "~",
        "wbk", "asd", "xlk", "crash", "stackdump", "err", "inprogress"
    )

    companion object {
        const val STALE_DOWNLOAD_AGE_MS: Long = 24L * 3600L * 1000L

        private val incompleteExtensions = setOf(
            "crdownload", "part", "partial", "download", "opdownload"
        )

        private val protectedZeroByteNames = setOf(
            ".nomedia", ".keep", ".gitkeep", "nomedia", "keep", "gitkeep"
        )

        fun isSafeZeroByteJunk(fileName: String, parentPath: String, sizeBytes: Long): Boolean {
            if (sizeBytes != 0L || fileName.isBlank()) return false
            if (fileName.startsWith(".")) return false
            val lower = fileName.lowercase()
            if (lower in protectedZeroByteNames) return false
            val normPath = parentPath.replace('\\', '/').lowercase()
            if (normPath.contains("/.git") || normPath.contains("/android/data") || normPath.contains("/android/obb")) {
                return false
            }
            return true
        }

        fun isStaleIncompleteDownload(
            fileName: String,
            parentPath: String,
            modifiedMs: Long,
            nowMs: Long
        ): Boolean {
            if (modifiedMs <= 0L || modifiedMs >= nowMs - STALE_DOWNLOAD_AGE_MS) return false
            val normPath = parentPath.replace('\\', '/')
            if (normPath.contains("/Android/", ignoreCase = true)) return false
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext in incompleteExtensions) return true
            if (ext == "tmp" && normPath.contains("/Download", ignoreCase = true) && !fileName.startsWith("~$")) {
                return true
            }
            return false
        }
    }

    suspend fun scan(
        settings: AppSettings,
        onProgress: (dir: String) -> Unit
    ): List<JunkCategoryResult> = withContext(io) {
        val tempLogItems = mutableListOf<JunkItem>()
        val thumbnailItems = mutableListOf<JunkItem>()
        val emptyFileItems = mutableListOf<JunkItem>()
        val incompleteItems = mutableListOf<JunkItem>()
        val apkItems = mutableListOf<JunkItem>()
        val messagingItems = mutableListOf<JunkItem>()
        val screenshotItems = mutableListOf<JunkItem>()
        val oldDownloadItems = mutableListOf<JunkItem>()
        val seenFileKeys = HashSet<String>()
        val seenEmptyDirKeys = HashSet<String>()

        val roots = scanner.roots()
        val rootPaths = roots.map { it.absolutePath }.toSet()

        val allDirs = mutableListOf<File>()

        val now = System.currentTimeMillis()
        val oneDayAgo = now - 24 * 3600 * 1000L
        val thirtyDaysAgo = now - 30L * 86_400_000L
        val threeDaysAgo = now - 3L * 86_400_000L
        val screenshotCutoff = now - (settings.screenshotsDays.toLong().takeIf { it > 0 } ?: 30L) * 86_400_000L
        val downloadCutoff = now - (settings.oldDownloadsDays.toLong().takeIf { it > 0 } ?: 90L) * 86_400_000L

        fun classifyFile(
            filePath: String,
            parentPath: String,
            name: String,
            size: Long,
            mod: Long,
            uri: String? = null,
            isSaf: Boolean = false,
            canDelete: Boolean = true
        ) {
            if (!seenFileKeys.add(SafTreeWalker.normalizePathKey(filePath))) return
            val ext = name.substringAfterLast('.', "").lowercase()

            // Empty file (never flag .nomedia, .keep, .gitkeep, or dotfiles)
            if (isSafeZeroByteJunk(name, parentPath, size)) {
                emptyFileItems.add(JunkItem(filePath, 0L, mod, JunkKind.EMPTY_FILE, uri = uri, isSaf = isSaf, canDelete = canDelete))
            }

            // Stale unfinished download (24h+ old only — never touch active downloads)
            val isIncomplete = isStaleIncompleteDownload(name, parentPath, mod, now)
            if (isIncomplete) {
                incompleteItems.add(JunkItem(filePath, size, mod, JunkKind.INCOMPLETE_DOWNLOAD, uri = uri, isSaf = isSaf, canDelete = canDelete))
            }

            // Temp & Log Documents (avoid double-counting stale unfinished downloads)
            val isTempName = name.startsWith("~$") ||
                    name.startsWith(".thumbdata") ||
                    name.equals("thumbs.db", ignoreCase = true) ||
                    name.equals(".DS_Store", ignoreCase = true) ||
                    name.equals("desktop.ini", ignoreCase = true)

            if (!isIncomplete && (ext in tempExtensions || isTempName)) {
                if (ext != "inprogress" || mod < oneDayAgo) {
                    tempLogItems.add(JunkItem(filePath, size, mod, JunkKind.TEMP_LOG, uri = uri, isSaf = isSaf, canDelete = canDelete))
                }
            }

            // Thumbnails folder
            if (parentPath.contains("/.thumbnails") || parentPath.contains("/.thumbs") || parentPath.contains("/thumbnails")) {
                if (parentPath.contains("/DCIM") || parentPath.contains("/Pictures")) {
                    thumbnailItems.add(JunkItem(filePath, size, mod, JunkKind.THUMBNAILS, uri = uri, isSaf = isSaf, canDelete = canDelete))
                }
            }

            // APK installers
            if (ext == "apk" && !parentPath.contains("/Android/")) {
                apkItems.add(JunkItem(filePath, size, mod, JunkKind.APK_INSTALLER, uri = uri, isSaf = isSaf, canDelete = canDelete))
            }

            // Messaging media (WhatsApp older than 30 days)
            if (parentPath.contains("WhatsApp") && parentPath.contains("Media")) {
                val isStatus = parentPath.contains(".Statuses")
                val isEligible = isStatus && mod < threeDaysAgo || mod < thirtyDaysAgo
                if (isEligible) {
                    messagingItems.add(JunkItem(filePath, size, mod, JunkKind.MESSAGING_MEDIA, uri = uri, isSaf = isSaf, canDelete = canDelete))
                }
            }

            // Old Screenshots
            val isScreenshotFolder = parentPath.contains("Screenshot", ignoreCase = true) ||
                    parentPath.contains("Screen recording", ignoreCase = true) ||
                    parentPath.contains("Screenrecorder", ignoreCase = true)
            if (isScreenshotFolder && mod < screenshotCutoff) {
                screenshotItems.add(JunkItem(filePath, size, mod, JunkKind.SCREENSHOTS, uri = uri, isSaf = isSaf, canDelete = canDelete))
            }

            // Old Downloads (>90d by default, excluding APKs and partial downloads)
            val isDownloadFolder = parentPath.contains("/Download", ignoreCase = true) && !parentPath.contains("/Android/")
            if (isDownloadFolder && mod < downloadCutoff && ext != "apk" && ext !in incompleteExtensions) {
                oldDownloadItems.add(JunkItem(filePath, size, mod, JunkKind.OLD_DOWNLOADS, uri = uri, isSaf = isSaf, canDelete = canDelete))
            }
        }

        val stack = ArrayDeque<File>().apply { addAll(roots) }

        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            allDirs.add(dir)

            val p = dir.absolutePath
            if (scanner.shouldSkipDir(dir, p, settings)) continue

            onProgress(p)
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue

            for (f in children) {
                if (f.isDirectory) {
                    if (!Files.isSymbolicLink(f.toPath())) {
                        stack.addLast(f)
                    }
                } else if (f.isFile) {
                    classifyFile(
                        filePath = f.absolutePath,
                        parentPath = p,
                        name = f.name,
                        size = f.length(),
                        mod = f.lastModified()
                    )
                }
            }
        }

        // Empty folders (deepest first post-order)
        val emptyDirs = HashSet<File>()
        for (d in allDirs.asReversed()) {
            val children = runCatching { d.listFiles() }.getOrNull() ?: emptyArray()
            val childFiles = children.filter { it.isFile }
            val childDirs = children.filter { it.isDirectory }
            if (childFiles.isEmpty() && childDirs.all { it in emptyDirs }) {
                emptyDirs.add(d)
            }
        }
        val topMostEmptyFolders = emptyDirs.filter { dir ->
            (dir.parentFile?.let { it !in emptyDirs } ?: true) &&
            dir.name !in protectedFolderNames &&
            dir.absolutePath !in rootPaths
        }.map { dir ->
            seenEmptyDirKeys.add(SafTreeWalker.normalizePathKey(dir.absolutePath))
            val nestedCount = emptyDirs.count { it != dir && it.absolutePath.startsWith(dir.absolutePath + File.separator) }
            JunkItem(dir.absolutePath, 0L, dir.lastModified(), JunkKind.EMPTY_FOLDER, isDir = true, nested = nestedCount)
        }.toMutableList()

        // Persisted Storage Access Framework (SAF) granted folders (deduplicated against File scan)
        val safGrants = StorageAccess.persistedSafGrants(ctx)
        for (grant in safGrants) {
            coroutineContext.ensureActive()
            val walk = SafTreeWalker.walkGrant(
                context = ctx,
                grant = grant,
                skipHidden = false,
                excludedFolders = settings.excludedFolders,
                protectedFolders = settings.protectedFolders,
                onDirectory = onProgress
            )
            for (node in walk.files) {
                if (ProtectedPathMatcher.isProtected(node.logicalPath, settings.protectedFolders)) continue
                classifyFile(
                    filePath = node.logicalPath,
                    parentPath = node.parentLogicalPath,
                    name = node.displayName,
                    size = node.sizeBytes,
                    mod = node.lastModifiedMs,
                    uri = node.documentUri.toString(),
                    isSaf = true,
                    canDelete = node.canDelete
                )
            }
            val emptySafIds = walk.emptyDirectories.map { it.documentId }.toSet()
            for (dir in walk.emptyDirectories) {
                if (dir.parentDocumentId in emptySafIds) continue
                if (dir.displayName in protectedFolderNames) continue
                if (ProtectedPathMatcher.isProtected(dir.logicalPath, settings.protectedFolders)) continue
                val key = SafTreeWalker.normalizePathKey(dir.logicalPath)
                if (!seenEmptyDirKeys.add(key)) continue
                val nestedCount = walk.emptyDirectories.count {
                    it.documentId != dir.documentId && it.logicalPath.startsWith("${dir.logicalPath}/")
                }
                topMostEmptyFolders.add(
                    JunkItem(
                        path = dir.logicalPath,
                        sizeBytes = 0L,
                        modifiedMs = dir.lastModifiedMs,
                        kind = JunkKind.EMPTY_FOLDER,
                        isDir = true,
                        nested = nestedCount,
                        uri = dir.documentUri.toString(),
                        isSaf = true,
                        canDelete = dir.canDelete
                    )
                )
            }
        }

        // App cache
        val appCacheItems = mutableListOf<JunkItem>()
        fun addCacheFiles(dir: File?) {
            dir?.listFiles()?.forEach { f ->
                if (f.isFile) {
                    appCacheItems.add(JunkItem(f.absolutePath, f.length(), f.lastModified(), JunkKind.APP_CACHE))
                } else if (f.isDirectory) {
                    addCacheFiles(f)
                }
            }
        }
        addCacheFiles(ctx.cacheDir)
        addCacheFiles(ctx.externalCacheDir)

        val results = mutableListOf(
            JunkCategoryResult(JunkKind.TEMP_LOG, tempLogItems, tempLogItems.sumOf { it.sizeBytes }, preselected = true),
            JunkCategoryResult(JunkKind.THUMBNAILS, thumbnailItems, thumbnailItems.sumOf { it.sizeBytes }, preselected = true),
            JunkCategoryResult(JunkKind.EMPTY_FILE, emptyFileItems, 0L, preselected = true),
            JunkCategoryResult(JunkKind.EMPTY_FOLDER, topMostEmptyFolders, 0L, preselected = true),
            JunkCategoryResult(JunkKind.INCOMPLETE_DOWNLOAD, incompleteItems, incompleteItems.sumOf { it.sizeBytes }, preselected = true),
            JunkCategoryResult(JunkKind.APP_CACHE, appCacheItems, appCacheItems.sumOf { it.sizeBytes }, preselected = true),
            JunkCategoryResult(JunkKind.APK_INSTALLER, apkItems, apkItems.sumOf { it.sizeBytes }, preselected = false),
            JunkCategoryResult(JunkKind.MESSAGING_MEDIA, messagingItems, messagingItems.sumOf { it.sizeBytes }, preselected = false)
        )

        if (screenshotItems.isNotEmpty()) {
            results.add(JunkCategoryResult(JunkKind.SCREENSHOTS, screenshotItems, screenshotItems.sumOf { it.sizeBytes }, preselected = false))
        }
        if (oldDownloadItems.isNotEmpty()) {
            results.add(JunkCategoryResult(JunkKind.OLD_DOWNLOADS, oldDownloadItems, oldDownloadItems.sumOf { it.sizeBytes }, preselected = false))
        }

        val orphanedItems = OrphanedFolderInspector(ctx).scan(roots, settings.excludedFolders)
        if (orphanedItems.isNotEmpty()) {
            results.add(JunkCategoryResult(JunkKind.ORPHANED_FOLDERS, orphanedItems, orphanedItems.sumOf { it.sizeBytes }, preselected = false))
        }

        results
    }

    suspend fun findLargeFiles(
        minSizeMb: Int
    ): List<JunkItem> = withContext(io) {
        val minSizeBytes = minSizeMb * 1024L * 1024L
        val minHeap = PriorityQueue<JunkItem>(100, compareBy { it.sizeBytes })

        val settings = AppSettings().copy(skipHiddenFolders = true)
        val stubs = scanner.enumerate(settings) { _, _ -> }

        for (stub in stubs) {
            if (stub.size >= minSizeBytes) {
                val item = JunkItem(stub.path, stub.size, stub.modified, JunkKind.TEMP_LOG)
                if (minHeap.size < 100) {
                    minHeap.add(item)
                } else {
                    val smallest = minHeap.peek()
                    if (smallest != null && stub.size > smallest.sizeBytes) {
                        minHeap.poll()
                        minHeap.add(item)
                    }
                }
            }
        }

        minHeap.toList().sortedByDescending { it.sizeBytes }
    }
}
