package com.picwords.app.data.subtitles

import kotlin.math.max

/**
 * Tells whether a subtitle line is where a card's example sentence comes from. Examples are often
 * shortened from what was said — a clause dropped, a name swapped — so a line matches when nearly all of
 * the example's words turn up in it, in the same order, though not necessarily next to each other.
 */
object ExampleMatch {
    /** A stretch of an example has to have this many words to be looked for. */
    private const val MIN_WORDS = 3

    /** At least four of a stretch's words in five have to turn up in the line, so of a few words all but one. */
    private const val WORDS_NEEDED = 4
    private const val WORDS_OUT_OF = 5

    /** Words shorter than this ("a", "is", "to") are too common to tell lines apart and are not counted. */
    private const val SHORT = 3

    private val TAG = Regex("<[^>]+>")
    private val OMISSION = Regex("\\.{2,}|…")
    private val NON_WORD = Regex("[^a-z0-9]+")

    /**
     * The stretches between the example's omissions ("..."), as lower-case words without markup and without
     * the short common words; stretches too short to be looked for are left out.
     */
    fun stretches(example: String): List<List<String>> =
        OMISSION.split(TAG.replace(example, " "))
            .filter { words(it).size >= MIN_WORDS }
            .map(::counted)
            .filter { it.isNotEmpty() }

    /**
     * How many of the example's words [line] has in order, when that is enough for the line to be where the
     * example comes from; 0 otherwise.
     */
    fun score(stretches: List<List<String>>, line: String): Int {
        val lineWords = counted(line)
        var best = 0
        for (stretch in stretches) {
            val matched = inOrder(stretch, lineWords)
            if (matched * WORDS_OUT_OF >= stretch.size * WORDS_NEEDED && matched > best) best = matched
        }
        return best
    }

    private fun words(text: String): List<String> = NON_WORD.split(text.lowercase()).filter { it.isNotEmpty() }

    private fun counted(text: String): List<String> = words(text).filter { it.length >= SHORT }

    /** The length of the longest part of [first] that [second] contains in the same order. */
    private fun inOrder(first: List<String>, second: List<String>): Int {
        var previous = IntArray(second.size + 1)
        for (word in first) {
            val current = IntArray(second.size + 1)
            for (j in second.indices) {
                current[j + 1] = if (word == second[j]) previous[j] + 1 else max(previous[j + 1], current[j])
            }
            previous = current
        }
        return previous[second.size]
    }
}
