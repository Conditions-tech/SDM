package io.github.conditionstech.sdm.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessTest {
    @Test
    fun quietPartsAreNearZeroAndBeatsNearOne() {
        val raw = FloatArray(100) { if (it % 10 == 0) 0.9f else 0.05f }
        val levels = Loudness.normalise(raw)
        assertEquals(0f, levels[1], 0.001f)
        assertEquals(1f, levels[10], 0.001f)
        assertEquals(0, Loudness.normalise(FloatArray(0)).size)
    }

    @Test
    fun aHitCountsMoreThanASteadyLoudSound() {
        val levels = FloatArray(200) { if (it >= 100) 0.9f else if (it % 10 == 0) 0.9f else 0.1f }
        val beats = Loudness.beats(levels)
        assertTrue(beats[50] > 0.9f) // a drum
        assertTrue(beats[150] < 0.3f) // a long loud note
        assertTrue(beats[55] < 0.1f) // between drums
    }
}
