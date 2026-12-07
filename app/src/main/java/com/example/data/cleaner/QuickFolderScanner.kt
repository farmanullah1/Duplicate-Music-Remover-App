package com.example.data.cleaner

import com.example.core.StorageAccess
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class QuickFolderSource(val label: String) {
    WHATSAPP("WhatsApp & Chats"),
    DOWNLOADS("Downloads"),
    SCREENSHOTS("Screenshots")
}

data class QuickFolderItem(
    val file: MediaFile,
    val source: QuickFolderSource,
    val relativeFolder: String,
    val ageDays: Int
)

data class QuickFolderScanResult(
    val items: List<QuickFolderItem>,
    val totalBytes: Long,
    val countsBySource: Map<QuickFolderSource, Int>
)

class QuickFolderScanner(
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun scan(rootOverride: File? = null): QuickFolderScanResult = withContext(io) {
        val root = rootOverride ?: StorageAccess.primaryExternalRoot()
            ?: return@withContext QuickFolderScanResult(emptyList(), 0L, emptyMap())
        val now = System.currentTimeMillis()
        val items = mutableListOf<QuickFolderItem>()
        val seenPaths = HashSet<String>()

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
                if (!dir.exists() || !dir.isDirectory) continue
                collectFiles(dir, source, root, now, seenPaths, items, maxDepth = 4)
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

    private fun collectFiles(
        dir: File,
        source: QuickFolderSource,
        root: File,
        now: Long,
        seen: MutableSet<String>,
        out: MutableList<QuickFolderItem>,
        maxDepth: Int,
        depth: Int = 0
    ) {
        if (depth > maxDepth) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.name == ".nomedia") continue
            if (child.isDirectory) {
                collectFiles(child, source, root, now, seen, out, maxDepth, depth + 1)
            } else if (child.isFile) {
                val path = child.absolutePath
                if (!seen.add(path)) continue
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
