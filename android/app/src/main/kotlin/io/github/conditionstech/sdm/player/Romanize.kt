package io.github.conditionstech.sdm.player

/**
 * Lyrics in English letters, the way people type them in chats ("tum mere dil mein ho"): Hindi,
 * Urdu and every other script. Bangla stays in Bengali letters and English as it is (owner's
 * requests, 2026-12-04 and 2026-12-23). Spelt out by simple rules. Not a dictionary: some words come out a little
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

    private val HINDI = Script(
        vowels = mapOf('ऌ' to "li", 'ऑ' to "o", 'ऍ' to "e", 'ऎ' to "e", 'ऒ' to "o", 'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"),
        signs = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e", 'ॆ' to "e", 'ॊ' to "o"),
        consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v", 'श' to "sh",
            'ष' to "sh", 'स' to "s", 'ह' to "h",
        ),
        marks = mapOf('ं' to "n", 'ँ' to "n", 'ः' to "h", '।' to ".", 'ॐ' to "om", 'ऽ' to "", '०' to "0", '१' to "1", '२' to "2", '३' to "3", '४' to "4", '५' to "5", '६' to "6", '७' to "7", '८' to "8", '९' to "9"),
        virama = '्',
        nukta = '़',
        inherent = "a",
        nuktaForms = mapOf('क' to "q", 'ख' to "kh", 'ग' to "g", 'ज' to "z", 'फ' to "f", 'ड' to "r", 'ढ' to "rh"),
    )

    private val DOTTED = mapOf('\u0929' to "न", '\u0931' to "र", '\u0934' to "ळ") +
        "कखगजडढफय".mapIndexed { i, plain -> '\u0958' + i to "$plain\u093C" }

    private val PUNCTUATION = mapOf('।' to '.', '॥' to '.', '،' to ',', '؟' to '?', '۔' to '.')

    /** Very common words people spell their own way (rules would give "men", "han"). */
    private val COMMON = mapOf("में" to "mein", "हैं" to "hain", "है" to "hai", "मैं" to "main", "नहीं" to "nahi", "क्या" to "kya", "हाँ" to "haan")

    /** For scripts without rules here (Arabic, Tamil, Korean...): Android's own converter, set by the app. */
    @Volatile var others: (String) -> String = { it }

    /** True when [text] has letters that [toLatin] would change. */
    fun needed(text: String): Boolean = text.any { isForeign(it) }

    private fun isForeign(c: Char): Boolean = (c.isLetter() || c.category.code.startsWith('M')) &&
        c !in '\u0980'..'\u09FF' && Character.UnicodeScript.of(c.code).let {
            it != Character.UnicodeScript.LATIN && it != Character.UnicodeScript.COMMON && it != Character.UnicodeScript.INHERITED
        }

    /** Punjabi and Gujarati letters sit in the same order as Hindi ones, so Hindi's rules read them. */
    private fun asHindi(c: Char): Char = when (c) {
        '\u0A70' -> 'ं'
        '\u0A71' -> '\u200C' // doubles the next sound; people rarely type it
        in '\u0A01'..'\u0A6F' -> c - 0x100
        in '\u0A81'..'\u0AEF' -> c - 0x180
        else -> c
    }

    fun toLatin(original: String): String {
        if (!needed(original)) return original
        // Letters with a dot below ("ड़") become letter + dot, whichever way they came.
        val text = original.map(::asHindi).filter { it != '\u200C' && it !in '\u064B'..'\u065F' } // and no Urdu vowel marks: they split words
            .joinToString("") { DOTTED[it] ?: it.toString() }
        val urdu = UrduLetters.isUrdu(text)
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val script = scriptOf(text[i])
            if (script == null && isForeign(text[i])) {
                var end = i
                while (end < text.length && isForeign(text[end]) && scriptOf(text[end]) == null) end++
                val piece = text.substring(i, end)
                out.append(if (urdu && Character.UnicodeScript.of(piece[0].code) == Character.UnicodeScript.ARABIC) UrduLetters.toLatin(piece) else others(piece))
                i = end
                continue
            }
            if (script == null) {
                out.append(PUNCTUATION[text[i]] ?: text[i]); i++; continue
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
