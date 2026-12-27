package com.example.data.cleaner

import com.example.core.ProtectedPathMatcher
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OrganizeRule {
    BY_TYPE,
    BY_MONTH,
    BY_TYPE_AND_MONTH
}

data class OrganizerMovePlanItem(
    val sourcePath: String,
    val destinationPath: String,
    val fileName: String,
    val targetSubfolder: String,
    val sizeBytes: Long
)

data class OrganizerAppliedMove(
    val sourcePath: String,
    val destinationPath: String
)

data class OrganizerExecutionResult(
    val appliedMoves: List<OrganizerAppliedMove>,
    val createdDirs: List<String>,
    val failedCount: Int
)

/**
 * Strictly offline, reversible folder organizer with full dry-run move planning.
 * Never overwrites existing files (resolves collisions safely) and skips protected/hidden files.
 */
object SafeFolderOrganizer {

    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "heic")
    private val videoExt = setOf("mp4", "mkv", "mov", "avi", "webm")
    private val audioExt = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus")
    private val docExt = setOf("pdf", "doc", "docx", "txt", "csv", "xls", "xlsx", "ppt", "pptx")
    private val archiveExt = setOf("zip", "rar", "7z", "tar", "gz")
    private val apkExt = setOf("apk", "xapk", "apks")

    fun categoryFolderFor(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext in imageExt -> "Photos"
            ext in videoExt -> "Videos"
            ext in audioExt -> "Audio"
            ext in docExt -> "Documents"
            ext in archiveExt -> "Archives"
            ext in apkExt -> "APKs"
            else -> "Other"
        }
    }

    /**
     * Generates a zero-touch dry-run plan for direct child files inside [targetDir].
     */
    fun buildDryRunPlan(
        targetDir: File,
        rule: OrganizeRule,
        protectedFolders: Set<String> = emptySet(),
        maxItems: Int = 500
    ): List<OrganizerMovePlanItem> {
        if (!targetDir.exists() || !targetDir.isDirectory || !targetDir.canRead()) return emptyList()
        val rootCanon = runCatching { targetDir.canonicalPath }.getOrDefault(targetDir.absolutePath)
        if (ProtectedPathMatcher.isProtected(rootCanon, protectedFolders)) return emptyList()

        val files = targetDir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?.take(maxItems)
            ?: return emptyList()

        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val reservedDestinations = HashSet<String>()
        val plan = mutableListOf<OrganizerMovePlanItem>()

        for (file in files) {
            if (ProtectedPathMatcher.isProtected(file.absolutePath, protectedFolders)) continue
            val monthFolder = monthFmt.format(Date(file.lastModified().coerceAtLeast(0L)))
            val typeFolder = categoryFolderFor(file.name)
            val subfolder = when (rule) {
                OrganizeRule.BY_TYPE -> typeFolder
                OrganizeRule.BY_MONTH -> monthFolder
                OrganizeRule.BY_TYPE_AND_MONTH -> "$typeFolder/$monthFolder"
            }
            val destDir = File(targetDir, subfolder)
            val destFile = resolveNonCollidingFile(destDir, file.name, reservedDestinations)
            val sourceCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            val destCanon = runCatching { destFile.canonicalPath }.getOrDefault(destFile.absolutePath)
            if (sourceCanon == destCanon) continue

            reservedDestinations.add(destFile.absolutePath)
            plan.add(
                OrganizerMovePlanItem(
                    sourcePath = file.absolutePath,
                    destinationPath = destFile.absolutePath,
                    fileName = file.name,
                    targetSubfolder = subfolder,
                    sizeBytes = file.length()
                )
            )
        }
        return plan
    }

    fun executePlan(plan: List<OrganizerMovePlanItem>): OrganizerExecutionResult {
        val applied = mutableListOf<OrganizerAppliedMove>()
        val createdDirs = LinkedHashSet<String>()
        var failed = 0

        for (item in plan) {
            val src = File(item.sourcePath)
            val dst = File(item.destinationPath)
            if (!src.exists() || !src.isFile || dst.exists()) {
                failed++
                continue
            }
            val parent = dst.parentFile ?: run {
                failed++
                continue
            }
            // Track any newly created parent chain so undo can remove empty dirs cleanly
            var dirCursor: File? = parent
            val toTrack = mutableListOf<String>()
            while (dirCursor != null && !dirCursor.exists()) {
                toTrack.add(dirCursor.absolutePath)
                dirCursor = dirCursor.parentFile
            }
            if (!parent.exists() && !parent.mkdirs()) {
                failed++
                continue
            }
            createdDirs.addAll(toTrack)

            val moved = src.renameTo(dst) || runCatching {
                src.copyTo(dst, overwrite = false)
                if (dst.exists() && dst.length() == src.length()) {
                    src.delete()
                } else {
                    dst.delete()
                    false
                }
            }.getOrDefault(false)

            if (moved) {
                applied.add(OrganizerAppliedMove(sourcePath = src.absolutePath, destinationPath = dst.absolutePath))
            } else {
                failed++
            }
        }
        return OrganizerExecutionResult(
            appliedMoves = applied,
            createdDirs = createdDirs.toList(),
            failedCount = failed
        )
    }

    fun undoBatch(result: OrganizerExecutionResult): Int {
        var restored = 0
        for (move in result.appliedMoves.asReversed()) {
            val src = File(move.sourcePath)
            val dst = File(move.destinationPath)
            if (!dst.exists() || src.exists()) continue
            src.parentFile?.mkdirs()
            val ok = dst.renameTo(src) || runCatching {
                dst.copyTo(src, overwrite = false)
                if (src.exists() && src.length() == dst.length()) {
                    dst.delete()
                } else {
                    src.delete()
                    false
                }
            }.getOrDefault(false)
            if (ok) restored++
        }
        // Clean up empty subfolders created during the organize batch (deepest first)
        result.createdDirs.sortedByDescending { it.length }.forEach { dirPath ->
            val dir = File(dirPath)
            if (dir.exists() && dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                dir.delete()
            }
        }
        return restored
    }

    private fun resolveNonCollidingFile(
        dir: File,
        fileName: String,
        reserved: Set<String>
    ): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists() && candidate.absolutePath !in reserved) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists() || candidate.absolutePath in reserved) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }
}
