package com.picwords.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsSnapshot(
    val newPerDay: Int = 20,
    val reviewPerDay: Int = 200,
    /** Speak the word when a question appears. */
    val speakWord: Boolean = true,
    /** Speak the example sentence when the answer is revealed. */
    val speakExample: Boolean = false,
    /** Show the illustration on the question side; when off it only appears with the answer. */
    val pictureOnFront: Boolean = true,
    /** Set once the bundled vocabulary has been imported, so deleted bundled decks stay deleted. */
    val seeded: Boolean = false,
    /** Set once the bundled episodes were imported; the listening screen waits for it. */
    val episodesSeeded: Boolean = false,
    /** UI language: "system", or a language tag such as "zh" or "en". */
    val language: String = Settings.LANGUAGE_SYSTEM,
    /** Playback speed of the listening module, kept from one episode to the next. */
    val playbackSpeed: Float = 1f,
    /** Keys of bundled episodes the user deleted, so they are not imported again at the next start. */
    val deletedEpisodes: Set<String> = emptySet(),
    /** Set once the user was asked whether the playback notification may be shown, so it is not asked again. */
    val notificationsAsked: Boolean = false,
    /** Show the heard subtitle line as a floating overlay over the home screen and other apps while playing in the background. */
    val floatingSubtitles: Boolean = false,
)

/** User preferences backed by SharedPreferences, exposed as a snapshot flow. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsSnapshot> = _state.asStateFlow()

    private fun read() = SettingsSnapshot(
        newPerDay = prefs.getInt(NEW_PER_DAY, SettingsSnapshot().newPerDay),
        reviewPerDay = prefs.getInt(REVIEW_PER_DAY, SettingsSnapshot().reviewPerDay),
        speakWord = prefs.getBoolean(SPEAK_WORD, SettingsSnapshot().speakWord),
        speakExample = prefs.getBoolean(SPEAK_EXAMPLE, SettingsSnapshot().speakExample),
        pictureOnFront = prefs.getBoolean(PICTURE_ON_FRONT, SettingsSnapshot().pictureOnFront),
        seeded = prefs.getBoolean(SEEDED, false),
        episodesSeeded = prefs.getBoolean(EPISODES_SEEDED, false),
        language = prefs.getString(LANGUAGE, SettingsSnapshot().language) ?: SettingsSnapshot().language,
        playbackSpeed = prefs.getFloat(PLAYBACK_SPEED, SettingsSnapshot().playbackSpeed),
        deletedEpisodes = prefs.getStringSet(DELETED_EPISODES, null)?.toSet().orEmpty(),
        notificationsAsked = prefs.getBoolean(NOTIFICATIONS_ASKED, false),
        floatingSubtitles = prefs.getBoolean(FLOATING_SUBTITLES, false),
    )

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = read()
    }

    fun setNewPerDay(value: Int) = edit { putInt(NEW_PER_DAY, value.coerceIn(1, 500)) }
    fun setReviewPerDay(value: Int) = edit { putInt(REVIEW_PER_DAY, value.coerceIn(10, 2000)) }
    fun setSpeakWord(value: Boolean) = edit { putBoolean(SPEAK_WORD, value) }
    fun setSpeakExample(value: Boolean) = edit { putBoolean(SPEAK_EXAMPLE, value) }
    fun setPictureOnFront(value: Boolean) = edit { putBoolean(PICTURE_ON_FRONT, value) }
    fun markSeeded() = edit { putBoolean(SEEDED, true) }
    fun markEpisodesSeeded() = edit { putBoolean(EPISODES_SEEDED, true) }
    fun setLanguage(code: String) = edit { putString(LANGUAGE, code) }
    fun setPlaybackSpeed(speed: Float) = edit { putFloat(PLAYBACK_SPEED, speed) }
    fun markNotificationsAsked() = edit { putBoolean(NOTIFICATIONS_ASKED, true) }
    fun setFloatingSubtitles(value: Boolean) = edit { putBoolean(FLOATING_SUBTITLES, value) }
    fun rememberDeletedEpisode(key: String) = edit {
        putStringSet(DELETED_EPISODES, prefs.getStringSet(DELETED_EPISODES, null).orEmpty() + key)
    }

    /** Forgets that bundled episodes were deleted, which is what restoring them needs. */
    fun forgetDeletedEpisodes(keys: Collection<String>) = edit {
        putStringSet(DELETED_EPISODES, prefs.getStringSet(DELETED_EPISODES, null).orEmpty() - keys.toSet())
    }

    /** Languages the UI can be switched to, as language tag to native name; "" means "follow the system". */
    val languageChoices = listOf(LANGUAGE_SYSTEM to "", "zh" to "中文", "en" to "English")

    companion object {
        const val LANGUAGE_SYSTEM = "system"

        private const val NEW_PER_DAY = "new_per_day"
        private const val REVIEW_PER_DAY = "review_per_day"
        private const val SPEAK_WORD = "speak_word"
        private const val SPEAK_EXAMPLE = "speak_example"
        private const val PICTURE_ON_FRONT = "picture_on_front"
        private const val SEEDED = "seeded"
        private const val EPISODES_SEEDED = "episodes_seeded"
        private const val LANGUAGE = "language"
        private const val PLAYBACK_SPEED = "playback_speed"
        private const val DELETED_EPISODES = "deleted_episodes"
        private const val NOTIFICATIONS_ASKED = "notifications_asked"
        private const val FLOATING_SUBTITLES = "floating_subtitles"
    }
}
