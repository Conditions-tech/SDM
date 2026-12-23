package io.github.conditionstech.sdm.player

/** The language a song is sung in, told to Whisper so it doesn't have to guess from the music. */
enum class LyricLanguage(val code: String, val label: String) {
    AUTO("auto", "Auto"),
    BANGLA("bn", "বাংলা"),
    HINDI("hi", "हिन्दी"),
    URDU("ur", "اردو"),
    ENGLISH("en", "English"),
    ;

    companion object {
        /** From the title: Bengali or Hindi letters say it; anything else is left to Whisper. */
        fun guess(title: String): LyricLanguage = when {
            title.any { it in '\u0980'..'\u09FF' } || title.contains("bangla", true) || title.contains("bengali", true) -> BANGLA
            title.any { it in '\u0900'..'\u0963' } || title.contains("hindi", true) -> HINDI
            else -> AUTO
        }
    }
}
