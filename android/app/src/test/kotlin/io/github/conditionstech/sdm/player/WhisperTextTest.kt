package io.github.conditionstech.sdm.player

import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperTextTest {
    @Test
    fun linesBecomeCuesMovedToTheirPlaceInTheVideo() {
        val answer = "lang\tko\n0\t2500\t Hello there.\n2500\t4000\t[Music]\n4000\t3000\tbackwards\n5000\t7000\tHow are you? 😀\nbroken line\n7000\t9000\tThank you for watching!\n"
        val result = WhisperText.parse(answer.toByteArray(), offsetMs = 60_000)
        assertEquals("ko", result.language)
        assertEquals(
            listOf(Captions.Cue(60_000, 62_500, "Hello there."), Captions.Cue(65_000, 67_000, "How are you? 😀")),
            result.cues,
        )
    }

    @Test
    fun anEmptyAnswerHasNoCues() {
        assertEquals(WhisperText.Result("", emptyList()), WhisperText.parse(ByteArray(0)))
    }
}
