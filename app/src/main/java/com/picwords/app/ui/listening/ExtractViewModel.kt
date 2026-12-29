package com.picwords.app.ui.listening

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.ImageStore
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.ai.AiConfig
import com.picwords.app.data.ai.AiFailure
import com.picwords.app.data.ai.BigModelException
import com.picwords.app.data.ai.CardGenerator
import com.picwords.app.data.ai.ChatOptions
import com.picwords.app.data.ai.EmptyAnswerException
import com.picwords.app.data.ai.ExtractedWord
import com.picwords.app.data.ai.GeneratedCard
import com.picwords.app.data.ai.WordExtractor
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.data.db.EpisodeEntity
import com.picwords.app.data.words.WordForms
import com.picwords.app.data.words.WordIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** One entry of the list: a word and the card GLM wrote for it, which is still being written while [pending]. */
data class ExtractWord(
    val word: String,
    val card: GeneratedCard? = null,
    /** Typed by the user rather than picked out of the subtitles. */
    val manual: Boolean = false,
    val picked: Boolean = true,
    val pending: Boolean = false,
    /** GLM could not write the card; it can be asked again. */
    val failed: Boolean = false,
)

enum class ExtractStep { IDLE, WORKING, READY, FAILED, ADDED }

/** What the extraction sheet shows. [ExtractStep.READY] lists the words to pick from; [ExtractStep.ADDED] tells what was added. */
data class ExtractUiState(
    /** The lowest CEFR level asked for; see [WordExtractor.LEVELS]. */
    val level: String = WordExtractor.DEFAULT_LEVEL,
    /** The deck the words go to; null for a new deck named after the episode. */
    val deckId: Long? = null,
    val decks: List<DeckEntity> = emptyList(),
    val step: ExtractStep = ExtractStep.IDLE,
    /** Why the last request failed, when it did; [needsKey] when it could not be made at all. */
    val failure: AiFailure? = null,
    val failureDetail: String? = null,
    val needsKey: Boolean = false,
    val words: List<ExtractWord> = emptyList(),
    /** How many of the words GLM listed are on a card already; those are left out of [words]. */
    val knownCount: Int = 0,
    val typed: String = "",
    /** The typed word is on the list or on a card already, so it was not taken. */
    val typedExists: Boolean = false,
    val added: StudyRepository.AddedWords? = null,
    /** How many of the added cards have their illustration; null while none are being drawn. */
    val imagesDone: Int? = null,
) {
    val pickedCount: Int get() = words.count { it.picked && it.card != null }
    val allPicked: Boolean get() = words.isNotEmpty() && words.all { it.picked }
    val writing: Boolean get() = words.any { it.pending }
    val settled: Boolean get() = step == ExtractStep.WORKING || step == ExtractStep.ADDED
}

/**
 * Picks the words worth learning out of an episode's subtitles with GLM, lets the user choose among them and
 * add their own, and puts the chosen ones on cards in a deck.
 */
class ExtractViewModel(private val container: AppContainer, private val episodeId: Long) : ViewModel() {
    private val repo = container.repository
    private val ai = container.ai

    private val _ui = MutableStateFlow(ExtractUiState())
    val ui: StateFlow<ExtractUiState> = _ui.asStateFlow()

    private var episode: EpisodeEntity? = null
    private var lines: List<String> = emptyList()
    private var index = WordIndex(emptyList())
    private var known: List<String> = emptyList()
    private var images: Job? = null

    init {
        viewModelScope.launch {
            episode = repo.observeEpisode(episodeId).first()
            lines = repo.observeCues(episodeId).first().map { it.text }
            repo.decksList.collect { decks ->
                _ui.update { it.copy(decks = decks, deckId = it.deckId?.takeIf { id -> decks.any { d -> d.id == id } } ?: defaultDeck(decks)) }
            }
        }
        viewModelScope.launch {
            repo.cards.collect { cards ->
                index = WordIndex(cards)
                known = cards.map { it.word }
            }
        }
    }

    /** The sheet was opened: one that had added its words starts over, since those words are on cards now. */
    fun onOpened() {
        if (_ui.value.step == ExtractStep.ADDED) _ui.update { ExtractUiState(level = it.level, decks = it.decks, deckId = defaultDeck(it.decks)) }
    }

