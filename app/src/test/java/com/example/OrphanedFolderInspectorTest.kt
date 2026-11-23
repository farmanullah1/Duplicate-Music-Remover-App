package com.example

import com.example.data.junk.OrphanedFolderInspector
import com.example.domain.model.JunkKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrphanedFolderInspectorTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun flagsStaleTrashAndUninstalledMediaPkgWhilePreservingFreshAndInstalled() {
        val root = tempFolder.newFolder("storage")
        val nowMs = 1_750_000_000_000L
        val twentyDaysAgo = nowMs - (20L * 86_400_000L)
        val fortyFiveDaysAgo = nowMs - (45L * 86_400_000L)
        val twoDaysAgo = nowMs - (2L * 86_400_000L)

        // 1. Stale .Trash (> 14 days) -> SHOULD flag
        val staleTrash = File(root, ".Trash").apply { mkdirs() }
        File(staleTrash, "old.tmp").writeBytes(ByteArray(512))
        staleTrash.setLastModified(twentyDaysAgo)

        // 2. Fresh .cache_old (< 14 days) -> should NOT flag
        val freshCache = File(root, ".cache_old").apply { mkdirs() }
        File(freshCache, "recent.tmp").writeBytes(ByteArray(512))
        freshCache.setLastModified(twoDaysAgo)

        // 3. Excluded .Trash-1000 -> should NOT flag
        val excludedTrash = File(root, ".Trash-1000").apply { mkdirs() }
        File(excludedTrash, "kept.tmp").writeBytes(ByteArray(512))
        excludedTrash.setLastModified(twentyDaysAgo)

        // 4. Android/media/<pkg> uninstalled vs installed (when visibleLauncherPackages.size > 5)
        val mediaRoot = File(root, "Android/media").apply { mkdirs() }
        val orphanedPkgDir = File(mediaRoot, "com.old.uninstalled").apply { mkdirs() }
        File(orphanedPkgDir, "media.dat").writeBytes(ByteArray(1024))
        orphanedPkgDir.setLastModified(fortyFiveDaysAgo)

        val installedPkgDir = File(mediaRoot, "com.still.installed").apply { mkdirs() }
        File(installedPkgDir, "media.dat").writeBytes(ByteArray(1024))
        installedPkgDir.setLastModified(fortyFiveDaysAgo)

        val visibleApps = setOf(
            "com.still.installed",
            "com.app.one",
            "com.app.two",
            "com.app.three",
            "com.app.four",
            "com.app.five"
        )

        val inspector = OrphanedFolderInspector(context = null)
        val results = inspector.scanRoots(
            roots = listOf(root),
            excludedFolders = setOf(excludedTrash.absolutePath),
            visibleLauncherPackages = visibleApps,
            nowMs = nowMs
        )

        val paths = results.map { it.path }.toSet()
        assertTrue(results.all { it.kind == JunkKind.ORPHANED_FOLDERS })
        assertTrue("Expected .Trash to be flagged", staleTrash.absolutePath in paths)
        assertTrue("Expected orphaned pkg dir to be flagged", orphanedPkgDir.absolutePath in paths)
        assertFalse("Fresh cache folder must not be flagged", freshCache.absolutePath in paths)
        assertFalse("Installed app media folder must not be flagged", installedPkgDir.absolutePath in paths)
        assertFalse("Excluded folder must not be flagged", excludedTrash.absolutePath in paths)
    }
}
