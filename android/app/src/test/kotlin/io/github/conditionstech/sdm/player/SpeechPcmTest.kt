package io.github.conditionstech.sdm.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpeechPcmTest {
    @Test
    fun stereoSixteenBitBecomesOneChannel() {
        // Frames: (L=16384, R=-16384) and (L=32767, R=32767), little-endian.
        val bytes = byteArrayOf(0x00, 0x40, 0x00, 0xC0.toByte(), 0xFF.toByte(), 0x7F, 0xFF.toByte(), 0x7F)
        assertArrayEquals(floatArrayOf(0f, 32767 / 32768f), SpeechPcm.mono16(bytes, bytes.size, 2), 1e-6f)
        assertArrayEquals(floatArrayOf(0.25f), SpeechPcm.monoFloat(floatArrayOf(0.5f, 0f), 2), 1e-6f)
    }

    @Test
    fun fortyEightKilohertzBecomesSixteenAndKeepsATone() {
        val seconds = 2
        val tone = FloatArray(48_000 * seconds) { sin(2 * PI * 440 * it / 48_000).toFloat() * 0.5f }
        val out = SpeechPcm.resample(tone, 48_000)
        assertEquals(16_000 * seconds, out.size)
        // Still a 440 Hz tone at about the same loudness.
        val expected = FloatArray(out.size) { sin(2 * PI * 440 * (it * 3 + 1) / 48_000).toFloat() * 0.5f }
        val error = out.indices.maxOf { abs(out[it] - expected[it]) }
        assert(error < 0.05f) { "error $error" }
    }

    @Test
    fun otherRatesWork() {
        assertEquals(16_000, SpeechPcm.resample(FloatArray(44_100), 44_100).size)
        assertEquals(16_000, SpeechPcm.resample(FloatArray(8_000) { 0.25f }, 8_000).size)
        assertEquals(0.25f, SpeechPcm.resample(FloatArray(8_000) { 0.25f }, 8_000)[123])
        assertEquals(5, SpeechPcm.resample(floatArrayOf(1f, 2f, 3f, 4f, 5f), 16_000).size)
    }
}
