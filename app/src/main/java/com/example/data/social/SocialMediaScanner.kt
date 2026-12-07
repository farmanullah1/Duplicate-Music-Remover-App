package com.example.data.social

import android.graphics.BitmapFactory
import com.example.core.StorageAccess
import com.example.data.scan.PerceptualHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SocialApp(val displayName: String) {
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    DEVICE_RECORDINGS("Recordings")
}

enum class SocialCategory(val title: String, val description: String) {
    VOICE_NOTES("Voice Notes & Memos", "Chat voice memos, audio notes, and device call/voice recordings"),
    FORWARDED_MEMES("Forwarded Memes & Statuses", "Clustered re-shared memes, compressed chat clips, and viral forwards"),
    SENT_DUPLICATES("Sent Media Duplicates", "Duplicate photos and videos generated when sending in chats"),
    STATUS_CACHE("Status & Story Cache", "Cached status updates and temporary media"),
    STICKERS_GIFS("Stickers & Animations", "Cached stickers, animated emojis, and custom GIFs")
}

data class SocialMediaItem(
    val file: File,
    val app: SocialApp,
    val category: SocialCategory,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val clusterLabel: String? = null
)

data class SocialCategorySummary(
    val category: SocialCategory,
    val totalBytes: Long,
    val itemCount: Int,
    val items: List<SocialMediaItem>
)

data class SocialScanResult(
    val categories: Map<SocialCategory, SocialCategorySummary>,
    val totalBytes: Long,
    val totalCount: Int
)

class SocialMediaScanner {

    private val audioMemoExtensions = setOf("opus", "m4a", "amr", "aac", "mp3", "wav", "3gp", "ogg")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp")
    private val videoExtensions = setOf("mp4", "mkv", "mov", "3gp", "webm")

