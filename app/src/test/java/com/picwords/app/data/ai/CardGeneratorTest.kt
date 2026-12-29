package com.picwords.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CardGeneratorTest {
    private val cardJson = """
        {
          "word": "serendipity",
          "phonetic": "/ˌserənˈdɪpəti/",
          "pos": "n.",
          "level": "c1",
          "meaning": "意外发现珍奇事物的运气；机缘巧合",
          "tip": "serendip（斯里兰卡的旧名）+ity；像在意外之地捡到宝 → 机缘巧合",
          "example": "Meeting her there was pure serendipity.",
          "exampleZh": "在那里遇见她纯属机缘巧合。",
          "scene": "an open treasure chest found by accident on a winding path",
          "background": "Cream Yellow"
        }
    """.trimIndent()

    @Test
    fun `reads a plain JSON answer`() {
        val card = CardGenerator.parse(cardJson)

        assertEquals("/ˌserənˈdɪpəti/", card.phonetic)
        assertEquals("n.", card.pos)
        assertEquals("C1", card.level)
        assertEquals("意外发现珍奇事物的运气；机缘巧合", card.meaning)
        assertEquals("Meeting her there was pure serendipity.", card.example)
        assertEquals("在那里遇见她纯属机缘巧合。", card.exampleZh)
        assertEquals("an open treasure chest found by accident on a winding path", card.scene)
    }

    @Test
    fun `normalises the level and background and treats missing optional fields as blank`() {
        val card = CardGenerator.parse("""{"meaning":"巧合", "level":"c1", "background":"Sky Blue"}""")

        assertEquals("C1", card.level)
        assertEquals("sky blue", card.background)
        assertEquals("", card.phonetic)
        assertEquals("", card.example)
    }

    @Test
    fun `reads an answer wrapped in a code fence with text around it`() {
        val answer = "好的，这是卡片：\n```json\n$cardJson\n```\n希望有帮助。"

        val card = CardGenerator.parse(answer)

        assertEquals("n.", card.pos)
        assertEquals("cream yellow", card.background)
    }

    @Test
    fun `rejects an answer that is not a card`() {
        assertThrows(CardGenerator.ParseException::class.java) { CardGenerator.parse("I cannot help with that.") }
        assertThrows(CardGenerator.ParseException::class.java) { CardGenerator.parse("""{"phonetic":"/x/"}""") }
        assertThrows(CardGenerator.ParseException::class.java) { CardGenerator.parse("""{"meaning": 12""") }
    }

    @Test
    fun `the illustration prompt carries the scene, the background and the house style`() {
        val prompt = CardGenerator.illustrationPrompt(CardGenerator.parse(cardJson))
        assertTrue(prompt.contains("Flat vector illustration of an open treasure chest found by accident on a winding path"))
        assertTrue(prompt.contains("cream yellow background"))
        assertTrue(prompt.contains("no text"))

        val fallback = CardGenerator.illustrationPrompt(CardGenerator.parse("""{"meaning":"巧合"}"""))
        assertTrue(fallback.contains("sky blue background"))
    }

    @Test
    fun `the system prompt names every field the parser reads`() {
        for (key in listOf("phonetic", "pos", "level", "meaning", "tip", "example", "exampleZh", "scene", "background")) {
            assertTrue("\"$key\"", CardGenerator.SYSTEM_PROMPT.contains("\"$key\""))
        }
    }
}
