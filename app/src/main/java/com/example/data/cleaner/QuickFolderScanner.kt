package com.example.data.cleaner

import android.content.Context
import com.example.core.ProtectedPathMatcher
import com.example.core.SafTreeWalker
import com.example.core.StorageAccess
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

enum class QuickFolderSource(val label: String) {
    WHATSAPP("WhatsApp & Chats"),
    DOWNLOADS("Downloads"),
    SCREENSHOTS("Screenshots"),
    GRANTED("Granted Folders")
}

data class QuickFolderItem(
    val file: MediaFile,
    val source: QuickFolderSource,
    val relativeFolder: String,
    val ageDays: Int,
    val isSaf: Boolean = false,
    val canDelete: Boolean = true
)

data class QuickFolderScanResult(
    val items: List<QuickFolderItem>,
    val totalBytes: Long,
    val countsBySource: Map<QuickFolderSource, Int>
)

class QuickFolderScanner(
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val context: Context? = null
) {
    suspend fun scan(
        rootOverride: File? = null,
        protectedFolders: Set<String> = emptySet()
    ): QuickFolderScanResult = withContext(io) {
        val root = rootOverride ?: StorageAccess.primaryExternalRoot(context)
        val now = System.currentTimeMillis()
        val items = mutableListOf<QuickFolderItem>()
        val seenPaths = HashSet<String>()

        if (root != null) {
            val targets: List<Pair<QuickFolderSource, List<File>>> = listOf(
                QuickFolderSource.WHATSAPP to listOf(
                    File(root, "WhatsApp/Media"),
                    File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
                    File(root, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media"),
                    File(root, "Telegram")
                ),
                QuickFolderSource.DOWNLOADS to listOf(
                    File(root, "Download"),
                    File(root, "Downloads")
                ),
                QuickFolderSource.SCREENSHOTS to listOf(
                    File(root, "Pictures/Screenshots"),
                    File(root, "DCIM/Screenshots")
                )
            )

            for ((source, dirs) in targets) {
                for (dir in dirs) {
                    coroutineContext.ensureActive()
                    if (!dir.exists() || !dir.isDirectory) continue
                    collectFiles(dir, source, root, now, protectedFolders, seenPaths, items, maxDepth = 4)
                }
            }
        }

        // Merge persisted SAF folder grants when scanning real device storage (isolated in rootOverride tests)
        if (rootOverride == null && context != null) {
            val safGrants = StorageAccess.persistedSafGrants(context)
            for (grant in safGrants) {
                coroutineContext.ensureActive()
                val walk = SafTreeWalker.walkGrant(
                    context = context,
                    grant = grant,
                    maxDepth = 6,
                    protectedFolders = protectedFolders
                )
                val treeLabel = File(grant.displayPath.trimEnd('/')).name
                    .ifBlank { QuickFolderSource.GRANTED.label }
                for (node in walk.files) {
                    if (node.displayName == ".nomedia") continue
                    if (ProtectedPathMatcher.isProtected(node.logicalPath, protectedFolders)) continue
                    if (!seenPaths.add(SafTreeWalker.normalizePathKey(node.logicalPath))) continue
                    val ext = node.displayName.substringAfterLast('.', "").lowercase()
                    val cat = inferCategory(ext)
                    val ageDays = ((now - node.lastModifiedMs).coerceAtLeast(0L) / 86_400_000L).toInt()
                    val source = classifySafSource(node.logicalPath, node.treeDisplayPath)
                    val rel = node.relativeParent.ifBlank { treeLabel }
                    items += QuickFolderItem(
                        file = MediaFile(
                            path = node.logicalPath,
                            name = node.displayName,
                            sizeBytes = node.sizeBytes,
                            modifiedMs = node.lastModifiedMs,
                            category = cat,
                            mime = node.mimeType.takeIf { it.isNotBlank() },
                            extension = ext,
                            uri = node.documentUri.toString()
                        ),
                        source = source,
                        relativeFolder = rel,
                        ageDays = ageDays,
                        isSaf = true,
                        canDelete = node.canDelete
                    )
                }
            }
        }

        val sorted = items.sortedByDescending { it.file.sizeBytes }
        val counts = QuickFolderSource.entries.associateWith { src ->
            sorted.count { it.source == src }
        }
        QuickFolderScanResult(
            items = sorted,
            totalBytes = sorted.sumOf { it.file.sizeBytes },
            countsBySource = counts
        )
    }

    private suspend fun collectFiles(
        dir: File,
        source: QuickFolderSource,
        root: File,
        now: Long,
        protectedFolders: Set<String>,
        seen: MutableSet<String>,
        out: MutableList<QuickFolderItem>,
        maxDepth: Int,
        depth: Int = 0
    ) {
        coroutineContext.ensureActive()
        if (depth > maxDepth) return
        if (protectedFolders.isNotEmpty() && ProtectedPathMatcher.isProtected(dir.absolutePath, protectedFolders)) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            coroutineContext.ensureActive()
            if (child.name == ".nomedia") continue
            if (child.isDirectory) {
                collectFiles(child, source, root, now, protectedFolders, seen, out, maxDepth, depth + 1)
            } else if (child.isFile) {
                val path = child.absolutePath
                if (protectedFolders.isNotEmpty() && ProtectedPathMatcher.isProtected(path, protectedFolders)) continue
                if (!seen.add(SafTreeWalker.normalizePathKey(path))) continue
                val size = child.length()
                val mod = child.lastModified()
                val ext = child.extension.lowercase()
                val cat = inferCategory(ext)
                val ageDays = ((now - mod).coerceAtLeast(0L) / 86_400_000L).toInt()
                val rel = child.parentFile?.absolutePath
                    ?.removePrefix(root.absolutePath)
                    ?.trimStart('/')
                    ?.ifBlank { source.label }
                    ?: source.label

                out += QuickFolderItem(
                    file = MediaFile(
                        path = path,
                        name = child.name,
                        sizeBytes = size,
                        modifiedMs = mod,
                        category = cat,
                        mime = null,
                        extension = ext
                    ),
                    source = source,
                    relativeFolder = rel,
                    ageDays = ageDays
                )
            }
        }
    }

    companion object {
        internal fun classifySafSource(logicalPath: String, treeDisplayPath: String): QuickFolderSource {
            val combined = SafTreeWalker.normalizePathKey(logicalPath)
            val treeNorm = SafTreeWalker.normalizePathKey(treeDisplayPath)
            return when {
                combined.contains("/whatsapp/media") ||
                    combined.contains("/whatsapp business/media") ||
                    combined.contains("/telegram/") ||
                    treeNorm.endsWith("/telegram") -> QuickFolderSource.WHATSAPP
                combined.contains("/screenshots/") || treeNorm.endsWith("/screenshots") -> QuickFolderSource.SCREENSHOTS
                combined.contains("/download/") || combined.contains("/downloads/") ||
                    treeNorm.endsWith("/download") || treeNorm.endsWith("/downloads") -> QuickFolderSource.DOWNLOADS
                else -> QuickFolderSource.GRANTED
            }
        }

        private fun inferCategory(ext: String): MediaCategory = when (ext) {
            "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp" -> MediaCategory.IMAGE
            "mp4", "mkv", "mov", "avi", "webm", "3gp" -> MediaCategory.VIDEO
            "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac" -> MediaCategory.AUDIO
            "pdf", "doc", "docx", "txt", "csv", "xls", "xlsx", "ppt", "pptx" -> MediaCategory.DOCUMENT
            "zip", "rar", "7z", "tar", "gz" -> MediaCategory.ARCHIVE
            "apk", "apks", "xapk" -> MediaCategory.APK
            else -> MediaCategory.OTHER
        }
    }
}
