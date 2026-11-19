package com.example.data.social

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SocialApp(val displayName: String) {
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram")
}

enum class SocialCategory(val title: String, val description: String) {
    VOICE_NOTES("Voice Notes & Audio", "Recorded voice memos and sent audio snippets"),
    SENT_DUPLICATES("Sent Media Duplicates", "Duplicate photos and videos generated when sending in chats"),
    STATUS_CACHE("Status & Story Cache", "Cached status updates and temporary media"),
    STICKERS_GIFS("Stickers & Animations", "Cached stickers, animated emojis, and custom GIFs")
}

data class SocialMediaItem(
    val file: File,
    val app: SocialApp,
    val category: SocialCategory,
    val sizeBytes: Long,
    val modifiedMs: Long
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

    suspend fun scan(): SocialScanResult = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory()
        val foundItems = mutableListOf<SocialMediaItem>()

        // 1. WhatsApp paths (both modern Android/media and legacy storage)
        val whatsappBaseDirs = listOf(
            File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
            File(root, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media"),
            File(root, "WhatsApp/Media")
        )

        for (base in whatsappBaseDirs) {
            if (!base.exists() || !base.isDirectory) continue

            // Voice Notes
            val voiceDir = File(base, "WhatsApp Voice Notes")
            scanDirRecursively(voiceDir, SocialApp.WHATSAPP, SocialCategory.VOICE_NOTES, foundItems)

            val audioDir = File(base, "WhatsApp Audio")
            val audioSent = File(audioDir, "Sent")
            scanDirDirectFiles(audioSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems)

            // Sent Images & Videos
            val imagesDir = File(base, "WhatsApp Images")
            val imagesSent = File(imagesDir, "Sent")
            scanDirDirectFiles(imagesSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems)

            val videoDir = File(base, "WhatsApp Video")
            val videoSent = File(videoDir, "Sent")
            scanDirDirectFiles(videoSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems)

            val docsDir = File(base, "WhatsApp Documents")
            val docsSent = File(docsDir, "Sent")
            scanDirDirectFiles(docsSent, SocialApp.WHATSAPP, SocialCategory.SENT_DUPLICATES, foundItems)

            // Statuses Cache
            val statuses = File(base, ".Statuses")
            scanDirDirectFiles(statuses, SocialApp.WHATSAPP, SocialCategory.STATUS_CACHE, foundItems)

            // Stickers
            val stickers = File(base, "WhatsApp Stickers")
            scanDirDirectFiles(stickers, SocialApp.WHATSAPP, SocialCategory.STICKERS_GIFS, foundItems)
        }

        // 2. Telegram paths
        val telegramBaseDirs = listOf(
            File(root, "Telegram"),
            File(root, "Android/data/org.telegram.messenger/files/Telegram"),
            File(root, "Android/media/org.telegram.messenger/Telegram"),
            File(root, "Movies/Telegram"),
            File(root, "Pictures/Telegram")
        )

        for (base in telegramBaseDirs) {
            if (!base.exists() || !base.isDirectory) continue

            val audioDir = File(base, "Telegram Audio")
            scanDirDirectFiles(audioDir, SocialApp.TELEGRAM, SocialCategory.VOICE_NOTES, foundItems)

            val videoDir = File(base, "Telegram Video")
            scanDirDirectFiles(videoDir, SocialApp.TELEGRAM, SocialCategory.STATUS_CACHE, foundItems)

            val imagesDir = File(base, "Telegram Images")
            scanDirDirectFiles(imagesDir, SocialApp.TELEGRAM, SocialCategory.STATUS_CACHE, foundItems)

            val docsDir = File(base, "Telegram Documents")
            scanDirDirectFiles(docsDir, SocialApp.TELEGRAM, SocialCategory.SENT_DUPLICATES, foundItems)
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

    private fun scanDirRecursively(
        dir: File,
        app: SocialApp,
        cat: SocialCategory,
        out: MutableList<SocialMediaItem>
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isDirectory) {
                scanDirRecursively(f, app, cat, out)
            } else if (f.isFile && f.length() > 0) {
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

    private fun scanDirDirectFiles(
        dir: File,
        app: SocialApp,
        cat: SocialCategory,
        out: MutableList<SocialMediaItem>
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isFile && f.length() > 0) {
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
