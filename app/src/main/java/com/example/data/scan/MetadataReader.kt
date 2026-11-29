package com.example.data.scan

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaMetadataRetriever.*
import android.os.Build
import android.util.LruCache
import java.io.File

data class AudioMeta(
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?
)

data class VideoMeta(
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val bitrateKbps: Int?
)

class MetadataReader(private val ctx: Context) {
    private val audioCache = object : LruCache<String, AudioMeta>(512) {}
    private val videoCache = object : LruCache<String, VideoMeta>(256) {}

    fun audio(path: String, sizeBytes: Long = -1L, modifiedMs: Long = -1L): AudioMeta? {
        val key = cacheKey(path, sizeBytes, modifiedMs)
        audioCache.get(key)?.let { return it }

        val r = MediaMetadataRetriever()
        val parsed = try {
            r.setDataSource(path)
            AudioMeta(
                title = r.extractMetadata(METADATA_KEY_TITLE)?.trim()?.ifBlank { null },
                artist = r.extractMetadata(METADATA_KEY_ARTIST)?.trim()?.ifBlank { null },
                album = r.extractMetadata(METADATA_KEY_ALBUM)?.trim()?.ifBlank { null },
                durationMs = r.extractMetadata(METADATA_KEY_DURATION)?.toLongOrNull(),
                bitrateKbps = r.extractMetadata(METADATA_KEY_BITRATE)?.toIntOrNull()?.div(1000),
                sampleRateHz = if (Build.VERSION.SDK_INT >= 31) r.extractMetadata(METADATA_KEY_SAMPLERATE)?.toIntOrNull() else null
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
        if (parsed != null) {
            audioCache.put(key, parsed)
        }
        return parsed
    }

    fun video(path: String, sizeBytes: Long = -1L, modifiedMs: Long = -1L): VideoMeta? {
        val key = cacheKey(path, sizeBytes, modifiedMs)
        videoCache.get(key)?.let { return it }

        val r = MediaMetadataRetriever()
        val parsed = try {
            r.setDataSource(path)
            VideoMeta(
                durationMs = r.extractMetadata(METADATA_KEY_DURATION)?.toLongOrNull(),
                width = r.extractMetadata(METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull(),
                height = r.extractMetadata(METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull(),
                bitrateKbps = r.extractMetadata(METADATA_KEY_BITRATE)?.toIntOrNull()?.div(1000)
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
        if (parsed != null) {
            videoCache.put(key, parsed)
        }
        return parsed
    }

    fun imageSize(path: String): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    fun clearCaches() {
        audioCache.evictAll()
        videoCache.evictAll()
    }

    fun cachedEntriesCount(): Int = audioCache.size() + videoCache.size()

    private fun cacheKey(path: String, sizeBytes: Long, modifiedMs: Long): String {
        if (sizeBytes >= 0L && modifiedMs >= 0L) return "$path:$sizeBytes:$modifiedMs"
        val f = File(path)
        return if (f.exists()) "$path:${f.length()}:${f.lastModified()}" else path
    }
}
