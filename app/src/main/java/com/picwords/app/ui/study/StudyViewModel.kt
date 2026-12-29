package com.picwords.app.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.schedState
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Rating
import com.picwords.app.sched.Schedule
import com.picwords.app.ui.common.plainExample
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface StudyStep {
    data object Loading : StudyStep
    data class Question(val card: CardEntity, val showPicture: Boolean) : StudyStep
    data class Answer(val card: CardEntity, val options: List<Pair<Rating, Schedule>>) : StudyStep
    data class Waiting(val secondsLeft: Long) : StudyStep
    /**
     * `emptyDeck` is true when the session ended without anything to show. `waitingCount` is how many learning
     * cards are still waiting for a later step when the user leaves before they come back.
     */
    data class Finished(val emptyDeck: Boolean, val waitingCount: Int = 0) : StudyStep
}

/** Cards still to come in this session, by queue. */
data class SessionCounts(val new: Int = 0, val learn: Int = 0, val due: Int = 0)

data class StudyUiState(
    val deckName: String = "",
    val step: StudyStep = StudyStep.Loading,
    val counts: SessionCounts = SessionCounts(),
    val canUndo: Boolean = false,
    val studied: Int = 0,
    val again: Int = 0,
    val elapsedMs: Long = 0L,
)

/**
 * One study session. Cards flow through two queues: [upcoming] holds reviews and new cards in order, while
 * cards in a timed learning step wait in [waiting] until they are due and then jump to the front.
 */
class StudyViewModel(private val container: AppContainer, private val deckId: Long) : ViewModel() {
    private val repo = container.repository
    private val scheduler = container.scheduler
    private val settings = container.settings
    private val speech = container.speech

    private val _ui = MutableStateFlow(StudyUiState())
    val ui: StateFlow<StudyUiState> = _ui.asStateFlow()

    private val upcoming = ArrayDeque<CardEntity>()
    private val waiting = ArrayList<CardEntity>()
    private var current: CardEntity? = null
    private var shownAt = 0L
    private val undoRecords = ArrayDeque<UndoRecord>()
    private var ticker: Job? = null
    private val sessionStart = repo.now()

    private data class UndoRecord(val cardBefore: CardEntity, val logId: Long, val rating: Rating)

    init {
        viewModelScope.launch {
            val now = repo.now()
            _ui.update { it.copy(deckName = repo.getDeck(deckId)?.name.orEmpty()) }
            for (card in repo.buildQueue(deckId)) {
                // Learning cards that are already due go straight to the front; the rest wait for their step.
                if (CardState.isIntraday(card.state) && card.dueAt > now) waiting.add(card) else upcoming.addLast(card)
            }
            if (upcoming.isEmpty() && waiting.isEmpty()) {
                _ui.update { it.copy(step = StudyStep.Finished(emptyDeck = true)) }
            } else {
                advance()
            }
        }
    }

    /** Turns the question over and works out what each answer button will do. */
    fun reveal() {
        val card = current ?: return
        val now = repo.now()
        val options = Rating.entries.map { it to scheduler.schedule(card.schedState, it, now) }
        _ui.update { it.copy(step = StudyStep.Answer(card, options)) }
        if (settings.state.value.speakExample && card.example.isNotBlank()) speech.speak(plainExample(card.example))
    }

    fun answer(rating: Rating) {
        val card = current ?: return
        val timeMs = (repo.now() - shownAt).coerceAtLeast(0)
        // Cleared first so a double tap cannot answer twice.
        current = null
        viewModelScope.launch {
            val result = repo.answer(card, rating, timeMs)
            undoRecords.addLast(UndoRecord(card, result.logId, rating))
            while (undoRecords.size > MAX_UNDO) undoRecords.removeFirst()
            if (CardState.isIntraday(result.schedule.state)) waiting.add(result.card)
            _ui.update {
                it.copy(
                    studied = it.studied + 1,
                    again = it.again + if (rating == Rating.AGAIN) 1 else 0,
                    canUndo = true,
                )
            }
            advance()
        }
    }

