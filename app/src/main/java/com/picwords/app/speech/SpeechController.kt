package com.picwords.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** Reads words and example sentences aloud with the device's text-to-speech engine. */
class SpeechController(context: Context) {
    private val _available = MutableStateFlow(false)
    /** False until the engine is ready and reports an English voice; the UI hides its speaker buttons meanwhile. */
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private var engine: TextToSpeech? = null
    private var queuedWhileStarting: String? = null

    init {
        @Suppress("DEPRECATION")
        engine = TextToSpeech(context.applicationContext) { status ->
            val tts = engine ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            when (tts.setLanguage(Locale.US)) {
                TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> Unit
                else -> {
                    tts.setSpeechRate(SPEECH_RATE)
                    _available.value = true
                    queuedWhileStarting?.let { speak(it) }
                    queuedWhileStarting = null
                }
            }
        }
    }

    fun speak(text: String) {
        val tts = engine ?: return
        if (!_available.value) {
            queuedWhileStarting = text
            return
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "picwords-${System.nanoTime()}")
    }

    fun stop() {
        engine?.stop()
    }

    private companion object {
        const val SPEECH_RATE = 0.9f
    }
}
