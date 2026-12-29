package com.picwords.app.sched

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.random.Random

/** The four answer buttons, in the order Anki shows them. */
enum class Rating(val value: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

object CardState {
    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3

    /** Cards in a timed learning step come back within the same study session. */
    fun isIntraday(state: Int) = state == LEARNING || state == RELEARNING
}

/** The scheduling columns of a card. */
data class SchedState(
    val state: Int,
    val step: Int,
    val intervalDays: Int,
    val ease: Float,
    val lapses: Int,
    val reps: Int,
)

/** What a single answer does to a card. */
data class Schedule(
    val state: Int,
    val step: Int,
    val intervalDays: Int,
    val ease: Float,
    val lapses: Int,
    val reps: Int,
    /** Epoch milliseconds at which the card becomes due again. */
    val dueAt: Long,
    /** Minutes until `dueAt` while the card is in a timed learning step, otherwise 0. */
    val stepMinutes: Double,
    /** Calendar days until `dueAt` for graduated cards, otherwise 0. */
    val days: Int,
)

/**
 * Spaced repetition with Anki's default parameters: learning steps 1m/10m, graduating interval 1 day,
 * easy interval 4 days, starting ease 2.5, easy bonus 1.3, hard interval 120%, lapse interval 0% and a
 * 4am day rollover. Intervals are aligned to collection days so cards stay due for the whole day.
 */
class Scheduler(
    private val learningStepsMin: IntArray = intArrayOf(1, 10),
    private val relearningStepsMin: IntArray = intArrayOf(10),
    private val graduatingDays: Int = 1,
    private val easyDays: Int = 4,
    private val easyBonus: Double = 1.3,
    private val hardFactor: Double = 1.2,
    private val lapseFactor: Double = 0.0,
    private val maxIntervalDays: Int = 365,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val rolloverHour: Int = 4,
    // A little randomness keeps cards with the same history from clumping on the same day.
    private val fuzzFactor: (Double) -> Double = { days -> days * (0.96 + Random.nextDouble() * 0.08) },
) {
    companion object {
        const val START_EASE = 2.5f
        const val MIN_EASE = 1.3f
    }

    fun newCard(): SchedState = SchedState(CardState.NEW, -1, 0, START_EASE, 0, 0)

    /** Schedules the card for each rating, so the answer buttons can show their intervals. */
    fun preview(card: SchedState, now: Long): List<Schedule> = Rating.entries.map { schedule(card, it, now) }

    fun schedule(card: SchedState, rating: Rating, now: Long): Schedule {
        var state = card.state
        var step = card.step
        var ease = card.ease
        var lapses = card.lapses
        var interval = card.intervalDays
        var stepMinutes = 0.0
        var days = 0

        when (state) {
            CardState.NEW, CardState.LEARNING -> {
                // A new card is answered as if it were sitting on the first learning step.
                val current = max(step, 0)
                when (rating) {
                    Rating.AGAIN -> {
                        state = CardState.LEARNING
                        step = 0
                        stepMinutes = learningStepsMin[0].toDouble()
                    }
                    Rating.HARD -> {
                        state = CardState.LEARNING
                        step = current
                        val previous = learningStepsMin[max(current - 1, 0)]
                        stepMinutes = if (current == 0) learningStepsMin[0].toDouble() else (learningStepsMin[current] + previous) / 2.0
                    }
                    Rating.GOOD -> if (current < learningStepsMin.lastIndex) {
                        state = CardState.LEARNING
                        step = current + 1
                        stepMinutes = learningStepsMin[step].toDouble()
                    } else {
                        state = CardState.REVIEW
                        step = -1
                        interval = graduatingDays
                        days = interval
                    }
                    Rating.EASY -> {
                        state = CardState.REVIEW
                        step = -1
                        interval = easyDays
                        days = interval
                        ease += 0.15f
                    }
                }
            }

            CardState.REVIEW -> when (rating) {
                Rating.AGAIN -> {
                    lapses += 1
                    ease -= 0.20f
                    state = CardState.RELEARNING
                    step = 0
                    stepMinutes = relearningStepsMin[0].toDouble()
                    // Kept on the card so re-graduating can use the configured share of the old interval.
                    interval = lapseInterval(interval)
                }
                Rating.HARD -> {
                    interval = fuzz(interval * hardFactor)
                    days = interval
                    ease -= 0.15f
                }
                Rating.GOOD -> {
                    interval = fuzz(interval * ease.toDouble())
                    days = interval
                }
                Rating.EASY -> {
                    interval = fuzz(interval * ease * easyBonus)
                    days = interval
                    ease += 0.15f
                }
            }

            CardState.RELEARNING -> when (rating) {
                Rating.AGAIN -> {
                    step = 0
                    stepMinutes = relearningStepsMin[0].toDouble()
                }
                Rating.HARD -> {
                    step = max(step, 0)
                    stepMinutes = relearningStepsMin[step].toDouble()
                }
                Rating.GOOD -> {
                    state = CardState.REVIEW
                    step = -1
                    days = interval
                }
                Rating.EASY -> {
                    state = CardState.REVIEW
                    step = -1
                    interval = max(1, (interval * easyBonus).roundToInt())
                    days = interval
                    ease += 0.15f
                }
            }
        }

        interval = interval.coerceIn(0, maxIntervalDays)
        ease = max(ease, MIN_EASE)
        val dueAt = if (stepMinutes > 0) now + (stepMinutes * 60_000).roundToLong() else dayStart(now, days)
        return Schedule(state, step, interval, ease, lapses, card.reps + 1, dueAt, stepMinutes, days)
    }

    /** Start of the current collection day (the default rollover is 4am local time). */
    fun todayStart(now: Long): Long = dayStart(now, 0)

    fun dayStart(now: Long, daysLater: Int): Long {
        val zoned = Instant.ofEpochMilli(now).atZone(zone)
        var start = zoned.toLocalDate().atStartOfDay(zone).withHour(rolloverHour)
        if (zoned.isBefore(start)) start = start.minusDays(1)
        return start.plusDays(daysLater.toLong()).toInstant().toEpochMilli()
    }

    private fun lapseInterval(previousDays: Int): Int = max(1, (previousDays * lapseFactor).roundToInt())

    private fun fuzz(days: Double): Int = max(1, fuzzFactor(days).roundToInt())
}
