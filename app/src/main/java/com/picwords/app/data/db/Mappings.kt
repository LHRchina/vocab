package com.picwords.app.data.db

import com.picwords.app.sched.CardState
import com.picwords.app.sched.Schedule
import com.picwords.app.sched.SchedState

val CardEntity.schedState: SchedState
    get() = SchedState(state, step, intervalDays, ease, lapses, reps)

fun CardEntity.withSchedule(schedule: Schedule): CardEntity = copy(
    state = schedule.state,
    step = schedule.step,
    intervalDays = schedule.intervalDays,
    ease = schedule.ease,
    lapses = schedule.lapses,
    reps = schedule.reps,
    dueAt = schedule.dueAt,
)

/** Whether the card belongs to today's queue: in a learning step, or a review card past its due time. */
fun CardEntity.isDue(now: Long): Boolean = when (state) {
    CardState.LEARNING, CardState.RELEARNING -> true
    CardState.REVIEW -> dueAt <= now
    else -> false
}
