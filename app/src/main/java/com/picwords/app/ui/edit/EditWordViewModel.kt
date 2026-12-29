package com.picwords.app.ui.edit

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.ImageStore
import com.picwords.app.data.ai.AiConfig
import com.picwords.app.data.ai.AiFailure
import com.picwords.app.data.ai.AiStage
import com.picwords.app.data.ai.AiStatus
import com.picwords.app.data.ai.BigModelClient
import com.picwords.app.data.ai.BigModelException
import com.picwords.app.data.ai.CardGenerator
import com.picwords.app.data.ai.ChatOptions
import com.picwords.app.data.ai.EmptyAnswerException
import com.picwords.app.data.ai.GeneratedCard
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Scheduler
import com.picwords.app.ui.common.plainExample
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What the form shows; the scheduling columns of a card are not edited here. */
data class WordDraft(
    val word: String = "",
    val phonetic: String = "",
    val level: String = "",
    val pos: String = "",
    val meaning: String = "",
    val tip: String = "",
    val example: String = "",
    val exampleZh: String = "",
    /** "file://…" once a picture is picked or generated; a bundled illustration is kept as it is. */
    val illustration: String = "",
    val deckId: Long = -1L,
)

data class EditUiState(
    val draft: WordDraft = WordDraft(),
    val decks: List<DeckEntity> = emptyList(),
    /** The card being edited, or null when adding a word. */
    val original: CardEntity? = null,
    /** The draft as it was first loaded, to tell whether anything was changed. */
    val initial: WordDraft = WordDraft(),
    val wordError: Boolean = false,
    val meaningError: Boolean = false,
    val aiStatus: AiStatus = AiStatus.Idle,
) {
    val dirty: Boolean get() = draft != initial
    val generating: Boolean get() = aiStatus is AiStatus.Working
}

/**
 * Handles both adding a word and editing an existing one; a `cardId` below zero means add. When adding,
 * [initialWord] is a word to start from, as one tapped in the subtitles of an episode.
 */
