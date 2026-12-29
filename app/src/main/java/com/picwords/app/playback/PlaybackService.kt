package com.picwords.app.playback

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.picwords.app.AppContainer
import com.picwords.app.MainActivity
import com.picwords.app.PicWordsApp
import com.picwords.app.R
import com.picwords.app.ui.inAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps [PlaybackSession] sounding while the app is in the background: as a foreground service the process
 * is left alone, and the notification, the lock-screen controls and the headset buttons work through a
 * media session. It runs from the first play until the user leaves the player screen or stops the sound.
 */
class PlaybackService : Service() {
    private lateinit var container: AppContainer
    private lateinit var session: PlaybackSession
    private lateinit var mediaSession: MediaSession
    private lateinit var floating: FloatingSubtitle
    private var wakeLock: PowerManager.WakeLock? = null

    /** Whether startForeground was called, which is what shows the notification. */
    private var shown = false

    // What the notification and the media session were last set to, so that only a change rewrites them.
    private var lastEpisode = -1L
    private var lastPlaying: Boolean? = null
    private var lastLine = -1
    private var lastDuration = 0L
    private var lastStateAt = -1_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        container = PicWordsApp.container(this)
        session = container.playback
        floating = FloatingSubtitle(this) { bringAppToFront() }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, localized().getString(R.string.playback_channel), NotificationManager.IMPORTANCE_LOW),
        )
        mediaSession = MediaSession(this, "PicWords").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = session.play()
                override fun onPause() = session.pause()
                override fun onSkipToNext() = session.nextLine()
                override fun onSkipToPrevious() = session.previousLine()
                override fun onStop() = session.close()
            })
            setSessionActivity(openApp())
            isActive = true
        }
        scope.launch {
            combine(
                session.state,
                session.currentCue,
                session.episode,
                container.inForeground,
                container.settings.state,
            ) { _, _, _, _, _ -> Unit }.collect { refresh() }
        }
    }

    // The service type is a constant that older systems simply do not know and ServiceCompat leaves out.
    @SuppressLint("InlinedApi")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> session.play()
            ACTION_PAUSE -> session.pause()
            ACTION_TOGGLE -> session.toggle()
            ACTION_PREVIOUS -> session.previousLine()
            ACTION_NEXT -> session.nextLine()
            ACTION_STOP -> {
                floating.hide()
                session.close()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        // Soon after startForegroundService, whatever the player is doing by now.
        shown = true
        lastPlaying = null
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        refresh()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(intent: Intent?) {
        // Swiping the app away is how a player in the background is dismissed.
        floating.hide()
        session.close()
        super.onTaskRemoved(intent)
    }

    override fun onDestroy() {
        scope.cancel()
        floating.hide()
        releaseWakeLock()
        mediaSession.release()
        running = false
        super.onDestroy()
    }

    /** Brings the notification, the lock-screen controls, the floating subtitle and the wake lock in line with the player. */
    private fun refresh() {
        val episode = session.episode.value
        if (!shown || episode == null) {
            floating.hide()
            return
        }
        val state = session.state.value
        if (state.isPlaying) keepAwake() else releaseWakeLock()

        val cue = session.currentCue.value
        val showOverlay = state.isPlaying &&
            !container.inForeground.value &&
            container.settings.state.value.floatingSubtitles &&
            cue != null &&
            cue.text.isNotBlank() &&
            floating.allowed()
        if (showOverlay) {
            floating.show(cue.text, cue.translation)
        } else {
            floating.hide()
        }

        val line = session.line.value
        if (episode.id != lastEpisode || state.isPlaying != lastPlaying || line != lastLine || state.durationMs != lastDuration) {
            lastEpisode = episode.id
            lastPlaying = state.isPlaying
            lastLine = line
            lastDuration = state.durationMs
            // The line being heard stands under the title, so that it can be read on a locked screen.
            updateMediaSession(episode.title, cue?.text ?: episode.series, episode.series)
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
        }
        // The clock of the lock-screen controls is set anew every second, and runs on its own in between.
        if (state.isPlaying && state.positionMs - lastStateAt >= STATE_EVERY_MS) updatePlaybackState()
    }

    private fun updateMediaSession(title: String, subtitle: String, series: String) {
        mediaSession.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, series)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, subtitle)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, session.state.value.durationMs)
                .build(),
        )
        updatePlaybackState()
    }

    private fun updatePlaybackState() {
        val state = session.state.value
        lastStateAt = state.positionMs
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
                )
                .setState(if (state.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, state.positionMs, session.speed)
                .build(),
        )
    }

    private fun notification(): Notification {
        val episode = session.episode.value
        val playing = session.state.value.isPlaying
        val text = localized()
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_playback)
            .setContentTitle(episode?.title.orEmpty())
            .setContentText(session.cue?.text ?: episode?.series.orEmpty())
            .setSubText(episode?.series?.takeIf { it.isNotBlank() })
            .setContentIntent(openApp())
            .setDeleteIntent(service(ACTION_STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .addAction(action(R.drawable.ic_skip_previous, R.string.player_prev, ACTION_PREVIOUS, text))
            .addAction(
                action(
                    if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                    if (playing) R.string.player_pause else R.string.player_play,
                    ACTION_TOGGLE,
                    text,
                ),
            )
            .addAction(action(R.drawable.ic_skip_next, R.string.player_next, ACTION_NEXT, text))
            .apply { if (!playing) addAction(action(R.drawable.ic_close, R.string.playback_stop, ACTION_STOP, text)) }
            .setStyle(Notification.MediaStyle().setMediaSession(mediaSession.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun action(icon: Int, label: Int, action: String, text: Context) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), text.getString(label), service(action)).build()

    /** Nobody binds to this service; it is talked to through the session it shares with the screens. */
    override fun onBind(intent: Intent?): IBinder? = null

    /** The app's language even outside its screens, so that the notification is in the one the user chose. */
    private fun localized() = inAppLanguage(PicWordsApp.container(this).settings.state.value.language)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun bringAppToFront() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
            )
        }
    }

    private fun service(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, PlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The processor is kept awake while the sound plays, or it would fall asleep with the screen. */
    @SuppressLint("WakelockTimeout")
    private fun keepAwake() {
        val lock = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "picwords:playback")
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        if (!lock.isHeld) lock.acquire()
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    companion object {
        /** Whether the service is up, or about to be, for [start] to know. */
        @Volatile
        private var running = false

        /**
         * Puts the service in the foreground. That is only allowed while the app is in the foreground or on one
         * of the notification's actions, which is where play is pressed; should it be refused, the sound goes on
         * without the service's protection.
         */
        fun start(context: Context) {
            if (running) return
            running = true
            runCatching { ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java)) }
                .onFailure { running = false }
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            context.stopService(Intent(context, PlaybackService::class.java))
        }

        /** How often the position of the lock-screen controls is brought up to date. */
        private const val STATE_EVERY_MS = 1_000L
        private const val CHANNEL_ID = "playback"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_PLAY = "com.picwords.app.playback.PLAY"
        private const val ACTION_PAUSE = "com.picwords.app.playback.PAUSE"
        private const val ACTION_TOGGLE = "com.picwords.app.playback.TOGGLE"
        private const val ACTION_PREVIOUS = "com.picwords.app.playback.PREVIOUS"
        private const val ACTION_NEXT = "com.picwords.app.playback.NEXT"
        private const val ACTION_STOP = "com.picwords.app.playback.STOP"
    }
}
