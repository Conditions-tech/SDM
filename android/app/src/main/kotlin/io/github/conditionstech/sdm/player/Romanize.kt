package io.github.conditionstech.sdm.player

/**
 * Lyrics in English letters (owner's request: "Banglish", like "ami tomake kaaj ta korte
 * bolchilam"). Bangla and Hindi (Devanagari) letters are spelt out by simple rules the way people
 * type them in chats; other text is left as it is. Not a dictionary: some words come out a little
 * different from how a person would write them. Plain Kotlin, tested on the PC.
 */
object Romanize {
    private class Script(
        val vowels: Map<Char, String>,
        val signs: Map<Char, String>,
        val consonants: Map<Char, String>,
        val marks: Map<Char, String>,
        val virama: Char,
        val nukta: Char?,
        val inherent: String,
        val nuktaForms: Map<Char, String> = emptyMap(),
        val yaPhala: Char? = null,
    )

    private val BANGLA = Script(
        vowels = mapOf('অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u", 'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou"),
        signs = mapOf('া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou"),
        consonants = mapOf(
            'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch", 'ছ' to "ch", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
            'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
            'প' to "p", 'ফ' to "f", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
            'স' to "s", 'হ' to "h", 'ৎ' to "t", 'ড়' to "r", 'ঢ়' to "rh", 'য়' to "y",
        ),
        marks = mapOf('ং' to "ng", 'ঃ' to "h", 'ঁ' to "", '।' to ".", '০' to "0", '১' to "1", '২' to "2", '৩' to "3", '৪' to "4", '৫' to "5", '৬' to "6", '৭' to "7", '৮' to "8", '৯' to "9"),
        virama = '্',
        nukta = '়',
        inherent = "o",
        nuktaForms = mapOf('ড' to "r", 'ঢ' to "rh", 'য' to "y"),
        yaPhala = 'য',
    )

    private val HINDI = Script(
        vowels = mapOf('अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"),
        signs = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e"),
        consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
            'ष' to "sh", 'स' to "s", 'ह' to "h",
        ),
        marks = mapOf('ं' to "n", 'ँ' to "n", 'ः' to "h", '।' to ".", 'ॐ' to "om", '०' to "0", '१' to "1", '२' to "2", '३' to "3", '४' to "4", '५' to "5", '६' to "6", '७' to "7", '८' to "8", '९' to "9"),
        virama = '्',
        nukta = '़',
        inherent = "a",
        nuktaForms = mapOf('क' to "q", 'ख' to "kh", 'ग' to "g", 'ज' to "z", 'फ' to "f", 'ड' to "r", 'ढ' to "rh"),
    )

    /** Very common words people spell their own way (rules would give "men", "han"). */
    private val COMMON = mapOf("में" to "mein", "हैं" to "hain", "है" to "hai", "मैं" to "main", "नहीं" to "nahi", "क्या" to "kya", "हाँ" to "haan")

    /** True when [text] has Bangla or Hindi letters that [toLatin] would change. */
    fun needed(text: String): Boolean = text.any { scriptOf(it) != null }

    fun toLatin(text: String): String {
        if (!needed(text)) return text
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val script = scriptOf(text[i])
            if (script == null) {
                out.append(if (text[i] == '।' || text[i] == '॥') '.' else text[i]); i++; continue
            }
            // One word of this script at a time.
            var end = i
            while (end < text.length && scriptOf(text[end]) == script) end++
            val piece = text.substring(i, end)
            out.append(COMMON[piece] ?: word(piece, script))
            i = end
        }
        return out.toString()
    }

    private fun scriptOf(c: Char): Script? = when (c) {
        in 'ঀ'..'৿' -> BANGLA
        in 'ऀ'..'ॿ' -> if (c == '।' || c == '॥') null else HINDI
        else -> null
    }

    /** A consonant (with its nukta) at [at], or null. */
    private fun consonant(word: String, at: Int, s: Script): Pair<String, Int>? {
        val c = word.getOrNull(at) ?: return null
        val plain = s.consonants[c] ?: return null
        return if (s.nukta != null && word.getOrNull(at + 1) == s.nukta) (s.nuktaForms[c] ?: plain) to 2 else plain to 1
    }

    private fun word(word: String, s: Script): String {
        val out = StringBuilder()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            val found = consonant(word, i, s)
            if (found == null) {
                out.append(s.vowels[c] ?: s.signs[c] ?: s.marks[c] ?: if (c == s.virama || c == s.nukta) "" else c.toString())
                i++
                continue
            }
            val (sound, length) = found
            i += length
            val next = word.getOrNull(i)
            when {
                next == s.virama -> {
                    i++
                    // Bangla "্য" after a consonant (ya-phala) reads as a doubled sound; write "y".
                    if (s.yaPhala != null && word.getOrNull(i) == s.yaPhala) { out.append(sound).append('y'); i++ } else out.append(sound)
                }
                next != null && s.signs.containsKey(next) -> { out.append(sound).append(s.signs.getValue(next)); i++ }
                else -> {
                    out.append(sound)
                    if (keepsInherent(word, i, s, wordStart = out.length == sound.length)) out.append(s.inherent)
                }
            }
        }
        return out.toString()
    }

    /**
     * Whether a consonant without a vowel sign is said with its built-in vowel ("o" in Bangla,
     * "a" in Hindi): not at the end of a word, and not before a consonant that has its own vowel
     * sign, except as the first letter of the word (k-o-r-t-e, b-o-l-ch-i-l-a-m, s-o-k-o-l).
     */
    private fun keepsInherent(word: String, at: Int, s: Script, wordStart: Boolean): Boolean {
        val next = consonant(word, at, s) ?: return at < word.length && s.marks.containsKey(word[at]) && word[at] != '।'
        if (wordStart) return true
        val after = word.getOrNull(at + next.second)
        val nextIsLast = at + next.second >= word.length || (s.marks.containsKey(after ?: ' '))
        return after == null || (!s.signs.containsKey(after) && after != s.virama && nextIsLast)
    }
}
