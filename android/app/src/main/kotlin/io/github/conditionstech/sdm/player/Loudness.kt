package io.github.conditionstech.sdm.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * How strongly a song hits every 50 ms, from 0 to 1, so the glow can pulse with the beat: mostly
 * the bass (drums), and each hit counts more than a steadily loud sound. Worked out
 * once per song by decoding it on the phone (Android's own decoder): no microphone and no
 * "record audio" permission, nothing leaves the phone. Songs longer than 15 minutes are skipped.
 */
object Loudness {
    const val STEP_MS = 50L
    private const val MAX_MS = 15 * 60_000L
    private val cache = object : LinkedHashMap<String, FloatArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>) = size > 8
    }

    fun cached(uri: String): FloatArray? = synchronized(cache) { cache[uri] }

    /** Blocking; call off the main thread. Null when the song can't be read or is too long. */
    fun of(context: Context, uri: String): FloatArray? {
        cached(uri)?.let { return it }
        val levels = runCatching { measure(context, Uri.parse(uri)) }.getOrNull() ?: return null
        synchronized(cache) { cache[uri] = levels }
        return levels
    }

    /** Pure maths, tested on the PC: raw loudness per step → 0..1, the loud parts near 1. */
    fun normalise(raw: FloatArray): FloatArray {
        if (raw.isEmpty()) return raw
        val sorted = raw.sortedArray()
        val floor = sorted[(sorted.size * 0.10).toInt()]
        val peak = sorted[((sorted.size - 1) * 0.95).toInt()].coerceAtLeast(floor + 1e-6f)
        return FloatArray(raw.size) { ((raw[it] - floor) / (peak - floor)).coerceIn(0f, 1f) }
    }

    /** Pure maths, tested on the PC: [levels] (0..1) → hits: how far each step rises above the 0.4 s before it. */
    fun beats(levels: FloatArray): FloatArray {
        val rises = FloatArray(levels.size) { i ->
            val from = maxOf(0, i - 8)
            var sum = 0f
            for (j in from until i) sum += levels[j]
            if (i == from) 0f else (levels[i] - sum / (i - from)).coerceAtLeast(0f)
        }
        val hits = normalise(rises)
        return FloatArray(levels.size) { 0.25f * levels[it] + 0.75f * hits[it] }
    }

    private fun measure(context: Context, uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { extractor.setDataSource(it.fileDescriptor) } ?: return null
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: return null
            val format = extractor.getTrackFormat(track)
            if (format.containsKey(MediaFormat.KEY_DURATION) && format.getLong(MediaFormat.KEY_DURATION) / 1000 > MAX_MS) return null
            extractor.selectTrack(track)
            decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder.configure(format, null, null, 0)
            decoder.start()
            val levels = ArrayList<Float>(6000)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floats = false
            var sum = 0.0
            var count = 0
            var bass = DoubleArray(channels)
            var keep = bassFilter(rate)

            fun add(v: Double, perStep: Int) {
                val channel = count % channels
                bass[channel] += keep * (v - bass[channel]) // a simple low-pass: drums and bass
                val heard = bass[channel] + 0.15 * v // some of the rest, for songs without bass
                sum += heard * heard
                if (++count >= perStep) { levels += sqrt(sum / count).toFloat(); sum = 0.0; count = 0 }
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val size = extractor.readSampleData(decoder.getInputBuffer(inIndex)!!, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 10_000)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = decoder.outputFormat
                    rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    bass = DoubleArray(channels)
                    keep = bassFilter(rate)
                    sum = 0.0
                    count = 0
                    floats = out.containsKey(MediaFormat.KEY_PCM_ENCODING) && out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (outIndex >= 0) {
                    val data = decoder.getOutputBuffer(outIndex)!!.order(ByteOrder.nativeOrder())
                    data.position(info.offset).limit(info.offset + info.size)
                    val perStep = (rate * STEP_MS / 1000).toInt().coerceAtLeast(1) * channels
                    if (floats) {
                        val samples = data.asFloatBuffer()
                        while (samples.hasRemaining()) {
                            add(samples.get().toDouble(), perStep)
                        }
                    } else {
                        val samples = data.asShortBuffer()
                        while (samples.hasRemaining()) {
                            add(samples.get() / 32768.0, perStep)
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return beats(normalise(levels.toFloatArray()))
        } finally {
            decoder?.let { runCatching { it.stop() }; it.release() }
            extractor.release()
        }
    }

    /** How fast the low-pass follows the sound: keeps about 150 Hz and below. */
    private fun bassFilter(rate: Int): Double = 1 - kotlin.math.exp(-2 * Math.PI * 150 / rate)
}
