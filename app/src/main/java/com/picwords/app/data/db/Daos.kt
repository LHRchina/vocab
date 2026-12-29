package com.picwords.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
    @Query(
        """
        SELECT d.*,
          (SELECT COUNT(*) FROM cards c WHERE c.deckId = d.id AND c.state = 0) AS newCount,
          (SELECT COUNT(*) FROM cards c WHERE c.deckId = d.id AND c.state IN (1, 3)) AS learnCount,
          (SELECT COUNT(*) FROM cards c WHERE c.deckId = d.id AND c.state = 2 AND c.dueAt <= :now) AS dueCount
        FROM decks d ORDER BY d.position, d.id
        """,
    )
    fun observeWithCounts(now: Long): Flow<List<DeckWithCounts>>

    @Query("SELECT * FROM decks ORDER BY position, id")
    fun observeAll(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks ORDER BY position, id")
    suspend fun getAll(): List<DeckEntity>

    @Query("SELECT * FROM decks WHERE id = :id")
    fun observeById(id: Long): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun getById(id: Long): DeckEntity?

    @Query("SELECT COUNT(*) FROM decks")
    suspend fun count(): Int

    @Insert
    suspend fun insert(deck: DeckEntity): Long

    @Query("UPDATE decks SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY sortKey, id")
    suspend fun getByDeck(deckId: Long): List<CardEntity>

    @Query("SELECT * FROM cards ORDER BY deckId, sortKey, id")
    fun observeAll(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun getById(id: Long): CardEntity?

    @Query("SELECT * FROM cards WHERE id = :id")
    fun observeById(id: Long): Flow<CardEntity?>

    @Query("SELECT * FROM cards WHERE word = :word COLLATE NOCASE LIMIT 1")
    suspend fun findByWord(word: String): CardEntity?

    @Query("SELECT COUNT(*) FROM cards WHERE firstStudiedAt >= :since")
    suspend fun countIntroducedSince(since: Long): Int

    @Insert
    suspend fun insert(card: CardEntity): Long

    @Insert
    suspend fun insertAll(cards: List<CardEntity>): List<Long>

    @Update
    suspend fun update(card: CardEntity)

    @Query("UPDATE cards SET starred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM cards WHERE deckId = :deckId")
    suspend fun deleteByDeck(deckId: Long)

    @Query("UPDATE cards SET illustration = :illustration WHERE id = :id")
    suspend fun setIllustration(id: Long, illustration: String)

    @Query(
        """UPDATE cards SET state = 0, step = -1, dueAt = 0, intervalDays = 0, ease = 2.5, lapses = 0,
           reps = 0, firstStudiedAt = 0, lastReviewedAt = 0 WHERE id = :id""",
    )
    suspend fun reset(id: Long)

    @Query(
        """UPDATE cards SET state = 0, step = -1, dueAt = 0, intervalDays = 0, ease = 2.5, lapses = 0,
           reps = 0, firstStudiedAt = 0, lastReviewedAt = 0 WHERE deckId = :deckId""",
    )
    suspend fun resetDeck(deckId: Long)

    @Query(
        """UPDATE cards SET state = 0, step = -1, dueAt = 0, intervalDays = 0, ease = 2.5, lapses = 0,
           reps = 0, firstStudiedAt = 0, lastReviewedAt = 0""",
    )
    suspend fun resetAll()
}

@Dao
interface ReviewLogDao {
    @Insert
    suspend fun insert(log: ReviewLogEntity): Long

    @Query("DELETE FROM review_log WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM review_log WHERE deckId = :deckId")
    suspend fun deleteByDeck(deckId: Long)

    @Query("SELECT * FROM review_log WHERE reviewedAt >= :since ORDER BY reviewedAt")
    fun observeSince(since: Long): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_log ORDER BY reviewedAt")
    suspend fun getAll(): List<ReviewLogEntity>
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes ORDER BY sortKey, id")
    fun observeAll(): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE id = :id")
    fun observeById(id: Long): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodes WHERE id = :id")
    suspend fun getById(id: Long): EpisodeEntity?

    @Query("SELECT * FROM episodes ORDER BY sortKey, id")
    suspend fun getAll(): List<EpisodeEntity>

    @Query("SELECT COUNT(*) FROM episodes")
    suspend fun count(): Int

    @Insert
    suspend fun insert(episode: EpisodeEntity): Long

    @Query("UPDATE episodes SET durationMs = :durationMs WHERE id = :id")
    suspend fun setDuration(id: Long, durationMs: Long)

    @Query("UPDATE episodes SET positionMs = :positionMs WHERE id = :id")
    suspend fun setPosition(id: Long, positionMs: Long)

    @Query("UPDATE episodes SET deckId = :deckId WHERE id = :id")
    suspend fun setDeck(id: Long, deckId: Long?)

    /** Older builds wrote the text "null" into deckKey of an episode that has no deck. */
    @Query("UPDATE episodes SET deckKey = NULL WHERE deckKey = 'null'")
    suspend fun unsetNullDeckKey()

    @Query("DELETE FROM episodes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CueDao {
    @Query("SELECT * FROM cues WHERE episodeId = :episodeId ORDER BY idx")
    fun observeByEpisode(episodeId: Long): Flow<List<CueEntity>>

    @Query("SELECT * FROM cues WHERE episodeId = :episodeId ORDER BY idx")
    suspend fun getByEpisode(episodeId: Long): List<CueEntity>

    @Query("SELECT episodeId, COUNT(*) AS lineCount FROM cues GROUP BY episodeId")
    fun observeCounts(): Flow<List<CueCount>>

    @Insert
    suspend fun insertAll(cues: List<CueEntity>)

    @Query("UPDATE cues SET translation = :translation WHERE id = :id")
    suspend fun setTranslation(id: Long, translation: String)

    @Query("DELETE FROM cues WHERE episodeId = :episodeId")
    suspend fun deleteByEpisode(episodeId: Long)
}
