package com.example.domain.usecase

import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.junk.JunkScanner
import com.example.data.repository.toMediaFile
import com.example.data.settings.SettingsRepository
import com.example.domain.model.*
import kotlinx.coroutines.flow.first

data class SmartPlan(
    val exactDuplicateFiles: List<MediaFile>,
    val junk: List<JunkCategoryResult>,
    val totalBytes: Long,
    val groupMappings: Map<Long, List<MediaFile>> = emptyMap()
)

class SmartCleanUseCase(
    private val duplicateDao: DuplicateDao,
    private val scannedFileDao: ScannedFileDao,
    private val junkScanner: JunkScanner,
    private val trashUseCase: TrashUseCase,
    private val settingsRepository: SettingsRepository
) {
    suspend fun plan(): SmartPlan {
        val settings = settingsRepository.flow.first()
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
                        val media = entity.toMediaFile()
                        exactRemovals.add(media)
                        groupMappings.getOrPut(g.id) { mutableListOf() }.add(media)
                    }
                }
            }
        }

        val allJunk = junkScanner.scan(settings) { _ -> }
        val safeJunk = allJunk.filter { it.preselected }

        val totalBytes = exactRemovals.sumOf { it.sizeBytes } + safeJunk.sumOf { it.totalBytes }
        return SmartPlan(
            exactDuplicateFiles = exactRemovals,
            junk = safeJunk,
            totalBytes = totalBytes,
            groupMappings = groupMappings
        )
    }

    suspend fun execute(plan: SmartPlan, selectedPaths: Set<String>): BatchResult {
        val requests = mutableMapOf<Long, List<MediaFile>>()
        val directFiles = mutableListOf<MediaFile>()

        if (plan.groupMappings.isNotEmpty()) {
            for ((groupId, files) in plan.groupMappings) {
                val selected = files.filter { it.path in selectedPaths }
                if (selected.isNotEmpty()) {
                    requests[groupId] = selected
                }
            }
        } else {
            directFiles.addAll(plan.exactDuplicateFiles.filter { it.path in selectedPaths })
        }

        val dupResult = if (requests.isNotEmpty()) {
            trashUseCase.trashFromGroups(requests)
        } else if (directFiles.isNotEmpty()) {
            trashUseCase.deletePermanently(directFiles)
        } else {
            BatchResult(emptyList(), emptyList(), 0L)
        }

        var junkFreed = 0L
        for (junkCat in plan.junk) {
            for (item in junkCat.items) {
                try {
                    val f = java.io.File(item.path)
                    if (f.exists()) {
                        val size = f.length()
                        if (f.delete()) {
                            junkFreed += size
                        }
                    }
                } catch (e: Exception) {
                }
            }
        }

        return BatchResult(
            succeeded = dupResult.succeeded,
            failed = dupResult.failed,
            bytes = dupResult.bytes + junkFreed
        )
    }
}
