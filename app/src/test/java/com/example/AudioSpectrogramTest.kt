package com.example

import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.RecommendKeeperUseCase
import com.example.ui.components.calculateSpectralProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSpectrogramTest {

    @Test
    fun testLosslessAudioReturnsFullBandwidth() {
        val flac = MediaFile(
            path = "/storage/Music/orchestra.flac",
            name = "orchestra.flac",
            sizeBytes = 25_000_000L,
            modifiedMs = 1000L,
            category = MediaCategory.AUDIO,
            mime = "audio/flac",
            extension = "flac",
            bitrateKbps = 900
        )

        val profile = calculateSpectralProfile(flac)
        assertTrue(profile.isLossless)
        assertEquals(22.05f, profile.cutoffKhz, 0.01f)
        assertTrue(profile.cutoffLabel.contains("Lossless"))
        // Energy in top 22kHz band should be maintained
        assertTrue(profile.bandEnergies.last() > 0.05f)
    }

    @Test
    fun testMp3CutoffReflectsBitrateCompression() {
        val mp3_320 = MediaFile(
            path = "/storage/Music/track_320.mp3",
            name = "track_320.mp3",
            sizeBytes = 8_000_000L,
            modifiedMs = 1000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 320
        )
        val profile320 = calculateSpectralProfile(mp3_320)
        assertFalse(profile320.isLossless)
        assertEquals(20.5f, profile320.cutoffKhz, 0.01f)

        val mp3_128 = MediaFile(
            path = "/storage/Music/track_128.mp3",
            name = "track_128.mp3",
            sizeBytes = 3_000_000L,
            modifiedMs = 1000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 128
        )
        val profile128 = calculateSpectralProfile(mp3_128)
        assertFalse(profile128.isLossless)
        assertEquals(16.0f, profile128.cutoffKhz, 0.01f)
        assertTrue(profile128.cutoffLabel.contains("16.0 kHz"))

        // Top frequency bands (e.g. 18kHz, 20kHz, 22kHz) should be attenuated heavily in 128 kbps
        val lastBand128 = profile128.bandEnergies.last()
        assertTrue(lastBand128 < 0.06f)
    }

    @Test
    fun testNonKeeperHasTransparentExplanation() {
        val keeper = MediaFile(
            path = "/storage/Music/song_320.mp3",
            name = "song_320.mp3",
            sizeBytes = 8_000_000L,
            modifiedMs = 1000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 320
        )
        val duplicate = MediaFile(
            path = "/storage/Music/song_128.mp3",
            name = "song_128.mp3",
            sizeBytes = 3_000_000L,
            modifiedMs = 2000L,
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3",
            bitrateKbps = 128
        )

        val result = RecommendKeeperUseCase().execute(listOf(keeper, duplicate), com.example.data.settings.AppSettings())
        val duplicateMember = result.first { !it.recommendedKeep }
        assertNotNull(duplicateMember.reason)
        assertTrue(duplicateMember.reason!!.contains("Lower bitrate") || duplicateMember.reason!!.contains("128 kbps"))
    }
}
