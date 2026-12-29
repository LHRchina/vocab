package com.picwords.app.data.ai

import org.json.JSONException
import org.json.JSONObject

/** The text of a card as the model fills it in. [scene] and [background] describe the illustration to draw for it. */
data class GeneratedCard(
    val phonetic: String,
    val pos: String,
    val level: String,
    val meaning: String,
    val tip: String,
    val example: String,
    val exampleZh: String,
    val scene: String,
    val background: String,
)

/** Turns a word into a card with GLM: the prompt, the parsing of its answer, and the illustration prompt. */
object CardGenerator {
    class ParseException(cause: Throwable) : Exception(cause)

    const val SYSTEM_PROMPT = """你为中文母语者编写英语词汇卡片。用户会给你一个英文单词或短语，请为它生成一张卡片。
只输出一个 JSON 对象，不要输出 JSON 之外的任何文字，也不要使用 Markdown 代码块。字段如下：
- "word"：原样返回用户给出的单词或短语
- "phonetic"：美式音标，两端加斜线，例如 /ˈbuːmɪŋ/
- "pos"：词性，只能是 n.、v.、adj.、adv.、prep.、conj.、phr.（短语）、idiom（习语）之一
- "level"：CEFR 等级，只能是 A1、A2、B1、B2、C1、C2 之一
- "meaning"：中文释义，不含词性；多个义项用分号分隔
- "tip"：一句话的记忆技巧：优先拆词根词缀或合成词，其次谐音或联想；40 个汉字以内
- "example"：一句自然地道的英文例句，体现常见用法，8 到 18 个词
- "exampleZh"：例句的中文翻译
- "scene"：一句英文，描述一张表现该词含义的插图画面。具体名词画事物本身；抽象词或习语用直观的视觉比喻（例如"灵活性"画一根被拉伸的弹簧）。画面里不要出现文字
- "background"：插图背景色，只能是 sky blue、mint green、cream yellow、peach、lilac、blush pink、light gray 之一
释义和翻译用简体中文。有多个常见义项时，释义取最常见的两到三个。"""

    fun userPrompt(word: String): String = "单词或短语：$word"

    /** Reads the card out of the model's answer, which should be a JSON object with or without a code fence. */
    fun parse(content: String): GeneratedCard = try {
        read(JSONObject(extractObject(content)))
    } catch (e: JSONException) {
        throw ParseException(e)
    }

    /** The card fields of one JSON object; the same fields come back for each word of a whole episode. */
    fun read(json: JSONObject): GeneratedCard {
        if (json.optString("meaning").isBlank()) throw ParseException(IllegalStateException("no meaning"))
        return GeneratedCard(
            phonetic = json.optString("phonetic").trim(),
            pos = json.optString("pos").trim(),
            level = json.optString("level").trim().uppercase(),
            meaning = json.optString("meaning").trim(),
            tip = json.optString("tip").trim(),
            example = json.optString("example").trim(),
            exampleZh = json.optString("exampleZh").trim(),
            scene = json.optString("scene").trim(),
            background = json.optString("background").trim().lowercase(),
        )
    }

    /** The picture prompt for the image model, written to match the style of the bundled illustrations. */
    fun illustrationPrompt(card: GeneratedCard): String {
        val scene = card.scene.ifBlank { "a simple symbolic picture" }
        val background = card.background.ifBlank { "sky blue" }
        return "Flat vector illustration of $scene. Minimal style built from simple geometric shapes and soft rounded forms, " +
            "a solid $background background with one large, slightly lighter circle behind the subject, subject centred, " +
            "two or three tiny sparkles, soft darker shades for depth, no outlines, no text, no letters, no numbers, no logo."
    }

    /** The JSON object in the model's answer, which may sit in a code fence or between other text. */
    fun extractObject(content: String): String {
        var text = content.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```")
            val fence = text.lastIndexOf("```")
            if (fence >= 0) text = text.substring(0, fence)
            text = text.trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw ParseException(IllegalStateException("no JSON object"))
        return text.substring(start, end + 1)
    }
}
