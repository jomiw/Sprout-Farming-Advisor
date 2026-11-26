package app.sprout.core

import java.util.Locale

/**
 * The four languages this build ships.
 *
 * [code] is the key used inside the knowledge base JSON. [locale] is what we
 * hand to SpeechRecognizer and TextToSpeech, which both want a full BCP-47 tag
 * with the region, because "ta" alone resolves to Sri Lankan Tamil on some
 * handsets.
 *
 * [endonym] is the name of the language written in that language. A farmer who
 * cannot read English cannot find "Tamil" in a list, but will recognise "தமிழ்".
 */
enum class Lang(
    val code: String,
    val locale: Locale,
    val endonym: String,
    val sttTag: String,
) {
    TAMIL("ta", Locale("ta", "IN"), "தமிழ்", "ta-IN"),
    HINDI("hi", Locale("hi", "IN"), "हिन्दी", "hi-IN"),
    TELUGU("te", Locale("te", "IN"), "తెలుగు", "te-IN"),
    ENGLISH("en", Locale("en", "IN"), "English", "en-IN");

    companion object {
        fun fromCode(code: String?): Lang = entries.firstOrNull { it.code == code } ?: ENGLISH

        /** Best guess at the user's language the very first time the app opens. */
        fun fromDeviceLocale(locale: Locale): Lang =
            entries.firstOrNull { it.code == locale.language } ?: ENGLISH
    }
}
