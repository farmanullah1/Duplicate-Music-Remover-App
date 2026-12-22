package com.example.domain.usecase

import android.os.Environment
import android.os.StatFs
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.ProtectedPathMatcher
import com.example.data.cleaner.QuickFolderItem
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.inspector.ApkAndDownloadInspector
import com.example.data.inspector.ApkInspectItem
import com.example.data.junk.JunkScanner
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.toMediaFile
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialCategory
import com.example.data.social.SocialMediaItem
import com.example.data.social.SocialMediaScanner
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import java.io.File
import kotlin.coroutines.coroutineContext

data class SmartPlan(
    val exactDuplicateFiles: List<MediaFile>,
    val junk: List<JunkCategoryResult>,
    val oldApks: List<ApkInspectItem> = emptyList(),
    val staleQuickFolderItems: List<QuickFolderItem> = emptyList(),
    val socialCacheItems: List<SocialMediaItem> = emptyList(),
    val totalBytes: Long,
    val groupMappings: Map<Long, List<MediaFile>> = emptyMap(),
    val skippedProtectedCount: Int = 0
)

data class SmartSimulationBucket(
    val id: String,
    val label: String,
    val itemCount: Int,
    val bytes: Long,
    val recoverableViaTrash: Boolean,
    val sampleNames: List<String> = emptyList()
)

data class SmartSimulationReport(
    val totalItems: Int,
    val totalBytesToReclaim: Long,
    val recoverableBytes: Long,
    val permanentJunkBytes: Long,
    val projectedFreeBytesAfter: Long,
    val totalDeviceBytes: Long,
    val skippedProtectedCount: Int,
    val buckets: List<SmartSimulationBucket>
)

