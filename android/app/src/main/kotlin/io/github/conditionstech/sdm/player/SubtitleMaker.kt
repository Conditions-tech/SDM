package io.github.conditionstech.sdm.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** One "make English subtitles" job (M18d-4), as the player and the notification show it. */
data class SubtitleJob(
    val key: String,
    val title: String,
    val model: WhisperModel,
    val phase: Phase,
    /** 0..1 of the current phase. */
    val progress: Float = 0f,
    val message: String? = null,
    /** Language Whisper heard, e.g. "ko"; empty until the first piece is done. */
    val language: String = "",
    /** How many pieces have been saved: the player reloads its subtitles when this grows. */
    val savedPieces: Int = 0,
    /** Song lyrics in the song's own language (not translated) instead of English subtitles. */
    val forLyrics: Boolean = false,
) {
    enum class Phase { DOWNLOADING_MODEL, LISTENING, DONE, FAILED, CANCELLED }

    val running: Boolean get() = phase == Phase.DOWNLOADING_MODEL || phase == Phase.LISTENING
}

/** What [SubtitleMaker] needs from the phone; the PC tests pass fakes. */
interface SpeechEngine {
    fun durationMs(uri: String): Long

    /** Hands over the sound in pieces (16 kHz mono) with where each starts. */
    fun decode(uri: String, pieceSeconds: Int, isCancelled: () -> Boolean, onChunk: (FloatArray, Long) -> Unit)

