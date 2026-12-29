package com.picwords.app.data.ai

import com.picwords.app.data.words.WordForms
import org.json.JSONException
import org.json.JSONObject

/** A word picked from an episode's subtitles, with the card GLM wrote for it. */
data class ExtractedWord(val word: String, val card: GeneratedCard)

/**
 * Finds the words worth learning in the subtitles of an episode with GLM: the prompts, the parsing of the
 * answer, and the mending of the example sentences that come with it. An answer that cannot be read is a
 * [CardGenerator.ParseException], as with a single card.
 */
object WordExtractor {
    /** The lowest levels that can be asked for, and the one asked for unless the user picks another. */
    val LEVELS = listOf("B2", "C1", "C2")
    const val DEFAULT_LEVEL = "C1"

    /** At most this many words are asked for, which keeps the answer within its output budget. */
    const val MAX_WORDS = 30

    /** Picking words out of a transcript is not asked to be thought hard about; this keeps the wait short. */
    const val EFFORT = "low"
    const val MAX_TOKENS = 16384

    const val SYSTEM_PROMPT = """你为中文母语者编写英语词汇卡片，素材是一段英语节目的字幕转写（由语音识别生成，可能有个别识别错误）。
只输出一个 JSON 对象，不要输出 JSON 之外的任何文字，也不要使用 Markdown 代码块：
{"words": [{"word": "…", "phonetic": "…", "pos": "…", "level": "…", "meaning": "…", "tip": "…", "example": "…", "exampleZh": "…", "scene": "…", "background": "…"}]}
字段：
- "word"：单词或短语的词典形式：动词用原形，名词用单数，全部小写，不含标点
- "phonetic"：美式音标，两端加斜线，例如 /ˈbuːmɪŋ/；短语留空
- "pos"：词性，只能是 n.、v.、adj.、adv.、prep.、conj.、phr.（短语）、idiom（习语）之一
- "level"：CEFR 等级，只能是 A1、A2、B1、B2、C1、C2 之一
- "meaning"：中文释义，不含词性；多个义项用分号分隔，取最常见的两到三个
- "tip"：一句话的记忆技巧：优先拆词根词缀或合成词，其次谐音或联想；40 个汉字以内
- "example"：字幕中含这个词的原文片段，8 到 18 个词，太长时用 ... 省略；把目标词在句中的实际拼写用 <b></b> 包起来
- "exampleZh"：例句的中文翻译
- "scene"：一句英文，描述一张表现该词含义的插图画面。具体名词画事物本身；抽象词或习语用直观的视觉比喻。画面里不要出现文字
- "background"：插图背景色，只能是 sky blue、mint green、cream yellow、peach、lilac、blush pink、light gray 之一
释义和翻译用简体中文。"""

    /** Asks for the words of [transcript] at or above [minLevel], leaving out the [known] ones. */
    fun extractionPrompt(minLevel: String, known: List<String>, transcript: String): String = buildString {
        append("请通读下面的字幕，找出 CEFR 等级不低于 $minLevel 的单词和短语：习语和固定搭配作为整体列出（如 burn the midnight oil）；")
        append("跳过专有名词（人名、地名、机构名）和已学单词。从中选出最值得中文学习者学习的词，按在字幕中首次出现的先后顺序排列，")
        append("最多 $MAX_WORDS 个。\n\n")
        append("最低 CEFR 等级：$minLevel\n")
        if (known.isNotEmpty()) append("已学单词（不要列出）：${known.joinToString(", ")}\n")
        append("\n字幕：\n$transcript")
    }

    /** Asks for cards for words the user chose themselves, quoting from [context] where they appear. */
    fun describePrompt(words: List<String>, context: String): String = buildString {
        append("学习者自己挑了下面这些词或短语，请为它们各写一张卡片，\"level\" 按实际难度填写，不必达到任何门槛。")
        append("例句优先从给出的字幕片段中摘录；片段里没有这个词时，自拟一句自然的例句。\n\n")
        append("要写的词：${words.joinToString(", ")}\n")
        append(if (context.isBlank()) "字幕里没有找到这些词。" else "\n字幕片段：\n$context")
    }

