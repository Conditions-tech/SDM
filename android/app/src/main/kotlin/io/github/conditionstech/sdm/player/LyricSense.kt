package io.github.conditionstech.sdm.player

import java.lang.Character.UnicodeScript
import java.util.Locale

/**
 * Tells words from the nonsense Whisper writes when it can't understand singing: letters of
 * other languages, phonetic signs, or one sound over and over (measured on a Bangla song,
 * 2026-12-19). Showing nothing is better than showing that. Plain Kotlin, tested on the PC.
 */
object LyricSense {
    private val LOOP = Regex("""(\S{1,4}?)\1{7,}""")
    private val SCRIPTS = mapOf(
        "bn" to UnicodeScript.BENGALI,
        "hi" to UnicodeScript.DEVANAGARI,
        "ur" to UnicodeScript.ARABIC,
        "en" to UnicodeScript.LATIN,
    )

    /** [language] is the song's language ("bn"), or "auto" when it isn't known. */
    fun makesSense(text: String, language: String): Boolean {
        if ('\uFFFD' in text || LOOP.containsMatchIn(text)) return false
        val words = text.lowercase(Locale.ROOT).split(' ').filter { it.isNotBlank() }
        if (words.size >= 8 && words.toSet().size <= words.size / 4) return false
        val letters = text.codePoints().toArray().filter(Character::isLetter)
        if (letters.isEmpty() || text.count { it.isLetter() || it.category.code.startsWith('M') } < 2) return false // a lone letter isn't a line
        val byScript = letters.groupingBy(::scriptOf).eachCount()
        if (UnicodeScript.UNKNOWN in byScript) return false
        val expected = SCRIPTS[language]
        val most = if (expected != null) byScript[expected] ?: 0 else byScript.values.max()
        return most * 10 >= letters.size * 6 // a few English words in a Bangla line are fine
    }

    /** Phonetic signs and rare Latin letters (ʒ, ġ's kin) count as no language's letters. */
    private fun scriptOf(letter: Int): UnicodeScript =
        UnicodeScript.of(letter).let { if (it == UnicodeScript.LATIN && letter >= 0x0180 && letter !in 0x1E00..0x1EFF) UnicodeScript.UNKNOWN else it }
}
