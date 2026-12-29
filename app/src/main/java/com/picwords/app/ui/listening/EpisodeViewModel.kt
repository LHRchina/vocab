package com.picwords.app.ui.listening

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.ai.AiConfig
import com.picwords.app.data.ai.BigModelException
import com.picwords.app.data.ai.ChatOptions
import com.picwords.app.data.ai.EmptyAnswerException
import com.picwords.app.data.ai.SentenceTranslator
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.CueEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.data.db.EpisodeEntity
import com.picwords.app.data.words.Token
import com.picwords.app.data.words.WordForms
import com.picwords.app.data.words.WordIndex
import com.picwords.app.playback.PlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What the player screen shows; [current] is the line being heard, an index into [cues] or -1 before the first. */
data class EpisodeUiState(
    val episode: EpisodeEntity? = null,
    val cues: List<CueEntity> = emptyList(),
    val player: PlayerState = PlayerState(),
    val speed: Float = 1f,
    val loop: Boolean = false,
    val subtitlesHidden: Boolean = false,
    /** Set once a hidden line was tapped, until the next line begins. */
    val revealed: Boolean = false,
    val current: Int = -1,
    val translating: Boolean = false,
    val translationFailed: Boolean = false,
    val translationNeedsKey: Boolean = false,
) {
    val cue: CueEntity? get() = cues.getOrNull(current)
}

/** A word tapped in the subtitles, with its card when it has one and the line it was tapped in. */
data class Lookup(val word: String, val card: CardEntity?, val line: CueEntity?)

/**
 * Shows the episode that is playing and keeps the subtitles in step with the sound. The sound itself belongs
 * to PlaybackSession and goes on while the app is in the background; this screen stops it only when the user
 * leaves it.
 */
