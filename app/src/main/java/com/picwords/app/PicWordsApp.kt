package com.picwords.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.picwords.app.data.Settings
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.ai.AiSettings
import com.picwords.app.data.db.AppDatabase
import com.picwords.app.playback.PlaybackSession
import com.picwords.app.sched.Scheduler
import com.picwords.app.speech.SpeechController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Long-lived objects shared by every screen. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val scheduler = Scheduler()
    val settings = Settings(context)
    val ai = AiSettings(context)
    val repository = StudyRepository(AppDatabase.build(context), settings, scheduler)
    val speech = SpeechController(context)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The episode that is playing, whichever screen is showing; see PlaybackService. */
    val playback = PlaybackSession(appContext, repository, settings)

    private val _inForeground = MutableStateFlow(false)
    /** Whether any activity of this app is currently visible; used to hide the floating subtitle inside the app. */
    val inForeground: StateFlow<Boolean> = _inForeground.asStateFlow()

    internal fun setForeground(value: Boolean) {
        _inForeground.value = value
    }
}

class PicWordsApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    lateinit var seeded: kotlinx.coroutines.Job
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) {
                started++
                container.setForeground(started > 0)
            }
            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                container.setForeground(started > 0)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        seeded = container.appScope.launch {
            container.repository.seedBundled(this@PicWordsApp)
            container.repository.seedEpisodes(this@PicWordsApp)
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).components { add(SvgDecoder.Factory()) }.build()

    companion object {
        fun container(context: Context): AppContainer = (context.applicationContext as PicWordsApp).container
    }
}
