package com.example.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File

object PerceptualHash {
    /** 64-bit difference hash. Returns null if the image cannot be decoded. */
    fun dHash(path: String, context: Context? = null, uri: String? = null): Long? {
        val file = File(path)
        val hasDirectFile = file.exists() && file.isFile
        val contentUri = if (!hasDirectFile && context != null) {
            parseContentUri(uri) ?: parseContentUri(path)
        } else null
        if (!hasDirectFile && contentUri == null) return null

        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            if (hasDirectFile) {
                BitmapFactory.decodeFile(path, b)
            } else if (context != null && contentUri != null) {
                context.contentResolver.openInputStream(contentUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, b)
                }
            }
        }
        if (b.outWidth <= 0 || b.outHeight <= 0) return null
        var sample = 1
        while (b.outWidth / (sample * 2) >= 64 && b.outHeight / (sample * 2) >= 64) sample *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
        val bmp = runCatching {
            if (hasDirectFile) {
                BitmapFactory.decodeFile(path, o)
            } else if (context != null && contentUri != null) {
                context.contentResolver.openInputStream(contentUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, o)
                }
            } else {
                null
            }
        }.getOrNull() ?: return null
        return try {
            dHashFromBitmap(bmp)
        } finally {
            bmp.recycle()
        }
    }

    private fun parseContentUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("content://", ignoreCase = true)) return null
        return runCatching { Uri.parse(trimmed) }.getOrNull()
    }

    /** Computes a 64-bit difference hash from an already-decoded [Bitmap] without mutating/recycling [bitmap]. */
    fun dHashFromBitmap(bitmap: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val l = gray(small.getPixel(x, y))
                val r = gray(small.getPixel(x + 1, y))
                if (l > r) hash = hash or (1L shl bit)
                bit++
            }
        }
        if (small !== bitmap) small.recycle()
        return hash
    }

    private fun gray(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).toInt()

    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
