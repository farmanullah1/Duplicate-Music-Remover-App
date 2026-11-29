package com.example

import com.example.data.social.SocialApp
import com.example.data.social.SocialCategory
import com.example.data.social.SocialMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SocialMediaScannerTest {

    @Test
    fun testSocialCategoryDescriptions() {
        assertEquals("Voice Notes & Memos", SocialCategory.VOICE_NOTES.title)
        assertEquals("Forwarded Memes & Statuses", SocialCategory.FORWARDED_MEMES.title)
        assertEquals("Sent Media Duplicates", SocialCategory.SENT_DUPLICATES.title)
        assertEquals("Status & Story Cache", SocialCategory.STATUS_CACHE.title)
        assertEquals("Stickers & Animations", SocialCategory.STICKERS_GIFS.title)
    }

    @Test
    fun testSocialAppDisplayNames() {
        assertEquals("WhatsApp", SocialApp.WHATSAPP.displayName)
        assertEquals("Telegram", SocialApp.TELEGRAM.displayName)
        assertEquals("Recordings", SocialApp.DEVICE_RECORDINGS.displayName)
    }

    @Test
    fun testSocialMediaItemProperties() {
        val dummyFile = File("/storage/emulated/0/WhatsApp/Media/WhatsApp Voice Notes/audio.opus")
        val item = SocialMediaItem(
            file = dummyFile,
            app = SocialApp.WHATSAPP,
            category = SocialCategory.VOICE_NOTES,
            sizeBytes = 250_000L,
            modifiedMs = 1700000000000L
        )

        assertEquals("audio.opus", item.file.name)
        assertEquals(SocialApp.WHATSAPP, item.app)
        assertEquals(SocialCategory.VOICE_NOTES, item.category)
        assertEquals(250_000L, item.sizeBytes)
    }
}
