package com.example.domain.usecase

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.StorageAccess
import com.example.data.db.*
import com.example.data.quality.BurstShotDetector
import com.example.data.quality.CorruptMediaDetector
import com.example.data.repository.HomeStats
import com.example.data.repository.toMediaFile
import com.example.data.scan.*
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class ScanUseCase(
    private val context: Context,
    private val fileScanner: FileScanner,
    private val mediaStoreScanner: MediaStoreScanner,
    private val metadataReader: MetadataReader,
    private val hasher: Hasher,
    private val recommendKeeperUseCase: RecommendKeeperUseCase,
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val exclusionDao: ExclusionDao,
    private val scanSessionDao: ScanSessionDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val defaultDispatcher: CoroutineDispatcher,
    private val diagnosticsLogger: DiagnosticsLogger? = null,
    private val scanSnapshotDao: ScanSnapshotDao? = null,
    private val folderSyncStampDao: FolderSyncStampDao? = null,
    private val scanCheckpointDao: ScanCheckpointDao? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val thermalThrottleController: ThermalThrottleController = ThermalThrottleController(context),
    private val burstShotDetector: BurstShotDetector = BurstShotDetector()
) {

    suspend operator fun invoke(
        settings: AppSettings,
        mode: StorageAccess.Mode,
        rootOverride: String? = null,
        forceFullRescan: Boolean = false,
        profile: ScanProfile = ScanProfile.FULL,
        onProgress: (ScanProgress) -> Unit
    ): ScanSummary = withContext(defaultDispatcher) {
        val effectiveForceFull = forceFullRescan || profile == ScanProfile.DEEP_AUDIT
        val runNearSimilarity = profile != ScanProfile.QUICK && profile != ScanProfile.DUPLICATES_FAST
        val effectiveSettings = when (profile) {
            ScanProfile.FULL, ScanProfile.DEEP_AUDIT -> settings
            ScanProfile.QUICK, ScanProfile.DUPLICATES_FAST -> settings.copy(
                detectSimilarImages = false,
                detectAudioTags = false,
                detectNameVariations = false,
                videoSimilarityEnabled = false
            )
            ScanProfile.MEDIA_ONLY -> settings.copy(
                scanImages = true,
                scanVideos = true,
                scanAudio = true,
                scanDocuments = false,
                scanArchivesApks = false
            )
        }
        val startTime = System.currentTimeMillis()
        var lastEmitTime = 0L

        fun emitThrottled(progress: ScanProgress) {
            val now = System.currentTimeMillis()
            if (now - lastEmitTime >= 250 || progress.phase == ScanPhase.DONE) {
                lastEmitTime = now
                val throttle = thermalThrottleController.currentStatus(effectiveSettings.lowPowerMode)
                onProgress(
                    if (progress.phase == ScanPhase.DONE) progress
                    else progress.copy(throttleLabel = progress.throttleLabel ?: throttle.label)
                )
            }
        }

        val scanId = withContext(ioDispatcher) {
            scanSessionDao.insert(
                ScanSessionEntity(
                    startedAt = startTime,
                    finishedAt = null,
                    filesScanned = 0,
                    groupsFound = 0,
                    reclaimableBytes = 0,
                    unreadableFiles = 0
                )
            )
        }

        val previousCheckpoint = withContext(ioDispatcher) {
            scanCheckpointDao?.getActive()
        }
        val resumedFromCheckpoint = !effectiveForceFull &&
            rootOverride == null &&
            previousCheckpoint != null &&
            !previousCheckpoint.isCompleted

        suspend fun saveCheckpoint(phase: ScanPhase, total: Int, processed: Int, lastPath: String) {
            if (scanCheckpointDao == null || rootOverride != null) return
            runCatching {
                scanCheckpointDao.upsert(
                    ScanCheckpointEntity(
                        id = 1,
                        scanId = scanId,
                        accessMode = mode.name,
                        phase = phase.name,
                        totalCandidates = total,
                        processedCount = processed,
                        lastProcessedPath = lastPath,
                        updatedAtMs = System.currentTimeMillis(),
                        isCompleted = false
                    )
                )
            }
        }

        // Pre-load Room cache early so delta-sync can skip unchanged folders & unchanged MediaStore entries
        val cache = withContext(ioDispatcher) {
            scannedFileDao.all().associateBy { it.path }
        }
        val cachedStamps = if (effectiveSettings.deltaSyncEnabled && !effectiveForceFull && rootOverride == null && mode == StorageAccess.Mode.FULL) {
            withContext(ioDispatcher) {
                folderSyncStampDao?.all()?.associateBy { it.folderPath }.orEmpty()
            }
        } else {
            emptyMap()
        }
        val cachedFilesByFolder = if (cachedStamps.isNotEmpty()) {
            cache.values.groupBy { File(it.path).parent.orEmpty() }
        } else {
            emptyMap()
        }

        // 1. ENUMERATE
        emitThrottled(ScanProgress(phase = ScanPhase.ENUMERATING, currentPath = "Enumerating storage..."))
        saveCheckpoint(ScanPhase.ENUMERATING, 0, 0, "Enumerating storage...")
        var skippedUnchangedFolders = 0
        var newFolderStamps: List<FolderSyncStampEntity> = emptyList()
        var newMediaStoreWatermark = effectiveSettings.mediaStoreDeltaWatermarkSec

        fun stubToCandidate(stub: FileStub): MediaFile? {
            val ext = stub.path.substringAfterLast('.', "")
            val cat = FileTypes.categoryOf(ext)
            val enabled = when (cat) {
                MediaCategory.AUDIO -> effectiveSettings.scanAudio
                MediaCategory.IMAGE -> effectiveSettings.scanImages
                MediaCategory.VIDEO -> effectiveSettings.scanVideos
                MediaCategory.DOCUMENT -> effectiveSettings.scanDocuments
                MediaCategory.ARCHIVE, MediaCategory.APK -> effectiveSettings.scanArchivesApks
                MediaCategory.OTHER -> effectiveSettings.scanArchivesApks
            }
            if (!enabled) return null
            if (stub.size < effectiveSettings.minFileSizeKb * 1024L) return null
            return MediaFile(
                path = stub.path,
                name = File(stub.path).name,
                sizeBytes = stub.size,
                modifiedMs = stub.modified,
                category = cat,
                mime = null,
                extension = ext
            )
        }

        val candidateFiles: List<MediaFile> = if (mode == StorageAccess.Mode.FULL) {
            val deltaResult = if (effectiveSettings.deltaSyncEnabled && !effectiveForceFull && rootOverride == null && cachedStamps.isNotEmpty()) {
                fileScanner.enumerateDelta(
                    settings = effectiveSettings,
                    cachedStamps = cachedStamps,
                    cachedFilesByFolder = cachedFilesByFolder,
                    scanId = scanId,
                    rootOverride = null
                ) { count, dir ->
                    emitThrottled(
                        ScanProgress(
                            phase = ScanPhase.ENUMERATING,
                            processed = count,
                            currentPath = dir
                        )
                    )
                }
            } else {
                fileScanner.enumerateDelta(
                    settings = effectiveSettings,
                    cachedStamps = emptyMap(),
                    cachedFilesByFolder = emptyMap(),
                    scanId = scanId,
                    rootOverride = rootOverride
                ) { count, dir ->
                    emitThrottled(
                        ScanProgress(
                            phase = ScanPhase.ENUMERATING,
                            processed = count,
                            currentPath = dir
                        )
                    )
                }
            }
            skippedUnchangedFolders = deltaResult.skippedUnchangedFolders
            newFolderStamps = deltaResult.stamps

            deltaResult.stubs.mapNotNull { stub ->
                coroutineContext.ensureActive()
                stubToCandidate(stub)
            }
        } else {
            val watermark = if (effectiveSettings.deltaSyncEnabled && !effectiveForceFull && cache.isNotEmpty()) {
                effectiveSettings.mediaStoreDeltaWatermarkSec
            } else {
                0L
            }
            val msDelta = mediaStoreScanner.queryDelta(effectiveSettings, watermark) { count, dir ->
                emitThrottled(
                    ScanProgress(
                        phase = ScanPhase.ENUMERATING,
                        processed = count,
                        currentPath = dir
                    )
                )
            }
            newMediaStoreWatermark = msDelta.maxModifiedSec
            if (watermark > 0L) {
                val merged = LinkedHashMap<String, MediaFile>(cache.size + msDelta.files.size)
                for (c in cache.values) {
                    val f = File(c.path)
                    val directMatch = f.exists() && f.length() == c.sizeBytes
                    val uriAccessible = !directMatch && !c.uri.isNullOrBlank() && runCatching {
                        context.contentResolver.openAssetFileDescriptor(Uri.parse(c.uri), "r")?.use { true } ?: false
                    }.getOrDefault(false)
                    if (directMatch || uriAccessible) {
                        merged[c.path] = c.toMediaFile()
                    }
                }
                for (fresh in msDelta.files) {
                    merged[fresh.path] = fresh
                }
                merged.values.toList()
            } else {
                msDelta.files
            }
        }

        coroutineContext.ensureActive()
        val totalFiles = candidateFiles.size

        // 3. READ_INFO (Adaptive concurrency honoring thermal status, battery saver & low-power setting)
        emitThrottled(ScanProgress(phase = ScanPhase.READING_INFO, total = totalFiles))
        saveCheckpoint(ScanPhase.READING_INFO, totalFiles, 0, "")
        val initialThrottle = thermalThrottleController.currentStatus(effectiveSettings.lowPowerMode)
        var unreadableCount = 0
        var corruptCount = 0
        val metadataDispatcher = ioDispatcher.limitedParallelism(initialThrottle.maxConcurrency.coerceIn(1, 3))
        val entitiesByPath = HashMap<String, ScannedFileEntity>(candidateFiles.size)
        val entitiesToSave = ArrayList<ScannedFileEntity>(candidateFiles.size)
        val hydratedFiles = ArrayList<MediaFile>(candidateFiles.size)

        val dirtyPaths = HashSet<String>(maxOf(16, candidateFiles.size / 4))
        val unchangedPaths = ArrayList<String>(candidateFiles.size)

        var processedCount = 0
        val infoBatch = ArrayList<ScannedFileEntity>(200)
        val unreadablePaths = mutableListOf<String>()

        for (file in candidateFiles) {
            coroutineContext.ensureActive()
            processedCount++

            val cached = cache[file.path]
            val entity: ScannedFileEntity
            if (cached != null && cached.sizeBytes == file.sizeBytes && cached.modifiedMs == file.modifiedMs) {
                entity = cached.copy(lastSeenScanId = scanId)
                unchangedPaths.add(entity.path)
            } else {
                var audioMeta: AudioMeta? = null
                var videoMeta: VideoMeta? = null
                var imgSize: Pair<Int, Int>? = null

                withContext(metadataDispatcher) {
                    when (file.category) {
                        MediaCategory.AUDIO -> {
                            audioMeta = metadataReader.audio(file.path, file.sizeBytes, file.modifiedMs, file.uri)
                            if (audioMeta == null) {
                                unreadableCount++
                                unreadablePaths.add(file.path)
                            }
                        }
                        MediaCategory.VIDEO -> {
                            videoMeta = metadataReader.video(file.path, file.sizeBytes, file.modifiedMs, file.uri)
                            if (videoMeta == null) {
                                unreadableCount++
                                unreadablePaths.add(file.path)
                            }
                        }
                        MediaCategory.IMAGE -> {
                            imgSize = metadataReader.imageSize(file.path, file.uri)
                            if (imgSize == null) {
                                unreadableCount++
                                unreadablePaths.add(file.path)
                            }
                        }
                        else -> {}
                    }
                }

                entity = ScannedFileEntity(
                    path = file.path,
                    name = file.name,
                    sizeBytes = file.sizeBytes,
                    modifiedMs = file.modifiedMs,
                    category = file.category.name,
                    mime = file.mime,
                    extension = file.extension,
                    durationMs = audioMeta?.durationMs ?: videoMeta?.durationMs ?: file.durationMs,
                    bitrateKbps = audioMeta?.bitrateKbps ?: videoMeta?.bitrateKbps ?: file.bitrateKbps,
                    sampleRateHz = audioMeta?.sampleRateHz ?: file.sampleRateHz,
                    title = audioMeta?.title ?: file.title,
                    artist = audioMeta?.artist ?: file.artist,
                    album = audioMeta?.album ?: file.album,
                    width = imgSize?.first ?: videoMeta?.width ?: file.width,
                    height = imgSize?.second ?: videoMeta?.height ?: file.height,
                    quickHash = null,
                    fullHash = null,
                    pHash = null,
                    docSimHash = null,
                    uri = file.uri,
                    lastSeenScanId = scanId
                )
                dirtyPaths.add(entity.path)
                infoBatch.add(entity)
            }

            entitiesByPath[entity.path] = entity
            entitiesToSave.add(entity)
            hydratedFiles.add(entity.toMediaFile())

            if (infoBatch.size >= 200) {
                val batchCopy = ArrayList(infoBatch)
                infoBatch.clear()
                withContext(ioDispatcher) {
                    scannedFileDao.upsertAll(batchCopy)
                }
                saveCheckpoint(ScanPhase.READING_INFO, totalFiles, processedCount, file.path)
            } else if (processedCount % 200 == 0) {
                saveCheckpoint(ScanPhase.READING_INFO, totalFiles, processedCount, file.path)
            }

            emitThrottled(
                ScanProgress(
                    phase = ScanPhase.READING_INFO,
                    processed = processedCount,
                    total = totalFiles,
                    currentPath = file.path,
                    unreadable = unreadableCount
                )
            )
        }

        if (infoBatch.isNotEmpty()) {
            withContext(ioDispatcher) {
                scannedFileDao.upsertAll(infoBatch)
            }
            infoBatch.clear()
        }
        if (unchangedPaths.isNotEmpty()) {
            withContext(ioDispatcher) {
                unchangedPaths.chunked(450).forEach { chunk ->
                    scannedFileDao.markSeenBatch(scanId, chunk)
                }
            }
        }

        // 4. HASHING (Parallel 3-stage pipeline: size -> quick -> full, pHash, video keyframes & burst keys)
        emitThrottled(ScanProgress(phase = ScanPhase.HASHING, total = totalFiles))
        saveCheckpoint(ScanPhase.HASHING, totalFiles, processedCount, "")
        val hashThrottle = thermalThrottleController.currentStatus(effectiveSettings.lowPowerMode)
        val hashSemaphore = Semaphore(hashThrottle.maxConcurrency)
        val filesByPath = hydratedFiles.associateBy { it.path }.toMutableMap()

        fun openStream(f: MediaFile): InputStream {
            return if (f.uri != null) {
                context.contentResolver.openInputStream(Uri.parse(f.uri))
                    ?: throw IllegalStateException("Cannot open URI stream for ${f.name}")
            } else {
                FileInputStream(f.path)
            }
        }

        // Stage 1: Group by size
        val bySize = hydratedFiles.groupBy { it.sizeBytes }.filter { it.value.size >= 2 }
        val candidateForQuick = bySize.values.flatten()
        val totalToHash = candidateForQuick.size
        val hashedCounter = AtomicInteger(0)

        // Stage 2: Parallel quick hash (uses O(1)-seek FileChannel when file path is directly readable)
        val quickResults = ConcurrentHashMap<String, String>()
        coroutineScope {
            candidateForQuick.map { f ->
                async(ioDispatcher) {
                    val existing = entitiesByPath[f.path]?.quickHash
                    if (existing != null) {
                        quickResults[f.path] = existing
                    } else {
                        hashSemaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            val liveThrottle = thermalThrottleController.currentStatus(effectiveSettings.lowPowerMode)
                            if (liveThrottle.batchDelayMs > 0L) delay(liveThrottle.batchDelayMs)
                            runCatching {
                                if (f.uri == null && !f.path.startsWith("content://")) {
                                    hasher.quickFile(File(f.path))
                                } else {
                                    hasher.quick({ openStream(f) }, f.sizeBytes)
                                }
                            }.onSuccess { qHash ->
                                quickResults[f.path] = qHash
                            }.onFailure { err ->
                                diagnosticsLogger?.logWarning(
                                    DiagnosticsSubsystem.SCAN,
                                    "Quick hash skipped for ${f.name}",
                                    err.localizedMessage
                                )
                            }
                        }
                    }
                    val doneNow = hashedCounter.incrementAndGet()
                    emitThrottled(
                        ScanProgress(
                            phase = ScanPhase.HASHING,
                            processed = doneNow,
                            total = totalToHash,
                            currentPath = f.name
                        )
                    )
                }
            }.awaitAll()
        }

        for (i in entitiesToSave.indices) {
            val path = entitiesToSave[i].path
            val q = quickResults[path]
            if (q != null && entitiesToSave[i].quickHash == null) {
                val updated = entitiesToSave[i].copy(quickHash = q)
                entitiesToSave[i] = updated
                entitiesByPath[path] = updated
                dirtyPaths.add(path)
            }
        }

        // Stage 3: Parallel Full SHA-256 for identical (size, quick) using chunked mmap for >= 16MB files
        val byQuick = candidateForQuick.groupBy {
            it.sizeBytes to entitiesByPath[it.path]?.quickHash
        }.filter { it.key.second != null && it.value.size >= 2 }

        val candidateForFull = byQuick.values.flatten()
        val fullResults = ConcurrentHashMap<String, String>()
        coroutineScope {
            candidateForFull.map { f ->
                async(ioDispatcher) {
                    val existing = entitiesByPath[f.path]?.fullHash
                    if (existing != null) {
                        fullResults[f.path] = existing
                    } else {
                        hashSemaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            val liveThrottle = thermalThrottleController.currentStatus(effectiveSettings.lowPowerMode)
                            if (liveThrottle.batchDelayMs > 0L) delay(liveThrottle.batchDelayMs)
                            runCatching {
                                if (f.uri == null && !f.path.startsWith("content://")) {
                                    hasher.fullFile(File(f.path))
                                } else {
                                    hasher.full { openStream(f) }
                                }
                            }.onSuccess { fHash ->
                                fullResults[f.path] = fHash
                            }.onFailure { err ->
                                diagnosticsLogger?.logWarning(
                                    DiagnosticsSubsystem.SCAN,
                                    "SHA-256 hash failed for ${f.name}",
                                    err.localizedMessage
                                )
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        for (i in entitiesToSave.indices) {
            val path = entitiesToSave[i].path
            val full = fullResults[path]
            if (full != null && entitiesToSave[i].fullHash == null) {
                val updated = entitiesToSave[i].copy(fullHash = full)
                entitiesToSave[i] = updated
                entitiesByPath[path] = updated
                filesByPath[path]?.let { filesByPath[path] = it.copy(fullHash = full) }
                dirtyPaths.add(path)
            }
        }

        // Parallel Perceptual hash for full-size images (skip tiny <48KB / <180px thumbnails)
        if (runNearSimilarity && effectiveSettings.scanImages && effectiveSettings.detectSimilarImages && !effectiveSettings.lowPowerMode) {
            val images = hydratedFiles.filter { img ->
                img.category == MediaCategory.IMAGE &&
                    img.sizeBytes >= 48 * 1024L &&
                    ((img.width == null || img.width >= 180) && (img.height == null || img.height >= 180))
            }
            val pHashResults = ConcurrentHashMap<String, Long>()
            coroutineScope {
                images.map { img ->
                    async(defaultDispatcher) {
                        val existing = entitiesByPath[img.path]?.pHash
                        if (existing == null) {
                            hashSemaphore.withPermit {
                                currentCoroutineContext().ensureActive()
                                runCatching {
                                    PerceptualHash.dHash(img.path, context, img.uri)
                                }.onSuccess { pHash ->
                                    if (pHash != null) pHashResults[img.path] = pHash
                                }.onFailure { err ->
                                    diagnosticsLogger?.logWarning(
                                        DiagnosticsSubsystem.SCAN,
                                        "Perceptual hash failed for ${img.name}",
                                        err.localizedMessage
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            for (i in entitiesToSave.indices) {
                val path = entitiesToSave[i].path
                val ph = pHashResults[path]
                if (ph != null && entitiesToSave[i].pHash == null) {
                    val updated = entitiesToSave[i].copy(pHash = ph)
                    entitiesToSave[i] = updated
                    entitiesByPath[path] = updated
                    filesByPath[path]?.let { filesByPath[path] = it.copy(pHash = ph) }
                    dirtyPaths.add(path)
                }
            }
        }

        // Parallel Document & PDF SimHash for near-duplicate document detection
        val docHashes = ConcurrentHashMap<String, Long>()
        if (runNearSimilarity && effectiveSettings.scanDocuments && !effectiveSettings.lowPowerMode) {
            val docs = hydratedFiles.filter { doc ->
                doc.category == MediaCategory.DOCUMENT &&
                    doc.sizeBytes in 64L..(25L * 1024L * 1024L) &&
                    DocumentSimilarity.isSupportedExtension(doc.extension)
            }
            docs.forEach { d ->
                entitiesByPath[d.path]?.docSimHash?.let { docHashes[d.path] = it }
            }
            coroutineScope {
                docs.filter { !docHashes.containsKey(it.path) }.map { doc ->
                    async(ioDispatcher) {
                        hashSemaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            runCatching {
                                DocumentSimilarity.computeSimHash(doc.path, doc.extension, context, doc.uri)
                            }.onSuccess { sh ->
                                if (sh != null) docHashes[doc.path] = sh
                            }
                        }
                    }
                }.awaitAll()
            }
            for (i in entitiesToSave.indices) {
                val path = entitiesToSave[i].path
                val sh = docHashes[path]
                if (sh != null && entitiesToSave[i].docSimHash == null) {
                    entitiesToSave[i] = entitiesToSave[i].copy(docSimHash = sh)
                    entitiesByPath[path] = entitiesToSave[i]
                    dirtyPaths.add(path)
                }
            }
        }

        // 3-keyframe perceptual hash for duration-clustered videos (catches re-encoded/compressed clips)
        if (runNearSimilarity && effectiveSettings.scanVideos && effectiveSettings.videoSimilarityEnabled && !effectiveSettings.lowPowerMode) {
            val sortedVideos = hydratedFiles
                .filter { it.category == MediaCategory.VIDEO && (it.durationMs ?: 0L) >= 1_000L }
                .sortedBy { it.durationMs ?: 0L }
            if (sortedVideos.size >= 2) {
                val clusteredVideos = ArrayList<MediaFile>()
                for (idx in sortedVideos.indices) {
                    val dur = sortedVideos[idx].durationMs ?: continue
                    val prevClose = idx > 0 && abs(dur - (sortedVideos[idx - 1].durationMs ?: 0L)) <= 2_500L
                    val nextClose = idx + 1 < sortedVideos.size && abs(dur - (sortedVideos[idx + 1].durationMs ?: 0L)) <= 2_500L
                    if (prevClose || nextClose) {
                        clusteredVideos.add(sortedVideos[idx])
                    }
                }
                if (clusteredVideos.size >= 2) {
                    val vHashes = ConcurrentHashMap<String, String>()
                    coroutineScope {
                        clusteredVideos.map { video ->
                            async(ioDispatcher) {
                                val cachedVHash = entitiesByPath[video.path]?.videoFrameHash
                                if (!cachedVHash.isNullOrBlank()) {
                                    vHashes[video.path] = cachedVHash
                                } else {
                                    hashSemaphore.withPermit {
                                        currentCoroutineContext().ensureActive()
                                        runCatching {
                                            VideoSimilarityMatcher.computeSignature(video.path, video.durationMs, context, video.uri)
                                        }.onSuccess { sig ->
                                            if (!sig.isNullOrBlank()) vHashes[video.path] = sig
                                        }
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    for (i in entitiesToSave.indices) {
                        val path = entitiesToSave[i].path
                        val vh = vHashes[path]
                        if (vh != null && entitiesToSave[i].videoFrameHash == null) {
                            val updated = entitiesToSave[i].copy(videoFrameHash = vh)
                            entitiesToSave[i] = updated
                            entitiesByPath[path] = updated
                            filesByPath[path]?.let { filesByPath[path] = it.copy(videoFrameHash = vh) }
                            dirtyPaths.add(path)
                        }
                    }
                }
            }
        }

        // Camera burst grouping keys (<= 4s window)
        if (runNearSimilarity && effectiveSettings.scanImages) {
            val burstKeys = burstShotDetector.assignBurstKeys(
                hydratedFiles.filter { it.category == MediaCategory.IMAGE }
            )
            if (burstKeys.isNotEmpty()) {
                for (i in entitiesToSave.indices) {
                    val path = entitiesToSave[i].path
                    val key = burstKeys[path]
                    if (key != null && entitiesToSave[i].burstGroupKey != key) {
                        val updated = entitiesToSave[i].copy(burstGroupKey = key)
                        entitiesToSave[i] = updated
                        entitiesByPath[path] = updated
                        filesByPath[path]?.let { filesByPath[path] = it.copy(burstGroupKey = key) }
                        dirtyPaths.add(path)
                    }
                }
            }
        }

        // Dirty-only incremental upsert to Room (avoids rewriting unchanged cached rows)
        val dirtyEntities = entitiesToSave.filter { it.path in dirtyPaths }
        if (dirtyEntities.isNotEmpty()) {
            withContext(ioDispatcher) {
                dirtyEntities.chunked(300).forEach { chunk ->
                    scannedFileDao.upsertAll(chunk)
                }
            }
        }

        // 5. COMPARING
        emitThrottled(ScanProgress(phase = ScanPhase.COMPARING, total = totalFiles))
        saveCheckpoint(ScanPhase.COMPARING, totalFiles, processedCount, "")
        val exclusions = withContext(ioDispatcher) {
            exclusionDao.all().map { it.hashA to it.hashB }.toSet()
        }

        fun isExcluded(hashA: String?, hashB: String?): Boolean {
            if (hashA.isNullOrBlank() || hashB.isNullOrBlank()) return false
            val pair = if (hashA < hashB) hashA to hashB else hashB to hashA
            return pair in exclusions
        }

        val allMedia = filesByPath.values.toList()
        val indexByPath = allMedia.mapIndexed { idx, f -> f.path to idx }.toMap()
        val edges = ArrayList<Edge>()

        // A. Exact duplicates (score 1.0f)
        val byFullHash = allMedia.mapNotNull { file ->
            file.fullHash?.takeIf { it.isNotBlank() }?.let { hash -> hash to file }
        }
            .groupBy({ it.first }, { it.second })
            .filter { it.value.size >= 2 }

        for ((_, group) in byFullHash) {
            for (i in 0 until group.size - 1) {
                val a = indexByPath[group[i].path] ?: continue
                val b = indexByPath[group[i + 1].path] ?: continue
                if (!isExcluded(group[i].fullHash, group[i + 1].fullHash)) {
                    edges.add(Edge(a, b, MatchType.EXACT_CONTENT, 1.0f))
                }
            }
        }

        // B. Similar images (Multi-band LSH pigeonhole bucketing -> sub-quadratic exact verification)
        if (runNearSimilarity && effectiveSettings.scanImages && effectiveSettings.detectSimilarImages && !effectiveSettings.lowPowerMode) {
            val maxDist = ((100 - effectiveSettings.imageSimilarity) * 64 / 100).coerceIn(1, 15)
            val imagesWithHash = allMedia.filter {
                it.category == MediaCategory.IMAGE && it.pHash != null && it.pHash != 0L && it.pHash != -1L
            }

            fun evaluateImagePair(imgA: MediaFile, imgB: MediaFile) {
                val pA = imgA.pHash ?: return
                val pB = imgB.pHash ?: return
                val dist = PerceptualHash.distance(pA, pB)
                if (dist <= maxDist) {
                    val hA = imgA.height ?: 0
                    val hB = imgB.height ?: 0
                    val arA = if (hA > 0) (imgA.width ?: 1).toFloat() / hA else 1f
                    val arB = if (hB > 0) (imgB.width ?: 1).toFloat() / hB else 1f
                    if (abs(arA - arB) <= 0.03f * arA) {
                        val aIdx = indexByPath[imgA.path] ?: return
                        val bIdx = indexByPath[imgB.path] ?: return
                        val score = 1.0f - (dist / 64f)
                        edges.add(Edge(aIdx, bIdx, MatchType.SIMILAR_IMAGE, score))
                    }
                }
            }

            if (imagesWithHash.size <= 120) {
                for (i in 0 until imagesWithHash.size) {
                    for (j in i + 1 until imagesWithHash.size) {
                        evaluateImagePair(imagesWithHash[i], imagesWithHash[j])
                    }
                }
            } else {
                // Disjoint k-band pigeonhole partition: k > maxDist guarantees 0 false negatives
                val (bandCount, bandBits) = if (maxDist <= 7) 8 to 8 else 16 to 4
                val bandMask = (1L shl bandBits) - 1L
                val buckets = HashMap<Long, MutableList<Int>>(imagesWithHash.size * bandCount / 4)
                for (i in imagesWithHash.indices) {
                    val hash = imagesWithHash[i].pHash ?: continue
                    for (b in 0 until bandCount) {
                        val slice = (hash ushr (b * bandBits)) and bandMask
                        val key = (b.toLong() shl 16) or slice
                        buckets.getOrPut(key) { ArrayList(2) }.add(i)
                    }
                }
                val seenPairs = HashSet<Long>()
                for (bucket in buckets.values) {
                    if (bucket.size < 2) continue
                    for (x in 0 until bucket.size) {
                        val i = bucket[x]
                        for (y in x + 1 until bucket.size) {
                            val j = bucket[y]
                            val lo = minOf(i, j)
                            val hi = maxOf(i, j)
                            val pairKey = (lo.toLong() shl 32) or hi.toLong()
                            if (seenPairs.add(pairKey)) {
                                evaluateImagePair(imagesWithHash[lo], imagesWithHash[hi])
                            }
                        }
                    }
                }
            }
        }

        // C. Same audio tags (title + artist, duration within 2000 ms) + Acoustic Fingerprint clusters
        if (runNearSimilarity && effectiveSettings.scanAudio && effectiveSettings.detectAudioTags) {
            val audioFiles = allMedia.filter {
                it.category == MediaCategory.AUDIO && !it.title.isNullOrBlank() && !it.artist.isNullOrBlank()
            }
            val byTags = audioFiles.groupBy { Names.tag(it.title) + "|" + Names.tag(it.artist) }
            for ((key, group) in byTags) {
                if (group.size >= 2 && !key.startsWith("null|")) {
                    val sorted = group.sortedBy { it.durationMs ?: 0L }
                    for (i in 0 until sorted.size - 1) {
                        val a = sorted[i]
                        val b = sorted[i + 1]
                        val diff = abs((a.durationMs ?: 0L) - (b.durationMs ?: 0L))
                        if (diff <= 2000L) {
                            val aIdx = indexByPath[a.path] ?: continue
                            val bIdx = indexByPath[b.path] ?: continue
                            val albumBonus = if (!a.album.isNullOrBlank() && a.album.equals(b.album, ignoreCase = true)) 0.05f else 0f
                            val score = (0.90f + albumBonus).coerceAtMost(0.95f)
                            edges.add(Edge(aIdx, bIdx, MatchType.SAME_AUDIO_TAGS, score))
                        }
                    }
                }
            }
        }

        // C2. Acoustic fingerprinting for duration-clustered audio tracks (catches untagged or re-encoded copies)
        if (runNearSimilarity && effectiveSettings.scanAudio && !effectiveSettings.lowPowerMode) {
            val durationAudio = allMedia
                .filter { it.category == MediaCategory.AUDIO && (it.durationMs ?: 0L) >= 5_000L }
                .sortedBy { it.durationMs ?: 0L }
            if (durationAudio.size >= 2) {
                val clusteredCandidates = LinkedHashSet<MediaFile>()
                for (i in durationAudio.indices) {
                    val curDur = durationAudio[i].durationMs ?: continue
                    val prevMatch = i > 0 && abs(curDur - (durationAudio[i - 1].durationMs ?: 0L)) <= 2_000L
                    val nextMatch = i + 1 < durationAudio.size && abs(curDur - (durationAudio[i + 1].durationMs ?: 0L)) <= 2_000L
                    if (prevMatch || nextMatch) {
                        clusteredCandidates.add(durationAudio[i])
                    }
                }

                if (clusteredCandidates.size >= 2) {
                    val fingerprints = ConcurrentHashMap<String, Long>()
                    coroutineScope {
                        clusteredCandidates.map { track ->
                            async(ioDispatcher) {
                                hashSemaphore.withPermit {
                                    currentCoroutineContext().ensureActive()
                                    val fp = AudioFingerprint.compute(track.path, track.durationMs, context, track.uri)
                                    if (fp != null) fingerprints[track.path] = fp
                                }
                            }
                        }.awaitAll()
                    }

                    val sortedCluster = clusteredCandidates.sortedBy { it.durationMs ?: 0L }
                    for (i in sortedCluster.indices) {
                        val a = sortedCluster[i]
                        val fpA = fingerprints[a.path] ?: continue
                        val durA = a.durationMs ?: continue
                        for (j in i + 1 until sortedCluster.size) {
                            val b = sortedCluster[j]
                            val durB = b.durationMs ?: break
                            if (durB - durA > 2_000L) break
                            if (!a.fullHash.isNullOrBlank() && a.fullHash == b.fullHash) continue
                            val fpB = fingerprints[b.path] ?: continue
                            val sim = AudioFingerprint.similarity(fpA, fpB)
                            if (sim >= 0.84f) {
                                val aIdx = indexByPath[a.path] ?: continue
                                val bIdx = indexByPath[b.path] ?: continue
                                edges.add(Edge(aIdx, bIdx, MatchType.SAME_AUDIO_TAGS, sim.coerceIn(0.84f, 0.96f)))
                            }
                        }
                    }
                }
            }
        }

        // D. Name variations (song (1).mp3, song - copy.mp3)
        if (runNearSimilarity && effectiveSettings.detectNameVariations) {
            val byBaseName = allMedia.groupBy {
                val (base, _) = Names.base(it.name)
                base to it.category
            }.filter { it.value.size >= 2 }

            for ((_, group) in byBaseName) {
                val anyHadSuffix = group.any { Names.base(it.name).second }
                val allIdenticalNames = group.map { it.name.lowercase() }.distinct().size == 1
                val foldersDiffer = group.map { it.folder }.distinct().size > 1

                if (anyHadSuffix || (allIdenticalNames && foldersDiffer)) {
                    for (i in 0 until group.size - 1) {
                        val a = group[i]
                        val b = group[i + 1]
                        val pass = if (a.category == MediaCategory.AUDIO && a.durationMs != null && b.durationMs != null) {
                            abs(a.durationMs - b.durationMs) <= 2000L
                        } else {
                            val diff = abs(a.sizeBytes - b.sizeBytes)
                            diff <= (a.sizeBytes * 0.01)
                        }
                        if (pass) {
                            val aIdx = indexByPath[a.path] ?: continue
                            val bIdx = indexByPath[b.path] ?: continue
                            edges.add(Edge(aIdx, bIdx, MatchType.NAME_VARIATION, 0.70f))
                        }
                    }
                }
            }
        }

        // D2. Near-duplicate PDF & Text documents (16-band SimHash LSH + Jaccard verification)
        if (runNearSimilarity && effectiveSettings.scanDocuments && !effectiveSettings.lowPowerMode && docHashes.size >= 2) {
            val docCandidates = allMedia.filter { docHashes.containsKey(it.path) }
            if (docCandidates.size >= 2) {
                val buckets = HashMap<Long, MutableList<Int>>(docCandidates.size * 4)
                for (i in docCandidates.indices) {
                    val sh = docHashes[docCandidates[i].path] ?: continue
                    for (b in 0 until 16) {
                        val slice = (sh ushr (b * 4)) and 0xFL
                        val key = (b.toLong() shl 16) or slice
                        buckets.getOrPut(key) { ArrayList(2) }.add(i)
                    }
                }
                val seenDocPairs = HashSet<Long>()
                for (bucket in buckets.values) {
                    if (bucket.size < 2) continue
                    for (x in 0 until bucket.size) {
                        val i = bucket[x]
                        for (y in x + 1 until bucket.size) {
                            val j = bucket[y]
                            val lo = minOf(i, j)
                            val hi = maxOf(i, j)
                            val pairKey = (lo.toLong() shl 32) or hi.toLong()
                            if (!seenDocPairs.add(pairKey)) continue

                            val docA = docCandidates[lo]
                            val docB = docCandidates[hi]
                            if (!docA.fullHash.isNullOrBlank() && docA.fullHash == docB.fullHash) continue
                            val shA = docHashes[docA.path] ?: continue
                            val shB = docHashes[docB.path] ?: continue
                            if (DocumentSimilarity.hammingDistance(shA, shB) <= 14) {
                                val jaccard = DocumentSimilarity.jaccardSimilarity(
                                    docA.path,
                                    docA.extension,
                                    docB.path,
                                    docB.extension,
                                    context,
                                    docA.uri,
                                    docB.uri
                                )
                                if (jaccard >= 0.72f) {
                                    val aIdx = indexByPath[docA.path] ?: continue
                                    val bIdx = indexByPath[docB.path] ?: continue
                                    edges.add(Edge(aIdx, bIdx, MatchType.SIMILAR_DOCUMENT, jaccard.coerceIn(0.72f, 0.98f)))
                                }
                            }
                        }
                    }
                }
            }
        }

        // D3. Re-encoded / visually similar videos (3-keyframe perceptual hash matching)
        if (runNearSimilarity && effectiveSettings.scanVideos && effectiveSettings.videoSimilarityEnabled && !effectiveSettings.lowPowerMode) {
            val videos = allMedia.filter { it.category == MediaCategory.VIDEO && !it.videoFrameHash.isNullOrBlank() }
            val videoMatches = VideoSimilarityMatcher.findSimilarVideoMatches(videos)
            for (m in videoMatches) {
                val aIdx = indexByPath[videos[m.indexA].path] ?: continue
                val bIdx = indexByPath[videos[m.indexB].path] ?: continue
                edges.add(Edge(aIdx, bIdx, MatchType.SIMILAR_VIDEO, m.similarityScore))
            }
        }

        // Union-find grouping
        val uf = UnionFind(allMedia.size)
        for (edge in edges) {
            uf.union(edge.a, edge.b)
        }

        val components = HashMap<Int, MutableList<Int>>()
        for (i in allMedia.indices) {
            val root = uf.find(i)
            components.getOrPut(root) { ArrayList() }.add(i)
        }

        val validGroups = components.filter { it.value.size >= 2 }
        var totalReclaimable = 0L

        val groupPairs = validGroups.values.map { memberIndices ->
            val memberFiles = memberIndices.map { allMedia[it] }
            val memberPaths = memberFiles.map { it.path }.toSet()

            // Find all edges inside this component to determine the weakest edge
            val componentEdges = edges.filter { allMedia[it.a].path in memberPaths && allMedia[it.b].path in memberPaths }
            val weakestEdge = componentEdges.minByOrNull { it.score }

            val matchType = weakestEdge?.type ?: MatchType.EXACT_CONTENT
            val score = weakestEdge?.score ?: 1.0f

            val recommended = recommendKeeperUseCase.execute(memberFiles, effectiveSettings)
            val reclaimable = recommended.filter { !it.recommendedKeep }.sumOf { it.file.sizeBytes }
            totalReclaimable += reclaimable

            val groupEntity = DuplicateGroupEntity(
                category = memberFiles.first().category.name,
                matchType = matchType.name,
                score = score,
                reclaimableBytes = reclaimable,
                scanId = scanId,
                resolved = false
            )

            val memberEntities = recommended.map { m ->
                DuplicateMemberEntity(
                    groupId = 0, // Assigned in replaceAll transaction
                    path = m.file.path,
                    recommendedKeep = m.recommendedKeep,
                    reason = m.reason
                )
            }

            groupEntity to memberEntities
        }

        // Inspect lightweight corrupt/unplayable candidates among scanned files
        val corruptPaths = ArrayList<String>()
        for (media in allMedia) {
            val suspectSmall = media.sizeBytes < 128L * 1024L &&
                media.category in setOf(MediaCategory.IMAGE, MediaCategory.AUDIO, MediaCategory.VIDEO, MediaCategory.ARCHIVE)
            val suspectBrokenMeta = media.path in unreadablePaths
            if (suspectSmall || suspectBrokenMeta) {
                val finding = CorruptMediaDetector.inspectFile(media)
                if (finding != null) {
                    corruptCount++
                    corruptPaths.add("${media.path} [${finding.reason.label}]")
                }
            }
        }

        // 6. SAVING
        emitThrottled(ScanProgress(phase = ScanPhase.SAVING, groupsFound = groupPairs.size))
        saveCheckpoint(ScanPhase.SAVING, totalFiles, processedCount, "")
        withContext(ioDispatcher) {
            duplicateDao.replaceAll(groupPairs)
            if (rootOverride == null) {
                scannedFileDao.deleteNotSeen(scanId)
                if (newFolderStamps.isNotEmpty() && folderSyncStampDao != null) {
                    folderSyncStampDao.clearAll()
                    newFolderStamps.chunked(300).forEach { chunk ->
                        folderSyncStampDao.upsertAll(chunk)
                    }
                }
                settingsRepository?.update { s ->
                    s.copy(
                        lastScanAccessMode = mode.name,
                        mediaStoreDeltaWatermarkSec = if (mode == StorageAccess.Mode.MEDIA_ONLY && newMediaStoreWatermark > 0L) {
                            newMediaStoreWatermark
                        } else {
                            s.mediaStoreDeltaWatermarkSec
                        }
                    )
                }
            }
            if (unreadablePaths.isNotEmpty() || corruptPaths.isNotEmpty()) {
                runCatching {
                    val logFile = File(context.filesDir, "scan_issues.log")
                    val lines = (unreadablePaths.take(150) + corruptPaths.take(100))
                    logFile.writeText(lines.joinToString("\n"))
                }
            }
            val finishedNow = System.currentTimeMillis()
            val volume = com.example.core.StorageVolumeStats.readExternalOrFallback(context.filesDir)
            val deviceTotalBytes = volume.totalBytes
            val deviceFreeBytes = volume.freeBytes
            val computedHealthScore = if (deviceTotalBytes > 0L) {
                val catTotals = allMedia.groupBy { it.category }.mapValues { (cat, list) ->
                    CategoryTotal(
                        category = cat.name,
                        count = list.size,
                        bytes = list.sumOf { it.sizeBytes }
                    )
                }
                val pseudoStats = HomeStats(
                    totalBytes = deviceTotalBytes,
                    freeBytes = deviceFreeBytes,
                    categoryTotals = catTotals,
                    openGroups = groupPairs.size,
                    reclaimableBytes = totalReclaimable,
                    trashCount = 0,
                    trashBytes = 0L,
                    lastScanAt = finishedNow,
                    totalFreedBytes = 0L
                )
                ComputeHealthScoreUseCase().compute(pseudoStats, emptyList()).score
            } else {
                null
            }
            scanSessionDao.update(
                ScanSessionEntity(
                    id = scanId,
                    startedAt = startTime,
                    finishedAt = finishedNow,
                    filesScanned = totalFiles,
                    groupsFound = groupPairs.size,
                    reclaimableBytes = totalReclaimable,
                    unreadableFiles = unreadableCount,
                    healthScore = computedHealthScore,
                    freeBytesSnapshot = deviceFreeBytes.takeIf { deviceTotalBytes > 0L }
                )
            )
            if (scanSnapshotDao != null && rootOverride == null) {
                val folderMap = HashMap<String, Pair<Int, Long>>()
                val catMap = HashMap<String, Pair<Int, Long>>()
                for (f in allMedia) {
                    val fCur = folderMap[f.folder]
                    folderMap[f.folder] = ((fCur?.first ?: 0) + 1) to ((fCur?.second ?: 0L) + f.sizeBytes)
                    val cKey = f.category.name
                    val cCur = catMap[cKey]
                    catMap[cKey] = ((cCur?.first ?: 0) + 1) to ((cCur?.second ?: 0L) + f.sizeBytes)
                }
                val snaps = ComputeStorageDiffUseCase.buildSnapshotEntities(
                    scanId = scanId,
                    capturedAt = finishedNow,
                    filesByFolder = folderMap,
                    filesByCategory = catMap
                )
                if (snaps.isNotEmpty()) {
                    scanSnapshotDao.insertAll(snaps)
                    scanSnapshotDao.pruneOld(8)
                }
            }
            if (rootOverride == null) {
                scanCheckpointDao?.markCompleted(finishedNow)
            }
        }

        runCatching {
            com.example.widget.WidgetUpdater.updateAll(context)
        }

        emitThrottled(
            ScanProgress(
                phase = ScanPhase.DONE,
                processed = totalFiles,
                total = totalFiles,
                groupsFound = groupPairs.size,
                unreadable = unreadableCount
            )
        )

        ScanSummary(
            filesScanned = totalFiles,
            groupsFound = groupPairs.size,
            reclaimableBytes = totalReclaimable,
            unreadableFiles = unreadableCount,
            corruptFilesCount = corruptCount,
            skippedUnchangedFolders = skippedUnchangedFolders,
            resumedFromCheckpoint = resumedFromCheckpoint
        )
    }
}
