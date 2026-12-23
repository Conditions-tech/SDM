package io.github.conditionstech.sdm.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sound for Whisper (M18d-2): 16 kHz, one channel, as floats between -1 and 1. Plain Kotlin,
 * tested on the PC; [SpeechAudio] feeds it from a video with Android's own decoders.
 */
object SpeechPcm {
    const val RATE = 16_000

    /** 16-bit little-endian PCM with [channels] interleaved → one channel. */
    fun mono16(bytes: ByteArray, length: Int, channels: Int): FloatArray {
        val frames = length / 2 / channels
        return FloatArray(frames) { frame ->
            var sum = 0
            for (c in 0 until channels) {
                val i = (frame * channels + c) * 2
                sum += (bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8)
            }
            sum / channels / 32768f
        }
    }

    /** Float PCM with [channels] interleaved → one channel. */
    fun monoFloat(samples: FloatArray, channels: Int): FloatArray =
        FloatArray(samples.size / channels) { frame ->
            var sum = 0f
            for (c in 0 until channels) sum += samples[frame * channels + c]
            sum / channels
        }

    /**
     * Any rate → 16 kHz. Each output sample averages the input samples it covers (a simple
     * low-pass, enough for speech), or interpolates when the input is slower than 16 kHz.
     */
    fun resample(input: FloatArray, fromRate: Int): FloatArray {
        if (fromRate == RATE || input.isEmpty()) return input.copyOf()
        val step = fromRate.toDouble() / RATE
        val out = FloatArray((input.size / step).toInt())
        for (n in out.indices) {
            val start = n * step
            if (step <= 1.0) {
                val i = start.toInt()
                val next = minOf(i + 1, input.size - 1)
                val f = (start - i).toFloat()
                out[n] = input[i] * (1 - f) + input[next] * f
            } else {
                val from = start.toInt()
                val to = minOf(((n + 1) * step).toInt(), input.size).coerceAtLeast(from + 1)
                var sum = 0f
                for (i in from until to) sum += input[i]
                out[n] = sum / (to - from)
            }
        }
        return out
    }
}

/** The video has no sound track, or Android can't decode it. The message is fit to show. */
class SpeechAudioException(message: String) : Exception(message)

/**
 * Decodes a video's first sound track and hands it over in pieces of [chunkSeconds] at 16 kHz
 * mono, with where each piece starts (ms). The whole film never sits in memory at once.
 */
class SpeechAudio(private val context: Context, private val chunkSeconds: Int = 300) {
    /** The sound's length in ms (0 if unknown), for progress. */
    fun durationMs(uri: Uri): Long = withTrack(uri) { _, format ->
        if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else 0
    }

    fun decode(uri: Uri, isCancelled: () -> Boolean, onChunk: (samples: FloatArray, startMs: Long) -> Unit) {
        withTrack(uri) { extractor, format ->
            val codec = try {
                MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            } catch (e: Exception) {
                throw SpeechAudioException("Android can't read this video's sound.")
            }
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                run(extractor, codec, isCancelled, onChunk)
            } catch (e: IllegalStateException) {
                throw SpeechAudioException("Android can't read this video's sound.")
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        }
    }

