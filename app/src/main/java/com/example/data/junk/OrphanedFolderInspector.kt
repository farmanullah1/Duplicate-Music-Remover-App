package com.example.data.junk

import android.content.Context
import android.content.Intent
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import java.io.File
import java.nio.file.Files

class OrphanedFolderInspector(
    private val context: Context? = null
) {
    companion object {
        private const val STALE_CACHE_DAYS_MS = 14L * 86_400_000L
        private const val STALE_MEDIA_PKG_DAYS_MS = 30L * 86_400_000L

        private val knownStaleFolderNames = setOf(
            ".trash", ".trash-1000", "lost+found", ".temp_cache", ".cache_old", "crash_dumps", "debug_logs"
        )
    }

    fun scan(roots: List<File>, excludedFolders: Set<String> = emptySet()): List<JunkItem> {
        val visibleLauncherPackages = queryVisibleLauncherPackages()
        return scanRoots(
            roots = roots,
            excludedFolders = excludedFolders,
            visibleLauncherPackages = visibleLauncherPackages,
            nowMs = System.currentTimeMillis()
        )
    }

    internal fun scanRoots(
        roots: List<File>,
        excludedFolders: Set<String>,
        visibleLauncherPackages: Set<String>,
        nowMs: Long
    ): List<JunkItem> {
        val found = mutableListOf<JunkItem>()
        val seen = HashSet<String>()

        for (root in roots) {
            if (!root.exists() || !root.isDirectory) continue

            // 1. Check top-level known leftover trash/cache directories under root
            val topChildren = runCatching { root.listFiles() }.getOrNull().orEmpty()
            for (child in topChildren) {
                if (!child.isDirectory || Files.isSymbolicLink(child.toPath())) continue
                if (child.absolutePath in excludedFolders) continue
                val lowerName = child.name.lowercase()
                val ageMs = (nowMs - child.lastModified()).coerceAtLeast(0L)
                if (lowerName in knownStaleFolderNames && ageMs >= STALE_CACHE_DAYS_MS) {
                    val (size, count) = computeDirStats(child)
                    if (size > 0L && seen.add(child.absolutePath)) {
                        found.add(
                            JunkItem(
                                path = child.absolutePath,
                                sizeBytes = size,
                                modifiedMs = child.lastModified(),
                                kind = JunkKind.ORPHANED_FOLDERS,
                                isDir = true,
                                nested = count
                            )
                        )
                    }
                }
            }

            // 2. Inspect accessible Android/media/<pkg> folders cleanly without QUERY_ALL_PACKAGES
            if (visibleLauncherPackages.size > 5) {
                val mediaDir = File(root, "Android/media")
                if (mediaDir.exists() && mediaDir.isDirectory) {
                    val pkgDirs = runCatching { mediaDir.listFiles() }.getOrNull().orEmpty()
                    for (pkgDir in pkgDirs) {
                        if (!pkgDir.isDirectory || Files.isSymbolicLink(pkgDir.toPath())) continue
                        if (pkgDir.absolutePath in excludedFolders) continue
                        val pkg = pkgDir.name
                        if (!looksLikePackageName(pkg)) continue
                        if (pkg.startsWith("com.android.") || pkg.startsWith("com.google.")) continue
                        if (pkg in visibleLauncherPackages) continue

                        val ageMs = (nowMs - pkgDir.lastModified()).coerceAtLeast(0L)
                        if (ageMs < STALE_MEDIA_PKG_DAYS_MS) continue

                        val (size, count) = computeDirStats(pkgDir)
                        if (size > 0L && seen.add(pkgDir.absolutePath)) {
                            found.add(
                                JunkItem(
                                    path = pkgDir.absolutePath,
                                    sizeBytes = size,
                                    modifiedMs = pkgDir.lastModified(),
                                    kind = JunkKind.ORPHANED_FOLDERS,
                                    isDir = true,
                                    nested = count
                                )
                            )
                        }
                    }
                }
            }
        }

        return found.sortedByDescending { it.sizeBytes }
    }

    private fun queryVisibleLauncherPackages(): Set<String> {
        val ctx = context ?: return emptySet()
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = ctx.packageManager.queryIntentActivities(intent, 0)
            buildSet {
                add(ctx.packageName)
                resolved.forEach { info ->
                    info.activityInfo?.packageName?.let { add(it) }
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun looksLikePackageName(name: String): Boolean =
        name.contains('.') && !name.startsWith('.') && name.all { it.isLetterOrDigit() || it == '.' || it == '_' }

    private fun computeDirStats(dir: File): Pair<Long, Int> {
        var bytes = 0L
        var fileCount = 0
        val stack = ArrayDeque<File>().apply { add(dir) }
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            val children = runCatching { cur.listFiles() }.getOrNull() ?: continue
            for (f in children) {
                if (f.isDirectory) {
                    if (!Files.isSymbolicLink(f.toPath())) stack.addLast(f)
                } else if (f.isFile) {
                    bytes += f.length()
                    fileCount++
                }
            }
        }
        return bytes to fileCount
    }
}
