package com.example

import com.example.data.quality.CorruptMediaDetector
import com.example.data.quality.CorruptReason
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Application
import java.io.ByteArrayOutputStream
import android.graphics.Bitmap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CorruptMediaDetectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectsZeroByteFilesAcrossAllCategories() {
        val emptyFile = tempFolder.newFile("empty_photo.jpg")
        val finding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = emptyFile.absolutePath,
                name = emptyFile.name,
                sizeBytes = 0L,
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.IMAGE,
                extension = "jpg",
                mime = "image/jpeg"
            )
        )
        assertNotNull(finding)
        assertEquals(CorruptReason.ZERO_BYTES, finding?.reason)
    }

    @Test
    fun detectsTruncatedInvalidImageVsValidPngBitmap() {
        val junkImg = tempFolder.newFile("broken.jpg").apply {
            writeBytes(ByteArray(128) { 0x42 })
        }
        val corruptFinding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = junkImg.absolutePath,
                name = junkImg.name,
                sizeBytes = junkImg.length(),
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.IMAGE,
                extension = "jpg",
                mime = "image/jpeg"
            )
        )
        assertEquals(CorruptReason.CORRUPT_IMAGE, corruptFinding?.reason)

        val validImg = tempFolder.newFile("valid.png")
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            validImg.writeBytes(out.toByteArray())
        }
        bmp.recycle()

        val validFinding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = validImg.absolutePath,
                name = validImg.name,
                sizeBytes = validImg.length(),
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.IMAGE,
                extension = "png",
                mime = "image/png"
            )
        )
        assertNull(validFinding)
    }

    @Test
    fun detectsTruncatedZipVsValidZipMagic() {
        val badZip = tempFolder.newFile("broken.zip").apply {
            writeBytes(ByteArray(40) { 0x00 })
        }
        val badFinding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = badZip.absolutePath,
                name = badZip.name,
                sizeBytes = badZip.length(),
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.ARCHIVE,
                extension = "zip",
                mime = "application/zip"
            )
        )
        assertEquals(CorruptReason.TRUNCATED_ARCHIVE, badFinding?.reason)

        val goodZip = tempFolder.newFile("backup.zip").apply {
            val bytes = ByteArray(64) { 0x00 }
            bytes[0] = 0x50 // 'P'
            bytes[1] = 0x4B // 'K'
            bytes[2] = 0x03
            bytes[3] = 0x04
            writeBytes(bytes)
        }
        val goodFinding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = goodZip.absolutePath,
                name = goodZip.name,
                sizeBytes = goodZip.length(),
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.ARCHIVE,
                extension = "zip",
                mime = "application/zip"
            )
        )
        assertNull(goodFinding)
    }

    @Test
    fun detectsUndersizedUnplayableAudioFile() {
        val tinyAudio = tempFolder.newFile("cut_song.mp3").apply {
            writeBytes(ByteArray(48) { 0x11 })
        }
        val finding = CorruptMediaDetector.inspectFile(
            MediaFile(
                path = tinyAudio.absolutePath,
                name = tinyAudio.name,
                sizeBytes = tinyAudio.length(),
                modifiedMs = System.currentTimeMillis(),
                category = MediaCategory.AUDIO,
                extension = "mp3",
                mime = "audio/mpeg",
                durationMs = 0L
            )
        )
        assertEquals(CorruptReason.CORRUPT_MEDIA, finding?.reason)
    }
}
