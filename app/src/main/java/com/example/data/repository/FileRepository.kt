package com.example.data.repository

import com.example.data.db.*
import com.example.domain.model.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

class FileRepository(
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val exclusionDao: ExclusionDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val defaultDispatcher: CoroutineDispatcher
) {
    fun groupsUi(): Flow<List<DuplicateGroupUi>> {
        return combine(
            duplicateDao.groups(),
            duplicateDao.allMembers()
        ) { groups, members ->
            groups to members
        }.map { (groups, members) ->
            if (groups.isEmpty()) return@map emptyList()
            
            // Read only scanned files referenced by duplicate members (avoids loading entire library)
            val allFiles = withContext(ioDispatcher) {
                members.map { it.path }
                    .distinct()
                    .chunked(450)
                    .flatMap { scannedFileDao.byPaths(it) }
                    .associateBy { it.path }
            }

            withContext(defaultDispatcher) {
                val membersByGroup = members.groupBy { it.groupId }

                groups.mapNotNull { groupEntity ->
                    val groupMembers = membersByGroup[groupEntity.id] ?: return@mapNotNull null
                    val memberUiList = groupMembers.mapNotNull { m ->
                        val fileEntity = allFiles[m.path] ?: return@mapNotNull null
                        MemberUi(
                            file = fileEntity.toMediaFile(),
                            recommendedKeep = m.recommendedKeep,
                            reason = m.reason
                        )
                    }

                    if (memberUiList.size < 2) return@mapNotNull null

                    val category = try {
                        MediaCategory.valueOf(groupEntity.category)
                    } catch (e: Exception) {
                        MediaCategory.OTHER
                    }

                    val matchType = try {
                        MatchType.valueOf(groupEntity.matchType)
                    } catch (e: Exception) {
                        MatchType.EXACT_CONTENT
                    }

                    DuplicateGroupUi(
                        id = groupEntity.id,
                        category = category,
                        matchType = matchType,
                        score = groupEntity.score,
                        files = memberUiList,
                        reclaimableBytes = groupEntity.reclaimableBytes
                    )
                }
            }
        }.flowOn(ioDispatcher)
    }

    suspend fun markNotDuplicate(group: DuplicateGroupUi) = withContext(ioDispatcher) {
        val files = group.files.map { it.file }
        for (i in 0 until files.size) {
            for (j in i + 1 until files.size) {
                val hashA = files[i].fullHash ?: ""
                val hashB = files[j].fullHash ?: ""
                if (hashA.isNotBlank() && hashB.isNotBlank()) {
                    val (first, second) = if (hashA < hashB) hashA to hashB else hashB to hashA
                    exclusionDao.add(ExclusionEntity(first, second, System.currentTimeMillis()))
                }
            }
        }
        duplicateDao.resolve(group.id)
    }

    suspend fun undoNotDuplicate(group: DuplicateGroupUi) = withContext(ioDispatcher) {
        val files = group.files.map { it.file }
        for (i in 0 until files.size) {
            for (j in i + 1 until files.size) {
                val hashA = files[i].fullHash ?: ""
                val hashB = files[j].fullHash ?: ""
                if (hashA.isNotBlank() && hashB.isNotBlank()) {
                    exclusionDao.remove(hashA, hashB)
                }
            }
        }
        duplicateDao.unresolve(group.id)
    }

    suspend fun getScannedFile(path: String): MediaFile? = withContext(ioDispatcher) {
        scannedFileDao.get(path)?.toMediaFile()
    }

    suspend fun getAllAudioFiles(): List<MediaFile> = withContext(ioDispatcher) {
        scannedFileDao.all()
            .map { it.toMediaFile() }
            .filter { it.category == MediaCategory.AUDIO }
    }

    suspend fun getAllCompressibleMedia(): List<MediaFile> = withContext(ioDispatcher) {
        scannedFileDao.all()
            .map { it.toMediaFile() }
            .filter { it.category == MediaCategory.AUDIO || it.category == MediaCategory.IMAGE }
    }

    suspend fun updateFileMetadata(path: String, title: String?, artist: String?, album: String?) = withContext(ioDispatcher) {
        scannedFileDao.updateMetadata(path, title, artist, album)
    }

    suspend fun batchUpdateMetadata(paths: List<String>, artist: String?, album: String?) = withContext(ioDispatcher) {
        for (path in paths) {
            val existing = scannedFileDao.get(path)
            scannedFileDao.updateMetadata(
                path = path,
                title = existing?.title,
                artist = if (!artist.isNullOrBlank()) artist else existing?.artist,
                album = if (!album.isNullOrBlank()) album else existing?.album
            )
        }
    }

    suspend fun batchUpdateFullAudioMetadata(
        updates: Map<String, com.example.ui.components.EntryMetadataState>
    ) = withContext(ioDispatcher) {
        for ((path, data) in updates) {
            val existing = scannedFileDao.get(path) ?: continue
            val finalAlbum = if (data.year.isNotBlank()) {
                val base = data.album.ifBlank { existing.album ?: "" }
                if (base.isNotBlank() && !base.contains(data.year)) {
                    "$base (${data.year})"
                } else if (base.isNotBlank()) {
                    base
                } else {
                    data.year
                }
            } else {
                data.album.ifBlank { null } ?: existing.album
            }

            scannedFileDao.updateMetadata(
                path = path,
                title = data.title.ifBlank { null } ?: existing.title,
                artist = data.artist.ifBlank { null } ?: existing.artist,
                album = finalAlbum
            )
        }
    }

    suspend fun renameFile(oldPath: String, newName: String): Boolean = withContext(ioDispatcher) {
        try {
            if (!isValidSingleFileName(newName)) return@withContext false
            val file = java.io.File(oldPath)
            if (!file.exists()) return@withContext false
            val parent = file.parentFile ?: return@withContext false
            val target = java.io.File(parent, newName)
            if (target.canonicalFile.parentFile != parent.canonicalFile) return@withContext false
            if (target.exists()) return@withContext false
            val success = file.renameTo(target)
            if (success) {
                scannedFileDao.updatePathAndName(oldPath, target.absolutePath, newName)
                duplicateDao.updateMemberPath(oldPath, target.absolutePath)
                true
            } else false
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            android.util.Log.e("FileRepository", "renameFile failed", e)
            false
        }
    }

    data class MoveResult(
        val movedPairs: List<Pair<String, String>>,
        val failed: List<String>
    )

    suspend fun moveFiles(paths: List<String>, targetDir: java.io.File): MoveResult = withContext(ioDispatcher) {
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return@withContext MoveResult(emptyList(), listOf("Could not create ${targetDir.name}"))
        }
        val moved = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<String>()

        for (srcPath in paths) {
            val src = java.io.File(srcPath)
            if (!src.exists() || !src.isFile) {
                failed.add("${src.name}: File unavailable")
                continue
            }
            if (src.parentFile?.absolutePath == targetDir.absolutePath) {
                continue
            }
            var dest = java.io.File(targetDir, src.name)
            if (dest.exists()) {
                val base = src.nameWithoutExtension
                val ext = src.extension
                var suffix = 1
                while (dest.exists()) {
                    val candidateName = if (ext.isNotEmpty()) "${base}_$suffix.$ext" else "${base}_$suffix"
                    dest = java.io.File(targetDir, candidateName)
                    suffix++
                }
            }
            val ok = runCatching {
                if (src.renameTo(dest)) {
                    true
                } else {
                    src.inputStream().use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (dest.length() == src.length() && src.delete()) {
                        true
                    } else {
                        dest.delete()
                        false
                    }
                }
            }.getOrDefault(false)

            if (ok) {
                scannedFileDao.updatePathAndName(src.absolutePath, dest.absolutePath, dest.name)
                duplicateDao.updateMemberPath(src.absolutePath, dest.absolutePath)
                moved.add(src.absolutePath to dest.absolutePath)
            } else {
                failed.add("${src.name}: Permission denied or I/O failure")
            }
        }
        MoveResult(moved, failed)
    }

    suspend fun undoMove(movedPairs: List<Pair<String, String>>): Int = withContext(ioDispatcher) {
        var restored = 0
        for ((originalPath, currentPath) in movedPairs) {
            val curr = java.io.File(currentPath)
            val orig = java.io.File(originalPath)
            if (!curr.exists()) continue
            orig.parentFile?.mkdirs()
            val ok = runCatching {
                if (!orig.exists() && curr.renameTo(orig)) {
                    true
                } else if (!orig.exists()) {
                    curr.inputStream().use { input ->
                        orig.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (orig.length() == curr.length() && curr.delete()) {
                        true
                    } else {
                        orig.delete()
                        false
                    }
                } else false
            }.getOrDefault(false)
            if (ok) {
                scannedFileDao.updatePathAndName(currentPath, originalPath, orig.name)
                duplicateDao.updateMemberPath(currentPath, originalPath)
                restored++
            }
        }
        restored
    }

    fun openGroupCount(): Flow<Int> = duplicateDao.openGroupCount()

    fun reclaimableBytes(): Flow<Long> = duplicateDao.reclaimable()

    suspend fun exportCsv(): String = withContext(ioDispatcher) {
        val groups = groupsUi().first()
        val sb = StringBuilder()
        sb.append("Group ID,Match Type,Confidence,File Name,Path,Size Bytes,Modified,Recommended Keep,Keep Reason\n")
        for (g in groups) {
            for (m in g.files) {
                sb.append(
                    "${g.id},${g.matchType},${g.score},${csvCell(m.file.name)},${csvCell(m.file.path)}," +
                        "${m.file.sizeBytes},${m.file.modifiedMs},${m.recommendedKeep},${csvCell(m.reason ?: "")}\n"
                )
            }
        }
        sb.toString()
    }

    companion object {
        internal fun isValidSingleFileName(name: String): Boolean =
            name.isNotBlank() &&
                name != "." &&
                name != ".." &&
                !name.contains('/') &&
                !name.contains('\\') &&
                !name.contains('\u0000')

        internal fun csvCell(raw: String): String {
            val guarded = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$raw"
            } else {
                raw
            }
            return "\"${guarded.replace("\"", "\"\"")}\""
        }
    }
}

fun ScannedFileEntity.toMediaFile(): MediaFile {
    val cat = try {
        MediaCategory.valueOf(category)
    } catch (e: Exception) {
        MediaCategory.OTHER
    }
    return MediaFile(
        path = path,
        name = name,
        sizeBytes = sizeBytes,
        modifiedMs = modifiedMs,
        category = cat,
        mime = mime,
        extension = extension,
        durationMs = durationMs,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        title = title,
        artist = artist,
        album = album,
        width = width,
        height = height,
        fullHash = fullHash,
        pHash = pHash,
        uri = uri,
        videoFrameHash = videoFrameHash,
        burstGroupKey = burstGroupKey
    )
}
