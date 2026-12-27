package com.example.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

object AudioSynthesizer {

    private const val SAMPLE_RATE = 44100
    private const val CHANNELS = 2 // Stereo

    private val NOTE_FREQS = mapOf(
        "C3" to 130.81, "D3" to 146.83, "E3" to 164.81, "F3" to 174.61, "G3" to 196.00, "A3" to 220.00, "B3" to 246.94,
        "C4" to 261.63, "D4" to 293.66, "E4" to 329.63, "F4" to 349.23, "G4" to 392.00, "A4" to 440.00, "B4" to 493.88,
        "C5" to 523.25, "D5" to 587.33, "E5" to 659.25, "F5" to 698.46, "G5" to 783.99, "A5" to 880.00
    )

    /**
     * Synthesizes a stereo PCM 16-bit 44.1kHz .wav file driven by prompt-derived [SynthParameters].
     */
    suspend fun generateMusicWav(
        context: Context,
        fileName: String,
        durationSeconds: Int = 20,
        bpm: Int = 100,
        genre: String = "Lo-Fi Chill",
        musicalKey: String = "C Major",
        synthParams: SynthParameters? = null
    ): File = withContext(Dispatchers.IO) {
        val params = synthParams ?: PromptSynthInterpreter.interpret("", genre, bpm)
        val safeBpm = bpm.coerceIn(60, 180)
        val safeDuration = durationSeconds.coerceIn(1, 120)

        val totalSamples = SAMPLE_RATE * safeDuration
        val pcmData = ShortArray(totalSamples * CHANNELS)

        val beatDuration = 60.0 / safeBpm
        val beatSamples = (SAMPLE_RATE * beatDuration).toInt().coerceAtLeast(100)
        val arpDiv = params.arpeggioSubdivision.coerceIn(1, 8)
        val arpStepSamples = (beatSamples / arpDiv).coerceAtLeast(1)

        val chordProgressions = when (params.scale) {
            SynthScale.MINOR_DARK -> listOf(
                listOf("A3", "C4", "E4"),
                listOf("F3", "A3", "C4"),
                listOf("D3", "F3", "A3"),
                listOf("E3", "G3", "B3")
            )
            SynthScale.DORIAN_JAZZ -> listOf(
                listOf("D3", "F3", "A3", "C4"),
                listOf("G3", "B3", "D4", "F4"),
                listOf("C3", "E3", "G3", "B3"),
                listOf("A3", "C4", "E4", "G4")
            )
            SynthScale.PENTATONIC_CALM -> listOf(
                listOf("C4", "E4", "G4", "A4"),
                listOf("A3", "C4", "E4", "G4"),
                listOf("F3", "A3", "C4", "E4"),
                listOf("G3", "B3", "D4", "G4")
            )
            SynthScale.MAJOR_BRIGHT -> when {
                genre.contains("sunrise", ignoreCase = true) -> listOf(
                    listOf("G3", "B3", "D4"),
                    listOf("C4", "E4", "G4"),
                    listOf("E3", "G3", "B3"),
                    listOf("D3", "F3", "A3")
                )
                else -> listOf(
                    listOf("C4", "E4", "G4"),
                    listOf("G3", "B3", "D4"),
                    listOf("A3", "C4", "E4"),
                    listOf("F3", "A3", "C4")
                )
            }
        }

        val leadScale = when (params.scale) {
            SynthScale.MINOR_DARK -> listOf(220.00, 261.63, 293.66, 329.63, 392.00, 440.00, 523.25, 659.25)
            SynthScale.DORIAN_JAZZ -> listOf(293.66, 349.23, 392.00, 440.00, 493.88, 523.25, 587.33, 698.46)
            SynthScale.PENTATONIC_CALM -> listOf(261.63, 293.66, 329.63, 392.00, 440.00, 523.25, 587.33, 783.99)
            SynthScale.MAJOR_BRIGHT -> listOf(261.63, 293.66, 329.63, 349.23, 392.00, 440.00, 493.88, 523.25)
        }

        val padScaleWeight = params.padDensity.coerceIn(0.4, 1.3)
        val width = params.stereoWidth.coerceIn(0.05, 0.48)
        val rng = Random(fileName.hashCode().toLong() xor safeBpm.toLong() xor params.scale.ordinal.toLong())

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatIndex = i / beatSamples
            val currentChord = chordProgressions[(beatIndex / 4) % chordProgressions.size]

            var leftSample = 0.0
            var rightSample = 0.0

            // 1. Harmonic pad / chord voicing scaled by padDensity & stereoWidth
            for ((noteIdx, noteName) in currentChord.withIndex()) {
                val freq = NOTE_FREQS[noteName] ?: 261.63
                val padWave = (sin(2.0 * PI * freq * t) * 0.13 +
                    sin(2.0 * PI * (freq * 2.0) * t) * 0.04) * padScaleWeight
                val leftGain = if (noteIdx % 2 == 0) 1.0 + width else 1.0 - width
                val rightGain = if (noteIdx % 2 == 0) 1.0 - width else 1.0 + width
                leftSample += padWave * leftGain
                rightSample += padWave * rightGain
            }

            // 2. Prompt-driven melody / arpeggio timbre
            val noteInBeat = (i % beatSamples) / arpStepSamples
            val melodyFreq = leadScale[(beatIndex * 2 + noteInBeat) % leadScale.size]
            val melodyEnvelope = 1.0 - ((i % arpStepSamples).toDouble() / arpStepSamples)
            val melodyWave = sampleWaveform(params.waveform, melodyFreq, t)
            leftSample += melodyWave * melodyEnvelope
            rightSample += melodyWave * melodyEnvelope

            // 3. Sub-bass anchor
            val rootNoteName = currentChord.first()
            val rootFreq = (NOTE_FREQS[rootNoteName] ?: 130.81) * 0.5
            val bassWave = sin(2.0 * PI * rootFreq * t) * 0.24
            leftSample += bassWave
            rightSample += bassWave

            // 4. Optional percussion driven by SynthParameters.hasDrums
            if (params.hasDrums) {
                val sampleInBeat = i % beatSamples
                if (sampleInBeat < SAMPLE_RATE * 0.14) {
                    val kickDecay = 1.0 - (sampleInBeat.toDouble() / (SAMPLE_RATE * 0.14))
                    val kickPitch = 118.0 * kickDecay
                    val kick = sin(2.0 * PI * kickPitch * (sampleInBeat.toDouble() / SAMPLE_RATE)) * 0.34 * kickDecay
                    leftSample += kick
                    rightSample += kick
                }
                if (beatIndex % 2 == 1 && sampleInBeat < SAMPLE_RATE * 0.16) {
                    val snareDecay = 1.0 - (sampleInBeat.toDouble() / (SAMPLE_RATE * 0.16))
                    val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.16 * snareDecay
                    leftSample += noise
                    rightSample += noise
                }
            }

            // 5. Optional vinyl / rain analog crackle texture
            if (params.hasVinylCrackle && rng.nextDouble() < 0.0028) {
                val pop = (rng.nextDouble() * 2.0 - 1.0) * 0.075
                leftSample += pop
                rightSample += pop
            }

            // Smooth short fade-in / fade-out (25ms) to avoid edge clicks
            val fadeSamples = (SAMPLE_RATE * 0.025).toInt().coerceAtLeast(1)
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > totalSamples - fadeSamples -> (totalSamples - i).toDouble().coerceAtLeast(0.0) / fadeSamples
                else -> 1.0
            }

