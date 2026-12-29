package com.picwords.app.data.subtitles

/** One line of subtitles: when it is spoken, by whom, and what is said. */
data class SubtitleCue(val startMs: Long, val endMs: Long, val speaker: String, val text: String)

/**
 * Reads subtitle files: SRT and WebVTT blocks, LRC lines, and the timestamped lines of a speech-recognition
 * transcript such as "[0:02.750 – 0:07.975] A: Hello…". The format is told from the content, so the file
 * name does not matter.
 */
object Subtitles {
    /** Reads every line of [text]; empty when no timed line could be recognised. */
    fun parse(text: String): List<SubtitleCue> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val cues = if (lines.any { BLOCK_TIME.containsMatchIn(it) || it.trimStart().startsWith("WEBVTT") }) {
            parseBlocks(lines)
        } else {
            parseTimedLines(lines)
        }
        return closeOpenEnds(cues.sortedBy { it.startMs })
    }

    /**
     * The line being spoken at [positionMs]: the last one that has started, or -1 before the first. A line
     * stays current during a pause that follows it, until the next one starts.
     */
    fun indexAt(startTimes: List<Long>, positionMs: Long): Int {
        var low = 0
        var high = startTimes.size - 1
        var found = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (startTimes[middle] <= positionMs) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }

    /** "00:00:02,750", "0:02.750" or "00:02.75" in milliseconds, or null for anything else. */
    fun timestamp(text: String): Long? {
        val match = TIME_ONLY.matchEntire(text.trim()) ?: return null
        val hours = match.groupValues[1].dropLast(1).toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLong()
        val seconds = match.groupValues[3].toLong()
        // LRC writes hundredths, SRT thousandths; either way the fraction is a decimal part of a second.
        val fraction = match.groupValues[4].padEnd(3, '0').ifEmpty { "0" }.toLong()
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + fraction
    }

    private const val OPEN_END = -1L

    /** How long a line without an end time stays up when nothing follows straight away. */
    private const val MAX_OPEN_END_MS = 10_000L

    private const val TIME = """(\d{1,3}:)?(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?"""

    private val TIME_ONLY = Regex("^$TIME$")

    /** A start time right at the start of the line followed by an arrow: the SRT and WebVTT layout. */
    private val BLOCK_TIME = Regex("""^\s*$TIME\s*-->""")

    private val BLOCK_LINE = Regex("""^(?<from>$TIME)\s*-->\s*(?<to>$TIME)\s*(?<rest>.*)$""")

    /** What separates the two times inside a bracket: "–", "-", "~" or "-->". */
    private val SEPARATORS = Regex("""\s*[-–—~>]+\s*""")

    /** "[00:12.34](00:15.00)", the end time of enhanced LRC. */
    private val END_IN_PARENS = Regex("""^\s*\(($TIME)\)""")

    private val ANY_TAG = Regex("<[^>]*>")

    /**
     * A speaker label before the text, as transcripts write it: "A: …", "Paul: …", "主持人：…". A label of
     * several words is only taken for what is numbered, such as "Speaker 1", so that a sentence with a
     * colon in it is not cut in two.
     */
    private val SPEAKER = Regex("""^([^\s:：]{1,24}|\S.{0,30}?\s\d{1,2})[:：]\s*(\S.*)$""")

    /** WebVTT's speaker tag. */
    private val VOICE_TAG = Regex("""^<v\s+([^>]+)>\s*(\S.*)$""")

    /** WebVTT cue settings after the times, such as "align:start position:0%", which are not text. */
    private val CUE_SETTINGS = Regex("""^(?:[A-Za-z-]+:\S+(?:\s+|$))*$""")

    private val WHITESPACE = Regex("""\s+""")

    /** SRT and WebVTT: a line with the times, then the text lines up to a blank line. */
    private fun parseBlocks(lines: List<String>): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val text = StringBuilder()
        var start = OPEN_END
        var end = OPEN_END

        fun flush() {
            if (start >= 0L) add(cues, start, end, text.toString())
            start = OPEN_END
            text.setLength(0)
        }

        var header = false
        var skipping = false
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) {
                flush()
                header = false
                skipping = false
            } else if (skipping) {
                // A NOTE, STYLE or REGION block goes on until a blank line.
            } else if (line.startsWith("WEBVTT")) {
                header = true
            } else if (header) {
                // The header's own lines, such as "Kind: captions".
            } else if (line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
                flush()
                skipping = true
            } else {
                val time = BLOCK_LINE.matchEntire(line)
                if (time != null) {
                    flush()
                    start = timestamp(time.groups["from"]!!.value)!!
                    end = timestamp(time.groups["to"]!!.value)!!
                    // What follows the times is cue settings in WebVTT, and text only in loose files.
                    val rest = time.groups["rest"]!!.value.trim()
                    if (rest.isNotEmpty() && !CUE_SETTINGS.matches(rest)) text.append(' ').append(rest)
                } else if (start >= 0L) {
                    text.append(' ').append(line)
                }
                // Anything before the first time line is left out, SRT's cue numbers included.
            }
        }
        flush()
        return cues
    }

    /**
     * Lines that start with their time in brackets: LRC ("[00:12.34]…"), transcripts that give a range
     * ("[0:02.750 – 0:07.975] A: …") and LRC files that repeat a line by listing several times.
     */
    private fun parseTimedLines(lines: List<String>): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        for (raw in lines) {
            var rest = raw.trim()
            val starts = ArrayList<Long>()
            var end = OPEN_END
            while (true) {
                if (rest.startsWith("**")) rest = rest.substring(2)
                val close = rest.indexOf(']')
                if (!rest.startsWith("[") || close < 0) break
                val times = rest.substring(1, close).split(SEPARATORS).mapNotNull(::timestamp)
                // Tags such as "[ti:Title]" and "[offset:+200]" are metadata, not lines.
                if (times.isEmpty()) break
                if (times.size >= 2) end = times[1]
                starts += times[0]
                rest = rest.substring(close + 1)
            }
            if (starts.isEmpty()) continue
            val inParens = END_IN_PARENS.find(rest)
            if (inParens != null) {
                if (end == OPEN_END) end = timestamp(inParens.groupValues[1])!!
                rest = rest.substring(inParens.value.length)
            }
            for (start in starts) add(cues, start, end, rest)
        }
        return cues
    }

    private fun add(cues: MutableList<SubtitleCue>, start: Long, end: Long, raw: String) {
        var text = raw.replace("**", " ").replace(WHITESPACE, " ").trim()
        var speaker = ""
        // WebVTT names the speaker in a tag before the text.
        val voice = VOICE_TAG.matchEntire(text)
        if (voice != null) {
            speaker = voice.groupValues[1].trim()
            text = voice.groupValues[2]
        }
        text = clean(text)
        if (text.isBlank()) return
        val label = SPEAKER.matchEntire(text)
        if (label != null && speaker.isBlank()) {
            speaker = label.groupValues[1].trim()
            text = label.groupValues[2].trim()
        }
        cues += SubtitleCue(start, end, speaker, text)
    }

    private fun clean(raw: String): String = raw
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace("&#39;", "'").replace("&quot;", "\"")
        .replace(ANY_TAG, "")
        .replace(WHITESPACE, " ")
        .trim()

    /** Gives lines without an end time one, and keeps each from reaching past the next line's start. */
    private fun closeOpenEnds(cues: List<SubtitleCue>): List<SubtitleCue> = cues.mapIndexed { index, cue ->
        if (cue.endMs > cue.startMs) return@mapIndexed cue
        val nextStart = cues.getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE
        cue.copy(endMs = minOf(nextStart, cue.startMs + MAX_OPEN_END_MS).coerceAtLeast(cue.startMs + 1))
    }
}
