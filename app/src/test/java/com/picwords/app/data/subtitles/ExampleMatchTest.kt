package com.picwords.app.data.subtitles

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleMatchTest {
    private val line = "Did you know that the gig economy where people work on individual " +
        "projects or short term tasks is booming."

    @Test
    fun `an example shortened from the line matches it`() {
        // "is" is too short a word to count.
        assertEquals(listOf(listOf("the", "gig", "economy", "booming")), ExampleMatch.stretches("the gig economy is booming"))
        assertEquals(4, ExampleMatch.score(ExampleMatch.stretches("the gig economy is booming"), line))
    }

    @Test
    fun `a line needs nearly all of the example's words`() {
        val stretch = ExampleMatch.stretches("the gig economy is booming")

        assertEquals(0, ExampleMatch.score(stretch, "There are so many options these days."))
        // "the" and "economy" only
        assertEquals(0, ExampleMatch.score(stretch, "The economy is growing fast."))
        // Three of the four words, in order, but one short
        assertEquals(0, ExampleMatch.score(stretch, "The gig economy is growing fast."))
    }

    @Test
    fun `a word said differently still matches`() {
        val stretch = ExampleMatch.stretches("earning income through advertising sponsorships")

        assertEquals(4, ExampleMatch.score(stretch, "Many creators earn income through advertising sponsorships."))
        assertEquals(0, ExampleMatch.score(stretch, "Many creators earn money through advertising deals."))
    }

    @Test
    fun `the words have to be in the example's order`() {
        // "starting", "feel", "bit" and "overwhelmed" is what counts.
        val stretch = ExampleMatch.stretches("I'm starting to feel a bit overwhelmed")

        assertEquals(0, ExampleMatch.score(stretch, "A bit overwhelming, to feel like you're starting over."))
    }

    @Test
    fun `markup, capitalisation and punctuation are ignored`() {
        val stretch = ExampleMatch.stretches("The <b>Gig Economy</b>… is <b>booming</b>.")

        // The stretch after the omission is too short to be looked for on its own.
        assertEquals(listOf(listOf("the", "gig", "economy")), stretch)
        assertEquals(3, ExampleMatch.score(stretch, line.uppercase()))
    }

    @Test
    fun `the stretch found in the line counts`() {
        val stretches = ExampleMatch.stretches("the gig economy is booming ... freelancers are happier than ever")

        assertEquals(
            listOf(listOf("the", "gig", "economy", "booming"), listOf("freelancers", "are", "happier", "than", "ever")),
            stretches,
        )
        assertEquals(5, ExampleMatch.score(stretches, "Freelancers are happier than ever before."))
        assertEquals(4, ExampleMatch.score(stretches, line))
    }

    @Test
    fun `too short examples are not looked for`() {
        assertEquals(emptyList<List<String>>(), ExampleMatch.stretches("sell it"))
        assertEquals(emptyList<List<String>>(), ExampleMatch.stretches("<b>Handmade</b>"))
        assertEquals(emptyList<List<String>>(), ExampleMatch.stretches("so as to do it"))
        assertEquals(listOf(listOf("selling", "handmade", "items")), ExampleMatch.stretches("selling <b>handmade</b> items"))
        assertEquals(listOf(listOf("intrigued")), ExampleMatch.stretches("I'm intrigued."))
    }
}
