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
    private val player: ExoPlayer? = runCatching {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }.getOrNull()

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
        val p = player ?: return
        runCatching {
            val pos = if (keepPosition) p.currentPosition else 0L
            val wasPlaying = p.isPlaying
            p.setMediaItem(MediaItem.fromUri(sources[i]))
            p.prepare()
            if (pos > 0) {
                p.seekTo(pos)
            }
            p.playWhenReady = wasPlaying
            _state.update { it.copy(activeIndex = i) }
        }
    }

    /**
     * Instant zero-latency switch between Track A and Track B at the exact same playhead millisecond.
     */
    fun switchTrack(newIndex: Int) {
        if (newIndex == _state.value.activeIndex || newIndex !in sources.indices) return
        val p = player ?: return
        runCatching {
            val currentPos = p.currentPosition
            val wasPlaying = p.isPlaying
            p.setMediaItem(MediaItem.fromUri(sources[newIndex]))
            p.prepare()
            p.seekTo(currentPos)
            p.playWhenReady = wasPlaying
            _state.update { it.copy(activeIndex = newIndex) }
        }
    }

    fun toggle() {
        val p = player ?: return
        runCatching { p.playWhenReady = !p.playWhenReady }
    }

    fun pause() {
        val p = player ?: return
        runCatching { p.playWhenReady = false }
    }

    fun seek(ms: Long) {
        val p = player ?: return
        runCatching {
            p.seekTo(ms)
            _state.update { it.copy(positionMs = ms) }
        }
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
        val p = player ?: return
        val cur = p.currentPosition
        val dur = p.duration.coerceAtLeast(0L)
        val windowMs = windowSeconds * 1000L
        val end = (cur + windowMs).coerceAtMost(if (dur > 0) dur else cur + windowMs)
        setLoop(enabled = true, startMs = cur, endMs = end)
    }

    fun clearLoop() {
        _state.update { it.copy(loopEnabled = false) }
    }

    fun startTicker(scope: CoroutineScope) {
        job?.cancel()
        val p = player ?: return
        job = scope.launch {
            while (isActive) {
                val curPos = p.currentPosition
                val dur = p.duration.coerceAtLeast(0)
                val s = _state.value

                if (s.loopEnabled && s.loopEndMs > s.loopStartMs && curPos >= s.loopEndMs) {
                    p.seekTo(s.loopStartMs)
                }

                _state.update {
                    it.copy(
                        isPlaying = p.isPlaying,
                        positionMs = p.currentPosition,
                        durationMs = dur
                    )
                }
                delay(120)
            }
        }
    }

    fun release() {
        job?.cancel()
        runCatching { player?.release() }
    }
}

