package io.github.conditionstech.sdm.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SungWordsTest {
    private val second = SpeechPcm.RATE

    private fun words(vararg timed: Pair<Double, String>) = timed.map { (at, text) -> SungWords.Word((at * 1000).toLong(), text) }

    @Test
    fun aSongIsCutWhereItIsQuiet() {
        val song = FloatArray(70 * second) { 0.5f }
        for (i in 25 * second until 25 * second + second / 2) song[i] = 0f
        val parts = SungWords.windows(song)
        assertTrue(parts[0].last in 25 * second until 25 * second + second / 2)
        assertEquals(0, parts.first().first)
        assertEquals(song.size - 1, parts.last().last)
        parts.zipWithNext { a, b -> assertEquals(a.last + 1, b.first) } // nothing lost, nothing twice
        assertTrue(parts.all { it.count() <= 30 * second })
    }

    @Test
    fun shortSoundIsOnePartAndAScrapIsNone() {
        assertEquals(listOf(0 until 10 * second), SungWords.windows(FloatArray(10 * second)))
        assertEquals(emptyList<IntRange>(), SungWords.windows(FloatArray(second / 2)))
    }

    @Test
    fun linesBreakAtTheLongestPauses() { // the times whisper.cpp gave for a real song, 2026-12-23
        val heard = words(12.2 to "ক্লান্ত", 16.1 to "এখন", 18.0 to "আজ", 18.5 to "চুপ", 19.4 to "স্বরূপ", 21.1 to "আকাশ", 25.8 to "আসবে", 27.3 to "আবার", 28.7 to "অপেক্ষার")
        val lines = SungWords.lines(heard, 30_000)
        assertEquals(listOf("ক্লান্ত এখন আজ চুপ স্বরূপ আকাশ", "আসবে আবার অপেক্ষার"), lines.map { it.text })
        assertEquals(listOf(12_200L, 25_800L), lines.map { it.startMs })
        assertEquals(listOf(24_100L, 30_000L), lines.map { it.endMs })
    }

    @Test
    fun aLongLineIsSplitWithoutLeavingAWordAlone() {
        val heard = words(0.0 to "aaaaaaaa", 2.0 to "bbbbbbbb", 2.5 to "cccccccc", 3.5 to "dddddddd", 4.0 to "eeeeeeee")
        assertEquals(listOf("aaaaaaaa bbbbbbbb cccccccc", "dddddddd eeeeeeee"), SungWords.lines(heard, 6_000).map { it.text })
    }

    @Test
    fun aSlowFirstWordStaysWithItsLineUnlessThePauseIsVeryLong() {
        assertEquals(listOf("ক্লান্ত এখন আজ"), SungWords.lines(words(8.0 to "ক্লান্ত", 14.0 to "এখন", 15.0 to "আজ"), 20_000).map { it.text })
        assertEquals(listOf("ক্লান্ত", "এখন আজ"), SungWords.lines(words(1.0 to "ক্লান্ত", 14.0 to "এখন", 15.0 to "আজ"), 20_000).map { it.text })
    }

    @Test
    fun oddAnswersAreReadSafely() {
        val read = SungWords.parse("500\tশান্ত\nrubbish\n\n300\tমন\nx\ty\n900\t \n".toByteArray(), offsetMs = 1_000)
        assertEquals(listOf(SungWords.Word(1_500, "শান্ত"), SungWords.Word(1_500, "মন")), read)
        assertEquals(emptyList<Captions.Cue>(), SungWords.lines(emptyList(), 1_000))
    }
}
