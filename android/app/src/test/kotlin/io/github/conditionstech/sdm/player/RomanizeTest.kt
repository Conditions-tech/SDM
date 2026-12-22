package io.github.conditionstech.sdm.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RomanizeTest {
    @Test
    fun banglaStaysBangla() {
        assertEquals("আমি তোমাকে কাজ টা করতে বলছিলাম", Romanize.toLatin("আমি তোমাকে কাজ টা করতে বলছিলাম"))
    }

    @Test
    fun hindiBecomesHinglish() {
        assertEquals("tum mere dil mein ho", Romanize.toLatin("तुम मेरे दिल में हो"))
        assertEquals("pyar kamal chalna", Romanize.toLatin("प्यार कमल चलना"))
    }

    @Test
    fun urduBecomesEnglishLetters() {
        assertEquals("pata nahi chala, hum badal gaye", Romanize.toLatin("پتا نہیں چلا، ہم بدل گئے"))
        assertEquals("karein ab kya hum ishq mein phasal gaye".replace("mein", "main"), Romanize.toLatin("کریں اب کیا ہم عشق میں پھسل گئے"))
        assertEquals("tere didar se pehle", Romanize.toLatin("تیرے دیدار سے پہلے"))
    }

    @Test
    fun punjabiIsReadLikeHindiAndOtherScriptsGoToAndroid() {
        assertEquals("dil", Romanize.toLatin("ਦਿਲ"))
        Romanize.others = { "<$it>" }
        assertEquals("<사랑> love আমি", Romanize.toLatin("사랑 love আমি"))
        Romanize.others = { it }
    }

    @Test
    fun banglaHeardAsHindiIsWrittenInBengaliLetters() {
        // Whisper's own words for two Bangla songs (2026-12-23).
        assertEquals("প্রাচিন মহা কাশে", BengaliLetters.fromHindi("प्राचिन महा काशे"))
        assertEquals("আদুরে দুকুল ভাসে", BengaliLetters.fromHindi("आदूरे दूकुल भाशे"))
        assertEquals("আসবে আবার", BengaliLetters.fromHindi("आश्वे आबार"))
        assertEquals("শান্ত এমন ভালো", BengaliLetters.fromHindi("शांतो एमुं भालो"))
        assertEquals("তোমায় ছেড়ে, love", BengaliLetters.fromHindi("तोमाय छेड़े, love"))
    }

    @Test
    fun otherTextIsUntouched() {
        assertEquals("Hello 123 ♪", Romanize.toLatin("Hello 123 ♪"))
        assertFalse(Romanize.needed("Rangeen"))
    }
}
