package com.example.data.scan

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.data.settings.AppSettings
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class MediaStoreDeltaResult(
    val files: List<MediaFile>,
    val maxModifiedSec: Long
)

class MediaStoreScanner(
    private val ctx: Context
) {
    suspend fun query(
        settings: AppSettings,
        onTick: (count: Int, dir: String) -> Unit
    ): List<MediaFile> = queryDelta(settings, deltaSinceSec = 0L, onTick = onTick).files

    suspend fun queryDelta(
        settings: AppSettings,
        deltaSinceSec: Long = 0L,
        onTick: (count: Int, dir: String) -> Unit
    ): MediaStoreDeltaResult = withContext(Dispatchers.IO) {
        val list = mutableListOf<MediaFile>()
        val maxSec = longArrayOf(deltaSinceSec)

        if (settings.scanAudio) {
            queryCollection(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                MediaCategory.AUDIO,
                settings,
                deltaSinceSec,
                maxSec,
                list,
                onTick
            )
        }
        if (settings.scanImages) {
            queryCollection(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaCategory.IMAGE,
                settings,
                deltaSinceSec,
                maxSec,
                list,
                onTick
            )
        }
        if (settings.scanVideos) {
            queryCollection(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaCategory.VIDEO,
                settings,
                deltaSinceSec,
                maxSec,
                list,
                onTick
            )
        }

        MediaStoreDeltaResult(files = list, maxModifiedSec = maxSec[0])
    }

    private fun queryCollection(
        collection: Uri,
        category: MediaCategory,
        settings: AppSettings,
        deltaSinceSec: Long,
        maxSecHolder: LongArray,
        out: MutableList<MediaFile>,
        onTick: (count: Int, dir: String) -> Unit
    ) {
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATA
        )

        if (category == MediaCategory.AUDIO || category == MediaCategory.VIDEO) {
            projection.add(MediaStore.MediaColumns.DURATION)
        }
        if (category == MediaCategory.IMAGE || category == MediaCategory.VIDEO) {
            projection.add(MediaStore.MediaColumns.WIDTH)
            projection.add(MediaStore.MediaColumns.HEIGHT)
        }

        val minSize = settings.minFileSizeKb * 1024L
        val selection = if (deltaSinceSec > 0L) {
            "${MediaStore.MediaColumns.SIZE} >= ? AND ${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"
        } else {
            "${MediaStore.MediaColumns.SIZE} >= ?"
        }
        val selectionArgs = if (deltaSinceSec > 0L) {
            arrayOf(minSize.toString(), deltaSinceSec.toString())
        } else {
            arrayOf(minSize.toString())
        }

        try {
            ctx.contentResolver.query(
                collection,
                projection.toTypedArray(),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (idCol < 0 || sizeCol < 0) return

                val durCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?: File(path).name.ifBlank { "media_$id" }
                    val size = cursor.getLong(sizeCol)
                    val modSec = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    if (modSec > maxSecHolder[0]) maxSecHolder[0] = modSec
                    val mod = modSec * 1000L
                    val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else null
                    val ext = name.substringAfterLast('.', "")
                    val uri = ContentUris.withAppendedId(collection, id).toString()
                    val effectivePath = path.ifBlank { uri }

                    if (size <= 0L) continue

                    if (path.isNotBlank()) {
                        if (settings.excludedFolders.any { path == it || path.startsWith("$it/") }) continue
                        if (settings.skipHiddenFolders && path.contains("/.")) continue
                    }

                    val dur = if (durCol >= 0 && !cursor.isNull(durCol)) cursor.getLong(durCol) else null
                    val width = if (widthCol >= 0 && !cursor.isNull(widthCol)) cursor.getInt(widthCol) else null
                    val height = if (heightCol >= 0 && !cursor.isNull(heightCol)) cursor.getInt(heightCol) else null

                    out.add(
                        MediaFile(
                            path = effectivePath,
                            name = name,
                            sizeBytes = size,
                            modifiedMs = mod,
                            category = category,
                            mime = mime,
                            extension = ext,
                            durationMs = dur,
                            width = width,
                            height = height,
                            uri = uri
                        )
                    )

                    if (out.size % 200 == 0) {
                        onTick(out.size, effectivePath.substringBeforeLast('/', ""))
                    }
                }
            }
        } catch (se: SecurityException) {
            android.util.Log.w("MediaStoreScanner", "Permission denied querying $collection", se)
        } catch (e: Exception) {
            android.util.Log.w("MediaStoreScanner", "Query failed for $collection", e)
        }
    }
}