    private fun run(extractor: MediaExtractor, codec: MediaCodec, isCancelled: () -> Boolean, onChunk: (FloatArray, Long) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var rate = 0
        var channels = 1
        var floats = false
        val pending = ArrayList<FloatArray>()
        var pendingFrames = 0
        var sentMs = 0L
        var inputDone = false

        fun flush() {
            if (pendingFrames == 0) return
            val all = FloatArray(pendingFrames)
            var at = 0
            for (piece in pending) {
                piece.copyInto(all, at)
                at += piece.size
            }
            pending.clear()
            pendingFrames = 0
            val samples = SpeechPcm.resample(all, rate)
            onChunk(samples, sentMs)
            sentMs += samples.size * 1000L / SpeechPcm.RATE
        }

        while (true) {
            if (isCancelled()) throw CancellationException("stopped")
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(10_000)
                if (index >= 0) {
                    val buffer = codec.getInputBuffer(index)!!
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val out = codec.dequeueOutputBuffer(info, 10_000)
            when {
                out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val format = codec.outputFormat
                    rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                out >= 0 -> {
                    if (rate == 0) {
                        val format = codec.getOutputFormat(out)
                        rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    val buffer = codec.getOutputBuffer(out)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val mono = if (floats) {
                        val f = FloatArray(info.size / 4)
                        buffer.asFloatBuffer().get(f)
                        SpeechPcm.monoFloat(f, channels)
                    } else {
                        val bytes = ByteArray(info.size)
                        buffer.get(bytes)
                        SpeechPcm.mono16(bytes, bytes.size, channels)
                    }
                    codec.releaseOutputBuffer(out, false)
                    if (mono.isNotEmpty()) {
                        pending += mono
                        pendingFrames += mono.size
                        if (pendingFrames >= rate.toLong() * chunkSeconds) flush()
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        flush()
                        return
                    }
                }
            }
        }
    }

    private fun <T> withTrack(uri: Uri, use: (MediaExtractor, MediaFormat) -> T): T {
        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: IOException) {
                throw SpeechAudioException("SDM can't open this video.")
            }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw SpeechAudioException("This video has no sound to listen to.")
            extractor.selectTrack(track)
            return use(extractor, extractor.getTrackFormat(track))
        } finally {
            extractor.release()
        }
    }
}

/** The phone's [SpeechEngine]: Android's decoders and whisper.cpp, one model loaded at a time. */
class AndroidSpeechEngine(context: Context) : SpeechEngine {
    private val appContext = context.applicationContext
    private val audio = SpeechAudio(appContext)
    private var loaded: Pair<String, Long>? = null
    // whisper.cpp's threads wait for each other by spinning, so more than there are free fast cores
    // slows all of them (a minute of song on 8 cores: 6 threads 21 s, 3 threads 12 s, 2026-12-23).
    // Don't tie them to the fast cores: Android switches some off, and the job then hung for ever.
    private val threads = (Runtime.getRuntime().availableProcessors() / 2 - 1).coerceIn(2, 4)

    override fun durationMs(uri: String): Long = audio.durationMs(Uri.parse(uri))

    override fun decode(uri: String, pieceSeconds: Int, isCancelled: () -> Boolean, onChunk: (FloatArray, Long) -> Unit) =
        SpeechAudio(appContext, pieceSeconds).decode(Uri.parse(uri), isCancelled, onChunk)

    override fun detect(model: java.io.File, samples: FloatArray): String = WhisperNative.detect(handle(model), samples, threads)

    override fun words(model: java.io.File, samples: FloatArray, language: String, listener: WhisperListener): ByteArray? =
        WhisperNative.words(handle(model, wordTimes = true), samples, threads, language, listener)

    override fun transcribe(model: java.io.File, samples: FloatArray, translate: Boolean, language: String, listener: WhisperListener): ByteArray? =
        WhisperNative.transcribe(handle(model), samples, threads, translate, language, if (translate) 0 else LYRIC_LINE_CHARS, listener)

    private fun handle(model: java.io.File, wordTimes: Boolean = false): Long =
        loaded?.takeIf { it.first == model.path }?.second ?: run {
            release()
            WhisperNative.load(model.path, wordTimes).also {
                if (it == 0L) throw SubtitleException("SDM could not read the Whisper model. Delete it in Settings and try again.")
                loaded = model.path to it
            }
        }

    override fun release() {
        loaded?.let { WhisperNative.free(it.second) }
        loaded = null
    }
}

/** Lyrics lines Whisper writes are cut at about this many characters, between words. */
private const val LYRIC_LINE_CHARS = 48