    /** Restores the last answered card and shows its question again. */
    fun undo() {
        val record = undoRecords.removeLastOrNull() ?: return
        viewModelScope.launch {
            repo.undo(record.cardBefore, record.logId)
            waiting.removeAll { it.id == record.cardBefore.id }
            // The card that was on screen goes back in front of the queue, just behind the restored one.
            current?.let { upcoming.addFirst(it) }
            current = null
            promoteDue(repo.now())
            upcoming.addFirst(record.cardBefore)
            _ui.update {
                it.copy(
                    studied = (it.studied - 1).coerceAtLeast(0),
                    again = (it.again - if (record.rating == Rating.AGAIN) 1 else 0).coerceAtLeast(0),
                    canUndo = undoRecords.isNotEmpty(),
                )
            }
            upcoming.removeFirstOrNull()?.let { show(it) }
        }
    }

    fun toggleStar() {
        val card = current ?: return
        val starred = !card.starred
        current = card.copy(starred = starred)
        _ui.update { state ->
            state.copy(
                step = when (val step = state.step) {
                    is StudyStep.Question -> step.copy(card = step.card.copy(starred = starred))
                    is StudyStep.Answer -> step.copy(card = step.card.copy(starred = starred))
                    else -> step
                },
            )
        }
        viewModelScope.launch { repo.setStarred(card.id, starred) }
    }

    /** Leaves the session while learning cards are still waiting for their step. */
    fun finishEarly() = finish()

    override fun onCleared() {
        ticker?.cancel()
        speech.stop()
    }

    private fun advance() {
        val now = repo.now()
        promoteDue(now)
        upcoming.removeFirstOrNull()?.let { show(it); return }
        val nextDue = waiting.minOfOrNull { it.dueAt }
        if (nextDue == null || nextDue - now > MAX_WAIT_MS) {
            finish()
            return
        }
        _ui.update { it.copy(step = StudyStep.Waiting(secondsLeft(nextDue, now)), counts = counts()) }
        startTicker()
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val now = repo.now()
                val nextDue = waiting.minOfOrNull { it.dueAt }
                if (nextDue == null || nextDue - now > MAX_WAIT_MS) {
                    finish()
                    return@launch
                }
                if (nextDue <= now) {
                    promoteDue(now)
                    upcoming.removeFirstOrNull()?.let { show(it) }
                    return@launch
                }
                _ui.update { it.copy(step = StudyStep.Waiting(secondsLeft(nextDue, now))) }
            }
        }
    }

    private fun show(card: CardEntity) {
        ticker?.cancel()
        current = card
        shownAt = repo.now()
        _ui.update { it.copy(step = StudyStep.Question(card, settings.state.value.pictureOnFront), counts = counts()) }
        if (settings.state.value.speakWord) speech.speak(card.word)
    }

    private fun finish() {
        ticker?.cancel()
        current = null
        _ui.update {
            it.copy(
                step = StudyStep.Finished(emptyDeck = false, waitingCount = waiting.size),
                counts = SessionCounts(),
                elapsedMs = repo.now() - sessionStart,
            )
        }
    }

    /** Moves learning cards whose step has elapsed to the front of the queue. */
    private fun promoteDue(now: Long) {
        if (waiting.isEmpty()) return
        val due = waiting.filter { it.dueAt <= now }
        if (due.isEmpty()) return
        waiting.removeAll(due)
        due.asReversed().forEach { upcoming.addFirst(it) }
    }

    private fun counts(): SessionCounts {
        val all = upcoming + waiting + listOfNotNull(current)
        return SessionCounts(
            new = all.count { it.state == CardState.NEW },
            learn = all.count { CardState.isIntraday(it.state) },
            due = all.count { it.state == CardState.REVIEW },
        )
    }

    private fun secondsLeft(dueAt: Long, now: Long) = (dueAt - now + 999) / 1_000

    private companion object {
        const val MAX_UNDO = 20

        /** Learning cards further away than this are left for a later session instead of showing a countdown. */
        const val MAX_WAIT_MS = 15 * 60_000L
    }
}