    /** Another level means another look through the subtitles; the words typed by the user are kept. */
    fun setLevel(level: String) = _ui.update {
        it.copy(level = level, knownCount = 0, failure = null, failureDetail = null, needsKey = false, typedExists = false,
            step = if (it.settled) it.step else ExtractStep.IDLE)
    }

    fun setDeck(deckId: Long?) = _ui.update { it.copy(deckId = deckId) }

    fun setTyped(text: String) = _ui.update { it.copy(typed = text, typedExists = false) }

    /** Has GLM read the subtitles and list the words of the chosen level that are not on a card yet. */
    fun extract() {
        if (_ui.value.step == ExtractStep.WORKING) return
        val config = ai.state.value
        if (!config.isConfigured) return fail(ExtractStep.FAILED, needsKey = true)
        val level = _ui.value.level
        _ui.update { it.copy(step = ExtractStep.WORKING, failure = null, failureDetail = null, needsKey = false) }
        viewModelScope.launch {
            try {
                val answer = config.newClient().chat(
                    WordExtractor.SYSTEM_PROMPT,
                    WordExtractor.extractionPrompt(level, known, lines.joinToString("\n")),
                    ChatOptions(model = model(config), effort = WordExtractor.EFFORT, maxTokens = WordExtractor.MAX_TOKENS),
                )
                show(WordExtractor.parse(answer, level))
            } catch (e: CardGenerator.ParseException) {
                fail(ExtractStep.FAILED, AiFailure.PARSE)
            } catch (e: EmptyAnswerException) {
                fail(ExtractStep.FAILED, AiFailure.TRUNCATED)
            } catch (e: BigModelException) {
                fail(ExtractStep.FAILED, AiFailure.API, e.message)
            } catch (e: IOException) {
                fail(ExtractStep.FAILED, AiFailure.NETWORK)
            }
        }
    }

    /** Adds a word the user typed, which GLM writes the card for while it is on the list. */
    fun addTyped() {
        val word = WordForms.words(_ui.value.typed).joinToString(" ")
        if (word.isEmpty()) return
        if (onList(word) || index.lookup(word) != null) {
            _ui.update { it.copy(typedExists = true) }
            return
        }
        val config = ai.state.value
        if (!config.isConfigured) return fail(needsKey = true)
        _ui.update {
            it.copy(typed = "", typedExists = false, failure = null, failureDetail = null, needsKey = false,
                words = it.words + ExtractWord(word, manual = true, pending = true))
        }
        write(word, config)
    }

    fun retry(entry: ExtractWord) {
        val config = ai.state.value
        if (!config.isConfigured) return fail(needsKey = true)
        _ui.update { state ->
            state.copy(failure = null, failureDetail = null, needsKey = false,
                words = state.words.map { if (it === entry) it.copy(pending = true, failed = false) else it })
        }
        write(entry.word, config)
    }

    fun remove(entry: ExtractWord) = _ui.update { it.copy(words = it.words - entry) }

    fun toggle(entry: ExtractWord) = _ui.update { it.copy(words = it.words.map { word -> if (word === entry) word.copy(picked = !word.picked) else word }) }

    fun pickAll(picked: Boolean) = _ui.update { it.copy(words = it.words.map { word -> if (word.card != null) word.copy(picked = picked) else word }) }

    /** Puts the picked words on new cards in the deck, making the deck when there is none yet. */
    fun addToDeck(newDeckName: String) {
        val state = _ui.value
        if (state.step != ExtractStep.READY || state.writing) return
        val picked = state.words.mapNotNull { word -> word.card?.takeIf { word.picked }?.let { ExtractedWord(word.word, it) } }
        if (picked.isEmpty()) return
        viewModelScope.launch {
            val added = repo.addWords(state.deckId, newDeckName, picked)
            // An episode with a deck of its own keeps that one; any other is tied to the deck from now on.
            if (episode?.deckKey == null) {
                repo.setEpisodeDeck(episodeId, added.deckId)
                episode = episode?.copy(deckId = added.deckId)
            }
            _ui.update { it.copy(step = ExtractStep.ADDED, added = added, deckId = added.deckId) }
            drawIllustrations(added)
        }
    }

    /** Leaves the cards without the illustrations that are still to be drawn. */
    fun skipImages() {
        images?.cancel()
        images = null
        _ui.update { it.copy(imagesDone = null) }
    }

