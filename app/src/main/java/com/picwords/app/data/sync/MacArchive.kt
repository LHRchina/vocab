package com.picwords.app.data.sync

import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.CueEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

internal data class MacCard(val id: String, val deck: String, val fields: CardEntity, val source: String?)
internal data class MacEpisode(
    val key: String, val title: String, val series: String, val cues: List<CueEntity>,
    val extras: String, val audio: File?, val hash: String?,
)
internal data class MacArchive(val cards: List<MacCard>, val episodes: List<MacEpisode>)

internal fun JSONArray.rows() = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.label(name: String) = getString(name).trim().also { require(it.isNotBlank() && it.length <= 4096) }

internal object MacReader {
    private const val MAX_MANIFEST = 16 * 1024 * 1024L
    private const val MAX_AUDIO = 1_900_000_000L
    private val builtins = setOf("bbc_news_20261203", "ft_cognition", "podcast_p01")

    // A streaming reader for the exact layout emitted by PhoneArchive. Never extract user paths.
    fun read(input: InputStream, stage: File, progress: (Long) -> Unit = {}): MacArchive {
        ZipInputStream(input.buffered()).use { zip ->
            var transferred = 0L
            val buffer = ByteArray(65536)
            fun entry(name: String, out: OutputStream, limit: Long, hash: MessageDigest? = null) {
                val item = zip.nextEntry
                require(item != null && item.name == name && item.size in 1..limit)
                var size = 0L
                while (true) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    size += n
                    require(size <= limit)
                    hash?.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                    progress(transferred + size)
                }
                require(size == item.size)
                transferred += size
                zip.closeEntry()
            }
            val raw = ByteArrayOutputStream()
            entry("manifest.json", raw, MAX_MANIFEST)
            val json = JSONObject(raw.toString("UTF-8"))
            require(json.getString("format") == "picwords-sync" && json.getInt("version") == 1)
            val cards = json.getJSONArray("cards").rows().map { row ->
                MacCard(
                    UUID.fromString(row.getString("id")).toString(), row.label("deck"),
                    CardEntity(
                        deckId = 0, word = row.label("word"), meaning = row.getString("meaning"),
                        level = row.optString("level"), phonetic = row.optString("phonetic"),
                        pos = row.optString("pos"), tip = row.optString("tip"),
                        example = row.optString("example"), exampleZh = row.optString("exampleZh"),
                    ), row.optString("episodeKey").ifBlank { null },
                )
            }
            require(cards.map { it.id }.distinct().size == cards.size)
            val episodes = json.getJSONArray("episodes").rows().mapIndexed { index, row ->
                val key = row.label("key")
                require(key.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
                val lines = row.getJSONArray("cues")
                val zh = row.getJSONArray("translations")
                require(lines.length() > 0 && (zh.length() == 0 || zh.length() == lines.length()))
                val cues = (0 until lines.length()).map { i ->
                    val c = lines.getJSONArray(i)
                    val start = c.getLong(0)
                    val end = c.getLong(1)
                    require(start >= 0 && end > start && c.getString(3).isNotBlank())
                    CueEntity(episodeId = 0, idx = i, startMs = start, endMs = end,
                        speaker = c.getString(2), text = c.getString(3), translation = zh.optString(i, ""))
                }
                require(cues.zipWithNext().all { it.first.startMs <= it.second.startMs })
                val study = row.getJSONObject("practice")
                for (part in listOf("before", "after")) {
                    for (q in study.getJSONArray(part).rows()) {
                        q.label("question")
                        q.getString("chinese")
                        q.getString("hint")
                        require(!q.has("cue") || q.getInt("cue") in cues.indices)
                    }
                }
                val terms = row.getJSONArray("terms")
                for (t in terms.rows()) {
                    t.label("word")
                    require(t.getInt("index") in cues.indices && t.getInt("count") > 0)
                }
                val extras = JSONObject().put("terms", terms).put("practice", study).toString()
                require(extras.toByteArray().size < 1_500_000)
                val sha = row.optString("audioSHA256").ifBlank { null }
                val file = if (sha != null) {
                    require(key !in builtins && sha.matches(Regex("[0-9a-f]{64}")))
                    val file = File(stage, "$index.mp3")
                    val digest = MessageDigest.getInstance("SHA-256")
                    file.outputStream().use { entry("audio-$index.mp3", it, MAX_AUDIO + raw.size() - transferred, digest) }
                    require(digest.digest().joinToString("") { "%02x".format(it) } == sha)
                    file
                } else {
                    require(key in builtins)
                    null
                }
                MacEpisode(key, row.label("title"), row.optString("series"), cues, extras, file, sha)
            }
            require(episodes.map { it.key }.distinct().size == episodes.size && zip.nextEntry == null)
            require(episodes.isNotEmpty() || cards.isNotEmpty())
            return MacArchive(cards, episodes)
        }
    }
}