class EditWordViewModel(
    private val container: AppContainer,
    private val cardId: Long,
    private val preferredDeckId: Long,
    initialWord: String = "",
) : ViewModel() {
    private val repo = container.repository
    private val ai = container.ai

    private val _ui = MutableStateFlow(EditUiState())
    val ui: StateFlow<EditUiState> = _ui.asStateFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emitted once after a successful save, so the screen can close itself. */
    val saved: SharedFlow<Unit> = _saved.asSharedFlow()

    /** Pictures copied into app storage by this form; they are deleted again if the word is never saved. */
    private val importedHere = ArrayList<String>()

    init {
        viewModelScope.launch {
            val decks = repo.getAllDecks()
            val original = if (cardId > 0) repo.getCard(cardId) else null
            val draft = original?.toDraft()
                ?: WordDraft(
                    word = initialWord,
                    deckId = decks.firstOrNull { it.id == preferredDeckId }?.id ?: decks.firstOrNull()?.id ?: -1L,
                )
            _ui.update { it.copy(draft = draft, decks = decks, original = original, initial = draft) }
        }
    }

    fun update(change: WordDraft.() -> WordDraft) = _ui.update { state ->
        val draft = state.draft.change()
        state.copy(
            draft = draft,
            wordError = state.wordError && draft.word.isNotBlank(),
            meaningError = state.meaningError && draft.meaning.isNotBlank(),
            // "Enter the word first" goes away by itself once there is a word.
            aiStatus = if (state.aiStatus == AiStatus.NeedWord && draft.word.isNotBlank()) AiStatus.Idle else state.aiStatus,
        )
    }

    fun pickPicture(context: Context, uri: Uri, onError: () -> Unit) = viewModelScope.launch {
        val stored = runCatching { ImageStore.import(context.applicationContext, uri) }.getOrNull()
        if (stored == null) {
            onError()
        } else {
            importedHere.add(stored)
            update { copy(illustration = stored) }
        }
    }

    fun removePicture() = update { copy(illustration = "") }

    /**
     * Fills the blank fields of the form from a card GLM writes for the word, then, if the settings ask for it,
     * an illustration for it. Nothing the user already typed is replaced.
     */
    fun generateWithAi(context: Context) {
        if (_ui.value.generating) return
        val config = ai.state.value
        if (!config.isConfigured) {
            setAiStatus(AiStatus.NeedKey)
            return
        }
        val word = _ui.value.draft.word.trim()
        if (word.isBlank()) {
            setAiStatus(AiStatus.NeedWord)
            return
        }
        val appContext = context.applicationContext
        val client = config.newClient()
        val textModel = config.textModel.ifBlank { AiConfig.DEFAULT_TEXT_MODEL }
        val imageModel = config.imageModel.ifBlank { AiConfig.DEFAULT_IMAGE_MODEL }
        setAiStatus(AiStatus.Working(AiStage.TEXT, textModel))

        viewModelScope.launch {
            try {
                val options = ChatOptions(model = textModel, effort = config.effort)
                val card = CardGenerator.parse(client.chat(CardGenerator.SYSTEM_PROMPT, CardGenerator.userPrompt(word), options))
                update { fillBlanks(card) }
                var imageFailure: AiStatus.Done = AiStatus.Done()
                if (config.generateImage && _ui.value.draft.illustration.isBlank()) {
                    setAiStatus(AiStatus.Working(AiStage.IMAGE, imageModel))
                    imageFailure = generateIllustration(appContext, client, card, imageModel)
                }
                setAiStatus(imageFailure)
            } catch (e: CardGenerator.ParseException) {
                setAiStatus(AiStatus.Failed(AiFailure.PARSE))
            } catch (e: EmptyAnswerException) {
                setAiStatus(AiStatus.Failed(AiFailure.TRUNCATED))
            } catch (e: BigModelException) {
                setAiStatus(AiStatus.Failed(AiFailure.API, e.message))
            } catch (e: IOException) {
                setAiStatus(AiStatus.Failed(AiFailure.NETWORK))
            }
        }
    }

    fun dismissAiStatus() = setAiStatus(AiStatus.Idle)

    /** Draws the card's illustration and stores it; a failure here is reported but does not undo the text. */
    private suspend fun generateIllustration(
        context: Context,
        client: BigModelClient,
        card: GeneratedCard,
        imageModel: String,
    ): AiStatus.Done = try {
        val url = client.generateImageUrl(CardGenerator.illustrationPrompt(card), imageModel, IMAGE_SIZE)
        val stored = ImageStore.importBytes(context, client.download(url))
        importedHere.add(stored)
        update { copy(illustration = stored) }
        AiStatus.Done()
    } catch (e: BigModelException) {
        AiStatus.Done(AiFailure.API, e.message)
    } catch (e: IOException) {
        AiStatus.Done(AiFailure.NETWORK)
    }

    private fun setAiStatus(status: AiStatus) = _ui.update { it.copy(aiStatus = status) }

    /** Validates the form and writes the card; closes nothing by itself, see [saved]. */
    fun save(context: Context) {
        val state = _ui.value
        val draft = state.draft
        val wordOk = draft.word.isNotBlank()
        val meaningOk = draft.meaning.isNotBlank()
        if (!wordOk || !meaningOk) {
            _ui.update { it.copy(wordError = !wordOk, meaningError = !meaningOk) }
            return
        }
        viewModelScope.launch {
            val clean = draft.copy(word = draft.word.trim(), meaning = draft.meaning.trim())
            val existing = state.original
            var card = existing?.fromDraft(clean) ?: CardEntity(
                deckId = clean.deckId,
                word = clean.word,
                sortKey = repo.getCardsOfDeck(clean.deckId).size,
                state = CardState.NEW,
                ease = Scheduler.START_EASE,
            ).fromDraft(clean)
            if (existing != null) {
                // The sentence itself was not edited, so keep the way it marks the target word.
                if (clean.example.trim() == plainExample(existing.example)) card = card.copy(example = existing.example)
                // A replaced custom picture is no longer shown anywhere.
                if (existing.illustration != clean.illustration) ImageStore.deleteStored(context, existing.illustration)
            }
            repo.saveCard(card)
            importedHere.clear()
            _saved.emit(Unit)
        }
    }

    /** Deletes pictures picked or generated in this form when the user leaves without saving. */
    fun discard(context: Context) {
        importedHere.forEach { ImageStore.deleteStored(context, it) }
        importedHere.clear()
    }

    private fun WordDraft.fillBlanks(card: GeneratedCard) = copy(
        phonetic = phonetic.ifBlank { card.phonetic },
        pos = pos.ifBlank { card.pos },
        level = level.ifBlank { card.level },
        meaning = meaning.ifBlank { card.meaning },
        tip = tip.ifBlank { card.tip },
        example = example.ifBlank { card.example },
        exampleZh = exampleZh.ifBlank { card.exampleZh },
    )

    private fun CardEntity.toDraft() = WordDraft(
        word = word, phonetic = phonetic, level = level, pos = pos, meaning = meaning, tip = tip,
        // The form shows the sentence as plain text; the word is highlighted automatically when it is shown.
        example = plainExample(example), exampleZh = exampleZh, illustration = illustration, deckId = deckId,
    )

    private fun CardEntity.fromDraft(d: WordDraft) = copy(
        deckId = d.deckId, word = d.word, phonetic = d.phonetic, level = d.level, pos = d.pos, meaning = d.meaning,
        tip = d.tip, example = d.example, exampleZh = d.exampleZh, illustration = d.illustration,
    )

    private companion object {
        const val IMAGE_SIZE = "1024x1024"
    }
}
