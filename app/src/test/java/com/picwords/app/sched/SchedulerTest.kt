package com.picwords.app.sched

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs

class SchedulerTest {
    private val zone = ZoneOffset.UTC
    // No fuzz, so intervals are exact.
    private val scheduler = Scheduler(zone = zone, fuzzFactor = { it })
    private val now = ZonedDateTime.of(2027, 1, 15, 10, 40, 0, 0, zone).toInstant().toEpochMilli()

    private fun learning(step: Int) = SchedState(CardState.LEARNING, step, 0, Scheduler.START_EASE, 0, 0)

    private fun review(interval: Int, ease: Float = Scheduler.START_EASE, lapses: Int = 0, reps: Int = 5) =
        SchedState(CardState.REVIEW, -1, interval, ease, lapses, reps)

    private fun stateOf(result: Schedule) =
        SchedState(result.state, result.step, result.intervalDays, result.ease, result.lapses, result.reps)

    private fun minutesUntil(schedule: Schedule) = (schedule.dueAt - now) / 60_000.0

    private fun at(day: Int, hour: Int) = ZonedDateTime.of(2027, 1, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `good on a new card moves to the next learning step`() {
        val result = scheduler.schedule(scheduler.newCard(), Rating.GOOD, now)
        assertEquals(CardState.LEARNING, result.state)
        assertEquals(1, result.step)
        assertEquals(10.0, minutesUntil(result), 0.01)
        assertEquals(1, result.reps)
    }

    @Test
    fun `again and hard on a new card repeat the first step`() {
        for (rating in listOf(Rating.AGAIN, Rating.HARD)) {
            val result = scheduler.schedule(scheduler.newCard(), rating, now)
            assertEquals(CardState.LEARNING, result.state)
            assertEquals(0, result.step)
            assertEquals(1.0, minutesUntil(result), 0.01)
        }
    }

    @Test
    fun `hard in the middle of learning averages the two steps`() {
        val result = scheduler.schedule(learning(step = 1), Rating.HARD, now)
        assertEquals(CardState.LEARNING, result.state)
        assertEquals(1, result.step)
        assertEquals(5.5, minutesUntil(result), 0.01)
    }

    @Test
    fun `good on the last learning step graduates after one day`() {
        val result = scheduler.schedule(learning(step = 1), Rating.GOOD, now)
        assertEquals(CardState.REVIEW, result.state)
        assertEquals(-1, result.step)
        assertEquals(1, result.intervalDays)
        assertEquals(at(16, 4), result.dueAt)
    }

    @Test
    fun `easy on a new card graduates after four days`() {
        val result = scheduler.schedule(scheduler.newCard(), Rating.EASY, now)
        assertEquals(CardState.REVIEW, result.state)
        assertEquals(4, result.intervalDays)
        assertEquals(2.65f, result.ease, 0.001f)
        assertEquals(at(19, 4), result.dueAt)
    }

    @Test
    fun `review intervals follow the ease factor`() {
        val card = review(interval = 10)
        val good = scheduler.schedule(card, Rating.GOOD, now)
        assertEquals(25, good.intervalDays)
        assertEquals(2.5f, good.ease, 0.001f)
        assertEquals(6, good.reps)

        val easy = scheduler.schedule(card, Rating.EASY, now)
        assertEquals(33, easy.intervalDays)
        assertEquals(2.65f, easy.ease, 0.001f)

        val hard = scheduler.schedule(card, Rating.HARD, now)
        assertEquals(12, hard.intervalDays)
        assertEquals(2.35f, hard.ease, 0.001f)
    }

    @Test
    fun `a lapse sends the card to relearning and resets its interval`() {
        val again = scheduler.schedule(review(interval = 20, lapses = 1), Rating.AGAIN, now)
        assertEquals(CardState.RELEARNING, again.state)
        assertEquals(0, again.step)
        assertEquals(10.0, minutesUntil(again), 0.01)
        assertEquals(2, again.lapses)
        assertEquals(2.3f, again.ease, 0.001f)
        assertEquals(1, again.intervalDays)

        val back = scheduler.schedule(stateOf(again), Rating.GOOD, now)
        assertEquals(CardState.REVIEW, back.state)
        assertEquals(1, back.intervalDays)
        assertEquals(at(16, 4), back.dueAt)
    }

    @Test
    fun `ease never drops below the minimum`() {
        val lapsed = scheduler.schedule(review(interval = 10, ease = 1.35f), Rating.AGAIN, now)
        assertEquals(Scheduler.MIN_EASE, lapsed.ease, 0.001f)
        val regraduated = scheduler.schedule(stateOf(lapsed), Rating.GOOD, now)
        val again = scheduler.schedule(stateOf(regraduated), Rating.AGAIN, now)
        assertEquals(Scheduler.MIN_EASE, again.ease, 0.001f)
    }

    @Test
    fun `intervals are capped at the maximum`() {
        val result = scheduler.schedule(review(interval = 360), Rating.EASY, now)
        assertEquals(365, result.intervalDays)
    }

    @Test
    fun `with fuzz enabled intervals stay within a few percent`() {
        val fuzzy = Scheduler(zone = zone)
        repeat(20) {
            val result = fuzzy.schedule(review(interval = 100), Rating.GOOD, now)
            assertTrue(abs(result.intervalDays - 250) <= 250 * 0.06)
        }
    }

    @Test
    fun `the collection day rolls over at 4am`() {
        assertEquals(at(14, 4), scheduler.todayStart(at(15, 3)))
        assertEquals(at(15, 4), scheduler.todayStart(at(15, 5)))
        assertEquals(at(16, 4), scheduler.dayStart(at(15, 5), 1))
        // 3am still belongs to the previous collection day, so a one-day interval ends at the very next rollover,
        // exactly as it does in Anki.
        assertEquals(at(15, 4), scheduler.schedule(learning(step = 1), Rating.GOOD, at(15, 3)).dueAt)
        assertEquals(at(16, 4), scheduler.schedule(learning(step = 1), Rating.GOOD, at(15, 5)).dueAt)
    }

    @Test
    fun `preview lists one schedule per rating in button order`() {
        val previews = scheduler.preview(scheduler.newCard(), now)
        assertEquals(4, previews.size)
        assertEquals(CardState.LEARNING, previews[Rating.AGAIN.ordinal].state)
        assertEquals(CardState.LEARNING, previews[Rating.GOOD.ordinal].state)
        assertEquals(CardState.REVIEW, previews[Rating.EASY.ordinal].state)
    }
}
