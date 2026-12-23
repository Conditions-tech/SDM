package io.github.conditionstech.sdm.player

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * whisper.cpp on the phone (M18d). Needs a model and a 16 kHz mono WAV that tests can't
 * download, so they are copied into the test app's private folder first (skipped otherwise):
 *   adb push ggml-base-q5_1.bin jfk.wav /data/local/tmp/
 *   adb shell run-as io.github.conditionstech.sdm.debug cp /data/local/tmp/ggml-base-q5_1.bin /data/local/tmp/jfk.wav files/
 * (Files pushed into Android/data are owned by the shell, and the app may not read them.)
 * jfk.wav is whisper.cpp's own sample (samples/jfk.wav, public-domain speech).
 */
@RunWith(AndroidJUnit4::class)
class WhisperDeviceTest {
    private val files = InstrumentationRegistry.getInstrumentation().targetContext.filesDir

    private fun wav(file: File): FloatArray {
        val bytes = file.readBytes()
        val data = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(data.remaining()) { data.get(it) / 32768f }
    }

    private class Listener(private val cancel: Boolean = false) : WhisperListener {
        val seen = mutableListOf<Int>()
        override fun onProgress(percent: Int) { seen += percent }
        override fun isCancelled() = cancel
    }

    @Test
    fun theJfkSampleIsWrittenDown() {
        val model = File(files, "ggml-base-q5_1.bin")
        val audio = File(files, "jfk.wav")
        assumeTrue("push the model and jfk.wav first", model.isFile && audio.isFile)
        val handle = WhisperNative.load(model.path, false)
        assertTrue(handle != 0L)
        try {
            val listener = Listener()
            val result = WhisperText.parse(WhisperNative.transcribe(handle, wav(audio), 4, true, "auto", 0, listener)!!, offsetMs = 1_000)
            assertEquals("en", result.language)
            val text = result.cues.joinToString(" ") { it.text }.lowercase()
            assertTrue(text, "ask not what your country can do for you" in text)
            assertTrue(result.cues.first().startMs >= 1_000)
        } finally {
            WhisperNative.free(handle)
        }
    }

    @Test
    fun cancellingStopsIt() {
        val model = File(files, "ggml-base-q5_1.bin")
        val audio = File(files, "jfk.wav")
        assumeTrue(model.isFile && audio.isFile)
        val handle = WhisperNative.load(model.path, false)
        try {
            assertNull(WhisperNative.transcribe(handle, wav(audio), 4, true, "auto", 0, Listener(cancel = true)))
        } finally {
            WhisperNative.free(handle)
        }
    }

    @Test
    fun aFileThatIsNotAModelIsRefused() {
        val fake = File(files, "not-a-model.bin").apply { writeText("hello") }
        assertEquals(0L, WhisperNative.load(fake.path, false))
        fake.delete()
    }

    private fun asset(name: String): android.net.Uri {
        val context = InstrumentationRegistry.getInstrumentation()
        val file = File(context.targetContext.cacheDir, name)
        context.context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        return android.net.Uri.fromFile(file)
    }

    @Test
    fun aVideosSoundComesOutAtSixteenKilohertzInPieces() {
        val audio = SpeechAudio(InstrumentationRegistry.getInstrumentation().targetContext, chunkSeconds = 1)
        val uri = asset("h264_aac.mp4")
        val pieces = mutableListOf<Pair<Int, Long>>()
        audio.decode(uri, { false }) { samples, startMs -> pieces += samples.size to startMs }
        val totalMs = pieces.sumOf { it.first } * 1000L / SpeechPcm.RATE
        val expectedMs = audio.durationMs(uri)
        assertTrue("$totalMs vs $expectedMs", kotlin.math.abs(totalMs - expectedMs) < 200)
        assertTrue(pieces.size >= 2)
        assertEquals(0L, pieces.first().second)
        assertTrue(pieces.zipWithNext().all { (a, b) -> b.second > a.second })
    }

    @Test
    fun aVideoWithoutSoundSaysSo() {
        val audio = SpeechAudio(InstrumentationRegistry.getInstrumentation().targetContext)
        val error = org.junit.Assert.assertThrows(SpeechAudioException::class.java) {
            audio.decode(asset("video_only.mp4"), { false }) { _, _ -> }
        }
        assertEquals("This video has no sound to listen to.", error.message)
    }

    @Test
    fun theWholePathFromAFileToText() {
        val model = File(files, "ggml-base-q5_1.bin")
        val wav = File(files, "jfk.wav")
        assumeTrue(model.isFile && wav.isFile)
        val chunks = mutableListOf<FloatArray>()
        SpeechAudio(InstrumentationRegistry.getInstrumentation().targetContext).decode(android.net.Uri.fromFile(wav), { false }) { s, _ -> chunks += s }
        val handle = WhisperNative.load(model.path, false)
        try {
            val text = WhisperText.parse(WhisperNative.transcribe(handle, chunks.single(), 4, true, "auto", 0, Listener())!!).cues.joinToString(" ") { it.text }
            assertTrue(text, "your country" in text.lowercase())
        } finally {
            WhisperNative.free(handle)
        }
    }
}
