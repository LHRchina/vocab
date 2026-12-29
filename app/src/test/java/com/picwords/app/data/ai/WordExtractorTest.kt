package com.picwords.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WordExtractorTest {
    private fun item(word: String, level: String = "C1", example: String = "… <b>$word</b> …") =
        """{"word": "$word", "phonetic": "/x/", "pos": "n.", "level": "$level", "meaning": "释义", "tip": "技巧",
            "example": "$example", "exampleZh": "翻译", "scene": "a scene", "background": "Sky Blue"}"""

    @Test
    fun `reads the words out of a fenced answer, in order and each once`() {
        val answer = "好的：\n```json\n{\"words\": [" +
            item("Magnate") + ", " + item("shun", example = "often <b>shunning</b> the rapid buying of shares") + ", " +
            item("tidbit", level = "B2") + ", " + item("magnate") + ", " + item("  ") + ", {\"word\": \"x\"}]}\n```"

        val words = WordExtractor.parse(answer, "C1")

        assertEquals(listOf("magnate", "shun"), words.map { it.word })
        assertEquals("/x/", words.first().card.phonetic)
        assertEquals("sky blue", words.first().card.background)
        // A word marked in its inflected form stays as it was marked.
        assertEquals("often <b>shunning</b> the rapid buying of shares", words[1].card.example)
    }

    @Test
    fun `the lowest level decides what is kept, and a missing level is kept`() {
        val answer = "{\"words\": [" + item("tidbit", level = "B2") + ", " + item("halo", level = "c1") + ", " +
            item("further", level = "") + "]}"

        assertEquals(listOf("halo", "further"), WordExtractor.parse(answer, "C1").map { it.word })
        assertEquals(listOf("tidbit", "halo", "further"), WordExtractor.parse(answer, "B2").map { it.word })
        assertEquals(3, WordExtractor.parse(answer).size)
        assertEquals(1, WordExtractor.rank("A1"))
        assertEquals(6, WordExtractor.rank("c2"))
        assertEquals(0, WordExtractor.rank(""))
    }

    @Test
    fun `an answer without the words is rejected`() {
        assertThrows(CardGenerator.ParseException::class.java) { WordExtractor.parse("I cannot help with that.") }
        assertThrows(CardGenerator.ParseException::class.java) { WordExtractor.parse("""{"cards": []}""") }
        assertThrows(CardGenerator.ParseException::class.java) { WordExtractor.parse("""{"words": ""}""") }
    }

    @Test
    fun `a word marked wrongly in its example is marked right`() {
        val example = "The US billionaire, business <b>magnate</b> and philanthropist was often described as..."

        assertEquals(
            "The US billionaire, business magnate and <b>philanthropist</b> was often described as...",
            WordExtractor.markTarget("philanthropist", example),
        )
    }

    @Test
    fun `the word is marked in whatever form and spelling it takes in the sentence`() {
        assertEquals("growth and <b>prioritising</b> growth", WordExtractor.markTarget("prioritize", "<b>growth</b> and prioritising growth"))
        assertEquals("companies that were <b>undervalued</b>", WordExtractor.markTarget("undervalue", "companies that were undervalued"))
        assertEquals("It was <b>dubbed</b> the Woodstock", WordExtractor.markTarget("dub", "It was dubbed the Woodstock"))
    }

    @Test
    fun `a word missing from its example loses the mark on another word`() {
        assertEquals(
            "I do not recall or I don't know.",
            WordExtractor.markTarget("testimony", "I do not <b>recall</b> or I don't know."),
        )
    }

    @Test
    fun `a phrase is marked whole, or by its first word where only that appears`() {
        assertEquals("lower down the <b>pecking order</b> than", WordExtractor.markTarget("pecking order", "lower down the pecking order than"))
        assertEquals("a <b>roller</b> coaster", WordExtractor.markTarget("roller coaster ride", "a roller coaster"))
    }

    @Test
    fun `the prompt carries the level, the known words and the subtitles`() {
        val prompt = WordExtractor.extractionPrompt("C1", listOf("booming", "gig economy"), "Line one. Line two.")

        assertTrue(prompt.contains("CEFR 等级不低于 C1"))
        assertTrue(prompt.contains("最多 ${WordExtractor.MAX_WORDS} 个"))
        assertTrue(prompt.contains("已学单词（不要列出）：booming, gig economy"))
        assertTrue(prompt.endsWith("字幕：\nLine one. Line two."))

        val bare = WordExtractor.extractionPrompt("C2", emptyList(), "Line.")
        assertTrue(bare.contains("最低 CEFR 等级：C2"))
        assertTrue("已学单词（不要列出）" !in bare)
    }

    @Test
    fun `the system prompt names every field the cards are read from`() {
        for (key in listOf("word", "phonetic", "pos", "level", "meaning", "tip", "example", "exampleZh", "scene", "background")) {
            assertTrue("\"$key\"", WordExtractor.SYSTEM_PROMPT.contains("\"$key\""))
        }
    }

    @Test
    fun `the words the user chose are asked for with the lines they are in`() {
        val lines = listOf("Life is a roller coaster ride.", "A side hustle pays.", "They said it was a win-win.", "Ride on.")

        val context = WordExtractor.context(listOf("side hustle", "win-win"), lines)

        assertEquals("A side hustle pays.\nThey said it was a win-win.", context)
        assertTrue(WordExtractor.describePrompt(listOf("side hustle"), context).contains("要写的词：side hustle"))
        val elsewhere = WordExtractor.describePrompt(listOf("kettle"), WordExtractor.context(listOf("kettle"), lines))
        assertTrue(elsewhere.contains("字幕里没有找到这些词"))
    }
}
