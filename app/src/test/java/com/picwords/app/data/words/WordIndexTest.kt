package com.picwords.app.data.words

import com.picwords.app.data.db.CardEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordIndexTest {
    /** A card whose meaning is its word, so a match can be told by the meaning. */
    private fun card(word: String) = CardEntity(deckId = 1L, word = word, meaning = word)

    private val index = WordIndex(
        listOf(
            card("booming"),
            card("gig economy"),
            card("side hustle"),
            card("opportunity"),
            card("run"),
            card("class"),
            card("on"),
            card("plan"),
        ),
    )

    @Test
    fun `a word is found in any common inflection`() {
        assertEquals("booming", index.lookup("booms")?.meaning)
        assertEquals("booming", index.lookup("Boom.")?.meaning)
        assertEquals("opportunity", index.lookup("opportunities,")?.meaning)
        assertEquals("opportunity", index.lookup("Opportunities")?.meaning)
        assertEquals("run", index.lookup("running")?.meaning)
        assertEquals("class", index.lookup("classes")?.meaning)
        // The consonant that was doubled before -ed is dropped again.
        assertEquals("plan", index.lookup("planned")?.meaning)
    }

    @Test
    fun `words that merely share an ending are kept apart`() {
        assertNull(index.lookup("glass"))
        assertNull(index.lookup("only"))
        assertNull(index.lookup("bus"))
        assertNull(index.lookup("boomerang"))
        assertNull(index.lookup("…"))
        assertNull(index.lookup(" "))
    }

    @Test
    fun `the words of a sentence are split and marked with their card`() {
        val tokens = index.annotate("A side hustle is a great way to boost the gig economy, which is booming.")

        assertEquals(
            listOf("side", "hustle", "gig", "economy,", "booming."),
            tokens.filter { it.card != null }.map { it.text },
        )
        assertEquals("side hustle", tokens[2].card?.meaning)
        assertEquals("gig economy", tokens[11].card?.meaning)
        assertEquals("booming", tokens[14].card?.meaning)
        assertNull(tokens[0].card)
    }

    @Test
    fun `a phrase is recognised with its last word inflected`() {
        val tokens = index.annotate("One side hustle leads to another.")

        assertEquals("side hustle", tokens[2].card?.meaning)
        assertEquals("side hustle", index.lookup("side-hustle,")?.meaning)
    }

    @Test
    fun `a word is cut out of its punctuation`() {
        assertEquals("hustle", WordForms.form("(Hustle,"))
        assertEquals("don't", WordForms.form("don’t"))
        assertEquals("dogs", WordForms.form("dogs'"))
        assertNull(WordForms.form("—"))
        assertNull(WordForms.form("..."))
    }

    @Test
    fun `stems are the word and what is left of its common endings`() {
        assertEquals(setOf("booming", "boom", "boome"), WordForms.stems("booming"))
        assertEquals(setOf("classes", "class"), WordForms.stems("classes"))
        assertEquals(setOf("class"), WordForms.stems("class"))
        assertEquals(setOf("goes", "go"), WordForms.stems("goes"))
        assertEquals(setOf("used", "use"), WordForms.stems("used"))
        assertEquals(setOf("only"), WordForms.stems("only"))
        assertEquals(setOf("running", "runn", "run", "runne"), WordForms.stems("running"))
    }

    @Test
    fun `an empty index knows no words`() {
        assertNull(WordIndex(emptyList()).lookup("word"))
        assertEquals(listOf(Token("A", null), Token("word.", null)), WordIndex(emptyList()).annotate("A word."))
    }
}
