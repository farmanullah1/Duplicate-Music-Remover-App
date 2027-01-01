package com.example.ui.theme

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.settings.UiSoundStyle
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight, 100% offline UI sound synthesizer.
 * Generates tiny subtle PCM tones only when the user explicitly enables UiSoundStyle.
 * Requires zero permissions and zero bundled audio assets.
 */
object SafaiSoundFx {
    private const val SAMPLE_RATE = 22_050

    fun play(style: UiSoundStyle, accent: Boolean = false) {
        if (style == UiSoundStyle.OFF) return
        val samples = rememberTone(style, accent)
        Thread {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(if (style == UiSoundStyle.WARM_CHIME) 180L else 60L)
                track.stop()
                track.release()
            }
        }.start()
    }

    internal fun synthesizePcm(style: UiSoundStyle, accent: Boolean = false): ShortArray {
        return when (style) {
            UiSoundStyle.OFF -> ShortArray(0)
            UiSoundStyle.SOFT_CLICK -> {
                val count = (SAMPLE_RATE * 0.028).toInt()
                val freq = if (accent) 920.0 else 680.0
                ShortArray(count) { i ->
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 140.0)
                    (sin(2.0 * PI * freq * t) * env * 5200.0).toInt().toShort()
                }
            }
            UiSoundStyle.WARM_CHIME -> {
                val count = (SAMPLE_RATE * 0.14).toInt()
                val f1 = if (accent) 587.33 else 523.25
                val f2 = if (accent) 880.0 else 659.25
                ShortArray(count) { i ->
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 19.0)
                    val mix = 0.65 * sin(2.0 * PI * f1 * t) + 0.35 * sin(2.0 * PI * f2 * t)
                    (mix * env * 4800.0).toInt().toShort()
                }
            }
        }
    }

    private fun rememberTone(style: UiSoundStyle, accent: Boolean): ShortArray =
        synthesizePcm(style, accent)
}

@Composable
fun rememberSafaiSound(): (Boolean) -> Unit {
    val style = LocalUiSoundStyle.current
    return remember(style) {
        { accent: Boolean -> SafaiSoundFx.play(style, accent) }
    }
}
