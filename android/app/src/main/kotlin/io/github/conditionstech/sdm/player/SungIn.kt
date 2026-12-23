package io.github.conditionstech.sdm.player

/**
 * How Whisper is asked to listen to a song. Told "Bangla", the models that fit on a phone write one
 * letter over and over; told "Hindi", they hear the Bangla words and spell them in Hindi
 * letters (measured on two Bangla songs, 2026-12-23). So SDM listens as Hindi and writes
 * the letters of the song's own language. Urdu sounds like Hindi, and its script leaves the
 * vowels out, so it is heard as Hindi too and shown in English letters like Hindi is.
 */
class SungIn private constructor(val listenFor: String, private val bangla: Boolean) {
    val isBangla: Boolean get() = bangla || listenFor == "bn"

    fun write(heard: String): String = if (bangla) BengaliLetters.fromHindi(heard) else heard

    companion object {
        /** A model trained on the language itself needs no trick. */
        fun itself(language: String) = SungIn(language, bangla = false)

        /** [language] is a code ("bn"), or "auto" or "" when it isn't known. */
        fun of(language: String): SungIn = when (language) {
            "bn", "as" -> SungIn("hi", bangla = true)
            "hi", "ur" -> SungIn("hi", bangla = false)
            "" -> SungIn("auto", bangla = false)
            else -> SungIn(language, bangla = false)
        }
    }
}

/**
 * Bangla words spelt in Hindi letters, written in Bengali letters. The two alphabets are laid
 * out alike in Unicode; the rest are spelling rules. Not a dictionary: some words
 * come out a little different from how a person would write them.
 */
object BengaliLetters {
    private const val VIRAMA = '\u09CD'
    private val ODD = mapOf('व' to "ব", 'ळ' to "ল", 'ऑ' to "অ", 'ॉ' to "া", 'ॅ' to "্যা", 'ऍ' to "অ্যা", 'ऩ' to "ন", 'ऱ' to "র", 'ॐ' to "ওঁ", 'ऽ' to "", 'ऎ' to "এ", 'ऒ' to "ও", 'ॆ' to "ে", 'ॊ' to "ো")

    /** Everyday words whose Bengali spelling the rules can't know. */
    private val WORDS = mapOf(
        "জে" to "যে", "জা" to "যা", "জায়" to "যায়", "জাই" to "যাই", "জাবে" to "যাবে", "জাবো" to "যাবো", "জাও" to "যাও", "জেনো" to "যেন", "জখন" to "যখন",
        "জদি" to "যদি", "জেখানে" to "যেখানে", "জেতে" to "যেতে", "শে" to "সে", "শেই" to "সেই", "শব" to "সব", "শাথে" to "সাথে", "শুখ" to "সুখ", "শুখে" to "সুখে",
        "আশে" to "আসে", "আশবে" to "আসবে", "আশ্বে" to "আসবে", "আসবে" to "আসবে", "ভাশে" to "ভাসে", "ভালোবাশা" to "ভালোবাসা", "ভালোবাশি" to "ভালোবাসি", "মোন" to "মন", "মোনে" to "মনে",
        "কেনো" to "কেন", "এখোন" to "এখন", "তখোন" to "তখন", "আকাশে" to "আকাশে", "শোমোয়" to "সময়", "শুর" to "সুর", "শুন্দর" to "সুন্দর", "এমুন" to "এমন", "কোরে" to "করে", "কোথা" to "কথা",
    )
    private val WORD = Regex("[\\u0900-\\u0963\\u0966-\\u097F]+")

    fun fromHindi(text: String): String = WORD.replace(text) { word(it.value) }

    private fun word(hindi: String): String {
        val out = StringBuilder()
        val source = hindi.replace("\u095C", "ड\u093C").replace("\u095D", "ढ\u093C").replace("\u095B", "ज").replace("\u095E", "फ")
            .replace("\u0958", "क").replace("\u0959", "ख").replace("\u095A", "ग")
        var i = 0
        while (i < source.length) {
            val c = source[i]
            val last = i == source.length - 1
            when {
                c == '\u093C' -> if (out.endsWith('ড') || out.endsWith('ঢ')) out.append('\u09BC')
                c == 'ं' -> out.append(nasal(source.getOrNull(i + 1)))
                c == 'ू' -> out.append('ু')
                c == 'ी' && last -> out.append('ি')
                // Hindi letters spell out the soft "o" that Bengali leaves unwritten after joined letters: শান্ত.
                c == 'ो' && last && out.length >= 2 && out[out.length - 2] == VIRAMA -> Unit
                c == 'य' && i > 0 && source[i - 1] != '्' -> out.append("\u09AF\u09BC")
                c in ODD -> out.append(ODD.getValue(c))
                else -> out.append(c + 0x80)
            }
            i++
        }
        return out.toString().let { WORDS[it] ?: it }
    }

    /** The Hindi dot stands for whichever nasal letter fits the next sound. */
    private fun nasal(next: Char?): String = when (next) {
        null -> "ন"
        in 'क'..'घ' -> "ঙ্"
        in 'च'..'झ' -> "ঞ্"
        in 'ट'..'ढ' -> "ণ্"
        in 'त'..'ध' -> "ন্"
        in 'प'..'म' -> "ম্"
        else -> "ং"
    }
}
