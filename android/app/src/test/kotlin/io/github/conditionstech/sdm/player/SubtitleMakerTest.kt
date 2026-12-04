package io.github.conditionstech.sdm.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SubtitleMakerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val modelBytes = "model".toByteArray()
    private lateinit var model: WhisperModel
    private var downloads = 0

    private fun setUp(engine: SpeechEngine): Pair<SubtitleMaker, SubtitleStore> {
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        model = WhisperModel("t", "T", "", "https://example.invalid/m", modelBytes.size.toLong(), sha)
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ ->
            downloads++
            File(into, "m").apply { writeBytes(modelBytes) }
        }
        val store = SubtitleStore(folder.newFolder("subs"))
        return SubtitleMaker(models, store, engine, scope) to store
    }

    /** Two pieces of 2 s each; Whisper "hears" one line per piece. */
    private open inner class Fake : SpeechEngine {
        override fun durationMs(uri: String) = 4_000L
        override fun decode(uri: String, pieceSeconds: Int, isCancelled: () -> Boolean, onChunk: (FloatArray, Long) -> Unit) {
            onChunk(FloatArray(32_000), 0)
            onChunk(FloatArray(32_000), 2_000)
        }
        override fun transcribe(model: File, samples: FloatArray, translate: Boolean, listener: WhisperListener): ByteArray? {
            listener.onProgress(50)
            return "lang\tja\n100\t1500\tHello\n".toByteArray()
        }
    }

    private fun SubtitleMaker.await(): SubtitleJob = runBlocking {
        withTimeout(5_000) { job.first { it != null && !it.running } }!!
    }

    @Test
    fun theModelIsFetchedOnceAndEveryPieceBecomesSubtitles() {
        val (maker, store) = setUp(Fake())
        assertTrue(maker.start("content://v/1", "id:1", "Film", model))
        val done = maker.await()
        assertEquals(SubtitleJob.Phase.DONE, done.phase)
        assertEquals("ja", done.language)
        assertEquals(listOf(Captions.Cue(100, 1_500, "Hello"), Captions.Cue(2_100, 3_500, "Hello")), store.load("id:1"))
        maker.dismiss()
        maker.start("content://v/1", "id:1", "Film", model)
        maker.await()
        assertEquals(1, downloads)
    }

    @Test
    fun cancellingKeepsWhatWasMade() {
        val firstDone = CountDownLatch(1)
        val release = CountDownLatch(1)
        val (maker, store) = setUp(object : Fake() {
            var calls = 0
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, listener: WhisperListener): ByteArray? {
                if (++calls == 2) {
                    firstDone.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    return if (listener.isCancelled()) null else super.transcribe(model, samples, translate, listener)
                }
                return super.transcribe(model, samples, translate, listener)
            }
        })
        maker.start("content://v/1", "id:1", "Film", model)
        assertTrue(firstDone.await(5, TimeUnit.SECONDS))
        assertFalse(maker.start("content://v/2", "id:2", "Other", model)) // one at a time
        maker.cancel()
        release.countDown()
        assertEquals(SubtitleJob.Phase.CANCELLED, maker.await().phase)
        assertEquals(listOf(Captions.Cue(100, 1_500, "Hello")), store.load("id:1"))
    }

    @Test
    fun aVideoWithNoSpeechSaysSo() {
        val (maker, _) = setUp(object : Fake() {
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, listener: WhisperListener) = "lang\ten\n".toByteArray()
        })
        maker.start("content://v/1", "id:1", "Film", model)
        val job = maker.await()
        assertEquals(SubtitleJob.Phase.FAILED, job.phase)
        assertEquals("Whisper heard no speech in this video.", job.message)
    }
}
