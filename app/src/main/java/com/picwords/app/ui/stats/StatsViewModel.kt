package com.picwords.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.data.db.ReviewLogEntity
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Rating
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Reviews on one collection day; `day` is that day's date (the collection day starts at 4am). */
data class DayCount(val day: LocalDate, val count: Int)

data class DeckProgressRow(val name: String, val new: Int, val learning: Int, val young: Int, val mature: Int)

data class StatsUiState(
    val reviewedToday: Int = 0,
    val againToday: Int = 0,
    /** Share of today's answers that were Good or Easy; null before the first answer of the day. */
    val retentionPercent: Int? = null,
    val timeTodayMs: Long = 0L,
    val days: List<DayCount> = emptyList(),
    val decks: List<DeckProgressRow> = emptyList(),
)

class StatsViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val scheduler = container.scheduler

    val ui: StateFlow<StatsUiState> = combine(
        repo.observeLogsSince(repo.todayStart() - Duration.ofDays((CHART_DAYS - 1).toLong()).toMillis()),
        repo.cards,
        repo.decksList,
    ) { logs, cards, decks -> build(logs, cards, decks) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    private fun build(logs: List<ReviewLogEntity>, cards: List<CardEntity>, decks: List<DeckEntity>): StatsUiState {
        val zone = ZoneId.systemDefault()
        val todayStart = repo.todayStart()
        val firstDay = Instant.ofEpochMilli(todayStart).atZone(zone).toLocalDate().minusDays((CHART_DAYS - 1).toLong())
        val counts = IntArray(CHART_DAYS)
        for (log in logs) {
            val day = Instant.ofEpochMilli(scheduler.dayStart(log.reviewedAt, 0)).atZone(zone).toLocalDate()
            val index = ChronoUnit.DAYS.between(firstDay, day).toInt()
            if (index in counts.indices) counts[index]++
        }
        val today = logs.filter { it.reviewedAt >= todayStart }
        return StatsUiState(
            reviewedToday = today.size,
            againToday = today.count { it.rating == Rating.AGAIN.value },
            retentionPercent = today.takeIf { it.isNotEmpty() }?.let { day ->
                Math.round(100f * day.count { it.rating >= Rating.GOOD.value } / day.size)
            },
            timeTodayMs = today.sumOf { it.timeMs },
            days = counts.mapIndexed { index, count -> DayCount(firstDay.plusDays(index.toLong()), count) },
            decks = decks.map { deck ->
                val inDeck = cards.filter { it.deckId == deck.id }
                DeckProgressRow(
                    name = deck.name,
                    new = inDeck.count { it.state == CardState.NEW },
                    learning = inDeck.count { CardState.isIntraday(it.state) },
                    young = inDeck.count { it.state == CardState.REVIEW && it.intervalDays < MATURE_DAYS },
                    mature = inDeck.count { it.state == CardState.REVIEW && it.intervalDays >= MATURE_DAYS },
                )
            },
        )
    }

    private companion object {
        const val CHART_DAYS = 14

        /** A review card counts as mature once its interval reaches this many days, as in Anki. */
        const val MATURE_DAYS = 21
    }
}
