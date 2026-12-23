package io.github.conditionstech.sdm.player

/** Told how far whisper.cpp is and asked whether to stop; called from the native code. */
interface WhisperListener {
    fun onProgress(percent: Int)
    fun isCancelled(): Boolean

    /** Lines just heard, in [WhisperText.parse]'s form, while the rest is still being written. */
    fun onText(lines: ByteArray) {}
}

/**
 * whisper.cpp through SDM's JNI bridge (app/src/main/cpp, M18d, ADR-0027). Only the phone has
 * the native library, so PC tests use [WhisperText] instead.
 */
object WhisperNative {
    init {
        System.loadLibrary("sdm_whisper")
    }

    /**
     * A loaded model's handle, or 0 if the file isn't a model whisper.cpp can read. [wordTimes]:
     * the model is a Whisper medium to be used with [words].
     */
    external fun load(modelPath: String, wordTimes: Boolean): Long

    external fun free(handle: Long)

    /** The language sung or spoken ("bn"), or "" if unknown. */
    external fun detect(handle: Long, samples: FloatArray, threads: Int): String

    /** Up to 30 s as UTF-8 lines for [SungWords.parse], or null if it failed or was cancelled. */
    external fun words(handle: Long, samples: FloatArray, threads: Int, language: String, listener: WhisperListener): ByteArray?

    /** UTF-8 lines for [WhisperText.parse], or null if it failed or was cancelled. */
    external fun transcribe(handle: Long, samples: FloatArray, threads: Int, translate: Boolean, language: String, maxLineChars: Int, listener: WhisperListener): ByteArray?
}

/** whisper.cpp's answer read as subtitle cues. Plain Kotlin, tested on the PC. */
object WhisperText {
    data class Result(val language: String, val cues: List<Captions.Cue>)

    /**
     * Reads "lang\tko" then "startMs\tendMs\ttext" lines. [offsetMs] moves the cues to where
     * this piece of audio starts in the video. Blank text and Whisper's well-known filler
     * lines on silence ("Thank you for watching", "[Music]") are dropped.
     */
    fun parse(bytes: ByteArray, offsetMs: Long = 0): Result {
        var language = ""
        val cues = mutableListOf<Captions.Cue>()
        for (line in String(bytes, Charsets.UTF_8).split('\n')) {
            val parts = line.split('\t', limit = 3)
            if (parts.size == 2 && parts[0] == "lang") {
                language = parts[1].trim()
                continue
            }
            if (parts.size != 3) continue
            val start = parts[0].toLongOrNull() ?: continue
            val end = parts[1].toLongOrNull() ?: continue
            val text = parts[2].trim()
            if (text.isEmpty() || end <= start || isFiller(text)) continue
            cues += Captions.Cue(start + offsetMs, end + offsetMs, text)
        }
        return Result(language, cues)
    }

    private val FILLER = Regex("""^[\[(（【].*[\])）】]$""")
    private val FILLER_PHRASES = setOf(
        "thank you for watching", "thanks for watching", "thank you.", "you",
        "please subscribe", "subtitles by the amara.org community",
    )

    private fun isFiller(text: String): Boolean =
        FILLER.matches(text) || text.trim().trimEnd('!', '.').lowercase() in FILLER_PHRASES.map { it.trimEnd('.') }
}
