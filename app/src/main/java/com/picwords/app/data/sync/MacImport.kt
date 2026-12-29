package com.picwords.app.data.sync

import android.content.Context
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.picwords.app.data.AudioSource
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MacResult(val newEpisodes: Int, val newCards: Int, val updates: Int)

internal fun CardEntity.withMacText(fields: CardEntity) = copy(
    word = fields.word, level = fields.level, meaning = fields.meaning, tip = fields.tip,
    phonetic = fields.phonetic, pos = fields.pos, example = fields.example, exampleZh = fields.exampleZh,
)

// Auxiliary identity map, kept in the same transaction as the Room rows it refers to.
// A Mac card's UUID is independent of its spelling and of the Android review schedule.
internal class MacImport(private val db: AppDatabase) {
    private val sql get() = db.openHelper.writableDatabase

    private fun ensureIndex() {
        sql.execSQL("CREATE TABLE IF NOT EXISTS mac_content (kind TEXT NOT NULL, source TEXT NOT NULL, localId INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(kind,source))")
        sql.execSQL("CREATE TRIGGER IF NOT EXISTS mac_episode_deleted AFTER DELETE ON episodes BEGIN DELETE FROM mac_content WHERE kind='episode' AND localId=OLD.id; END")
        sql.execSQL("CREATE TRIGGER IF NOT EXISTS mac_card_deleted AFTER DELETE ON cards BEGIN DELETE FROM mac_content WHERE kind='card' AND localId=OLD.id; END")
    }

    suspend fun study(id: Long): JSONObject? = withContext(Dispatchers.IO) {
        if (!sql.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name='mac_content'").use { it.moveToFirst() }) return@withContext null
        sql.query("SELECT payload FROM mac_content WHERE kind='episode' AND localId=?", arrayOf<Any>(id)).use {
            if (it.moveToFirst()) JSONObject(it.getString(0)) else null
        }
    }

    private fun record(kind: String, source: String, id: Long, data: String = "") {
        sql.execSQL("INSERT OR REPLACE INTO mac_content(kind,source,localId,payload) VALUES (?,?,?,?)",
            arrayOf<Any>(kind, source, id, data))
    }

    suspend fun merge(context: Context, archive: MacArchive): MacResult {
        val durations = archive.episodes.associate { ep ->
            ep.key to ep.audio?.let { AudioSource.durationMs(context, it.toUri().toString()).also { ms ->
                require(ms > 0 && ep.cues.last().startMs < ms && ep.cues.all { it.endMs <= ms + 30000 })
            } }
        }
        val installed = mutableListOf<File>()
        val obsolete = mutableListOf<File>()
        val media = StudyRepository.episodesDir(context).apply { mkdirs() }
        // Once commit begins, rotation or leaving the dialog must not unlink a committed file.
        return withContext(NonCancellable) {
            val result = try {
                db.withTransaction {
                    ensureIndex()
                    val cards = db.cardDao()
                    val decks = db.deckDao()
                    val episodes = db.episodeDao()
                    val cues = db.cueDao()
                    var added = 0
                    var addedCards = 0
                    var updates = 0
                    val now = System.currentTimeMillis()
                    val mapped = mutableMapOf<String, Long>()
                    sql.query("SELECT source,localId FROM mac_content WHERE kind='card'").use {
                        while (it.moveToNext()) mapped[it.getString(0)] = it.getLong(1)
                    }
                    val books = decks.getAll().associate { it.name to it.id }.toMutableMap()
                    val associated = mutableMapOf<String, Long>()
                    for ((name, incoming) in archive.cards.groupBy { it.deck }) {
                        val deck = books.getOrPut(name) {
                            decks.insert(DeckEntity(name = name, position = books.size, createdAt = now))
                        }
                        val current = cards.getByDeck(deck)
                        val existing = current.associateBy { it.word.trim().lowercase() }.toMutableMap()
                        var order = (current.maxOfOrNull { it.sortKey } ?: -1) + 1
                        for (c in incoming) {
                            val old = mapped[c.id]?.let { cards.getById(it) }
                            val spelling = c.fields.word.trim().lowercase()
                            if (old != null) {
                                val edited = old.withMacText(c.fields)
                                if (edited != old) {
                                    cards.update(edited)
                                    updates++
                                }
                            } else if (spelling !in existing) {
                                val fresh = c.fields.copy(deckId = deck, sortKey = order++)
                                val id = cards.insert(fresh)
                                record("card", c.id, id)
                                existing[spelling] = fresh.copy(id = id)
                                addedCards++
                            }
                            c.source?.let { associated[it] = old?.deckId ?: deck }
                        }
                    }
                    val stored = episodes.getAll().associateBy { it.builtinKey }
                    for (item in archive.episodes) {
                        val key = if (item.audio == null) item.key else "mac-" + item.key
                        val old = stored[key]
                        if (old == null && item.audio == null) continue // Respect removed built-ins.
                        val prior = old?.audio?.takeIf { it.startsWith("file://") }?.toUri()?.path?.let(::File)
                        val audio = if (item.audio != null &&
                            (prior == null || !prior.isFile || !prior.name.startsWith("mac-" + item.hash + "-"))) {
                            val dest = File(media, "mac-" + item.hash + "-" + UUID.randomUUID() + ".mp3")
                            check(item.audio.renameTo(dest))
                            installed += dest
                            if (prior != null && prior.parentFile == media) obsolete += prior
                            dest.toUri().toString()
                        } else old!!.audio
                        val deck = associated[item.key]
                        val id = if (old == null) {
                            added++
                            episodes.insert(EpisodeEntity(title = item.title, series = item.series, audio = audio,
                                durationMs = durations.getValue(item.key)!!, builtinKey = key,
                                deckId = deck, sortKey = 100000, createdAt = now))
                        } else {
                            if (item.audio != null && (audio != old.audio || item.title != old.title || item.series != old.series)) {
                                sql.execSQL("UPDATE episodes SET audio=?,title=?,series=?,durationMs=? WHERE id=?",
                                    arrayOf<Any>(audio, item.title, item.series, durations.getValue(item.key)!!, old.id))
                                updates++
                            }
                            if (deck != null && old.deckId == null) episodes.setDeck(old.id, deck)
                            old.id
                        }
                        val previous = if (old != null) cues.getByEpisode(id) else emptyList()
                        val next = item.cues.mapIndexed { i, line ->
                            val same = previous.getOrNull(i)?.takeIf { it.text == line.text && it.startMs == line.startMs }
                            line.copy(episodeId = id, translation = line.translation.ifBlank { same?.translation.orEmpty() })
                        }
                        if (previous.map { it.copy(id = 0) } != next) {
                            cues.deleteByEpisode(id)
                            cues.insertAll(next)
                            if (old != null) updates++
                        }
                        record("episode", key, id, item.extras)
                    }
                    MacResult(added, addedCards, updates)
                }
            } catch (e: Throwable) {
                installed.forEach { it.delete() }
                throw e
            }
            obsolete.forEach { it.delete() }
            result
        }
    }
}