    /** Has GLM write the card of a word the user chose, quoting the lines of the subtitles it appears in. */
    private fun write(word: String, config: AiConfig) {
        viewModelScope.launch {
            try {
                val answer = config.newClient().chat(
                    WordExtractor.SYSTEM_PROMPT,
                    WordExtractor.describePrompt(listOf(word), WordExtractor.context(listOf(word), lines)),
                    ChatOptions(model = model(config), effort = WordExtractor.EFFORT, maxTokens = MAX_CARD_TOKENS),
                )
                val written = WordExtractor.parse(answer).firstOrNull() ?: throw CardGenerator.ParseException(IllegalStateException("no word"))
                // The word stays as the user wrote it, so the example is marked for that form.
                val card = written.card.copy(example = WordExtractor.markTarget(word, written.card.example))
                _ui.update { state ->
                    state.copy(words = state.words.map { if (it.word == word && it.pending) it.copy(card = card, pending = false) else it })
                }
            } catch (e: CardGenerator.ParseException) {
                failed(word, AiFailure.PARSE)
            } catch (e: EmptyAnswerException) {
                failed(word, AiFailure.TRUNCATED)
            } catch (e: BigModelException) {
                failed(word, AiFailure.API, e.message)
            } catch (e: IOException) {
                failed(word, AiFailure.NETWORK)
            }
        }
    }

    /** The episode's own deck, or the one its words went to last time; null for a new deck. */
    private fun defaultDeck(decks: List<DeckEntity>): Long? {
        val own = episode ?: return null
        return own.deckKey?.let { key -> decks.firstOrNull { it.builtinKey == key }?.id }
            ?: decks.firstOrNull { it.id == own.deckId }?.id
    }

    /** Lists the words that are not on a card yet, under the ones the user typed, which are kept. */
    private fun show(found: List<ExtractedWord>) {
        _ui.update { state ->
            val typed = state.words.filter { it.manual }
            val fresh = found.filter { word -> index.lookup(word.word) == null && typed.none { it.word.equals(word.word, ignoreCase = true) } }
            state.copy(
                step = ExtractStep.READY,
                words = typed + fresh.map { ExtractWord(it.word, it.card) },
                knownCount = found.size - fresh.size,
            )
        }
    }

    private fun onList(word: String) = _ui.value.words.any { !it.failed && it.word.equals(word, ignoreCase = true) }

    /**
     * Draws the illustration of each new card, one after another, for as long as the app runs, in a scope of
     * its own so that closing the sheet does not stop it. A card whose picture fails keeps its lettered tile.
     */
    private fun drawIllustrations(added: StudyRepository.AddedWords) {
        val config = ai.state.value
        if (!config.generateImage || added.cards.isEmpty()) return
        val client = config.newClient()
        val model = config.imageModel.ifBlank { AiConfig.DEFAULT_IMAGE_MODEL }
        images = container.appScope.launch {
            var done = 0
            _ui.update { it.copy(imagesDone = done) }
            for ((id, word) in added.cards) {
                try {
                    val url = client.generateImageUrl(CardGenerator.illustrationPrompt(word.card), model, IMAGE_SIZE)
                    repo.setIllustration(id, ImageStore.importBytes(container.appContext, client.download(url)))
                } catch (e: IOException) {
                    // The lettered tile stays on this card.
                }
                done += 1
                _ui.update { it.copy(imagesDone = done) }
            }
        }
    }

    private fun failed(word: String, reason: AiFailure, detail: String? = null) = _ui.update {
        it.copy(
            failure = reason, failureDetail = detail,
            words = it.words.map { entry -> if (entry.word == word && entry.pending) entry.copy(pending = false, failed = true) else entry },
        )
    }

    private fun fail(step: ExtractStep? = null, reason: AiFailure? = null, detail: String? = null, needsKey: Boolean = false) = _ui.update {
        it.copy(step = step ?: it.step, failure = reason, failureDetail = detail, needsKey = needsKey)
    }

    private fun model(config: AiConfig): String = config.textModel.ifBlank { AiConfig.DEFAULT_TEXT_MODEL }

    private companion object {
        const val IMAGE_SIZE = "1024x1024"
        const val MAX_CARD_TOKENS = 4096
    }
}
