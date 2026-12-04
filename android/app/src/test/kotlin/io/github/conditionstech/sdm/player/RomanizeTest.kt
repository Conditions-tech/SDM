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
    fun otherTextIsUntouched() {
        assertEquals("Hello 123 ♪", Romanize.toLatin("Hello 123 ♪"))
        assertFalse(Romanize.needed("Rangeen"))
    }
}
