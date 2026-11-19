package com.example.ui.duplicates

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PlayerCoordinator(context: Context) {
    private val player = ExoPlayer.Builder(context).build().apply {
        repeatMode = Player.REPEAT_MODE_OFF
    }

    data class UiState(
        val activeIndex: Int = 0,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val loopEnabled: Boolean = false,
        val loopStartMs: Long = 0L,
        val loopEndMs: Long = 0L,
        val trackLabels: List<String> = emptyList()
    )

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private var sources: List<Uri> = emptyList()
    private var job: Job? = null

    fun setSources(list: List<Uri>, labels: List<String> = emptyList()) {
        sources = list
        _state.update {
            it.copy(
                trackLabels = if (labels.isNotEmpty()) labels else list.mapIndexed { idx, _ -> "Track ${('A' + idx)}" }
            )
        }
        if (list.isNotEmpty()) {
            select(0, keepPosition = false)
        }
    }

    fun select(i: Int, keepPosition: Boolean = true) {
        if (i !in sources.indices) return
        val pos = if (keepPosition) player.currentPosition else 0L
        val wasPlaying = player.isPlaying
        player.setMediaItem(MediaItem.fromUri(sources[i]))
        player.prepare()
        if (pos > 0) {
            player.seekTo(pos)
        }
        player.playWhenReady = wasPlaying
        _state.update { it.copy(activeIndex = i) }
    }

    /**
     * Instant zero-latency switch between Track A and Track B at the exact same playhead millisecond.
     */
    fun switchTrack(newIndex: Int) {
        if (newIndex == _state.value.activeIndex || newIndex !in sources.indices) return
        val currentPos = player.currentPosition
        val wasPlaying = player.isPlaying
        player.setMediaItem(MediaItem.fromUri(sources[newIndex]))
        player.prepare()
        player.seekTo(currentPos)
        player.playWhenReady = wasPlaying
        _state.update { it.copy(activeIndex = newIndex) }
    }

    fun toggle() {
        player.playWhenReady = !player.playWhenReady
    }

    fun pause() {
        player.playWhenReady = false
    }

    fun seek(ms: Long) {
        player.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun setLoop(enabled: Boolean, startMs: Long = 0L, endMs: Long = 0L) {
        _state.update {
            it.copy(
                loopEnabled = enabled,
                loopStartMs = startMs.coerceAtLeast(0L),
                loopEndMs = endMs.coerceAtLeast(startMs)
            )
        }
    }

    fun setLoopWindowFromCurrent(windowSeconds: Int) {
        val cur = player.currentPosition
        val dur = player.duration.coerceAtLeast(0L)
        val windowMs = windowSeconds * 1000L
        val end = (cur + windowMs).coerceAtMost(if (dur > 0) dur else cur + windowMs)
        setLoop(enabled = true, startMs = cur, endMs = end)
    }

    fun clearLoop() {
        _state.update { it.copy(loopEnabled = false) }
    }

    fun startTicker(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                val curPos = player.currentPosition
                val dur = player.duration.coerceAtLeast(0)
                val s = _state.value

                if (s.loopEnabled && s.loopEndMs > s.loopStartMs && curPos >= s.loopEndMs) {
                    player.seekTo(s.loopStartMs)
                }

                _state.update {
                    it.copy(
                        isPlaying = player.isPlaying,
                        positionMs = player.currentPosition,
                        durationMs = dur
                    )
                }
                delay(120)
            }
        }
    }

    fun release() {
        job?.cancel()
        player.release()
    }
}

