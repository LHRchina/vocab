package com.picwords.app.ui.detail

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.ImageStore
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.db.CardEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CardDetailUiState(val card: CardEntity? = null, val deckName: String = "")

class CardDetailViewModel(private val container: AppContainer, private val cardId: Long) : ViewModel() {
    private val repo = container.repository

    val ui: StateFlow<CardDetailUiState> = combine(repo.observeCard(cardId), repo.decksList) { card, decks ->
        CardDetailUiState(card, decks.firstOrNull { it.id == card?.deckId }?.name.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardDetailUiState())

    private val _exampleLine = MutableStateFlow<StudyRepository.ExampleLine?>(null)

    /** The episode line the example sentence comes from, once it has been looked for. */
    val exampleLine: StateFlow<StudyRepository.ExampleLine?> = _exampleLine.asStateFlow()

    init {
        viewModelScope.launch {
            val card = ui.map { it.card }.firstOrNull { it != null } ?: return@launch
            if (card.example.isBlank()) return@launch
            val deckKey = repo.getAllDecks().firstOrNull { it.id == card.deckId }?.builtinKey
            _exampleLine.value = repo.findExampleLine(card.example, deckKey)
        }
    }

    fun toggleStar() = viewModelScope.launch {
        val card = ui.value.card ?: return@launch
        repo.setStarred(card.id, !card.starred)
    }

    fun reset() = viewModelScope.launch { repo.resetCard(cardId) }

    fun delete(context: Context) = viewModelScope.launch {
        repo.getCard(cardId)?.let { ImageStore.deleteStored(context, it.illustration) }
        repo.deleteCard(cardId)
    }

    /** Copies a picked picture into app storage and uses it as the card's illustration. */
    fun changePicture(context: Context, uri: Uri, onError: () -> Unit) = viewModelScope.launch {
        val stored = runCatching { ImageStore.import(context.applicationContext, uri) }.getOrNull()
        if (stored == null) {
            onError()
            return@launch
        }
        repo.getCard(cardId)?.let { ImageStore.deleteStored(context, it.illustration) }
        repo.setIllustration(cardId, stored)
    }

    fun removePicture(context: Context) = viewModelScope.launch {
        repo.getCard(cardId)?.let { ImageStore.deleteStored(context, it.illustration) }
        repo.setIllustration(cardId, "")
    }
}
