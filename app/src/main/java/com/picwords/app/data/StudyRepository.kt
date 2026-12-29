package com.picwords.app.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.picwords.app.data.ai.ExtractedWord
import com.picwords.app.data.db.AppDatabase
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.CueCount
import com.picwords.app.data.db.CueEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.data.db.EpisodeEntity
import com.picwords.app.data.db.ReviewLogEntity
import com.picwords.app.data.db.schedState
import com.picwords.app.data.db.withSchedule
import com.picwords.app.data.subtitles.ExampleMatch
import com.picwords.app.data.subtitles.SubtitleCue
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Rating
import com.picwords.app.sched.Schedule
import com.picwords.app.sched.Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** One deck as the deck list shows it; `newCount` is already capped by today's remaining new-card allowance. */
data class DeckOverview(
    val deck: DeckEntity,
    val newCount: Int,
    val learnCount: Int,
    val dueCount: Int,
) {
    val dueToday: Int get() = newCount + learnCount + dueCount
}

/** Everything the screens read and write goes through this repository. */
@OptIn(ExperimentalCoroutinesApi::class)
class StudyRepository(
    private val db: AppDatabase,
    private val settings: Settings,
    private val scheduler: Scheduler,
) {
    internal val macImport = com.picwords.app.data.sync.MacImport(db)
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val logDao = db.reviewLogDao()
    private val episodeDao = db.episodeDao()
    private val cueDao = db.cueDao()

    // Due counts drift as time passes, so they are recomputed every minute and after every write.
    private val changed = MutableStateFlow(0L)
    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

    val decks: Flow<List<DeckOverview>> = combine(changed, clock) { _, now -> now }
        .flatMapLatest { now ->
            combine(deckDao.observeWithCounts(now), settings.state) { decks, cfg -> decks to cfg }
                .map { (decks, cfg) ->
                    val newLeft = (cfg.newPerDay - cardDao.countIntroducedSince(scheduler.todayStart(now))).coerceAtLeast(0)
                    decks.map { DeckOverview(it.deck, minOf(it.newCount, newLeft), it.learnCount, it.dueCount) }
                }
        }

    val cards: Flow<List<CardEntity>> = cardDao.observeAll()

    /** The decks without counts, for pickers and statistics. */
    val decksList: Flow<List<DeckEntity>> = deckDao.observeAll()

    fun observeCard(id: Long): Flow<CardEntity?> = cardDao.observeById(id)
    fun observeDeck(id: Long): Flow<DeckEntity?> = deckDao.observeById(id)
    fun observeLogsSince(since: Long): Flow<List<ReviewLogEntity>> = logDao.observeSince(since)

    fun now(): Long = System.currentTimeMillis()
    fun todayStart(): Long = scheduler.todayStart(now())

    /**
     * Imports the bundled decks that are missing from the database. [onlyOnce] is the normal start-up path: it does
     * nothing after the first import, so bundled decks the user deleted stay deleted. The deck list's menu calls it
     * with `false` to bring those decks back.
     */
    suspend fun seedBundled(context: Context, onlyOnce: Boolean = true) = withContext(Dispatchers.IO) {
        if (onlyOnce && settings.state.value.seeded) return@withContext
        val bundled = loadBundledVocabulary(context)
        db.withTransaction {
            val present = deckDao.getAll().mapNotNull { it.builtinKey }.toSet()
            bundled.forEachIndexed { index, (key, name, cards) ->
                if (key in present) return@forEachIndexed
                val deckId = deckDao.insert(DeckEntity(name = name, position = index, builtinKey = key, createdAt = now()))
                cardDao.insertAll(cards.mapIndexed { i, card -> card.copy(deckId = deckId, sortKey = i) })
            }
        }
        settings.markSeeded()
    }

    /** Cards to study now, in queue order: learning, then due reviews, then new cards up to today's limit. */
    suspend fun buildQueue(deckId: Long): List<CardEntity> {
        val now = now()
        val cfg = settings.state.value
        val cards = cardDao.getByDeck(deckId)
        val newLeft = (cfg.newPerDay - cardDao.countIntroducedSince(scheduler.todayStart(now))).coerceAtLeast(0)
        val learning = cards.filter { CardState.isIntraday(it.state) }.sortedBy { it.dueAt }
        val review = cards.filter { it.state == CardState.REVIEW && it.dueAt <= now }.sortedBy { it.dueAt }.take(cfg.reviewPerDay)
        val fresh = cards.filter { it.state == CardState.NEW }.take(newLeft)
        return learning + review + fresh
    }

    data class ReviewResult(val schedule: Schedule, val card: CardEntity, val logId: Long)

    suspend fun answer(card: CardEntity, rating: Rating, timeMs: Long): ReviewResult {
        val now = now()
        val schedule = scheduler.schedule(card.schedState, rating, now)
        val updated = card.withSchedule(schedule).copy(
            lastReviewedAt = now,
            firstStudiedAt = if (card.firstStudiedAt == 0L) now else card.firstStudiedAt,
        )
        val log = ReviewLogEntity(
            cardId = card.id, deckId = card.deckId, rating = rating.value, stateBefore = card.state,
            reviewedAt = now, intervalDays = schedule.intervalDays, ease = schedule.ease, timeMs = timeMs,
        )
        val logId = db.withTransaction {
            cardDao.update(updated)
            logDao.insert(log)
        }
        changed.value = now
        return ReviewResult(schedule, updated, logId)
    }

    /** Puts a card back as it was before one answer and drops that answer from the log. */
    suspend fun undo(cardBefore: CardEntity, logId: Long) {
        db.withTransaction {
            cardDao.update(cardBefore)
            logDao.delete(logId)
        }
        changed.value = now()
    }

    suspend fun getCard(id: Long): CardEntity? = cardDao.getById(id)
    suspend fun getDeck(id: Long): DeckEntity? = deckDao.getById(id)
    suspend fun getAllDecks(): List<DeckEntity> = deckDao.getAll()
    suspend fun getCardsOfDeck(deckId: Long): List<CardEntity> = cardDao.getByDeck(deckId)

    suspend fun saveCard(card: CardEntity): Long {
        val id = if (card.id == 0L) cardDao.insert(card) else { cardDao.update(card); card.id }
        changed.value = now()
        return id
    }

    suspend fun setStarred(cardId: Long, starred: Boolean) = cardDao.setStarred(cardId, starred)
    suspend fun setIllustration(cardId: Long, illustration: String) = cardDao.setIllustration(cardId, illustration)
    suspend fun resetCard(cardId: Long) = cardDao.reset(cardId)
    suspend fun deleteCard(cardId: Long) = cardDao.delete(cardId)

    suspend fun createDeck(name: String): Long =
        deckDao.insert(DeckEntity(name = name, position = deckDao.count(), createdAt = now()))

    suspend fun renameDeck(deckId: Long, name: String) = deckDao.rename(deckId, name)
    suspend fun resetDeck(deckId: Long) = cardDao.resetDeck(deckId)
    suspend fun resetAll() = cardDao.resetAll()
    suspend fun deleteDeck(deckId: Long) = db.withTransaction {
        cardDao.deleteByDeck(deckId)
        logDao.deleteByDeck(deckId)
        deckDao.delete(deckId)
    }

    // Listening: episodes, their subtitles and where playback stopped.

    val episodes: Flow<List<EpisodeEntity>> = episodeDao.observeAll()

    /** How many lines of subtitles each episode has. */
    val cueCounts: Flow<List<CueCount>> = cueDao.observeCounts()

    fun observeEpisode(id: Long): Flow<EpisodeEntity?> = episodeDao.observeById(id)
    fun observeCues(episodeId: Long): Flow<List<CueEntity>> = cueDao.observeByEpisode(episodeId)

    /**
     * Imports the bundled episodes that are missing from the database. Episodes the user deleted stay
     * deleted; the listening screen's menu calls this with `restore` to bring them back.
     */
    suspend fun seedEpisodes(context: Context, restore: Boolean = false) = withContext(Dispatchers.IO) {
        val present = episodeDao.getAll().mapNotNull { it.builtinKey }.toSet()
        val deleted = settings.state.value.deletedEpisodes
        val found = ArrayList<BundledEpisode>()
        for (file in context.assets.list(BUNDLED_EPISODES).orEmpty().sorted()) {
            if (!file.endsWith(".json")) continue
            val key = file.removeSuffix(".json")
            if (key in present || (!restore && key in deleted)) continue
            found += readBundledEpisode(context, file)
        }
        // In the order of the decks they belong to, so that the list mirrors the deck list.
        val deckPositions = deckDao.getAll().withIndex().associate { it.value.builtinKey to it.index }
        val missing = found
            .sortedWith(compareBy({ deckPositions[it.episode.deckKey] ?: Int.MAX_VALUE }, { it.episode.builtinKey }))
            .map { bundled ->
                val episode = bundled.episode.copy(sortKey = deckPositions[bundled.episode.deckKey] ?: BUNDLED_WITHOUT_DECK)
                episode.copy(durationMs = AudioSource.durationMs(context, episode.audio)) to bundled.cues
            }
        db.withTransaction {
            for ((episode, cues) in missing) {
                val id = episodeDao.insert(episode)
                cueDao.insertAll(cues.map { it.copy(episodeId = id) })
            }
            // Builds before this one stored the text "null" for an episode without a deck.
            episodeDao.unsetNullDeckKey()
        }
        if (missing.isNotEmpty()) settings.forgetDeletedEpisodes(missing.mapNotNull { it.first.builtinKey })
        settings.markEpisodesSeeded()
    }

    /** Copies a picked audio file into app storage and files its subtitles under it; returns the episode id. */
    suspend fun importEpisode(context: Context, title: String, series: String, audio: Uri, cues: List<SubtitleCue>): Long =
        withContext(Dispatchers.IO) {
            val stored = copyAudio(context, audio)
            try {
                db.withTransaction {
                    val episode = EpisodeEntity(
                        title = title.trim(),
                        series = series.trim(),
                        audio = stored,
                        durationMs = AudioSource.durationMs(context, stored),
                        sortKey = IMPORTED_SORT_KEY,
                        createdAt = now(),
                    )
                    val id = episodeDao.insert(episode)
                    cueDao.insertAll(cues.mapIndexed { i, cue -> cue.toEntity(id, i) })
                    id
                }
            } catch (e: Exception) {
                File(stored.toUri().path!!).delete()
                throw e
            }
        }

    /** Removes an episode with its subtitles and, for an imported one, its audio file. */
    suspend fun deleteEpisode(episode: EpisodeEntity) {
        db.withTransaction {
            cueDao.deleteByEpisode(episode.id)
            episodeDao.delete(episode.id)
        }
        if (episode.audio.startsWith("file://")) runCatching { File(episode.audio.toUri().path!!).delete() }
        episode.builtinKey?.takeUnless { it.startsWith("mac-") }?.let { settings.rememberDeletedEpisode(it) }
    }

    suspend fun savePosition(episodeId: Long, positionMs: Long) = episodeDao.setPosition(episodeId, positionMs)
    suspend fun setEpisodeDuration(episodeId: Long, durationMs: Long) = episodeDao.setDuration(episodeId, durationMs)
    suspend fun setCueTranslation(cueId: Long, translation: String) = cueDao.setTranslation(cueId, translation)
    suspend fun setEpisodeDeck(episodeId: Long, deckId: Long) = episodeDao.setDeck(episodeId, deckId)

    /** Words added to a deck: the deck and, for each word, the id of the card that was made for it. */
    data class AddedWords(val deckId: Long, val deckName: String, val cards: List<Pair<Long, ExtractedWord>>)

    /**
     * Adds words picked out of an episode to a deck, after the deck's own cards. A [deckId] of null, or of a
     * deck that is gone, means the deck called [newDeckName], which is made unless it already exists.
     */
    suspend fun addWords(deckId: Long?, newDeckName: String, words: List<ExtractedWord>): AddedWords {
        val added = db.withTransaction {
            val decks = deckDao.getAll()
            val target = deckId?.takeIf { id -> decks.any { it.id == id } }
                ?: decks.firstOrNull { it.name == newDeckName }?.id
                ?: deckDao.insert(DeckEntity(name = newDeckName, position = deckDao.count(), createdAt = now()))
            var sortKey = cardDao.getByDeck(target).size
            val cards = words.map { word ->
                val card = CardEntity(deckId = target, word = word.word, sortKey = sortKey++, state = CardState.NEW, ease = Scheduler.START_EASE)
                val id = cardDao.insert(
                    card.copy(
                        phonetic = word.card.phonetic, pos = word.card.pos, level = word.card.level, meaning = word.card.meaning,
                        tip = word.card.tip, example = word.card.example, exampleZh = word.card.exampleZh,
                    ),
                )
                id to word
            }
            AddedWords(target, decks.firstOrNull { it.id == target }?.name ?: newDeckName, cards)
        }
        changed.value = now()
        return added
    }

    /** An episode line that an example sentence comes from. */
    data class ExampleLine(val episode: EpisodeEntity, val cue: CueEntity)

    /**
     * Finds the spoken line a card's example was taken from, allowing for the example being cut short with
     * "..." or shortened from what was said (see [ExampleMatch]). The episode the deck's words come from
     * is searched first, and its closest line is taken if it has any.
     */
    suspend fun findExampleLine(example: String, deckKey: String?): ExampleLine? {
        val stretches = ExampleMatch.stretches(example)
        if (stretches.isEmpty()) return null
        for (episode in episodeDao.getAll().sortedBy { it.deckKey != deckKey }) {
            var best: ExampleLine? = null
            var bestScore = 0
            for (cue in cueDao.getByEpisode(episode.id)) {
                val score = ExampleMatch.score(stretches, cue.text)
                if (score > bestScore) {
                    bestScore = score
                    best = ExampleLine(episode, cue)
                }
            }
            if (best != null) return best
        }
        return null
    }

    private fun SubtitleCue.toEntity(episodeId: Long, index: Int) =
        CueEntity(episodeId = episodeId, idx = index, startMs = startMs, endMs = endMs, speaker = speaker, text = text)

    private data class BundledEpisode(val episode: EpisodeEntity, val cues: List<CueEntity>)

    private fun readBundledEpisode(context: Context, file: String): BundledEpisode {
        val text = context.assets.open("$BUNDLED_EPISODES/$file").bufferedReader().use { it.readText() }
        val json = JSONObject(text)
        val cues = json.getJSONArray("cues")
        val episode = EpisodeEntity(
            title = json.getString("title"),
            series = json.optString("series"),
            audio = json.getString("audio"),
            // optString turns JSON null into the text "null", which is no deck's key.
            deckKey = if (json.isNull("deckKey")) null else json.optString("deckKey").ifBlank { null },
            builtinKey = json.getString("key"),
            createdAt = now(),
        )
        return BundledEpisode(
            episode,
            (0 until cues.length()).map { i ->
                val cue = cues.getJSONArray(i)
                CueEntity(
                    episodeId = 0L,
                    idx = i,
                    startMs = cue.getLong(0),
                    endMs = cue.getLong(1),
                    speaker = cue.optString(2),
                    text = cue.getString(3),
                )
            },
        )
    }

    /** Streams a picked file into the episodes folder; the original stays where it is. */
    private fun copyAudio(context: Context, uri: Uri): String {
        val extension = Regex("[a-z0-9]{1,5}").find(Documents.displayName(context, uri).substringAfterLast('.', ""))
            ?.value ?: "mp3"
        val dir = episodesDir(context).apply { mkdirs() }
        val target = File(dir, "ep-${System.currentTimeMillis()}.$extension")
        val input = context.contentResolver.openInputStream(uri) ?: run { target.delete(); throw IOException("cannot open $uri") }
        input.use { source -> target.outputStream().use { source.copyTo(it) } }
        if (target.length() == 0L) {
            target.delete()
            throw IOException("empty audio file")
        }
        return target.toUri().toString()
    }

    private data class BundledDeck(val key: String, val name: String, val cards: List<CardEntity>)

    private fun loadBundledVocabulary(context: Context): List<BundledDeck> {
        val text = context.assets.open(BUNDLED_VOCAB).bufferedReader().use { it.readText() }
        val decks = JSONObject(text).getJSONArray("decks")
        return (0 until decks.length()).map { index ->
            val deck = decks.getJSONObject(index)
            val words = deck.getJSONArray("words")
            val cards = (0 until words.length()).map { i ->
                val w = words.getJSONObject(i)
                CardEntity(
                    deckId = 0L,
                    word = w.getString("word"),
                    phonetic = w.optString("phonetic"),
                    level = w.optString("level"),
                    pos = w.optString("pos"),
                    meaning = w.optString("meaning"),
                    tip = w.optString("tip"),
                    example = w.optString("example"),
                    exampleZh = w.optString("exampleZh"),
                    illustration = assetIllustration(w.getString("illustration")),
                    sortKey = i,
                )
            }
            BundledDeck(deck.getString("key"), deck.getString("name"), cards)
        }
    }

    companion object {
        const val BUNDLED_VOCAB = "vocab.json"
        const val ASSET_SCHEME = "asset://"

        /** Reference to an illustration bundled with the app. */
        fun assetIllustration(name: String): String = "$ASSET_SCHEME$BUNDLED_ILLUSTRATIONS/$name.svg"

        /** Coil can load these directly. */
        fun loadablePath(illustration: String): String =
            if (illustration.startsWith(ASSET_SCHEME)) "file:///android_asset/${illustration.removePrefix(ASSET_SCHEME)}" else illustration

        /** Where pictures picked by the user are kept. */
        fun imagesDir(context: Context): File = File(context.filesDir, "images")

        /** Where audio files picked by the user are copied, one per imported episode. */
        fun episodesDir(context: Context): File = File(context.filesDir, "episodes")

        private const val BUNDLED_ILLUSTRATIONS = "illustrations"

        /** Bundled episodes, one JSON with the subtitles and an MP3 next to it; see tools/build_episodes.py. */
        private const val BUNDLED_EPISODES = "episodes"

        /** Episodes are listed by sortKey and then by id: a bundled one takes its deck's position, a bundled
         *  one without a deck comes after those in the order it was added, and an imported one comes last. */
        const val IMPORTED_SORT_KEY = Int.MAX_VALUE
        private const val BUNDLED_WITHOUT_DECK = IMPORTED_SORT_KEY - 1
    }
}