class EpisodeViewModel(
    private val container: AppContainer,
    private val episodeId: Long,
    /** Where to start, or a negative value to carry on from where the episode last stopped. */
    private val startAtMs: Long,
) : ViewModel() {
    private val repo = container.repository
    private val session = container.playback

    private data class Options(
        val speed: Float = 1f,
        val hidden: Boolean = false,
        val revealed: Boolean = false,
        val translating: Boolean = false,
        val translationFailed: Boolean = false,
        val translationNeedsKey: Boolean = false,
    )

    /** The sound as it is, with the heard line only while it is this episode that is loaded. */
    private data class Playing(val player: PlayerState = PlayerState(), val current: Int = -1, val loop: Boolean = false)

    private val options = MutableStateFlow(Options(speed = session.speed))
    private val episodeFlow = repo.observeEpisode(episodeId)

    private class Script(val cues: List<CueEntity>)

    private val script: StateFlow<Script?> = repo.observeCues(episodeId).map { Script(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val playing = combine(session.state, session.line, session.loop, session.episode) { player, line, loop, episode ->
        Playing(player, if (episode?.id == episodeId) line else -1, loop)
    }

    val ui: StateFlow<EpisodeUiState> = combine(episodeFlow, script, playing, options) { episode, lines, play, opt ->
        EpisodeUiState(
            episode = episode,
            cues = lines?.cues.orEmpty(),
            player = play.player,
            speed = opt.speed,
            loop = play.loop,
            subtitlesHidden = opt.hidden,
            revealed = opt.revealed,
            current = play.current,
            translating = opt.translating,
            translationFailed = opt.translationFailed,
            translationNeedsKey = opt.translationNeedsKey,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EpisodeUiState())

    /** The deck whose words come from this episode, when it has one: its bundled deck, or the one that words
     *  picked out of it were added to. */
    val deck: StateFlow<DeckEntity?> = combine(repo.decksList, episodeFlow) { decks, episode ->
        val own = episode ?: return@combine null
        own.deckKey?.let { key -> decks.firstOrNull { it.builtinKey == key } } ?: decks.firstOrNull { it.id == own.deckId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Where a word looked up here is added: the episode's deck, or else the first one. */
    val addDeckId: StateFlow<Long> = combine(repo.decksList, deck) { decks, own -> own?.id ?: decks.firstOrNull()?.id ?: -1L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), -1L)

    /** Which words are on a card, built from every card; see WordIndex. */
    val words: StateFlow<WordIndex> = repo.cards.map { WordIndex(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WordIndex(emptyList()))

    private val _lookup = MutableStateFlow<Lookup?>(null)
    val lookup: StateFlow<Lookup?> = _lookup.asStateFlow()

    init {
        viewModelScope.launch {
            val episode = episodeFlow.filterNotNull().first()
            session.open(episode, script.filterNotNull().first().cues, startAtMs)
            script.filterNotNull().collect { session.updateCues(episodeId, it.cues) }
        }
    }

    fun togglePlay() = session.toggle()

    fun seekTo(positionMs: Long) = session.seekTo(positionMs)

    /** Jumps to a line of the subtitles, which is also the line that is repeated from then on. */
    fun seekToLine(index: Int) = session.seekToLine(index)

    fun previousLine() = session.previousLine()

    fun nextLine() = session.nextLine()

    fun setSpeed(value: Float) {
        session.setSpeed(value)
        options.update { it.copy(speed = value) }
    }

    fun toggleLoop() = session.toggleLoop()

    fun toggleSubtitles() = options.update { it.copy(hidden = !it.hidden, revealed = false) }

    fun reveal() = options.update { it.copy(revealed = true) }

    /** The heard line changed: a revealed line hides again and an earlier translation error goes away. */
    fun lineChanged() = options.update { it.copy(revealed = false, translationFailed = false) }

    /** Silences the episode while something else is looked at, such as a word's card. */
    fun pause() = session.pause()

    /** The user leaves the screen, which is the only thing that ends the sound for good. */
    fun close() = session.close()

    /** Opens a word: playback stops, and the word is matched with its card if it has one. */
    fun lookUp(token: Token) {
        session.pause()
        val word = WordForms.form(token.text) ?: return
        _lookup.value = Lookup(word, token.card ?: words.value.lookup(word), ui.value.cue)
    }

    fun dismissLookup() {
        _lookup.value = null
    }

    /** Asks GLM for the Chinese translation of a line and keeps it with the line. */
    fun translate(cue: CueEntity) {
        if (cue.id <= 0L || cue.translation.isNotBlank() || options.value.translating) return
        val config = container.ai.state.value
        if (!config.isConfigured) {
            options.update { it.copy(translationNeedsKey = true) }
            return
        }
        options.update { it.copy(translating = true, translationNeedsKey = false, translationFailed = false) }
        val client = config.newClient()
        viewModelScope.launch {
            try {
                val answer = client.chat(
                    SentenceTranslator.SYSTEM_PROMPT,
                    cue.text,
                    ChatOptions(
                        model = config.textModel.ifBlank { AiConfig.DEFAULT_TEXT_MODEL },
                        effort = SentenceTranslator.EFFORT,
                        jsonResponse = false,
                        maxTokens = MAX_TRANSLATION_TOKENS,
                    ),
                )
                val text = SentenceTranslator.clean(answer)
                if (text.isBlank()) throw EmptyAnswerException()
                repo.setCueTranslation(cue.id, text)
                options.update { it.copy(translating = false) }
            } catch (e: EmptyAnswerException) {
                options.update { it.copy(translating = false, translationFailed = true) }
            } catch (e: BigModelException) {
                options.update { it.copy(translating = false, translationFailed = true) }
            } catch (e: IOException) {
                options.update { it.copy(translating = false, translationFailed = true) }
            }
        }
    }

    companion object {
        val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val MIN_SPEED: Float get() = SPEEDS.first()
        val MAX_SPEED: Float get() = SPEEDS.last()

        /** "1×", "0.75×": no trailing zeros. */
        fun speedLabel(speed: Float): String {
            val whole = if (speed == kotlin.math.floor(speed)) speed.toInt().toString() else speed.toString()
            return whole + "×"
        }

        private const val MAX_TRANSLATION_TOKENS = 2048
    }
}
