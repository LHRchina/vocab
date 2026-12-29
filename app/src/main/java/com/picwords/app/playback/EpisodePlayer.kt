package com.picwords.app.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.picwords.app.data.AudioSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What the player is doing, for the screen to show. */
data class PlayerState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    /** Set once the audio ran to its end; playing again then starts from the beginning. */
    val ended: Boolean = false,
    /** Set when the audio could not be opened or gave way. */
    val failed: Boolean = false,
) {
    /** How far in the audio is, from 0 to 1. */
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Plays one episode with Android's MediaPlayer: where it is, how fast, and when it has to pause
 * because something else took the sound or the headphones were unplugged. Every method runs on the
 * main thread, which is where MediaPlayer is meant to be used.
 */
class EpisodePlayer(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    var speed: Float = 1f
        private set

    /** Called every [TICK_MS] while playing, with the position at that moment. */
    var onTick: ((Long) -> Unit)? = null

    private var player: MediaPlayer? = null
    private var prepared = false
    private var playWhenReady = false
    private var ticker: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeWithFocus = false
    private var noisyRegistered = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeWithFocus = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // A phone call: silence now, go on where it was afterwards.
                resumeWithFocus = _state.value.isPlaying
                pause()
            }
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeWithFocus) {
                resumeWithFocus = false
                play()
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    /** Loads [source], an "asset://" or "file://" reference, and moves to [startAt]; nothing sounds until [play]. */
    fun open(source: String, startAt: Long) {
        close()
        _state.value = PlayerState(positionMs = startAt.coerceAtLeast(0L))
        playWhenReady = false
        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        mediaPlayer.setOnPreparedListener { preparedPlayer ->
            // Callbacks of an earlier file may still arrive after a new one was opened.
            if (preparedPlayer !== player) return@setOnPreparedListener
            prepared = true
            _state.update { it.copy(durationMs = preparedPlayer.duration.toLong().coerceAtLeast(0L)) }
            preparedPlayer.seekTo(_state.value.positionMs.toInt())
            applySpeed()
            if (playWhenReady) {
                playWhenReady = false
                play()
            }
        }
        mediaPlayer.setOnCompletionListener { finishedPlayer -> if (finishedPlayer === player) finish() }
        mediaPlayer.setOnErrorListener { failedPlayer, _, _ ->
            if (failedPlayer === player) fail()
            true
        }
        try {
            AudioSource.open(context, source).use { fd ->
                mediaPlayer.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mediaPlayer.prepareAsync()
        } catch (e: IOException) {
            fail()
        } catch (e: RuntimeException) {
            // MediaPlayer reports a file it cannot decode this way.
            fail()
        }
    }

    fun play() {
        val mediaPlayer = player ?: return
        if (_state.value.failed) return
        if (!prepared) {
            playWhenReady = true
            return
        }
        if (!requestFocus()) return
        val fromStart = _state.value.ended
        try {
            if (fromStart) mediaPlayer.seekTo(0)
            mediaPlayer.start()
        } catch (e: IllegalStateException) {
            fail()
            return
        }
        registerNoisy()
        _state.update { it.copy(isPlaying = true, ended = false, positionMs = if (fromStart) 0L else it.positionMs) }
        startTicker()
    }

    fun pause() {
        val mediaPlayer = player ?: return
        if (prepared) runCatching { mediaPlayer.pause() }
        _state.update { it.copy(isPlaying = false) }
        stopTicker()
    }

    fun toggle() = if (_state.value.isPlaying) pause() else play()

    fun seekTo(positionMs: Long) {
        val state = _state.value
        val target = if (state.durationMs > 0L) positionMs.coerceIn(0L, state.durationMs) else positionMs.coerceAtLeast(0L)
        val mediaPlayer = player ?: return
        if (prepared) {
            try {
                mediaPlayer.seekTo(target.toInt())
            } catch (e: IllegalStateException) {
                fail()
                return
            }
        }
        _state.update { it.copy(positionMs = target, ended = false) }
    }

    fun setSpeed(value: Float) {
        speed = value
        applySpeed()
    }

    /** Frees the sound and the state; [open] may then load another episode. */
    fun release() {
        close()
        _state.value = PlayerState()
    }

    private fun applySpeed() {
        val mediaPlayer = player ?: return
        if (!prepared) return
        val wasPlaying = _state.value.isPlaying
        try {
            // A paused player that is given a speed starts playing, so it is paused again below.
            mediaPlayer.playbackParams = PlaybackParams().setSpeed(speed)
        } catch (e: IllegalArgumentException) {
            speed = 1f
        } catch (e: IllegalStateException) {
            return
        }
        if (!wasPlaying) runCatching { mediaPlayer.pause() }
    }

    private fun startTicker() {
        stopTicker()
        ticker = scope.launch {
            while (true) {
                val mediaPlayer = player ?: break
                val position = try {
                    mediaPlayer.currentPosition.toLong()
                } catch (e: IllegalStateException) {
                    break
                }
                // At a speed other than 1x, MediaPlayer can sit at the end of the file for a long while
                // before it reports that the audio is over. The position tells first.
                if (_state.value.durationMs > 0L && position >= _state.value.durationMs) {
                    finish()
                    break
                }
                if (position != _state.value.positionMs) _state.update { it.copy(positionMs = position) }
                onTick?.invoke(position)
                delay(TICK_MS)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun finish() {
        stopTicker()
        player?.let { if (prepared) runCatching { it.pause() } }
        _state.update { it.copy(isPlaying = false, ended = true, positionMs = it.durationMs) }
        abandonFocus()
        unregisterNoisy()
    }

    private fun fail() {
        stopTicker()
        _state.update { it.copy(isPlaying = false, failed = true) }
        abandonFocus()
        unregisterNoisy()
    }

    private fun requestFocus(): Boolean {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener(focusListener, Handler(Looper.getMainLooper()))
            .build()
            .also { focusRequest = it }
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val request = focusRequest ?: return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        manager.abandonAudioFocusRequest(request)
    }

    private fun registerNoisy() {
        if (noisyRegistered) return
        ContextCompat.registerReceiver(
            context,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyRegistered) return
        runCatching { context.unregisterReceiver(noisyReceiver) }
        noisyRegistered = false
    }

    private fun close() {
        stopTicker()
        abandonFocus()
        unregisterNoisy()
        player?.release()
        player = null
        prepared = false
    }

    private companion object {
        const val TICK_MS = 150L
    }
}
