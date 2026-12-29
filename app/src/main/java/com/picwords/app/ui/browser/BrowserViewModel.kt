package com.picwords.app.ui.browser

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.R
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.sched.CardState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class StateFilter(@get:StringRes val label: Int) {
    ALL(R.string.state_all),
    NEW(R.string.state_new),
    LEARNING(R.string.state_learning),
    REVIEW(R.string.state_review),
    STARRED(R.string.state_starred),
}

private data class Filters(
    val query: String = "",
    val deckId: Long? = null,
    val state: StateFilter = StateFilter.ALL,
)

data class BrowserUiState(
    val query: String = "",
    val deckId: Long? = null,
    val state: StateFilter = StateFilter.ALL,
    val decks: List<DeckEntity> = emptyList(),
    val cards: List<CardEntity> = emptyList(),
)

/** Every card, narrowed by a text search, a deck and a learning state. */
class BrowserViewModel(container: AppContainer, deckId: Long = -1L) : ViewModel() {
    private val repo = container.repository
    // A positive deck id opens the browser on that deck alone.
    private val filters = MutableStateFlow(Filters(deckId = if (deckId > 0L) deckId else null))

    val ui: StateFlow<BrowserUiState> = combine(repo.cards, repo.decksList, filters) { cards, decks, f ->
        val needle = f.query.trim().lowercase()
        val matching = cards.filter { card ->
            val inDeck = f.deckId == null || card.deckId == f.deckId
            val inState = when (f.state) {
                StateFilter.ALL -> true
                StateFilter.NEW -> card.state == CardState.NEW
                StateFilter.LEARNING -> CardState.isIntraday(card.state)
                StateFilter.REVIEW -> card.state == CardState.REVIEW
                StateFilter.STARRED -> card.starred
            }
            val matches = needle.isBlank() || listOf(card.word, card.meaning, card.example, card.exampleZh)
                .any { it.lowercase().contains(needle) }
            inDeck && inState && matches
        }
        BrowserUiState(f.query, f.deckId, f.state, decks, matching)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowserUiState())

    fun setQuery(query: String) = filters.update { it.copy(query = query) }
    fun setDeck(deckId: Long?) = filters.update { it.copy(deckId = deckId) }
    fun setState(state: StateFilter) = filters.update { it.copy(state = state) }
}