            val clampedL = ((leftSample * env).coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
            val clampedR = ((rightSample * env).coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()

            pcmData[i * 2] = clampedL
            pcmData[i * 2 + 1] = clampedR
        }

        val outputDir = File(context.filesDir, "sound_studio").apply { mkdirs() }
        val sanitizedName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val finalFile = File(outputDir, if (sanitizedName.endsWith(".wav")) sanitizedName else "$sanitizedName.wav")

        FileOutputStream(finalFile).use { fos ->
            writeWavHeader(fos, totalSamples, CHANNELS, SAMPLE_RATE)
            val buffer = ByteBuffer.allocate(pcmData.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in pcmData) {
                buffer.putShort(s)
            }
            fos.write(buffer.array())
        }

        finalFile
    }

    private fun sampleWaveform(waveform: SynthWaveform, freq: Double, t: Double): Double {
        val omegaT = 2.0 * PI * freq * t
        return when (waveform) {
            SynthWaveform.SQUARE_CHIPTUNE -> {
                if (sin(omegaT) >= 0.0) 0.16 else -0.16
            }
            SynthWaveform.SAW_SYNTHWAVE -> {
                (sin(omegaT) * 0.50 +
                    sin(omegaT * 2.0) * 0.25 +
                    sin(omegaT * 3.0) * 0.15) * 0.23
            }
            SynthWaveform.TRIANGLE_MELLOW -> {
                sin(omegaT) * 0.19 - sin(omegaT * 3.0) * 0.035 + sin(omegaT * 0.5) * 0.06
            }
            SynthWaveform.SINE_WARM -> {
                sin(omegaT) * 0.19 + sin(omegaT * 2.0) * 0.04
            }
        }
    }

