package com.example.data.compress

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

enum class VideoCompressionPreset(
    val label: String,
    val subtitle: String,
    val maxHeight: Int,
    val preferHevc: Boolean
) {
    HEVC_1080P("HEVC 1080p", "Sharp HD · High Efficiency", 1080, true),
    HEVC_720P("HEVC 720p", "Best Space Saver", 720, true),
    H264_BALANCED("H.264 720p", "Universal Playback", 720, false);

    val estimatedSavingsFraction: Float
        get() = when (this) {
            HEVC_1080P -> 0.42f
            HEVC_720P -> 0.58f
            H264_BALANCED -> 0.45f
        }
}

data class CompressibleItem(
    val file: MediaFile,
    val estimatedSavingsBytes: Long,
    val category: MediaCategory
)

data class CompressionPreviewResult(
    val originalFile: MediaFile,
    val previewFile: MediaFile,
    val quality: Int,
    val originalSizeBytes: Long,
    val previewSizeBytes: Long,
    val estimatedSavingsBytes: Long
)

data class CompressionResult(
    val originalPath: String,
    val originalSizeBytes: Long,
    val newSizeBytes: Long,
    val freedBytes: Long,
    val success: Boolean,
    val errorMessage: String? = null
)

class MediaCompressor(
    private val context: Context,
    private val recycleBinManager: RecycleBinManager,
    private val settingsRepository: com.example.data.settings.SettingsRepository? = null
) {
    companion object {
        const val VIDEO_MIN_BYTES = 15_000_000L

        /**
         * Moves or copies [tempOutput] into [targetFile] and verifies exact [expectedSize]
         * before removing or replacing [originalFile], avoiding data loss on write failure.
         */
        internal fun promoteCompressedOutput(
            tempOutput: File,
            originalFile: File,
            targetFile: File,
            expectedSize: Long,
            backupAlreadyTaken: Boolean
        ) {
            if (expectedSize <= 0L || !tempOutput.exists() || tempOutput.length() != expectedSize) {
                throw IOException("Compressed output is missing or incomplete")
            }
            if (targetFile != originalFile) {
                try {
                    tempOutput.copyTo(targetFile, overwrite = true)
                    if (targetFile.length() != expectedSize) {
                        throw IOException("Failed to verify compressed output")
                    }
                } catch (t: Throwable) {
                    runCatching { targetFile.delete() }
                    throw t
                }
                if (!backupAlreadyTaken && originalFile.exists()) {
                    runCatching { originalFile.delete() }
                }
                return
            }

            if (backupAlreadyTaken || !originalFile.exists()) {
                tempOutput.copyTo(targetFile, overwrite = true)
                if (targetFile.length() != expectedSize) {
                    throw IOException("Failed to verify compressed output")
                }
                return
            }

            val parent = targetFile.parentFile
            if (parent == null) {
                tempOutput.copyTo(targetFile, overwrite = true)
                if (targetFile.length() != expectedSize) {
                    throw IOException("Failed to verify compressed output")
                }
                return
            }

            val sameDir = runCatching { tempOutput.parentFile?.canonicalFile == parent.canonicalFile }
                .getOrDefault(false)
            val staged = if (sameDir) {
                tempOutput
            } else {
                File(parent, ".safai_comp_stage_${UUID.randomUUID()}.tmp")
            }
            val rollback = File(parent, ".safai_comp_rollback_${UUID.randomUUID()}.tmp")
            var movedOriginal = false
            try {
                if (!sameDir) {
                    tempOutput.copyTo(staged, overwrite = true)
                    if (staged.length() != expectedSize) {
                        throw IOException("Failed to stage compressed output")
                    }
                }
                if (!originalFile.renameTo(rollback)) {
                    throw IOException("Could not stage original file before replacement")
                }
                movedOriginal = true
                if (!staged.renameTo(targetFile) || targetFile.length() != expectedSize) {
                    runCatching { targetFile.delete() }
                    rollback.renameTo(targetFile)
                    movedOriginal = false
                    throw IOException("Could not replace original file with compressed output")
                }
            } catch (t: Throwable) {
                if (movedOriginal && rollback.exists() && !targetFile.exists()) {
                    runCatching { rollback.renameTo(targetFile) }
                }
                throw t
            } finally {
                if (!sameDir && staged.exists()) {
                    runCatching { staged.delete() }
                }
                if (rollback.exists() && targetFile.exists() && targetFile.length() == expectedSize) {
                    runCatching { rollback.delete() }
                }
            }
        }
    }

    /**
     * Identifies large media files (> 1MB images, > 3MB audio, > 15MB videos) eligible for compression.
     */
    suspend fun findCompressibleFiles(allFiles: List<MediaFile>): List<CompressibleItem> = withContext(Dispatchers.Default) {
        val list = mutableListOf<CompressibleItem>()
        for (f in allFiles) {
            when (f.category) {
                MediaCategory.IMAGE -> {
                    if (f.sizeBytes > 1_000_000L) {
                        val est = (f.sizeBytes * 0.55f).toLong()
                        list.add(CompressibleItem(f, est, MediaCategory.IMAGE))
                    }
                }
                MediaCategory.AUDIO -> {
                    if (f.sizeBytes > 3_000_000L || (f.bitrateKbps ?: 0) >= 256) {
                        val est = (f.sizeBytes * 0.35f).toLong()
                        list.add(CompressibleItem(f, est, MediaCategory.AUDIO))
                    }
                }
                MediaCategory.VIDEO -> {
                    if (f.sizeBytes > VIDEO_MIN_BYTES) {
                        val est = (f.sizeBytes * 0.45f).toLong()
                        list.add(CompressibleItem(f, est, MediaCategory.VIDEO))
                    }
                }
                else -> Unit
            }
        }
        list.sortedByDescending { it.estimatedSavingsBytes }
    }

    suspend fun previewCompressedImage(
        file: MediaFile,
        quality: Int = 75,
        maxDimension: Int = 2048
    ): CompressionPreviewResult? = withContext(Dispatchers.IO) {
        val originalFile = File(file.path)
        if (!originalFile.exists()) return@withContext null

        return@withContext runCatching {
            val originalSize = originalFile.length()
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(originalFile.absolutePath, opts)
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) return@runCatching null

            var inSampleSize = 1
            val maxSide = maxOf(w, h)
            if (maxSide > maxDimension) {
                inSampleSize = (maxSide.toFloat() / maxDimension.toFloat()).roundToInt().coerceAtLeast(1)
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(originalFile.absolutePath, decodeOpts) ?: return@runCatching null

            val outW: Int
            val outH: Int
            val previewOut = File(context.cacheDir, "comp_preview.webp")
            val compressedOk = try {
                outW = bitmap.width
                outH = bitmap.height
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(previewOut).use { out ->
                    bitmap.compress(format, quality.coerceIn(10, 100), out)
                }
            } finally {
                bitmap.recycle()
            }

            val previewBytes = previewOut.length()
            if (!compressedOk || previewBytes <= 0L) {
                runCatching { previewOut.delete() }
                return@runCatching null
            }
            val savings = (originalSize - previewBytes).coerceAtLeast(0L)
            val previewMedia = file.copy(
                path = previewOut.absolutePath,
                name = "Compressed (${quality}%)",
                sizeBytes = previewBytes,
                extension = "webp",
                width = outW,
                height = outH,
                uri = null
            )
            CompressionPreviewResult(
                originalFile = file,
                previewFile = previewMedia,
                quality = quality,
                originalSizeBytes = originalSize,
                previewSizeBytes = previewBytes,
                estimatedSavingsBytes = savings
            )
        }.onFailure { err ->
            if (err is CancellationException) throw err
            android.util.Log.w("MediaCompressor", "Preview failed for ${file.name}", err)
        }.getOrNull()
    }

    /**
     * Compresses an image file safely on disk.
     * Backs up original file to Safai Recycle Bin before replacing.
     */
    suspend fun compressImageFile(
        file: MediaFile,
        quality: Int = 75,
        maxDimension: Int = 2048,
        backupToRecycleBin: Boolean = true
    ): CompressionResult = withContext(Dispatchers.IO) {
        val protectedFolders = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
        if (com.example.core.ProtectedPathMatcher.isProtected(file.path, protectedFolders)) {
            return@withContext CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = "Protected folder cannot be overwritten"
            )
        }
        val originalFile = File(file.path)
        if (!originalFile.exists() || !originalFile.canWrite()) {
            return@withContext CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = "File not found or not writable"
            )
        }

        var tempFile: File? = null
        try {
            val originalSize = originalFile.length()

            // 1. Decode bounds
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(originalFile.absolutePath, opts)
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) {
                return@withContext CompressionResult(file.path, originalSize, originalSize, 0L, false, "Invalid image data")
            }

            // 2. Compute sample size
            var inSampleSize = 1
            val maxSide = maxOf(w, h)
            if (maxSide > maxDimension) {
                inSampleSize = (maxSide.toFloat() / maxDimension.toFloat()).roundToInt().coerceAtLeast(1)
            }

            // 3. Decode scaled bitmap
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(originalFile.absolutePath, decodeOpts)
                ?: return@withContext CompressionResult(file.path, originalSize, originalSize, 0L, false, "Decoding failed")

            // 4. Compress to temporary file
            val outTemp = File(originalFile.parentFile ?: context.cacheDir, "comp_${System.currentTimeMillis()}_${originalFile.name}")
            tempFile = outTemp
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            val compressedOk = try {
                FileOutputStream(outTemp).use { out ->
                    bitmap.compress(format, quality.coerceIn(10, 100), out)
                }
            } finally {
                bitmap.recycle()
            }

            val compressedSize = outTemp.length()
            if (!compressedOk || compressedSize <= 0L) {
                return@withContext CompressionResult(
                    originalPath = file.path,
                    originalSizeBytes = originalSize,
                    newSizeBytes = originalSize,
                    freedBytes = 0L,
                    success = false,
                    errorMessage = "Image compression produced an empty output"
                )
            }
            if (compressedSize >= originalSize) {
                // If compression didn't save space, keep original
                return@withContext CompressionResult(
                    originalPath = file.path,
                    originalSizeBytes = originalSize,
                    newSizeBytes = originalSize,
                    freedBytes = 0L,
                    success = false,
                    errorMessage = "Original is already smaller than compressed output"
                )
            }

            // 5. Safely back up original to Recycle Bin if requested
            if (backupToRecycleBin) {
                when (val backupOutcome = recycleBinManager.moveToTrash(file)) {
                    is com.example.data.trash.TrashOutcome.Fail -> {
                        return@withContext CompressionResult(
                            originalPath = file.path,
                            originalSizeBytes = originalSize,
                            newSizeBytes = originalSize,
                            freedBytes = 0L,
                            success = false,
                            errorMessage = "Recycle Bin backup failed: ${backupOutcome.reason}"
                        )
                    }
                    is com.example.data.trash.TrashOutcome.RequiresUserConsent -> {
                        recycleBinManager.discardStaged(backupOutcome)
                        return@withContext CompressionResult(
                            originalPath = file.path,
                            originalSizeBytes = originalSize,
                            newSizeBytes = originalSize,
                            freedBytes = 0L,
                            success = false,
                            errorMessage = "System delete confirmation required before replacing original"
                        )
                    }
                    is com.example.data.trash.TrashOutcome.Ok -> Unit
                }
            }

            // 6. Replace original with verified compressed file
            promoteCompressedOutput(
                tempOutput = outTemp,
                originalFile = originalFile,
                targetFile = originalFile,
                expectedSize = compressedSize,
                backupAlreadyTaken = backupToRecycleBin
            )

            val freed = (originalSize - compressedSize).coerceAtLeast(0L)
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = originalSize,
                newSizeBytes = compressedSize,
                freedBytes = freed,
                success = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = e.localizedMessage ?: "Compression failed"
            )
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    /**
     * Compresses a video using Media3 Transformer (HEVC/H.265 with H.264 fallback).
     * Backs up original video to Recycle Bin before replacing.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun compressVideoFile(
        file: MediaFile,
        preset: VideoCompressionPreset = VideoCompressionPreset.HEVC_720P,
        backupToRecycleBin: Boolean = true,
        onProgress: (Float) -> Unit = {},
        onRegisterCancel: ((() -> Unit) -> Unit)? = null
    ): CompressionResult = withContext(Dispatchers.IO) {
        val protectedFolders = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
        if (com.example.core.ProtectedPathMatcher.isProtected(file.path, protectedFolders)) {
            return@withContext CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = "Protected folder cannot be overwritten"
            )
        }
        val originalFile = File(file.path)
        if (!originalFile.exists() || !originalFile.canWrite()) {
            return@withContext CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = "Video file not found or not writable"
            )
        }

        val originalSize = originalFile.length()
        val tempOutput = File(context.cacheDir, "vid_comp_${System.currentTimeMillis()}.mp4")
        try {
            val primaryMime = if (preset.preferHevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264
            var exportError: Throwable? = runTransformerAttempt(
                sourceFile = originalFile,
                outputFile = tempOutput,
                videoMimeType = primaryMime,
                maxHeight = preset.maxHeight,
                onProgress = onProgress,
                onRegisterCancel = onRegisterCancel
            )

            // Fallback to H.264 if HEVC encoder failed on this device
            if (exportError != null && preset.preferHevc && coroutineContext.isActive) {
                runCatching { tempOutput.delete() }
                exportError = runTransformerAttempt(
                    sourceFile = originalFile,
                    outputFile = tempOutput,
                    videoMimeType = MimeTypes.VIDEO_H264,
                    maxHeight = preset.maxHeight,
                    onProgress = onProgress,
                    onRegisterCancel = onRegisterCancel
                )
            }

            if (exportError != null) {
                return@withContext CompressionResult(
                    originalPath = file.path,
                    originalSizeBytes = originalSize,
                    newSizeBytes = originalSize,
                    freedBytes = 0L,
                    success = false,
                    errorMessage = exportError.localizedMessage ?: "Video transcode failed"
                )
            }

            val compressedSize = tempOutput.length()
            if (compressedSize <= 0L || compressedSize >= originalSize) {
                return@withContext CompressionResult(
                    originalPath = file.path,
                    originalSizeBytes = originalSize,
                    newSizeBytes = originalSize,
                    freedBytes = 0L,
                    success = false,
                    errorMessage = "Original video is already smaller"
                )
            }

            val parentDir = originalFile.parentFile
            val targetFile = if (originalFile.extension.equals("mp4", ignoreCase = true) || parentDir == null) {
                originalFile
            } else {
                var candidate = File(parentDir, "${originalFile.nameWithoutExtension}_compressed.mp4")
                var idx = 1
                while (candidate.exists()) {
                    candidate = File(parentDir, "${originalFile.nameWithoutExtension}_compressed_$idx.mp4")
                    idx++
                }
                candidate
            }

            if (backupToRecycleBin) {
                when (val backupOutcome = recycleBinManager.moveToTrash(file)) {
                    is com.example.data.trash.TrashOutcome.Fail -> {
                        return@withContext CompressionResult(
                            originalPath = file.path,
                            originalSizeBytes = originalSize,
                            newSizeBytes = originalSize,
                            freedBytes = 0L,
                            success = false,
                            errorMessage = "Recycle Bin backup failed: ${backupOutcome.reason}"
                        )
                    }
                    is com.example.data.trash.TrashOutcome.RequiresUserConsent -> {
                        recycleBinManager.discardStaged(backupOutcome)
                        return@withContext CompressionResult(
                            originalPath = file.path,
                            originalSizeBytes = originalSize,
                            newSizeBytes = originalSize,
                            freedBytes = 0L,
                            success = false,
                            errorMessage = "System delete confirmation required before replacing original"
                        )
                    }
                    is com.example.data.trash.TrashOutcome.Ok -> Unit
                }
            }

            promoteCompressedOutput(
                tempOutput = tempOutput,
                originalFile = originalFile,
                targetFile = targetFile,
                expectedSize = compressedSize,
                backupAlreadyTaken = backupToRecycleBin
            )
            runCatching {
                MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf("video/mp4"), null)
            }
            onProgress(1f)

            val freed = (originalSize - compressedSize).coerceAtLeast(0L)
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = originalSize,
                newSizeBytes = compressedSize,
                freedBytes = freed,
                success = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = originalSize,
                newSizeBytes = originalSize,
                freedBytes = 0L,
                success = false,
                errorMessage = e.localizedMessage ?: "Video compression failed"
            )
        } finally {
            runCatching { tempOutput.delete() }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun runTransformerAttempt(
        sourceFile: File,
        outputFile: File,
        videoMimeType: String,
        maxHeight: Int,
        onProgress: (Float) -> Unit,
        onRegisterCancel: ((() -> Unit) -> Unit)?
    ): Throwable? {
        val mainHandler = Handler(Looper.getMainLooper())
        val done = CompletableDeferred<Throwable?>()
        var transformerRef: Transformer? = null

        withContext(Dispatchers.Main) {
            val mediaItem = MediaItem.fromUri(Uri.fromFile(sourceFile))
            val videoEffects = listOf(Presentation.createForHeight(maxHeight))
            val edited = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(videoMimeType)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!done.isCompleted) done.complete(null)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (!done.isCompleted) done.complete(exportException)
                    }
                })
                .build()
            transformerRef = transformer
            onRegisterCancel?.invoke { mainHandler.post { runCatching { transformer.cancel() } } }
            transformer.start(edited, outputFile.absolutePath)
        }

        val holder = ProgressHolder()
        return try {
            while (!done.isCompleted) {
                withContext(Dispatchers.Main) {
                    val t = transformerRef
                    if (t != null) {
                        runCatching {
                            val state = t.getProgress(holder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                            }
                        }
                    }
                }
                delay(250L)
            }
            done.await()
        } catch (ce: CancellationException) {
            mainHandler.post { runCatching { transformerRef?.cancel() } }
            throw ce
        }
    }
}
