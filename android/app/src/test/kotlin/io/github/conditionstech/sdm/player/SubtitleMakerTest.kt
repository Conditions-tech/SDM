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
    private var hold: CountDownLatch? = null // keeps the fake engine waiting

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
        override fun durationMs(uri: String): Long {
            hold?.await(5, TimeUnit.SECONDS)
            return 4_000L
        }
        override fun decode(uri: String, pieceSeconds: Int, isCancelled: () -> Boolean, onChunk: (FloatArray, Long) -> Unit) {
            onChunk(FloatArray(32_000), 0)
            onChunk(FloatArray(32_000), 2_000)
        }
        override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray? {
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
        val held = CountDownLatch(1)
        hold = held
        maker.start("content://v/2", "id:2", "Another film", model)
        assertEquals(SubtitleJob.Phase.LISTENING, maker.job.value!!.phase) // never "downloading" again
        held.countDown()
        maker.await()
        assertEquals(1, downloads)
    }

    @Test
    fun cancellingKeepsWhatWasMade() {
        val firstDone = CountDownLatch(1)
        val release = CountDownLatch(1)
        val (maker, store) = setUp(object : Fake() {
            var calls = 0
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray? {
                if (++calls == 2) {
                    firstDone.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    return if (listener.isCancelled()) null else super.transcribe(model, samples, translate, language, listener)
                }
                return super.transcribe(model, samples, translate, language, listener)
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
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener) = "lang\ten\n".toByteArray()
        })
        maker.start("content://v/1", "id:1", "Film", model)
        val job = maker.await()
        assertEquals(SubtitleJob.Phase.FAILED, job.phase)
        assertEquals("Whisper heard no speech in this video.", job.message)
    }

    @Test
    fun lyricsAppearWhileWhisperStillListensInTheChosenLanguage() {
        val lyrics = LyricsStore(folder.newFolder("lyrics"))
        val languages = mutableListOf<String>()
        val early = mutableListOf<List<String>>()
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        val small = WhisperModel("t", "T", "", "https://example.invalid/m", modelBytes.size.toLong(), sha)
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ -> File(into, "m").apply { writeBytes(modelBytes) } }
        val engine = object : Fake() {
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray? {
                languages += language
                listener.onText("100\t900\tएक\n".toByteArray())
                early += lyrics.load("id:1")!!.lines.map { it.text }
                return "lang\thi\n100\t900\tएक\n1000\t1500\tदुइ\n".toByteArray()
            }
        }
        val maker = SubtitleMaker(models, SubtitleStore(folder.newFolder("subs")), engine, scope, lyrics)
        maker.start("content://a/1", "id:1", "Song", small, forLyrics = true, language = "bn")
        assertEquals(SubtitleJob.Phase.DONE, maker.await().phase)
        assertEquals(listOf("hi", "hi"), languages) // Bangla is heard as Hindi, written in Bengali letters
        assertEquals(listOf(listOf("এক"), listOf("এক", "দুই", "এক")), early)
        assertEquals(listOf("এক", "দুই", "এক", "দুই"), lyrics.load("id:1")!!.lines.map { it.text })
    }

    @Test
    fun nonsenseIsToldFromWords() { // the nonsense is what Whisper small wrote for a real Bangla song
        for (bad in listOf("ʒɣ ha негоha ʒ a ʒ Þeega ʒpilni", "lost your head with the bowl", "ༀ ༀ ༀ ༀ ༀ ༀ ༀ ༀ ༀ", "গাগাগাগাগাগাগাগাগাগা", ".", "র")) {
            assertFalse(bad, LyricSense.makesSense(bad, "bn"))
        }
        assertTrue(LyricSense.makesSense("তোমার চোখে চেয়ে দেখি, my love", "bn"))
        assertTrue(LyricSense.makesSense("তোমার চোখে চেয়ে দেখি আমি জীবনটাকে", "bn"))
        assertTrue(LyricSense.makesSense("না", "bn"))
        assertTrue(LyricSense.makesSense("tum mere dil mein ho", "auto"))
        assertTrue(LyricSense.makesSense("너를 사랑해", "auto"))
        assertFalse(LyricSense.makesSense("ʒiddu ὀmaybei ʒ ʒ Dietalo", "auto"))
    }

    @Test
    fun anUnknownLanguageIsDetectedOnce() {
        val lyrics = LyricsStore(folder.newFolder("lyrics"))
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        val small = WhisperModel("t", "T", "", "https://example.invalid/m", modelBytes.size.toLong(), sha)
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ -> File(into, "m").apply { writeBytes(modelBytes) } }
        var detections = 0
        val engine = object : Fake() {
            override fun detect(model: File, samples: FloatArray) = "bn".also { detections++ }
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener) =
                "lang\t$language\n100\t900\tआमार\n".toByteArray()
        }
        val maker = SubtitleMaker(models, SubtitleStore(folder.newFolder("subs")), engine, scope, lyrics)
        maker.start("content://a/1", "id:1", "Song", small, forLyrics = true)
        assertEquals(SubtitleJob.Phase.DONE, maker.await().phase)
        assertEquals(1, detections)
        assertEquals(listOf("আমার", "আমার"), lyrics.load("id:1")!!.lines.map { it.text })
    }

    @Test
    fun aSongWhisperCannotUnderstandSaysSoAndSavesNothing() {
        val lyrics = LyricsStore(folder.newFolder("lyrics"))
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        val small = WhisperModel("t", "T", "", "https://example.invalid/m", modelBytes.size.toLong(), sha)
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ -> File(into, "m").apply { writeBytes(modelBytes) } }
        val engine = object : Fake() {
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener) =
                "lang\tbn\n0\t500\tएक\n500\t900\tʒ ʒ ʒ\n900\t1500\tbowl he was\n".toByteArray()
        }
        val maker = SubtitleMaker(models, SubtitleStore(folder.newFolder("subs")), engine, scope, lyrics)
        maker.start("content://a/1", "id:1", "Song", small, forLyrics = true, language = "bn")
        val job = maker.await()
        assertEquals(SubtitleJob.Phase.FAILED, job.phase)
        assertTrue(job.message!!.contains("couldn't make out the words"))
        assertEquals(null, lyrics.load("id:1"))
    }

    @Test
    fun aMinuteOfNonsenseStopsTheJobEarly() {
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        val small = WhisperModel("t", "T", "", "https://example.invalid/m", modelBytes.size.toLong(), sha)
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ -> File(into, "m").apply { writeBytes(modelBytes) } }
        var windows = 0
        val engine = object : Fake() {
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray? {
                for (window in 0 until 10) {
                    if (listener.isCancelled()) return null
                    windows++
                    listener.onText("${window * 30_000}\t${(window + 1) * 30_000}\tʒ ʒ ʒ\n".toByteArray())
                }
                return "lang\tbn\n".toByteArray()
            }
        }
        val maker = SubtitleMaker(models, SubtitleStore(folder.newFolder("subs")), engine, scope, LyricsStore(folder.newFolder("lyrics")))
        maker.start("content://a/1", "id:1", "Song", small, forLyrics = true, language = "bn")
        assertTrue(maker.await().message!!.contains("couldn't make out the words"))
        assertEquals(3, windows)
    }

    private fun banglaMaker(engine: SpeechEngine, lyrics: LyricsStore): Pair<SubtitleMaker, WhisperModel> {
        val sha = WhisperModels.sha256(File(folder.newFolder(), "m").apply { writeBytes(modelBytes) })
        val bangla = WhisperModel("b", "B", "", "https://example.invalid/m", modelBytes.size.toLong(), sha, onlyFor = "bn")
        val models = WhisperModels(folder.newFolder("models")) { _, into, _ -> File(into, "m").apply { writeBytes(modelBytes) } }
        return SubtitleMaker(models, SubtitleStore(folder.newFolder("subs")), engine, scope, lyrics) to bangla
    }

    @Test
    fun theBanglaModelHearsBanglaAndItsWordsBecomeTimedLines() {
        val lyrics = LyricsStore(folder.newFolder("lyrics"))
        val asked = mutableListOf<String>()
        val (maker, bangla) = banglaMaker(object : Fake() {
            override fun words(model: File, samples: FloatArray, language: String, listener: WhisperListener): ByteArray {
                asked += language
                return "200\tআসবে\n600\tআবার\n".toByteArray()
            }
            override fun transcribe(model: File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener) = error("not for this model")
        }, lyrics)
        maker.start("content://a/1", "id:1", "Song", bangla, forLyrics = true, language = "bn")
        assertEquals(SubtitleJob.Phase.DONE, maker.await().phase)
        assertEquals(listOf("bn", "bn"), asked)
        assertEquals(listOf(200L to "আসবে আবার", 2_200L to "আসবে আবার"), lyrics.load("id:1")!!.lines.map { it.timeMs to it.text })
    }

    @Test
    fun stoppingTheBanglaModelKeepsTheLinesSoFar() {
        val lyrics = LyricsStore(folder.newFolder("lyrics"))
        lateinit var maker: SubtitleMaker
        var calls = 0
        val made = banglaMaker(object : Fake() {
            override fun words(model: File, samples: FloatArray, language: String, listener: WhisperListener): ByteArray? {
                if (++calls == 2) maker.cancel()
                return if (listener.isCancelled()) null else "0\tআসবে\n".toByteArray()
            }
        }, lyrics)
        maker = made.first
        maker.start("content://a/1", "id:1", "Song", made.second, forLyrics = true, language = "bn")
        assertEquals(SubtitleJob.Phase.CANCELLED, maker.await().phase)
        assertEquals(listOf("আসবে"), lyrics.load("id:1")!!.lines.map { it.text })
    }
}
