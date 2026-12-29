package com.picwords.app.playback

import android.content.Context
import com.picwords.app.data.Settings
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.db.CueEntity
import com.picwords.app.data.db.EpisodeEntity
import com.picwords.app.data.subtitles.Subtitles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The episode that is playing, for the whole app rather than one screen: [PlaybackService] keeps it going
 * while the app is in the background. There is one, in the app container; the player screen drives it and
 * stops it only when the user leaves that screen.
 */
class PlaybackSession(
    private val context: Context,
    private val repo: StudyRepository,
    private val settings: Settings,
) {
    /** MediaPlayer is used on the main thread, so the position is read there as well; this scope lives as long as the app. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val player = EpisodePlayer(context, scope)

    private val _episode = MutableStateFlow<EpisodeEntity?>(null)
    /** The episode that is loaded, or null before the first one and after [close]. */
    val episode: StateFlow<EpisodeEntity?> = _episode.asStateFlow()

    private var cues: List<CueEntity> = emptyList()
    private var starts: List<Long> = emptyList()

    private val _line = MutableStateFlow(-1)
    /** The line being heard, an index into the subtitles; -1 before the first one and with no episode loaded. */
    val line: StateFlow<Int> = _line.asStateFlow()

    private val _currentCue = MutableStateFlow<CueEntity?>(null)
    /** The subtitle cue being heard, updated when playback moves or when a line's translation arrives. */
    val currentCue: StateFlow<CueEntity?> = _currentCue.asStateFlow()

    val cue: CueEntity? get() = _currentCue.value
    val state: StateFlow<PlayerState> = player.state
    val speed: Float get() = player.speed

    private val _loop = MutableStateFlow(false)
    /** Whether the line being heard is repeated over and over. */
    val loop: StateFlow<Boolean> = _loop.asStateFlow()

    /** The line that is repeated while looping. It is fixed when looping starts or a line is jumped to, so
     *  that a short gap before the next line cannot let the check slip past the end of this one. */
    private var loopLine: Int? = null
    private var lastSavedAt = 0L

    init {
        player.onTick = ::onTick
        player.setSpeed(settings.state.value.playbackSpeed.takeIf { it > 0f } ?: 1f)
        scope.launch {
            player.state.map { it.positionMs }.distinctUntilChanged().collect {
                val index = if (starts.isEmpty()) -1 else Subtitles.indexAt(starts, it)
                _line.value = index
                _currentCue.value = cues.getOrNull(index)
            }
        }
        scope.launch {
            player.state.map { it.ended }.distinctUntilChanged().filter { it }.collect {
                if (_loop.value) {
                    // The repeated line comes round again after the audio ran out.
                    cues.getOrNull(loopLine ?: cues.lastIndex)?.let {
                        player.seekTo(it.startMs)
                        player.play()
                    }
                } else {
                    savePosition()
                    // Nothing is left to hear, so the notification goes; the screen keeps the finished episode.
                    PlaybackService.stop(context)
                }
            }
        }
        scope.launch {
            var known = 0L
            player.state.map { it.durationMs }.filter { it > 0L }.distinctUntilChanged().collect { duration ->
                if (duration != known) {
                    known = duration
                    _episode.value?.let { repo.setEpisodeDuration(it.id, duration) }
                }
            }
        }
    }

    /**
     * Loads [episode] with its subtitles, to be heard from [startAtMs], or from where it stopped when that is
     * negative. An episode that is loaded already is left as it is, and only jumped to [startAtMs] when given,
     * so that a screen made anew attaches to the sound instead of starting it over.
     */
    fun open(episode: EpisodeEntity, cues: List<CueEntity>, startAtMs: Long) {
        if (_episode.value?.id == episode.id && !player.state.value.failed) {
            if (startAtMs >= 0L) seekTo(startAtMs)
            return
        }
        savePosition()
        this.cues = cues
        starts = cues.map { it.startMs }
        loopLine = null
        _episode.value = episode
        // One that was heard to the end starts over next time.
        val from = if (startAtMs >= 0L) startAtMs else if (episode.finished) 0L else episode.positionMs
        val initial = if (starts.isEmpty()) -1 else Subtitles.indexAt(starts, from)
        _line.value = initial
        _currentCue.value = cues.getOrNull(initial)
        player.open(episode.audio, from)
    }

    /** Refreshes the subtitles of the loaded episode, e.g. once a line has been translated. */
    fun updateCues(episodeId: Long, cues: List<CueEntity>) {
        if (_episode.value?.id != episodeId) return
        this.cues = cues
        starts = cues.map { it.startMs }
        val index = if (starts.isEmpty()) -1 else Subtitles.indexAt(starts, player.state.value.positionMs)
        _line.value = index
        _currentCue.value = cues.getOrNull(index)
    }

    fun play() {
        player.play()
        PlaybackService.start(context)
    }

    fun pause() {
        player.pause()
        savePosition()
    }

    fun toggle() = if (player.state.value.isPlaying) pause() else play()

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        if (_loop.value) loopLine = Subtitles.indexAt(starts, positionMs)
        savePosition()
    }

    /** Jumps to a line of the subtitles, which is also the line that is repeated from then on. */
    fun seekToLine(index: Int) {
        val cue = cues.getOrNull(index) ?: return
        player.seekTo(cue.startMs)
        loopLine = index
        savePosition()
    }

    /** Back to where the heard line begins, or to the line before it when this one only just began. */
    fun previousLine() {
        if (_line.value < 0) return
        val justBegan = player.state.value.positionMs - cues[_line.value].startMs < RESTART_WINDOW_MS
        seekToLine(if (justBegan) _line.value - 1 else _line.value)
    }

    fun nextLine() = seekToLine(_line.value + 1)

    fun setSpeed(value: Float) {
        player.setSpeed(value)
        settings.setPlaybackSpeed(value)
    }

    /** Starts or stops repeating a line: the one being heard, or the one that was last jumped to. */
    fun toggleLoop() {
        _loop.value = !_loop.value
        if (_loop.value) {
            _line.value.takeIf { it >= 0 }?.let { loopLine = it }
        } else {
            loopLine = null
        }
    }

    /** Stops the sound for good, which is when the user leaves the player screen. */
    fun close() {
        savePosition()
        player.release()
        cues = emptyList()
        starts = emptyList()
        loopLine = null
        _line.value = -1
        _currentCue.value = null
        _episode.value = null
        PlaybackService.stop(context)
    }

    private fun onTick(positionMs: Long) {
        if (_loop.value) {
            // Until a line is fixed, the first one that is heard takes over, and is what gets repeated from then on.
            val index = loopLine ?: Subtitles.indexAt(starts, positionMs).takeIf { it >= 0 }?.also { loopLine = it } ?: -1
            // The line is let to finish before it comes round again.
            cues.getOrNull(index)?.let { cue -> if (positionMs >= cue.endMs + LOOP_TAIL_MS) player.seekTo(cue.startMs) }
        }
        if (System.currentTimeMillis() - lastSavedAt >= SAVE_EVERY_MS) savePosition()
    }

    private fun savePosition() {
        lastSavedAt = System.currentTimeMillis()
        val episode = _episode.value ?: return
        val position = player.state.value.positionMs
        scope.launch { repo.savePosition(episode.id, position) }
    }

    private companion object {
        /** How long a line must have been playing for "previous line" to mean the one before. */
        const val RESTART_WINDOW_MS = 2_500L

        /** Silence allowed after a repeated line before it starts again. */
        const val LOOP_TAIL_MS = 300L
        const val SAVE_EVERY_MS = 5_000L
    }
}
