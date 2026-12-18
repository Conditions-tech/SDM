package io.github.conditionstech.sdm.player

import java.text.Normalizer
import java.util.Locale

/**
 * A downloaded song's title taken apart ("Neela __ নীলা __ Miles __ Lyrics Video"), to search
 * for its lyrics and to tell the right song from others with the same name. Plain Kotlin,
 * tested on the PC.
 */
class SongTitle(title: String, artist: String? = null) {
    private val parts: List<String> = normal(title).split(SEPARATOR)
        .map { part ->
            part.split(Regex("""\s+""")).filter { word -> words(word).let { it.isEmpty() || !NOISE.containsAll(it) } }
                .joinToString(" ").trim(' ', '&', ',', '(', ')')
        }
        .filter { words(it).isNotEmpty() }
    private val artist = artist?.let(::normal)
    private val all: Set<String> = words(normal(title) + " " + (this.artist ?: ""))

    /** A slowed, sped-up or similar version: the words are the same but not their times. */
    val retimed: Boolean = words(normal(title)).any { it in RETIMED }

    /** What to search for, best guess first: LRCLIB names most songs in English letters. */
    fun queries(): List<String> {
        val (latin, other) = parts.partition { part -> part.any { it in 'a'..'z' || it in 'A'..'Z' } }
        val names = latin.ifEmpty { other }
        val first = names.firstOrNull() ?: return emptyList()
        val last = artist ?: names.drop(1).lastOrNull()
        return listOfNotNull(
            last?.let { first + " " + it.split(SINGERS).first() },
            names.getOrNull(1)?.let { "$first $it" },
            last?.let { "$first $it" },
            first,
            other.firstOrNull(),
        ).distinct()
    }

    /**
     * How surely a search result is this song: 2 when its name and its singer are both in the
     * title, 1 when only its name is (two words or more, and a whole part of the title: "Neela"
     * alone is the name of many songs), 0 when it's another song.
     */
    fun match(trackName: String, artistName: String): Int {
        val track = words(normal(trackName)) - NOISE
        val singer = words(normal(artistName)) - NOISE
        if (track.isEmpty() || !all.containsAll(track)) return 0
        val heard = singer.count { it in all }
        if (heard > 0 && heard * 2 >= singer.size && (track - singer).isNotEmpty()) return 2
        return if (artist == null && track.size >= 2 && parts.any { words(it) == track }) 1 else 0
    }

    private companion object {
        // Android file names have "_" where the video's title had "|".
        val SEPARATOR = Regex("""\s*[_|]+\s*|\s+[-–—:]+\s+""")
        val SINGERS = Regex("""\s*[,&]\s*|\s+(?:x|ft\.?|feat\.?)\s+""", RegexOption.IGNORE_CASE)
        val RETIMED = setOf("slowed", "sped", "nightcore", "lofi", "reverb", "remix", "mashup")
        val NOISE = RETIMED + setOf(
            "official", "video", "audio", "music", "lyrics", "lyric", "lyrical", "full", "hd", "hq", "4k", "mv", "song", "songs",
            "version", "mix", "sad", "new", "bangla", "bengali", "hindi", "urdu", "the", "visualizer", "up", "1", "2",
        ) + (2000..2099).map(Int::toString)

        fun normal(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

        /** Lower-case words; vowel signs (\p{M}) belong to a word, or Bangla falls apart. */
        fun words(text: String): Set<String> =
            text.lowercase(Locale.ROOT).split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.isNotEmpty() }.toSet()
    }
}