    enum class SoundExportTarget(
        val relativeDir: String,
        val displayFolder: String,
        val isRingtone: Boolean,
        val isNotification: Boolean,
        val isMusic: Boolean
    ) {
        MUSIC(
            relativeDir = Environment.DIRECTORY_MUSIC + "/Safai Sound Studio",
            displayFolder = "Music/Safai Sound Studio",
            isRingtone = false,
            isNotification = false,
            isMusic = true
        ),
        RINGTONES(
            relativeDir = Environment.DIRECTORY_RINGTONES + "/Safai Sound Studio",
            displayFolder = "Ringtones/Safai Sound Studio",
            isRingtone = true,
            isNotification = false,
            isMusic = false
        ),
        NOTIFICATIONS(
            relativeDir = Environment.DIRECTORY_NOTIFICATIONS + "/Safai Sound Studio",
            displayFolder = "Notifications/Safai Sound Studio",
            isRingtone = false,
            isNotification = true,
            isMusic = false
        )
    }

    fun sanitizeTitleForFileName(rawTitle: String, fallback: String = "Safai_Sound"): String {
        val cleaned = rawTitle
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]+"), "_")
            .replace(Regex("\\s+"), " ")
            .trim('.', ' ', '_')
            .take(64)
        return cleaned.ifBlank { fallback }
    }

    /**
     * Exports the synthesized file into the requested MediaStore audio collection
     * (Music, Ringtones, or Notifications) with zero extra permissions.
     */
    suspend fun exportToCollection(
        context: Context,
        wavFile: File,
        title: String,
        artist: String,
        target: SoundExportTarget = SoundExportTarget.MUSIC
    ): Uri? = withContext(Dispatchers.IO) {
        val safeTitle = sanitizeTitleForFileName(title)
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$safeTitle.wav")
            put(MediaStore.Audio.Media.TITLE, safeTitle)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, "Safai Sound Studio")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            put(MediaStore.Audio.Media.IS_RINGTONE, if (target.isRingtone) 1 else 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, if (target.isNotification) 1 else 0)
            put(MediaStore.Audio.Media.IS_MUSIC, if (target.isMusic) 1 else 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, target.relativeDir)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return@withContext null

        try {
            resolver.openOutputStream(uri)?.use { out: OutputStream ->
                wavFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        } catch (e: Exception) {
            android.util.Log.e("AudioSynthesizer", "Failed exporting audio to ${target.displayFolder}", e)
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    /**
     * Exports the synthesized file into the device's public Music/Safai Sound Studio folder using MediaStore.
     */
    suspend fun exportToDeviceMusicFolder(
        context: Context,
        wavFile: File,
        title: String,
        artist: String
    ): Uri? = exportToCollection(
        context = context,
        wavFile = wavFile,
        title = title,
        artist = artist,
        target = SoundExportTarget.MUSIC
    )

    private fun writeWavHeader(out: OutputStream, totalAudioSamples: Int, channels: Int, sampleRate: Int) {
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = totalAudioSamples * channels * bitsPerSample / 8
        val chunkSize = 36 + dataSize

        val header = ByteArray(44)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)

        buf.put("RIFF".toByteArray())
        buf.putInt(chunkSize)
        buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign.toShort())
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray())
        buf.putInt(dataSize)

        out.write(header)
    }
}
