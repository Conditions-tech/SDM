package io.github.conditionstech.sdm.player

import kotlin.math.sqrt

/**
 * Lyrics from the Bangla model (ADR-0029). It writes good Bangla but no line times, and it hears at
 * most 30 seconds at once. So SDM cuts the song where it is quietest, gets each word's time from
 * whisper.cpp, and builds the lines here. Plain Kotlin, tested on the PC.
 */
object SungWords {
    data class Word(val startMs: Long, val text: String)

    private const val STEP = SpeechPcm.RATE / 10 // loudness is compared in tenths of a second
    private const val LONGEST = 29 * SpeechPcm.RATE
    private const val SHORTEST = 20 * SpeechPcm.RATE
    private const val TOO_SHORT = SpeechPcm.RATE // a last scrap under a second holds no words

    private const val LINE_CHARS = 36
    private const val PAUSE_MS = 4_500L // singers hold words for seconds, so only a long gap ends a line by itself
    private const val LONE_WORD_MS = 8_000L // and only a very long one leaves a word by itself
    private const val LAST_WORD_MS = 3_000L

    /** Where to cut [samples]: parts of 20 to 29 s that end at the quietest moment, so words stay whole. */
    fun windows(samples: FloatArray): List<IntRange> {
        val parts = mutableListOf<IntRange>()
        var from = 0
        while (samples.size - from > LONGEST) {
            var best = from + LONGEST
            var quietest = Float.MAX_VALUE
            for (at in from + SHORTEST..from + LONGEST - STEP step STEP) {
                val loudness = loudness(samples, at, STEP)
                if (loudness < quietest) {
                    quietest = loudness
                    best = at + STEP / 2
                }
            }
            parts += from until best
            from = best
        }
        if (samples.size - from >= TOO_SHORT) parts += from until samples.size
        return parts
    }

    private fun loudness(samples: FloatArray, from: Int, count: Int): Float {
        var sum = 0f
        for (i in from until from + count) sum += samples[i] * samples[i]
        return sqrt(sum / count)
    }

    /** Reads "startMs\tword" lines; [offsetMs] is where this part starts in the song. */
    fun parse(bytes: ByteArray, offsetMs: Long): List<Word> {
        var last = 0L // times never run backwards
        return String(bytes, Charsets.UTF_8).split('\n').mapNotNull { line ->
            val parts = line.split('\t', limit = 2)
            val start = parts[0].toLongOrNull() ?: return@mapNotNull null
            val text = parts.getOrNull(1)?.trim().orEmpty()
            if (text.isEmpty()) return@mapNotNull null
            last = maxOf(last, start)
            Word(last + offsetMs, text)
        }
    }

    /** Words to lines: split at the longest pauses until every line is short enough to sing along to. */
    fun lines(words: List<Word>, endMs: Long): List<Captions.Cue> {
        val groups = split(words)
        return groups.mapIndexed { i, line ->
            val next = groups.getOrNull(i + 1)?.first()?.startMs ?: endMs
            val end = minOf(next, line.last().startMs + LAST_WORD_MS).coerceAtLeast(line.first().startMs + 1)
            Captions.Cue(line.first().startMs, end, line.joinToString(" ") { it.text })
        }
    }

    private fun split(words: List<Word>): List<List<Word>> {
        if (words.size < 2) return if (words.isEmpty()) emptyList() else listOf(words)
        fun gap(i: Int) = words[i].startMs - words[i - 1].startMs
        val long = words.sumOf { it.text.length + 1 } - 1 > LINE_CHARS
        // A word alone on a line looks odd: avoid it unless the pause really is long.
        val inside = (2..words.size - 2).maxByOrNull(::gap)
        val anywhere = (1 until words.size).maxByOrNull(::gap)!!
        val at = when {
            gap(anywhere) >= LONE_WORD_MS -> anywhere
            inside != null && gap(inside) >= PAUSE_MS -> inside
            !long -> return listOf(words)
            else -> inside ?: anywhere
        }
        return split(words.take(at)) + split(words.drop(at))
    }
}
