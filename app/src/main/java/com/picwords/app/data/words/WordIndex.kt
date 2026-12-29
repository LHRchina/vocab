package com.picwords.app.data.words

import com.picwords.app.data.db.CardEntity

/** A word as it is written in a sentence, with the card it belongs to when there is one. */
data class Token(val text: String, val card: CardEntity?)

/**
 * Tells which words of a sentence are on a card, in any common inflection: "booms" goes with the card
 * "booming", "side hustles" with "side hustle". Built from every card; build a new one when they change.
 */
class WordIndex(cards: List<CardEntity>) {
    /** Single-word cards by every stem of the word, the first card winning when stems collide. */
    private val byStem = HashMap<String, CardEntity>()

    /** Phrase cards by their words, for a phrase that is written hyphenated: "side-hustle". */
    private val byPhrase = HashMap<String, CardEntity>()

    /** Phrase cards, longest first, as their words: a list of forms and the card they name. */
    private val phrases = cards
        .map { WordForms.words(it.word) to it }
        .filter { it.first.size > 1 }
        .onEach { byPhrase.putIfAbsent(it.first.joinToString(" "), it.second) }
        .sortedByDescending { it.first.size }

    init {
        for (card in cards) {
            val words = WordForms.words(card.word)
            if (words.size == 1) {
                for (stem in WordForms.stems(words[0])) byStem.putIfAbsent(stem, card)
            }
        }
    }

    /** Splits the sentence into its words; each word carries its card, or null when it is on none. */
    fun annotate(sentence: String): List<Token> {
        val tokens = sentence.trim().split(WHITESPACE).filter { it.isNotEmpty() }.map { Token(it, null) }.toTypedArray()
        val used = arrayOfNulls<CardEntity>(tokens.size)
        for ((words, card) in phrases) {
            var i = 0
            while (i + words.size <= tokens.size) {
                if (words.indices.all { k -> sameWord(tokens[i + k].text, words[k]) }) {
                    for (k in words.indices) if (used[i + k] == null) used[i + k] = card
                    i += words.size
                } else {
                    i++
                }
            }
        }
        for (i in tokens.indices) {
            val card = used[i] ?: lookup(tokens[i].text) ?: continue
            tokens[i] = Token(tokens[i].text, card)
        }
        return tokens.toList()
    }

    /** The card a single word belongs to in any inflection, or null. */
    fun lookup(word: String): CardEntity? {
        val form = WordForms.form(word) ?: return null
        if ('-' in form) byPhrase[form.replace('-', ' ')]?.let { return it }
        return WordForms.stems(form).firstNotNullOfOrNull { byStem[it] }
    }

    /** Whether the two forms share a stem, so "hustles" matches "hustle" and "booming" matches "boom". */
    private fun sameWord(a: String, b: String): Boolean {
        val left = WordForms.stems(WordForms.form(a) ?: return false)
        val right = WordForms.stems(WordForms.form(b) ?: return false)
        return left.any { it in right }
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}

/** The forms a word takes, reduced far enough for matching: see [stems]. */
object WordForms {
    private val LEADING_PUNCTUATION = Regex("^[^\\p{L}\\p{N}]+")
    private val TRAILING_PUNCTUATION = Regex("[^\\p{L}\\p{N}'’-]+$")
    private val WHITESPACE = Regex("\\s+")

    /** The words of a phrase or a single word, lower-case and without punctuation. */
    fun words(text: String): List<String> = text.lowercase().split(WHITESPACE).mapNotNull(::form)

    /** A word cut out of a sentence: "(Hustle," becomes "hustle". Null when nothing letter-like is left. */
    fun form(word: String): String? = word
        .replace('’', '\'')
        .lowercase()
        .replace(LEADING_PUNCTUATION, "")
        .replace(TRAILING_PUNCTUATION, "")
        .trim('\'')
        .ifEmpty { null }

    /**
     * The spellings a form could share a word with: itself, then what is left when a common ending is
     * taken off ("booming": booming, boom, boome). Two forms match when their sets meet, which puts
     * "booms" and "booming" together without listing every ending.
     */
    fun stems(form: String): Set<String> {
        val word = form.lowercase().replace('’', '\'')
        val stems = LinkedHashSet<String>()
        fun add(stem: String, ifAtLeast: Int) {
            if (stem.length >= ifAtLeast) stems += stem
        }

        stems += word
        if (word.isEmpty() || !word.last().isLetter()) return stems
        when {
            word.endsWith("sses") -> add(word.dropLast(2), 1)
            word.endsWith("ies") && word.length > 4 -> add(word.dropLast(3) + "y", 1)
            // "does" and "goes" keep their root of two letters.
            word.endsWith("es") && word.length > 3 -> add(word.dropLast(2), 2)
            // "class", "bus" and "this" are not plurals.
            word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") && !word.endsWith("is") && word.length > 3 ->
                add(word.dropLast(1), 2)
        }
        if (word.endsWith("ied") && word.length > 4) add(word.dropLast(3) + "y", 1)
        if (word.endsWith("ed")) {
            // "used" and "agreed" keep their e; "altered" loses the whole ending.
            if (word.length > 3 && word[word.length - 2] == 'e') add(word.dropLast(1), 2)
            if (word.length > 5) add(word.dropLast(2), 4)
            // "dubbed" and "planned" drop the consonant that was doubled as well.
            val stem = word.dropLast(2)
            val last = stem.lastOrNull() ?: ' '
            if (stem.length >= 3 && last == stem[stem.length - 2] && last !in "lsz") add(stem.dropLast(1), 2)
        }
        if (word.endsWith("ing") && word.length > 4) {
            val stem = word.dropLast(3)
            add(stem, 2)
            add(stem + "e", 4)
            // "running" runs on "run".
            val last = stem.lastOrNull() ?: ' '
            if (stem.length >= 3 && last == stem[stem.length - 2] && last !in "lsz") add(stem.dropLast(1), 2)
        }
        if (word.endsWith("ly") && word.length > 5) add(word.dropLast(2), 4)
        return stems
    }
}
