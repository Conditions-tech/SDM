package io.github.conditionstech.sdm.player

/**
 * Urdu lyrics in English letters, as people type them ("pata nahi chala, hum badal gaye"). Urdu
 * leaves short vowels out, so common song words come from a list and the rest follow simple
 * rules, which can miss a vowel. Plain Kotlin, tested on the PC.
 */
object UrduLetters {
    /** Letters Urdu has and Arabic doesn't: other Arabic-script text is not for these rules. */
    fun isUrdu(text: String): Boolean = text.any { it in "ٹڈڑںےہھگچپکیژۓ" }

    fun toLatin(word: String): String {
        val plain = word.replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('ه', 'ہ').filterNot { it in '\u064B'..'\u065F' || it == '\u0640' }
        return COMMON[plain] ?: spell(plain)
    }

    private class Sound(val text: String, val vowel: Boolean)

    private fun spell(word: String): String {
        val sounds = mutableListOf<Sound>()
        for ((i, c) in word.withIndex()) {
            val last = i == word.length - 1
            val afterVowel = sounds.lastOrNull()?.vowel != false
            when (c) {
                'ھ' -> sounds.removeLastOrNull()?.let { sounds += Sound(it.text + "h", it.vowel) }
                'ا', 'أ', 'إ', 'ٱ' -> sounds += Sound("a", true)
                'آ' -> sounds += Sound("aa", true)
                'و', 'ؤ' -> sounds += if (i == 0 || word.getOrNull(i + 1) == 'ا') Sound("w", false) else Sound("o", true)
                'ی' -> sounds += if (i == 0 || (!last && word[i + 1] == 'ا')) Sound("y", false) else Sound("i", true)
                'ے', 'ۓ' -> sounds += Sound("e", true)
                'ئ', 'ء' -> Unit
                'ع' -> if (afterVowel && i > 0) Unit else sounds += Sound("a", true)
                'ں' -> sounds += Sound("n", false)
                'ہ', 'ۃ', 'ة' -> sounds += if (last && !afterVowel) Sound("a", true) else Sound("h", false)
                else -> sounds += Sound(CONSONANTS[c] ?: c.toString(), false)
            }
        }
        val out = StringBuilder()
        for ((i, sound) in sounds.withIndex()) {
            out.append(sound.text)
            val next = sounds.getOrNull(i + 1) ?: break
            // An unwritten vowel: after the first letter, and before the last ("بدل" is badal).
            if (!sound.vowel && !next.vowel && (i == 0 || i + 1 == sounds.lastIndex)) out.append('a')
        }
        return out.toString()
    }

    private val CONSONANTS = mapOf(
        'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t", 'ث' to "s", 'ج' to "j", 'چ' to "ch", 'ح' to "h", 'خ' to "kh", 'د' to "d", 'ڈ' to "d", 'ذ' to "z",
        'ر' to "r", 'ڑ' to "r", 'ز' to "z", 'ژ' to "zh", 'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "z", 'ط' to "t", 'ظ' to "z", 'غ' to "gh", 'ف' to "f",
        'ق' to "q", 'ک' to "k", 'گ' to "g", 'ل' to "l", 'م' to "m", 'ن' to "n",
        '۔' to ".", '،' to ",", '؟' to "?",
    )

