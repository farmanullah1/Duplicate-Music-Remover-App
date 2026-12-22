package com.example.core

import java.io.File
import java.nio.file.Files

data class SafeDeleteTreeResult(
    val fullyDeleted: Boolean,
    val deletedBytes: Long,
    val skippedProtected: Boolean
)

object ProtectedPathMatcher {
    fun isProtected(path: String, protectedFolders: Set<String>): Boolean {
        if (protectedFolders.isEmpty()) return false
        val normalized = path.replace('\\', '/').lowercase()
        return protectedFolders.any { raw ->
            val clean = raw.trim().replace('\\', '/').trim('/').lowercase()
            clean.isNotEmpty() && (
                normalized.contains("/$clean/") ||
                    normalized.endsWith("/$clean") ||
                    normalized == clean ||
                    normalized.startsWith("$clean/")
                )
        }
    }

    /**
     * Deletes [root] (file or directory) while preserving any nested protected folder or file,
     * including empty protected subdirectories, without traversing symlinked directories.
     */
    fun deleteTreeRespectingProtected(root: File, protectedFolders: Set<String>): SafeDeleteTreeResult {
        if (!root.exists()) return SafeDeleteTreeResult(false, 0L, false)
        if (isPathOrCanonicalProtected(root, protectedFolders)) {
            return SafeDeleteTreeResult(false, 0L, true)
        }
        val isRootSymlink = runCatching { Files.isSymbolicLink(root.toPath()) }.getOrDefault(false)
        if (isRootSymlink || !root.isDirectory) {
            val size = if (root.isFile && !isRootSymlink) root.length().coerceAtLeast(0L) else 0L
            val deleted = root.delete()
            return SafeDeleteTreeResult(deleted, if (deleted) size else 0L, false)
        }

        var skippedProtected = false
        val entries = root.walkTopDown()
            .onEnter { dir ->
                val isSym = runCatching { Files.isSymbolicLink(dir.toPath()) }.getOrDefault(false)
                if (isPathOrCanonicalProtected(dir, protectedFolders)) {
                    skippedProtected = true
                    false
                } else {
                    !isSym
                }
            }
            .toList()
            .asReversed()

        var deletedBytes = 0L
        for (entry in entries) {
            if (isPathOrCanonicalProtected(entry, protectedFolders)) {
                skippedProtected = true
                continue
            }
            val isSym = runCatching { Files.isSymbolicLink(entry.toPath()) }.getOrDefault(false)
            if (entry.isDirectory && !isSym) {
                val children = entry.list()
                if (children != null && children.isEmpty()) {
                    entry.delete()
                }
            } else {
                val size = if (!isSym && entry.isFile) entry.length().coerceAtLeast(0L) else 0L
                if (entry.delete()) {
                    deletedBytes += size
                }
            }
        }
        return SafeDeleteTreeResult(
            fullyDeleted = !root.exists(),
            deletedBytes = deletedBytes,
            skippedProtected = skippedProtected
        )
    }

    private fun isPathOrCanonicalProtected(file: File, protectedFolders: Set<String>): Boolean {
        if (protectedFolders.isEmpty()) return false
        if (isProtected(file.absolutePath, protectedFolders)) return true
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return canonical != file.absolutePath && isProtected(canonical, protectedFolders)
    }
}