    /** One piece to text, or null if cancelled; [language] is a code ("bn") or "auto". Returns WhisperText's input. */
    fun transcribe(model: java.io.File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray?

    /** At most 30 s of singing as [SungWords.parse]'s input, or null if cancelled; for models with [WhisperModel.onlyFor]. */
    fun words(model: java.io.File, samples: FloatArray, language: String, listener: WhisperListener): ByteArray? = null

    /** The language sung ("bn"), or "" if unknown. */
    fun detect(model: java.io.File, samples: FloatArray): String = ""

    fun release() {}
}

/**
 * Makes English subtitles on the phone: downloads the model if needed, then listens to the video
 * piece by piece. Whisper translates other languages to English as it goes. Subtitles are saved
 * after every piece, so the start of a film can be watched while the rest is still being made.
 * One job at a time.
 */
class SubtitleMaker(
    private val models: WhisperModels,
    private val store: SubtitleStore,
    private val engine: SpeechEngine,
    private val scope: CoroutineScope,
    private val lyrics: LyricsStore? = null,
) {
    private val state = MutableStateFlow<SubtitleJob?>(null)
    val job: StateFlow<SubtitleJob?> = state.asStateFlow()

    @Volatile private var cancelled = false
    private var worker: Job? = null

    /** Starts unless a job is already running; false if one is. */
    fun start(uri: String, key: String, title: String, model: WhisperModel, forLyrics: Boolean = false, language: String = "auto"): Boolean {
        if (state.value?.running == true) return false
        cancelled = false
        // A model is downloaded once; saying "downloading" for later songs looked like it was fetched each time.
        val first = if (models.has(model)) SubtitleJob.Phase.LISTENING else SubtitleJob.Phase.DOWNLOADING_MODEL
        state.value = SubtitleJob(key, title, model, first, forLyrics = forLyrics)
        worker = scope.launch(Dispatchers.Default) { run(uri, key, model, forLyrics, language) }
        return true
    }

    fun cancel() {
        cancelled = true
        worker?.cancel()
    }

    /** Hides a finished, failed or cancelled job. */
    fun dismiss() {
        if (state.value?.running == false) state.value = null
    }

    private fun update(change: (SubtitleJob) -> SubtitleJob) {
        state.value = state.value?.let(change)
    }

    private suspend fun run(uri: String, key: String, model: WhisperModel, forLyrics: Boolean, language: String) {
        try {
            if (!models.has(model)) {
                models.install(model) { received, total ->
                    val size = total ?: model.bytes
                    update { it.copy(progress = (received.toFloat() / size).coerceIn(0f, 1f)) }
                }
            }
            update { it.copy(phase = SubtitleJob.Phase.LISTENING, progress = 0f) }
            val duration = engine.durationMs(uri).coerceAtLeast(1)
            val cues = mutableListOf<Captions.Cue>()
            var nonsense = 0
            var hopeless = false
            var singing = model.onlyFor?.let(SungIn::itself) ?: SungIn.of(language)
            fun sensible(heard: List<Captions.Cue>) =
                if (forLyrics) heard.filter { LyricSense.makesSense(it.text, singing.listenFor) }.map { it.copy(text = singing.write(it.text)) } else heard
            // 5-minute pieces: Whisper always works on 30 s windows, so shorter pieces cost more in all, and
            // each piece may pick a different script for the same language (measured on a song, 2026-12-04).
            engine.decode(uri, 300, { cancelled }) { samples, startMs ->
                if (model.onlyFor != null) {
                    val listener = object : WhisperListener {
                        override fun onProgress(percent: Int) = Unit
                        override fun isCancelled() = cancelled
                    }
                    for (part in SungWords.windows(samples)) {
                        val partMs = startMs + part.first * 1000L / SpeechPcm.RATE
                        val endMs = startMs + (part.last + 1) * 1000L / SpeechPcm.RATE
                        val answer = engine.words(models.file(model), samples.copyOfRange(part.first, part.last + 1), model.onlyFor, listener)
                            ?: throw CancellationException("stopped")
                        val heard = SungWords.lines(SungWords.parse(answer, partMs), endMs)
                        val kept = sensible(heard)
                        nonsense += heard.size - kept.size
                        cues += kept
                        if (cues.isEmpty() && nonsense >= 2 && endMs >= GIVE_UP_MS) break
                        val saved = kept.isNotEmpty() && Lyrics.fromCues(cues, WHISPER)?.also { lyrics?.save(key, it) } != null
                        update { it.copy(progress = (endMs.toFloat() / duration).coerceIn(0f, 0.99f), language = model.onlyFor, savedPieces = it.savedPieces + if (saved) 1 else 0) }
                    }
                    return@decode
                }
                if (forLyrics && language == "auto" && startMs == 0L) singing = SungIn.of(engine.detect(models.file(model), samples))
                val pieceMs = samples.size * 1000L / SpeechPcm.RATE
                val listener = object : WhisperListener {
                    override fun onProgress(percent: Int) {
                        val done = startMs + pieceMs * percent / 100
                        update { it.copy(progress = (done.toFloat() / duration).coerceIn(0f, 0.99f)) }
                    }

                    override fun isCancelled() = cancelled || hopeless

                    private val early = mutableListOf<Captions.Cue>()
                    private var earlyNonsense = 0

                    override fun onText(lines: ByteArray) { // lyrics appear as they are heard
                        if (!forLyrics) return
                        val heard = WhisperText.parse(lines, offsetMs = startMs).cues
                        val kept = sensible(heard)
                        early += kept
                        earlyNonsense += heard.size - kept.size
                        // A minute and a half of mostly nonsense: the rest won't be better, so don't make people wait.
                        if (cues.isEmpty() && earlyNonsense >= 2 && earlyNonsense > early.size && heard.any { it.endMs >= GIVE_UP_MS }) hopeless = true
                        Lyrics.fromCues(cues + early, WHISPER)?.let { lyrics?.save(key, it) } ?: return
                        update { it.copy(savedPieces = it.savedPieces + 1) }
                    }
                }
                val answer = engine.transcribe(models.file(model), samples, !forLyrics, if (forLyrics) singing.listenFor else language, listener)
                if (hopeless) {
                    lyrics?.delete(key)
                    throw SubtitleException(notUnderstood(model, singing))
                }
                answer ?: throw CancellationException("stopped")
                val heard = WhisperText.parse(answer, offsetMs = startMs)
                val kept = sensible(heard.cues)
                nonsense += heard.cues.size - kept.size
                cues += kept
                val saved = if (forLyrics) {
                    Lyrics.fromCues(cues, WHISPER)?.also { lyrics?.save(key, it) } != null
                } else {
                    cues.isNotEmpty() && store.save(key, cues) != null
                }
                update { job ->
                    job.copy(language = job.language.ifEmpty { heard.language }, savedPieces = job.savedPieces + if (saved) 1 else 0)
                }
            }
            if (forLyrics && nonsense > cues.size) { // mostly nonsense: the few other lines aren't to be trusted either
                lyrics?.delete(key)
                throw SubtitleException(notUnderstood(model, singing))
            }
            update {
                if (cues.isEmpty()) {
                    it.copy(phase = SubtitleJob.Phase.FAILED, message = if (forLyrics) "Whisper heard no singing in this song." else "Whisper heard no speech in this video.")
                } else {
                    it.copy(phase = SubtitleJob.Phase.DONE, progress = 1f, message = if (forLyrics) "${cues.size} lines written" else "${cues.size} subtitles made")
                }
            }
        } catch (e: CancellationException) {
            update { it.copy(phase = SubtitleJob.Phase.CANCELLED, message = "Stopped. Subtitles made so far are kept.") }
        } catch (e: SubtitleException) {
            update { it.copy(phase = SubtitleJob.Phase.FAILED, message = e.message) }
        } catch (e: SpeechAudioException) {
            update { it.copy(phase = SubtitleJob.Phase.FAILED, message = e.message) }
        } catch (e: OutOfMemoryError) {
            update { it.copy(phase = SubtitleJob.Phase.FAILED, message = "The phone ran out of memory. Try the Fast model.") }
        } finally {
            engine.release()
        }
    }
}

private const val GIVE_UP_MS = 89_000L
private fun notUnderstood(model: WhisperModel, singing: SungIn) = "Whisper couldn't make out the words of this song. " +
    when {
        singing.isBangla && model.onlyFor == null -> "Try again with the Bangla model: choose \u09AC\u09BE\u0982\u09B2\u09BE, then Bangla."
        model == WhisperModel.BASE -> "Try again with Better: it understands far more."
        else -> "A .lrc file from the internet works best here."
    }

/** Shown under lyrics Whisper wrote. */
const val WHISPER = "Whisper on this phone"

/** The same from SDM 1.2.0, whose LRCLIB search missed many songs: those are looked up once more. */
const val OLD_WHISPER = "Whisper (on this phone)"
