package com.picwords.app.ui.listening

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.data.db.EpisodeEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** An episode as the list shows it, with the deck its words are collected in when there is one. */
data class EpisodeUi(val episode: EpisodeEntity, val lineCount: Int, val deck: DeckEntity?)

data class ListeningUiState(
    val episodes: List<EpisodeUi> = emptyList(),
    /** False until the bundled episodes have been imported, which the first start does in the background. */
    val seeded: Boolean = false,
)

class ListeningViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository

    val ui: StateFlow<ListeningUiState> = combine(repo.episodes, repo.cueCounts, repo.decksList, container.settings.state) {
        episodes, counts, decks, cfg ->
        val lines = counts.associate { it.episodeId to it.lineCount }
        ListeningUiState(
            episodes = episodes.map { episode ->
                EpisodeUi(
                    episode,
                    lines[episode.id] ?: 0,
                    episode.deckKey?.let { key -> decks.firstOrNull { it.builtinKey == key } } ?: decks.firstOrNull { it.id == episode.deckId },
                )
            },
            seeded = cfg.episodesSeeded,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningUiState())

    fun delete(episode: EpisodeEntity) = viewModelScope.launch { repo.deleteEpisode(episode) }

    /** Brings back bundled episodes that were deleted. */
    fun restoreBundled(context: Context) = viewModelScope.launch {
        repo.seedEpisodes(context.applicationContext, restore = true)
    }
}