    suspend fun scan(rootOverride: File? = null): SocialScanResult = withContext(Dispatchers.IO) {
        val root = rootOverride ?: StorageAccess.primaryExternalRoot()
            ?: return@withContext SocialScanResult(emptyMap(), 0L, 0)
        val foundItems = mutableListOf<SocialMediaItem>()
        val seenPaths = HashSet<String>()
        val memeCandidateFiles = mutableListOf<Pair<SocialApp, File>>()

        fun addItem(item: SocialMediaItem) {
            if (seenPaths.add(item.file.absolutePath)) {
                foundItems.add(item)
            }
        }

        // 1. WhatsApp paths (both modern Android/media and legacy storage)
        val whatsappBaseDirs = listOf(
            File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
            File(root, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media"),
            File(root, "WhatsApp/Media")
        )

        for (base in whatsappBaseDirs) {
            if (!base.exists() || !base.isDirectory) continue

            val voiceDir = File(base, "WhatsApp Voice Notes")
            scanDirRecursively(voiceDir, SocialApp.WHATSAPP, SocialCategory.VOICE_NOTES, foundItems, seenPaths)

            val audioDir = File(base, "WhatsApp Audio")
            val audioSent = File(audioDir, "Sent")
            scanDirDirectFiles(audioSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems, seenPaths)
            // Received WhatsApp Audio files
            audioDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0 && f.extension.lowercase() in audioMemoExtensions) {
                    addItem(SocialMediaItem(f, SocialApp.WHATSAPP, SocialCategory.VOICE_NOTES, f.length(), f.lastModified(), "Chat Audio"))
                }
            }

            val imagesDir = File(base, "WhatsApp Images")
            val imagesSent = File(imagesDir, "Sent")
            scanDirDirectFiles(imagesSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems, seenPaths)
            imagesDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0) memeCandidateFiles += SocialApp.WHATSAPP to f
            }

            val videoDir = File(base, "WhatsApp Video")
            val videoSent = File(videoDir, "Sent")
            scanDirDirectFiles(videoSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems, seenPaths)
            videoDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0) memeCandidateFiles += SocialApp.WHATSAPP to f
            }

            val docsDir = File(base, "WhatsApp Documents")
            val docsSent = File(docsDir, "Sent")
            scanDirDirectFiles(docsSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems, seenPaths)

            val statuses = File(base, ".Statuses")
            scanDirDirectFiles(statuses, SocialApp.WHATSAPP, SocialCategory.STATUS_CACHE, foundItems, seenPaths)

            val stickers = File(base, "WhatsApp Stickers")
            scanDirDirectFiles(stickers, SocialApp.WHATSAPP, SocialCategory.STICKERS_GIFS, foundItems, seenPaths)
        }

        // 2. Telegram paths
        val telegramBaseDirs = listOf(
            File(root, "Telegram"),
            File(root, "Android/data/org.telegram.messenger/files/Telegram"),
            File(root, "Android/media/org.telegram.messenger/Telegram"),
            File(root, "Movies/Telegram"),
            File(root, "Pictures/Telegram")
        )
        val telegramStatusFallbackDirs = mutableListOf<File>()

        for (base in telegramBaseDirs) {
            if (!base.exists() || !base.isDirectory) continue

            val audioDir = File(base, "Telegram Audio")
            scanDirDirectFiles(audioDir, SocialApp.TELEGRAM, SocialCategory.VOICE_NOTES, foundItems, seenPaths)

            val videoDir = File(base, "Telegram Video")
            videoDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0) memeCandidateFiles += SocialApp.TELEGRAM to f
            }
            telegramStatusFallbackDirs += videoDir

            val imagesDir = File(base, "Telegram Images")
            imagesDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0) memeCandidateFiles += SocialApp.TELEGRAM to f
            }
            telegramStatusFallbackDirs += imagesDir

            val docsDir = File(base, "Telegram Documents")
            scanDirDirectFiles(docsDir, SocialApp.TELEGRAM, SocialCategory.SENT_DUPLICATES, foundItems, seenPaths)
        }

        // 3. System Voice Notes & Call Recordings (Recordings/, CallRecordings/, VoiceRecorder/, Sounds/)
        val deviceRecordingDirs = listOf(
            File(root, "Recordings"),
            File(root, "Music/Recordings"),
            File(root, "CallRecordings"),
            File(root, "VoiceRecorder"),
            File(root, "Sounds"),
            File(root, "MIUI/sound_recorder")
        )
        for (dir in deviceRecordingDirs) {
            scanAudioMemosRecursively(dir, SocialApp.DEVICE_RECORDINGS, foundItems, seenPaths)
        }

        // 4. Forwarded Memes & Viral Status Video Clusters (keeps DCIM/Camera untouched)
        detectForwardedMemes(memeCandidateFiles, foundItems, seenPaths)

        // Any remaining unclustered Telegram images/videos fall into Status & Story Cache
        for (dir in telegramStatusFallbackDirs) {
            scanDirDirectFiles(dir, SocialApp.TELEGRAM, SocialCategory.STATUS_CACHE, foundItems, seenPaths)
        }

        val summaries = SocialCategory.entries.associateWith { cat ->
            val catItems = foundItems.filter { it.category == cat }.sortedByDescending { it.sizeBytes }
            SocialCategorySummary(
                category = cat,
                totalBytes = catItems.sumOf { it.sizeBytes },
                itemCount = catItems.size,
                items = catItems
            )
        }

        val totalBytes = foundItems.sumOf { it.sizeBytes }
        val totalCount = foundItems.size

        SocialScanResult(
            categories = summaries,
            totalBytes = totalBytes,
            totalCount = totalCount
        )
    }

    private fun detectForwardedMemes(
        candidates: List<Pair<SocialApp, File>>,
        out: MutableList<SocialMediaItem>,
        seenPaths: MutableSet<String>
    ) {
        if (candidates.isEmpty()) return
        val filtered = candidates.filter { (_, f) ->
            val p = f.absolutePath
            !p.contains("/DCIM/Camera", ignoreCase = true) && f.length() > 0L
        }
        if (filtered.isEmpty()) return

        // Group exact-size matches across images/videos
        val bySize = filtered.groupBy { it.second.length() }.filterValues { it.size >= 2 }
        var clusterIdx = 1
        for ((_, group) in bySize) {
            val label = "Forwarded Cluster #$clusterIdx (${group.size}x)"
            clusterIdx++
            for ((app, file) in group) {
                if (seenPaths.add(file.absolutePath)) {
                    out.add(
                        SocialMediaItem(
                            file = file,
                            app = app,
                            category = SocialCategory.FORWARDED_MEMES,
                            sizeBytes = file.length(),
                            modifiedMs = file.lastModified(),
                            clusterLabel = label
                        )
                    )
                }
            }
        }

        // Perceptual hash clustering for compressed WhatsApp/Telegram meme images
        val smallImages = filtered.filter { (_, f) ->
            val ext = f.extension.lowercase()
            ext in imageExtensions && f.length() in 8_000L..650_000L && f.absolutePath !in seenPaths
        }.take(200)

        val hashedImages = smallImages.mapNotNull { (app, file) ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
            val smallDims = bounds.outWidth <= 0 || (bounds.outWidth <= 1280 && bounds.outHeight <= 1280)
            if (!smallDims) return@mapNotNull null
            val hash = runCatching { PerceptualHash.dHash(file.absolutePath) }.getOrNull() ?: return@mapNotNull null
            Triple(app, file, hash)
        }

        val usedIndices = BooleanArray(hashedImages.size)
        for (i in hashedImages.indices) {
            if (usedIndices[i]) continue
            val group = mutableListOf(hashedImages[i])
            for (j in i + 1 until hashedImages.size) {
                if (usedIndices[j]) continue
                if (PerceptualHash.distance(hashedImages[i].third, hashedImages[j].third) <= 10) {
                    usedIndices[j] = true
                    group += hashedImages[j]
                }
            }
            if (group.size >= 2) {
                usedIndices[i] = true
                val label = "Meme Cluster #$clusterIdx (${group.size} similar)"
                clusterIdx++
                for ((app, file, _) in group) {
                    if (seenPaths.add(file.absolutePath)) {
                        out.add(
                            SocialMediaItem(
                                file = file,
                                app = app,
                                category = SocialCategory.FORWARDED_MEMES,
                                sizeBytes = file.length(),
                                modifiedMs = file.lastModified(),
                                clusterLabel = label
                            )
                        )
                    }
                }
            }
        }

        // Compressed forwarded status/meme videos or explicitly named meme files
        for ((app, file) in filtered) {
            if (file.absolutePath in seenPaths) continue
            val nameLower = file.name.lowercase()
            val ext = file.extension.lowercase()
            val isMemeNamed = nameLower.contains("meme") || nameLower.contains("forward") || nameLower.contains("status")
            val isCompactWaVideo = ext in videoExtensions && nameLower.startsWith("vid-") && file.length() in 120_000L..8_000_000L
            if (isMemeNamed || isCompactWaVideo) {
                if (seenPaths.add(file.absolutePath)) {
                    out.add(
                        SocialMediaItem(
                            file = file,
                            app = app,
                            category = SocialCategory.FORWARDED_MEMES,
                            sizeBytes = file.length(),
                            modifiedMs = file.lastModified(),
                            clusterLabel = if (isCompactWaVideo) "Status / Forwarded Clip" else "Meme Media"
                        )
                    )
                }
            }
        }
    }

    private fun scanAudioMemosRecursively(
        dir: File,
        app: SocialApp,
        out: MutableList<SocialMediaItem>,
        seenPaths: MutableSet<String>
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isDirectory) {
                scanAudioMemosRecursively(f, app, out, seenPaths)
            } else if (f.isFile && f.length() > 0 && f.extension.lowercase() in audioMemoExtensions) {
                if (seenPaths.add(f.absolutePath)) {
                    out.add(
                        SocialMediaItem(
                            file = f,
                            app = app,
                            category = SocialCategory.VOICE_NOTES,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified(),
                            clusterLabel = dir.name
                        )
                    )
                }
            }
        }
    }

    private fun scanDirRecursively(
        dir: File,
        app: SocialApp,
        cat: SocialCategory,
        out: MutableList<SocialMediaItem>,
        seenPaths: MutableSet<String>
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isDirectory) {
                scanDirRecursively(f, app, cat, out, seenPaths)
            } else if (f.isFile && f.length() > 0) {
                if (seenPaths.add(f.absolutePath)) {
                    out.add(
                        SocialMediaItem(
                            file = f,
                            app = app,
                            category = cat,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified()
                        )
                    )
                }
            }
        }
    }

    private fun scanDirDirectFiles(
        dir: File,
        app: SocialApp,
        cat: SocialCategory,
        out: MutableList<SocialMediaItem>,
        seenPaths: MutableSet<String>
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isFile && f.length() > 0) {
                if (seenPaths.add(f.absolutePath)) {
                    out.add(
                        SocialMediaItem(
                            file = f,
                            app = app,
                            category = cat,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified()
                        )
                    )
                }
            }
        }
    }
}
