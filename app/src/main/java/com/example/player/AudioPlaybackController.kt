package com.example.player

import android.content.Context
import android.media.audiofx.Equalizer
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.local.DownloadItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EqPreset(val label: String) {
    NORMAL("Normal"),
    BASS_BOOST("Bass Boost"),
    POP("Pop"),
    ROCK("Rock"),
    VOCAL("Vocal")
}

data class AudioControllerState(
    val currentItem: DownloadItemEntity? = null,
    val isPlaying: Boolean = false,
    val currentPosMs: Long = 0L,
    val durationMs: Long = 0L,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val sleepTimerRemainingSec: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val isRepeatOne: Boolean = false,
    val isShuffleEnabled: Boolean = false
)

class AudioPlaybackController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val player: ExoPlayer by lazy {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        _state.update { it.copy(isPlaying = playing) }
                        val item = _state.value.currentItem
                        if (item != null && (playing || AudioPlaybackService.isRunning())) {
                            AudioPlaybackService.update(context, item.title, playing)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (exo.duration > 0L) {
                            _state.update { it.copy(durationMs = exo.duration) }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        _state.update { it.copy(isPlaying = false) }
                    }
                })
            }
    }

    private var equalizer: Equalizer? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(AudioControllerState())
    val state: StateFlow<AudioControllerState> = _state.asStateFlow()

    fun playAudio(item: DownloadItemEntity, uri: Uri) {
        val currentId = _state.value.currentItem?.id
        _state.update { it.copy(currentItem = item) }
        if (currentId != item.id || player.playbackState == Player.STATE_IDLE) {
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }
        player.setPlaybackSpeed(_state.value.playbackSpeed)
        player.repeatMode = if (_state.value.isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.playWhenReady = true
        applyEqualizerPreset(_state.value.eqPreset)
        startProgressTicker()
        AudioPlaybackService.update(context, item.title, true)
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceAtLeast(0L))
        _state.update { it.copy(currentPosMs = player.currentPosition.coerceAtLeast(0L)) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        player.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setRepeatOne(repeatOne: Boolean) {
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        _state.update { it.copy(isRepeatOne = repeatOne) }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        _state.update { it.copy(isShuffleEnabled = enabled) }
    }

    fun applyEqualizerPreset(preset: EqPreset) {
        _state.update { it.copy(eqPreset = preset) }
        runCatching {
            val sessionId = player.audioSessionId
            if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return@runCatching
            if (equalizer == null) {
                equalizer = Equalizer(0, sessionId).apply { enabled = true }
            }
            val eq = equalizer ?: return@runCatching
            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val span = (max - min) / 2
            val gains = when (preset) {
                EqPreset.NORMAL -> listOf(0f, 0f, 0f, 0f, 0f)
                EqPreset.BASS_BOOST -> listOf(0.85f, 0.55f, 0.1f, 0f, 0.15f)
                EqPreset.POP -> listOf(-0.1f, 0.35f, 0.55f, 0.35f, -0.1f)
                EqPreset.ROCK -> listOf(0.6f, 0.25f, -0.2f, 0.35f, 0.65f)
                EqPreset.VOCAL -> listOf(-0.25f, 0.1f, 0.65f, 0.55f, 0.1f)
            }
            for (b in 0 until bands) {
                val factor = gains.getOrElse(b) { 0f }
                val targetLevel = (factor * span).toInt().coerceIn(min, max).toShort()
                eq.setBandLevel(b.toShort(), targetLevel)
            }
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingSec = 0) }
            return
        }
        val totalSec = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSec = totalSec) }
        sleepTimerJob = scope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            player.pause()
            _state.update { it.copy(sleepTimerRemainingSec = 0) }
        }
    }

    fun stopAndClear() {
        sleepTimerJob?.cancel()
        progressJob?.cancel()
        _state.value = AudioControllerState(eqPreset = _state.value.eqPreset)
        runCatching {
            player.stop()
            player.clearMediaItems()
        }
        runCatching {
            equalizer?.release()
            equalizer = null
        }
        AudioPlaybackService.stop(context)
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (_state.value.currentItem != null) {
                _state.update {
                    it.copy(
                        currentPosMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = if (player.duration > 0L) player.duration else it.durationMs,
                        isPlaying = player.isPlaying
                    )
                }
                delay(350L)
            }
        }
    }
}
