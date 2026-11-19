package com.example.data.compress

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class CompressibleItem(
    val file: MediaFile,
    val estimatedSavingsBytes: Long,
    val category: MediaCategory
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
    private val recycleBinManager: RecycleBinManager
) {
    /**
     * Identifies large media files (> 1.5MB images, > 3MB audio) eligible for compression.
     */
    suspend fun findCompressibleFiles(allFiles: List<MediaFile>): List<CompressibleItem> = withContext(Dispatchers.Default) {
        val list = mutableListOf<CompressibleItem>()
        for (f in allFiles) {
            when (f.category) {
                MediaCategory.IMAGE -> {
                    // Images over 1MB typically compress by 50% - 75% with WebP/JPEG 75%
                    if (f.sizeBytes > 1_000_000L) {
                        val est = (f.sizeBytes * 0.55f).toLong()
                        list.add(CompressibleItem(f, est, MediaCategory.IMAGE))
                    }
                }
                MediaCategory.AUDIO -> {
                    // Audio files over 3MB or high bitrate (>192kbps) can save space
                    if (f.sizeBytes > 3_000_000L || (f.bitrateKbps ?: 0) >= 256) {
                        val est = (f.sizeBytes * 0.35f).toLong()
                        list.add(CompressibleItem(f, est, MediaCategory.AUDIO))
                    }
                }
                else -> Unit
            }
        }
        list.sortedByDescending { it.estimatedSavingsBytes }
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
            val tempFile = File(originalFile.parentFile, "comp_${System.currentTimeMillis()}_${originalFile.name}")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            FileOutputStream(tempFile).use { out ->
                bitmap.compress(format, quality, out)
            }
            bitmap.recycle()

            val compressedSize = tempFile.length()
            if (compressedSize >= originalSize) {
                // If compression didn't save space, keep original
                tempFile.delete()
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
                recycleBinManager.moveToTrash(file)
            }

            // 6. Replace original with compressed file
            tempFile.copyTo(originalFile, overwrite = true)
            tempFile.delete()

            val freed = (originalSize - compressedSize).coerceAtLeast(0L)
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = originalSize,
                newSizeBytes = compressedSize,
                freedBytes = freed,
                success = true
            )
        } catch (e: Exception) {
            CompressionResult(
                originalPath = file.path,
                originalSizeBytes = file.sizeBytes,
                newSizeBytes = file.sizeBytes,
                freedBytes = 0L,
                success = false,
                errorMessage = e.localizedMessage ?: "Compression failed"
            )
        }
    }
}
