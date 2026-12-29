package com.picwords.app.ui.decks

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.DeckOverview
import com.picwords.app.data.ImageStore
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.DeckEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A deck row: its counts, how many cards it holds in total and up to four pictures for its cover. */
data class DeckUi(
    val overview: DeckOverview,
    val totalCount: Int,
    val covers: List<CardEntity>,
)

data class DecksUiState(
    val decks: List<DeckUi> = emptyList(),
    /** Null until the database has answered, then whether the bundled vocabulary has been imported. */
    val seeded: Boolean? = null,
    val studiedToday: Int = 0,
    val timeTodayMs: Long = 0L,
) {
    val dueToday: Int get() = decks.sumOf { it.overview.dueToday }
    val firstDeckId: Long get() = decks.firstOrNull()?.overview?.deck?.id ?: -1L
}

class DeckListViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settings = container.settings

    val uiState: StateFlow<DecksUiState> = combine(
        repo.decks,
        repo.cards,
        repo.observeLogsSince(repo.todayStart()),
        settings.state,
    ) { decks, cards, logs, cfg ->
        val covers = cards.filter { it.illustration.isNotBlank() }.groupBy { it.deckId }.mapValues { (_, v) -> v.take(4) }
        DecksUiState(
            decks = decks.map { DeckUi(it, cards.count { c -> c.deckId == it.deck.id }, covers[it.deck.id].orEmpty()) },
            seeded = cfg.seeded,
            studiedToday = logs.size,
            timeTodayMs = logs.sumOf { it.timeMs },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DecksUiState())

    fun createDeck(name: String) = viewModelScope.launch { repo.createDeck(name) }
    fun renameDeck(deckId: Long, name: String) = viewModelScope.launch { repo.renameDeck(deckId, name) }
    fun resetDeck(deckId: Long) = viewModelScope.launch { repo.resetDeck(deckId) }

    fun deleteDeck(context: Context, deckId: Long) = viewModelScope.launch {
        repo.getCardsOfDeck(deckId).forEach { ImageStore.deleteStored(context, it.illustration) }
        repo.deleteDeck(deckId)
    }

    /** Brings back bundled decks that were deleted. */
    fun importBundled(context: Context) = viewModelScope.launch { repo.seedBundled(context, onlyOnce = false) }
}