class SmartCleanUseCase(
    private val duplicateDao: DuplicateDao,
    private val scannedFileDao: ScannedFileDao,
    private val junkScanner: JunkScanner,
    private val trashUseCase: TrashUseCase,
    private val settingsRepository: SettingsRepository,
    private val apkInspector: ApkAndDownloadInspector? = null,
    private val quickFolderScanner: QuickFolderScanner? = null,
    private val socialMediaScanner: SocialMediaScanner? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) {
    suspend fun plan(): SmartPlan {
        val settings = settingsRepository.flow.first()
        val protected = settings.protectedFolders
        var skippedProtected = 0
        val alreadyClaimedPaths = HashSet<String>()

        fun allowPath(path: String): Boolean {
            if (ProtectedPathMatcher.isProtected(path, protected)) {
                skippedProtected++
                return false
            }
            return alreadyClaimedPaths.add(path)
        }

        // 1. Exact duplicate non-keeper files
        val groups = duplicateDao.groups().first().filter { it.matchType == MatchType.EXACT_CONTENT.name }
        val members = duplicateDao.allMembers().first().groupBy { it.groupId }
        val allScanned = scannedFileDao.all().associateBy { it.path }

        val exactRemovals = mutableListOf<MediaFile>()
        val groupMappings = mutableMapOf<Long, MutableList<MediaFile>>()

        for (g in groups) {
            val groupMembers = members[g.id] ?: continue
            for (m in groupMembers) {
                if (!m.recommendedKeep) {
                    allScanned[m.path]?.let { entity ->
                        if (allowPath(entity.path)) {
                            val media = entity.toMediaFile()
                            exactRemovals.add(media)
                            groupMappings.getOrPut(g.id) { mutableListOf() }.add(media)
                        }
                    }
                }
            }
        }

        // 2. Safe junk categories (protected-path filtered)
        val allJunk = runCatching { junkScanner.scan(settings) { _ -> } }
            .onFailure { err ->
                if (err is CancellationException) throw err
                diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "Smart Clean junk scan partial", err.localizedMessage)
            }
            .getOrDefault(emptyList())

        val safeJunk = allJunk.filter { it.preselected }.mapNotNull { cat ->
            val filteredItems = cat.items.filter { it.canDelete && allowPath(it.path) }
            if (filteredItems.isEmpty()) null
            else cat.copy(items = filteredItems, totalBytes = filteredItems.sumOf { it.sizeBytes })
        }

        // 3. Old or superseded/corrupt APK installers
        val apkDays = settings.autoCleanOldApksDays.coerceAtLeast(1)
        val oldApks = runCatching {
            apkInspector?.inspect(settings)?.apks.orEmpty()
        }.onFailure { err ->
            if (err is CancellationException) throw err
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "Smart Clean APK scan skipped", err.localizedMessage)
        }.getOrDefault(emptyList()).filter { apk ->
            (apk.isSupersededDuplicate || apk.isCorrupt || apk.ageDays >= apkDays) && allowPath(apk.path)
        }

        // 4. Stale Quick Folder items (WhatsApp/Downloads/Screenshots older than threshold)
        val staleDays = settings.autoCleanQuickFoldersDays.coerceAtLeast(7)
        val staleQuick = runCatching {
            quickFolderScanner?.scan()?.items.orEmpty()
        }.onFailure { err ->
            if (err is CancellationException) throw err
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "Smart Clean Quick Folders skipped", err.localizedMessage)
        }.getOrDefault(emptyList()).filter { item ->
            item.canDelete && item.ageDays >= staleDays && allowPath(item.file.path)
        }

        // 5. Ephemeral Social status/sticker/sent caches
        val socialCaches = runCatching {
            socialMediaScanner?.scan()?.categories?.values?.flatMap { it.items }.orEmpty()
        }.onFailure { err ->
            if (err is CancellationException) throw err
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "Smart Clean Social cache skipped", err.localizedMessage)
        }.getOrDefault(emptyList()).filter { item ->
            (item.category == SocialCategory.STATUS_CACHE || item.category == SocialCategory.SENT_DUPLICATES) &&
                allowPath(item.file.absolutePath)
        }

        val totalBytes = exactRemovals.sumOf { it.sizeBytes } +
            safeJunk.sumOf { it.totalBytes } +
            oldApks.sumOf { it.sizeBytes } +
            staleQuick.sumOf { it.file.sizeBytes } +
            socialCaches.sumOf { it.sizeBytes }

        return SmartPlan(
            exactDuplicateFiles = exactRemovals,
            junk = safeJunk,
            oldApks = oldApks,
            staleQuickFolderItems = staleQuick,
            socialCacheItems = socialCaches,
            totalBytes = totalBytes,
            groupMappings = groupMappings,
            skippedProtectedCount = skippedProtected
        )
    }

    /**
     * Zero-mutation dry-run simulator computing exact item counts, recoverable vs. permanent
     * reclaim breakdown, and projected storage headroom without touching any file on disk.
     */
    fun simulate(
        plan: SmartPlan,
        selectedPaths: Set<String>
    ): SmartSimulationReport {
        val dupItems = plan.exactDuplicateFiles.filter { it.path in selectedPaths }
        val junkItems = plan.junk.flatMap { it.items }.filter { it.path in selectedPaths }
        val apkItems = plan.oldApks.filter { it.path in selectedPaths }
        val quickItems = plan.staleQuickFolderItems.filter { it.file.path in selectedPaths }
        val socialItems = plan.socialCacheItems.filter { it.file.absolutePath in selectedPaths }

        val buckets = buildList {
            if (dupItems.isNotEmpty()) {
                add(
                    SmartSimulationBucket(
                        id = "duplicates",
                        label = "Exact Duplicate Copies",
                        itemCount = dupItems.size,
                        bytes = dupItems.sumOf { it.sizeBytes },
                        recoverableViaTrash = true,
                        sampleNames = dupItems.take(3).map { it.name }
                    )
                )
            }
            if (junkItems.isNotEmpty()) {
                add(
                    SmartSimulationBucket(
                        id = "junk",
                        label = "Temp & Cache Junk",
                        itemCount = junkItems.size,
                        bytes = junkItems.sumOf { it.sizeBytes },
                        recoverableViaTrash = false,
                        sampleNames = junkItems.take(3).map { File(it.path).name }
                    )
                )
            }
            if (apkItems.isNotEmpty()) {
                add(
                    SmartSimulationBucket(
                        id = "apks",
                        label = "Old / Superseded APKs",
                        itemCount = apkItems.size,
                        bytes = apkItems.sumOf { it.sizeBytes },
                        recoverableViaTrash = true,
                        sampleNames = apkItems.take(3).map { it.fileName }
                    )
                )
            }
            if (quickItems.isNotEmpty()) {
                add(
                    SmartSimulationBucket(
                        id = "quick_folders",
                        label = "Stale Downloads & WhatsApp",
                        itemCount = quickItems.size,
                        bytes = quickItems.sumOf { it.file.sizeBytes },
                        recoverableViaTrash = true,
                        sampleNames = quickItems.take(3).map { it.file.name }
                    )
                )
            }
            if (socialItems.isNotEmpty()) {
                add(
                    SmartSimulationBucket(
                        id = "social",
                        label = "Social Status & Sent Caches",
                        itemCount = socialItems.size,
                        bytes = socialItems.sumOf { it.sizeBytes },
                        recoverableViaTrash = true,
                        sampleNames = socialItems.take(3).map { it.file.name }
                    )
                )
            }
        }

        val recoverableBytes = buckets.filter { it.recoverableViaTrash }.sumOf { it.bytes }
        val permanentJunkBytes = buckets.filterNot { it.recoverableViaTrash }.sumOf { it.bytes }
        val totalReclaim = recoverableBytes + permanentJunkBytes
        val totalItems = buckets.sumOf { it.itemCount }

        val volume = com.example.core.StorageVolumeStats.readExternalOrFallback()
        val deviceTotal = volume.totalBytes
        val currentFree = volume.freeBytes

        return SmartSimulationReport(
            totalItems = totalItems,
            totalBytesToReclaim = totalReclaim,
            recoverableBytes = recoverableBytes,
            permanentJunkBytes = permanentJunkBytes,
            projectedFreeBytesAfter = (currentFree + totalReclaim).coerceAtMost(
                if (deviceTotal > 0L) deviceTotal else Long.MAX_VALUE
            ),
            totalDeviceBytes = deviceTotal,
            skippedProtectedCount = plan.skippedProtectedCount,
            buckets = buckets
        )
    }

    suspend fun execute(plan: SmartPlan, selectedPaths: Set<String>): BatchResult {
        val requests = mutableMapOf<Long, List<MediaFile>>()
        val nonGroupFiles = mutableListOf<MediaFile>()

        if (plan.groupMappings.isNotEmpty()) {
            for ((groupId, files) in plan.groupMappings) {
                val selected = files.filter { it.path in selectedPaths }
                if (selected.isNotEmpty()) {
                    requests[groupId] = selected
                }
            }
        } else {
            // Safely trash via groupId = 0L instead of irreversible deletePermanently
            nonGroupFiles.addAll(plan.exactDuplicateFiles.filter { it.path in selectedPaths })
        }

        plan.oldApks.filter { it.path in selectedPaths }.forEach { apk ->
            nonGroupFiles.add(
                MediaFile(
                    path = apk.path,
                    name = apk.fileName,
                    sizeBytes = apk.sizeBytes,
                    modifiedMs = apk.modifiedMs,
                    category = MediaCategory.APK,
                    mime = "application/vnd.android.package-archive",
                    extension = "apk"
                )
            )
        }

        plan.staleQuickFolderItems.filter { it.file.path in selectedPaths }.forEach { qf ->
            nonGroupFiles.add(qf.file)
        }

        plan.socialCacheItems.filter { it.file.absolutePath in selectedPaths }.forEach { sc ->
            nonGroupFiles.add(
                MediaFile(
                    path = sc.file.absolutePath,
                    name = sc.file.name,
                    sizeBytes = sc.sizeBytes,
                    modifiedMs = sc.modifiedMs,
                    category = MediaCategory.OTHER,
                    mime = null,
                    extension = sc.file.extension.lowercase()
                )
            )
        }

        if (nonGroupFiles.isNotEmpty()) {
            requests[0L] = nonGroupFiles
        }

        val trashedResult = if (safeCleanupUseCase != null && requests.isNotEmpty()) {
            val candidates = requests.flatMap { (groupId, files) ->
                files.map { f -> CleanupCandidate(file = f, groupId = groupId) }
            }
            val sum = safeCleanupUseCase.execute(
                action = CleanupAction.MOVE_TO_TRASH,
                toolSource = "SMART_CLEAN",
                summaryTitle = "Smart Clean Trash Stage",
                candidates = candidates,
                recordHistory = false,
                updateWeeklyGoal = false
            )
            BatchResult(sum.trashedEntities, sum.failedMessages, sum.movedToTrashBytes)
        } else if (requests.isNotEmpty()) {
            trashUseCase.trashFromGroups(requests)
        } else {
            BatchResult(emptyList(), emptyList(), 0L)
        }

        // Remove selected junk categories (empty folders / zero-byte temp files / app cache)
        val junkFailed = mutableListOf<String>()
        var junkFreed = 0L
        var junkRemovedCount = 0
        val junkRemovedNames = mutableListOf<String>()
        val protectedFolders = settingsRepository.flow.first().protectedFolders

        if (safeCleanupUseCase != null) {
            val junkCandidates = plan.junk.flatMap { cat ->
                cat.items
                    .filter { it.canDelete && it.path in selectedPaths }
                    .map { item ->
                        val f = File(item.path)
                        CleanupCandidate(
                            file = MediaFile(
                                path = item.path,
                                name = f.name.ifBlank { item.kind.name },
                                sizeBytes = if (item.isDir && item.uri == null && !item.path.startsWith("content://") && f.isDirectory) {
                                    f.walkTopDown().filter { it.isFile }.sumOf { it.length() }.coerceAtLeast(item.sizeBytes)
                                } else {
                                    item.sizeBytes
                                },
                                modifiedMs = item.modifiedMs,
                                category = MediaCategory.OTHER,
                                mime = null,
                                extension = f.extension.lowercase(),
                                uri = item.uri
                            ),
                            groupId = 0L,
                            isDirectory = item.isDir,
                            skipModifiedCheck = true
                        )
                    }
            }
            if (junkCandidates.isNotEmpty()) {
                val junkSum = safeCleanupUseCase.execute(
                    action = CleanupAction.DELETE_PERMANENT,
                    toolSource = "SMART_CLEAN",
                    summaryTitle = "Smart Clean Junk Purge",
                    candidates = junkCandidates,
                    recordHistory = false,
                    updateWeeklyGoal = true
                )
                junkFreed = junkSum.permanentlyDeletedBytes
                junkRemovedCount = junkSum.succeededCount
                junkRemovedNames.addAll(junkSum.sampleNames)
                junkFailed.addAll(junkSum.failedMessages)
            }
        } else {
            for (junkCat in plan.junk) {
                for (item in junkCat.items) {
                    coroutineContext.ensureActive()
                    if (item.path !in selectedPaths) continue
                    if (ProtectedPathMatcher.isProtected(item.path, protectedFolders)) {
                        junkFailed.add("${File(item.path).name}: Protected folder")
                        continue
                    }
                    runCatching {
                        val f = File(item.path)
                        if (f.exists()) {
                            if (item.isDir && f.isDirectory) {
                                val res = ProtectedPathMatcher.deleteTreeRespectingProtected(f, protectedFolders)
                                if (res.fullyDeleted || res.deletedBytes > 0L) {
                                    junkFreed += res.deletedBytes
                                    junkRemovedCount++
                                    if (junkRemovedNames.size < 4) junkRemovedNames.add(f.name)
                                }
                                if (res.skippedProtected) {
                                    junkFailed.add("${f.name}: Contains protected folder")
                                } else if (!res.fullyDeleted) {
                                    junkFailed.add("${f.name}: Could not remove junk item")
                                }
                            } else {
                                val size = f.length().coerceAtLeast(item.sizeBytes)
                                if (f.delete()) {
                                    junkFreed += size
                                    junkRemovedCount++
                                    if (junkRemovedNames.size < 4) junkRemovedNames.add(f.name)
                                } else {
                                    junkFailed.add("${f.name}: Could not remove junk item")
                                }
                            }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        val name = File(item.path).name
                        junkFailed.add("$name: ${err.localizedMessage ?: "Cleanup failed"}")
                        diagnostics?.logWarning(
                            DiagnosticsSubsystem.SCAN,
                            "Smart Clean skipped junk $name",
                            err.localizedMessage
                        )
                    }
                }
            }
            if (junkFreed > 0L) {
                settingsRepository.recordFreedTowardGoal(junkFreed)
            }
        }

        val totalCleanedBytes = trashedResult.bytes + junkFreed
        val totalItemsCleaned = trashedResult.succeeded.size + junkRemovedCount
        if (totalItemsCleaned > 0) {
            val actionType = when {
                trashedResult.succeeded.isNotEmpty() && junkRemovedCount > 0 -> "SMART_CLEAN"
                trashedResult.succeeded.isNotEmpty() -> "MOVE_TO_TRASH"
                else -> "DELETE_PERMANENT"
            }
            runCatching {
                cleanupHistoryRepository?.recordRun(
                    toolSource = "SMART_CLEAN",
                    summaryTitle = "Smart Clean ($totalItemsCleaned item${if (totalItemsCleaned == 1) "" else "s"})",
                    itemCount = totalItemsCleaned,
                    bytesFreed = totalCleanedBytes,
                    trashIds = trashedResult.succeeded.map { it.id },
                    sampleNames = (trashedResult.succeeded.map { it.name } + junkRemovedNames).take(4),
                    movedToTrashBytes = trashedResult.bytes,
                    actionType = actionType
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        }

        return BatchResult(
            succeeded = trashedResult.succeeded,
            failed = trashedResult.failed + junkFailed,
            bytes = totalCleanedBytes
        )
    }
}
