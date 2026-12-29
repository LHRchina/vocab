package com.picwords.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Scheduler

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int = 0,
    /** Stable key of a bundled deck, which keeps first-launch seeding idempotent; null for user decks. */
    val builtinKey: String? = null,
    val createdAt: Long = 0L,
)

@Entity(
    tableName = "cards",
    indices = [Index("deckId"), Index("state"), Index("dueAt"), Index("firstStudiedAt")],
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val word: String,
    val phonetic: String = "",
    val level: String = "",
    /** Part of speech as written on the card, e.g. "adj" or "idiom"; may be empty. */
    val pos: String = "",
    val meaning: String = "",
    /** Mnemonic shown under the meaning. */
    val tip: String = "",
    /** English example; the target word is wrapped in <b>…</b>. */
    val example: String = "",
    val exampleZh: String = "",
    /** "asset://…" for a bundled illustration, "file://…" for a picture the user picked, "" for a placeholder. */
    val illustration: String = "",
    val sortKey: Int = 0,
    val starred: Boolean = false,
    // Scheduling columns; see sched/Scheduler.kt.
    val state: Int = CardState.NEW,
    val step: Int = -1,
    val dueAt: Long = 0L,
    val intervalDays: Int = 0,
    val ease: Float = Scheduler.START_EASE,
    val lapses: Int = 0,
    val reps: Int = 0,
    val firstStudiedAt: Long = 0L,
    val lastReviewedAt: Long = 0L,
)

@Entity(tableName = "review_log", indices = [Index("cardId"), Index("reviewedAt")])
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val deckId: Long,
    val rating: Int,
    val stateBefore: Int,
    val reviewedAt: Long,
    val intervalDays: Int,
    val ease: Float,
    val timeMs: Long,
)

/** An audio file with its subtitles; see data/StudyRepository.kt for how bundled and imported ones differ. */
@Entity(tableName = "episodes")
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Where the audio comes from, e.g. the name of a podcast series. */
    val series: String = "",
    /** "asset://…" for a bundled episode, "file://…" for an imported one; see data/AudioSource.kt. */
    val audio: String,
    val durationMs: Long = 0L,
    /** Where playback last stopped. */
    val positionMs: Long = 0L,
    /** [DeckEntity.builtinKey] of the deck whose words come from this episode; null if there is none. */
    val deckKey: String? = null,
    /**
     * The deck that words picked out of this episode were last added to, once any were; an episode with a
     * bundled [deckKey] goes with that deck instead.
     */
    val deckId: Long? = null,
    /** Stable key of a bundled episode, which keeps seeding idempotent; null for imported ones. */
    val builtinKey: String? = null,
    val sortKey: Int = 0,
    val createdAt: Long = 0L,
) {
    /** How much of the episode has been heard, from 0 to 1. */
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val finished: Boolean get() = durationMs > 0L && positionMs >= durationMs - FINISHED_MARGIN_MS
}

private const val FINISHED_MARGIN_MS = 2_000L

/** One line of subtitles of an episode, in order of [idx]. */
@Entity(tableName = "cues", indices = [Index("episodeId")])
data class CueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val episodeId: Long,
    val idx: Int,
    val startMs: Long,
    val endMs: Long,
    /** Who speaks, such as "A" or "Paul"; empty when the subtitles do not say. */
    val speaker: String = "",
    val text: String,
    /** A Chinese translation from the AI, once it was asked for; empty before. */
    val translation: String = "",
)

data class DeckWithCounts(
    @Embedded val deck: DeckEntity,
    @ColumnInfo(name = "newCount") val newCount: Int,
    @ColumnInfo(name = "learnCount") val learnCount: Int,
    @ColumnInfo(name = "dueCount") val dueCount: Int,
)

data class CueCount(
    @ColumnInfo(name = "episodeId") val episodeId: Long,
    @ColumnInfo(name = "lineCount") val lineCount: Int,
)