    /** The lines of the subtitles in which any of the [words] appears, for the model to quote from. */
    fun context(words: List<String>, lines: List<String>): String =
        lines.filter { line -> words.any { word -> WordForms.words(word).firstOrNull()?.let { contains(line, it) } == true } }
            .take(MAX_CONTEXT_LINES)
            .joinToString("\n")

    /**
     * The words of the model's answer, each once, in its order. With a [minLevel], the words below it are
     * left out; one whose level is missing is kept.
     */
    fun parse(content: String, minLevel: String? = null): List<ExtractedWord> {
        val json = try {
            JSONObject(CardGenerator.extractObject(content))
        } catch (e: JSONException) {
            throw CardGenerator.ParseException(e)
        }
        val items = json.optJSONArray("words") ?: throw CardGenerator.ParseException(IllegalStateException("no words"))
        val found = LinkedHashMap<String, ExtractedWord>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val word = WordForms.words(item.optString("word")).joinToString(" ")
            if (word.isEmpty()) continue
            val card = try {
                CardGenerator.read(item)
            } catch (e: CardGenerator.ParseException) {
                continue
            }
            if (minLevel != null && rank(card.level) in 1 until rank(minLevel)) continue
            found.putIfAbsent(word, ExtractedWord(word, card.copy(example = markTarget(word, card.example))))
        }
        return found.values.toList()
    }

    /** A1 is 1 and C2 is 6; a level that is not one of the six is 0. */
    fun rank(level: String): Int = LEVEL_ORDER.indexOf(level.trim().uppercase()) + 1

    /**
     * The example with its target word marked. The model is asked to wrap the word in <b> tags; when it marks
     * another word, or none, the word is marked here in whatever form it takes in the sentence, and the tag
     * on the other word goes.
     */
    fun markTarget(word: String, example: String): String {
        val marked = BOLD.find(example)?.groupValues?.get(1)
        if (marked != null && sameWord(marked, word)) return example.trim()
        val plain = example.replace(ANY_TAG, "")
        val target = WordForms.words(word)
        val single = target.firstOrNull() ?: return plain.trim()
        val tokens = TOKEN.findAll(plain).toList()
        // A phrase is marked whole where its words follow one another.
        val start = tokens.indices.firstOrNull { first ->
            first + target.size <= tokens.size && target.indices.all { k -> sameWord(tokens[first + k].value, target[k]) }
        }
        if (start != null) return wrap(plain, tokens[start].range.first, tokens[start + target.size - 1].range.last + 1)
        // Otherwise the word that matches best, the longest, is marked.
        val hit = tokens.filter { sameWord(it.value, single) }.maxByOrNull { it.value.length } ?: return plain.trim()
        return wrap(plain, hit.range.first, hit.range.last + 1)
    }

    private fun wrap(text: String, from: Int, to: Int) = text.substring(0, from) + "<b>" + text.substring(from, to) + "</b>" + text.substring(to)

    private fun contains(line: String, word: String) = TOKEN.findAll(line).any { sameWord(it.value, word) }

    /** Whether two written forms share a word: "shunning" and "shun", "prioritising" and "prioritize". */
    private fun sameWord(a: String, b: String): Boolean {
        val left = WordForms.form(a) ?: return false
        val right = WordForms.form(b) ?: return false
        return variants(left).any { it in variants(right) }
    }

    /** The stems of a form, with -ise and -ize spellings treated as one. */
    private fun variants(form: String): Set<String> =
        WordForms.stems(form).flatMap { listOf(it, it.replace("iz", "is")) }.toSet()

    private val BOLD = Regex("<b>(.*?)</b>", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("<[^>]+>")
    private val TOKEN = Regex("[\\p{L}\\p{N}'’-]+")
    private val LEVEL_ORDER = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    private const val MAX_CONTEXT_LINES = 8
}