    private val COMMON = mapOf(
        "پتا" to "pata", "پتہ" to "pata", "نہیں" to "nahi", "نہ" to "na", "نا" to "na", "ہم" to "hum", "تم" to "tum", "میں" to "main", "تو" to "tu",
        "آپ" to "aap", "وہ" to "woh", "یہ" to "yeh", "ہے" to "hai", "ہیں" to "hain", "ہو" to "ho", "ہوں" to "hoon", "تھا" to "tha", "تھی" to "thi",
        "تھے" to "the", "کا" to "ka", "کی" to "ki", "کے" to "ke", "کو" to "ko", "سے" to "se", "پر" to "par", "پہ" to "pe", "نے" to "ne",
        "اور" to "aur", "یا" to "ya", "بھی" to "bhi", "ہی" to "hi", "جو" to "jo", "جب" to "jab", "تب" to "tab", "اب" to "ab", "کب" to "kab",
        "کیا" to "kya", "کیوں" to "kyun", "کیسے" to "kaise", "کیسا" to "kaisa", "کیسی" to "kaisi", "کون" to "kaun", "کہاں" to "kahan",
        "یہاں" to "yahan", "وہاں" to "wahan", "جہاں" to "jahan", "جیسے" to "jaise", "جیسا" to "jaisa", "جیسی" to "jaisi", "ایسے" to "aise",
        "ایسا" to "aisa", "ایسی" to "aisi", "میرا" to "mera", "میری" to "meri", "میرے" to "mere", "تیرا" to "tera", "تیری" to "teri",
        "تیرے" to "tere", "ہمارا" to "hamara", "ہماری" to "hamari", "ہمارے" to "hamare", "تمہارا" to "tumhara", "تمہاری" to "tumhari",
        "تمہارے" to "tumhare", "اپنا" to "apna", "اپنی" to "apni", "اپنے" to "apne", "مجھ" to "mujh", "مجھے" to "mujhe", "تجھ" to "tujh",
        "تجھے" to "tujhe", "ہمیں" to "humein", "تمہیں" to "tumhein", "اس" to "us", "ان" to "un", "اسے" to "use", "انہیں" to "unhein", "جس" to "jis",
        "جن" to "jin", "کس" to "kis", "کسی" to "kisi", "کوئی" to "koi", "کچھ" to "kuch", "سب" to "sab", "دل" to "dil", "دلوں" to "dilon",
        "عشق" to "ishq", "محبت" to "mohabbat", "پیار" to "pyar", "یار" to "yaar", "زندگی" to "zindagi", "جان" to "jaan", "جاں" to "jaan",
        "جہان" to "jahan", "دنیا" to "duniya", "خدا" to "khuda", "اللہ" to "Allah", "مولا" to "maula", "رب" to "rab", "دعا" to "dua",
        "آنکھ" to "aankh", "آنکھیں" to "aankhein", "آنکھوں" to "aankhon", "نظر" to "nazar", "نظریں" to "nazrein", "نظروں" to "nazron",
        "خواب" to "khwab", "خوابوں" to "khwabon", "خوشی" to "khushi", "غم" to "gham", "درد" to "dard", "آنسو" to "aansu", "رات" to "raat",
        "راتیں" to "raatein", "راتوں" to "raaton", "دن" to "din", "شام" to "shaam", "صبح" to "subah", "چاند" to "chand", "چاندنی" to "chandni",
        "ستارے" to "sitare", "آسمان" to "aasman", "زمین" to "zameen", "بارش" to "baarish", "ہوا" to "hawa", "راہ" to "raah", "راہیں" to "raahein",
        "راستے" to "raaste", "راستہ" to "raasta", "منزل" to "manzil", "سفر" to "safar", "ساتھ" to "saath", "پاس" to "paas", "دور" to "door",
        "بات" to "baat", "باتیں" to "baatein", "باتوں" to "baaton", "یاد" to "yaad", "یادیں" to "yaadein", "یادوں" to "yaadon", "لوگ" to "log",
        "لفظ" to "lafz", "الفاظ" to "alfaaz", "نام" to "naam", "کام" to "kaam", "شہر" to "shehar", "گھر" to "ghar", "وقت" to "waqt",
        "لمحہ" to "lamha", "لمحے" to "lamhe", "پل" to "pal", "سانس" to "saans", "سانسیں" to "saansein", "سانسوں" to "saanson", "ہاتھ" to "haath",
        "ہاتھوں" to "haathon", "بانہوں" to "baahon", "چہرہ" to "chehra", "چہرے" to "chehre", "ہونٹ" to "honth", "مسکراہٹ" to "muskurahat",
        "حسن" to "husn", "حسین" to "haseen", "صنم" to "sanam", "جاناں" to "jaana", "جانا" to "jaana", "جاؤ" to "jao", "جائے" to "jaye",
        "جائیں" to "jayein", "جاتا" to "jaata", "جاتی" to "jaati", "جاتے" to "jaate", "آجا" to "aaja", "آؤ" to "aao", "آیا" to "aaya",
        "آئی" to "aayi", "آئے" to "aaye", "آتا" to "aata", "آتی" to "aati", "آتے" to "aate", "گیا" to "gaya", "گئی" to "gayi", "گئے" to "gaye",
        "دیا" to "diya", "دی" to "di", "دیے" to "diye", "دے" to "de", "دو" to "do", "لے" to "le", "لو" to "lo", "لیا" to "liya", "لی" to "li",
        "کیے" to "kiye", "کر" to "kar", "کرو" to "karo", "کریں" to "karein", "کرے" to "kare", "کرتا" to "karta", "کرتی" to "karti", "کرتے" to "karte",
        "کرنا" to "karna", "کروں" to "karun", "رہا" to "raha", "رہی" to "rahi", "رہے" to "rahe", "رہو" to "raho", "رہنا" to "rehna", "ہوئی" to "hui",
        "ہوئے" to "hue", "ہوتا" to "hota", "ہوتی" to "hoti", "ہوتے" to "hote", "ہونا" to "hona", "ہوگا" to "hoga", "ہوگی" to "hogi", "چلا" to "chala",
        "چلو" to "chalo", "چلے" to "chale", "چلی" to "chali", "چل" to "chal", "بدل" to "badal", "بدلے" to "badle", "سمجھ" to "samajh",
        "سمجھا" to "samjha", "سمجھے" to "samjhe", "دیکھ" to "dekh", "دیکھا" to "dekha", "دیکھو" to "dekho", "دیکھے" to "dekhe", "دیکھوں" to "dekhun",
        "کہا" to "kaha", "کہو" to "kaho", "کہہ" to "keh", "کہنا" to "kehna", "کہتے" to "kehte", "کہتا" to "kehta", "سن" to "sun", "سنو" to "suno",
        "پہلے" to "pehle", "پھر" to "phir", "بعد" to "baad", "بن" to "bin", "بنا" to "bina", "بنے" to "bane", "تک" to "tak", "لیے" to "liye",
        "لئے" to "liye", "ایک" to "ek", "دونوں" to "dono", "بس" to "bas", "مگر" to "magar", "لیکن" to "lekin", "اگر" to "agar", "شاید" to "shayad",
        "ہر" to "har", "کبھی" to "kabhi", "ابھی" to "abhi", "تبھی" to "tabhi", "سبھی" to "sabhi", "جدا" to "juda", "جدائی" to "judaai", "بے" to "be",
        "بہت" to "bahut", "ذرا" to "zara", "سچ" to "sach", "جھوٹ" to "jhooth", "خود" to "khud", "حال" to "haal", "رنگ" to "rang", "رنگوں" to "rangon",
        "عادت" to "aadat", "فاصلے" to "faasle", "بڑھتے" to "badhte", "پڑھتے" to "padhte", "تنہا" to "tanha", "تنہائی" to "tanhaai",
        "بغیر" to "baghair", "صرف" to "sirf", "طرح" to "tarah", "طرف" to "taraf", "قسم" to "kasam", "وفا" to "wafa", "بیوفا" to "bewafa",
        "جنون" to "junoon", "سکون" to "sukoon", "دیوانہ" to "deewana", "دیوانے" to "deewane", "پروانہ" to "parwana", "ہاں" to "haan", "نئی" to "nayi",
        "نیا" to "naya", "مل" to "mil", "ملا" to "mila", "ملے" to "mile", "ملی" to "mili", "ملنا" to "milna", "پسند" to "pasand",
    )
}
