package com.picwords.app.data.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitlesTest {
    private fun line(startMs: Long, endMs: Long, speaker: String = "", text: String) =
        SubtitleCue(startMs, endMs, speaker, text)

    @Test
    fun `srt blocks give one line each, their text lines joined`() {
        val srt = """
            1
            00:00:02,750 --> 00:00:07,975
            Hello English learners
            and welcome

            2
            00:00:07,975 --> 00:00:09,000
            I'm fantastic.
        """.trimIndent()

        assertEquals(
            listOf(line(2750, 7975, text = "Hello English learners and welcome"), line(7975, 9000, text = "I'm fantastic.")),
            Subtitles.parse(srt),
        )
    }

    @Test
    fun `webvtt names the speaker from its tag, drops other tags and skips notes`() {
        val vtt = "WEBVTT\n\nNOTE made by hand\n\nintro\n" +
            "00:02.750 --> 00:07.975 align:start position:0%\n<v Paul>Hello <i>everyone</i>\n\n" +
            "00:08.000 --> 00:09.000\n<v Sam>Hi.\n"

        assertEquals(listOf(line(2750, 7975, "Paul", "Hello everyone"), line(8000, 9000, "Sam", "Hi.")), Subtitles.parse(vtt))
    }

    @Test
    fun `a speech recognition transcript gives the range and the speaker of each line`() {
        val transcript = """
            # Show — 文字稿

            - **来源视频**：[BV1](https://example.com/video)（p01）

            **[0:02.750 – 0:07.975] A:** Hello English learners and welcome to English podcast.

            [00:00.00 – 00:05.78] B:** Side by side, yeah.

            A line without a time.
        """.trimIndent()

        assertEquals(
            listOf(
                line(0, 5780, "B", "Side by side, yeah."),
                line(2750, 7975, "A", "Hello English learners and welcome to English podcast."),
            ),
            Subtitles.parse(transcript),
        )
    }

    @Test
    fun `lrc lines end where the next one begins, or ten seconds later when nothing follows soon`() {
        val lrc = """
            [ti:Title]
            [ar:Someone]
            [offset:+200]

            [00:12.34]First line
            [00:20.00]Second line
            [01:05.5]Last line
        """.trimIndent()

        assertEquals(
            listOf(line(12340, 20000, text = "First line"), line(20000, 30000, text = "Second line"), line(65500, 75500, text = "Last line")),
            Subtitles.parse(lrc),
        )
    }

    @Test
    fun `a line repeated at several times in lrc is one line per time`() {
        val cues = Subtitles.parse("[00:10.00][00:30.00]Chorus\n[00:20.00]Verse")

        assertEquals(
            listOf(line(10000, 20000, text = "Chorus"), line(20000, 30000, text = "Verse"), line(30000, 40000, text = "Chorus")),
            cues,
        )
    }

    @Test
    fun `timestamps in their usual spellings`() {
        assertEquals(646165L, Subtitles.timestamp("00:10:46,165"))
        assertEquals(2750L, Subtitles.timestamp("0:02.750"))
        assertEquals(5780L, Subtitles.timestamp("00:05.78"))
        assertEquals(65000L, Subtitles.timestamp("01:05"))
        assertNull(Subtitles.timestamp("ti:Title"))
        assertNull(Subtitles.timestamp("abc"))
    }

    @Test
    fun `the heard line is the last one that has started`() {
        val starts = listOf(2750L, 7975L, 12000L)

        assertEquals(-1, Subtitles.indexAt(starts, 0))
        assertEquals(-1, Subtitles.indexAt(starts, 2749))
        assertEquals(0, Subtitles.indexAt(starts, 2750))
        // The pause after the second line still belongs to it.
        assertEquals(1, Subtitles.indexAt(starts, 11000))
        assertEquals(2, Subtitles.indexAt(starts, 12000))
        assertEquals(2, Subtitles.indexAt(starts, 999999))
        assertEquals(-1, Subtitles.indexAt(emptyList(), 5000))
    }

    @Test
    fun `text without any time is not subtitles`() {
        assertEquals(emptyList<SubtitleCue>(), Subtitles.parse("Just a sentence.\nAnother one.\n"))
        assertEquals(emptyList<SubtitleCue>(), Subtitles.parse(""))
    }
}
