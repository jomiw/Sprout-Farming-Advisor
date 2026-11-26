package app.sprout.rag

/**
 * Splits text into comparable tokens across Latin and Indic scripts.
 *
 * A plain `split(" ")` is wrong here for two reasons. Devanagari, Tamil and
 * Telugu attach matras and virama marks that belong to the preceding letter, so
 * we have to keep combining marks with their base character rather than letting
 * them fall out. And Indian languages are agglutinative enough that an exact
 * token match is often too strict, which is why [stems] trims common inflection
 * tails so that "நெல்லுக்கு" can still meet "நெல்".
 */
object Tokenizer {

    private val splitter = Regex("[^\\p{L}\\p{M}\\p{Nd}]+")

    /** Suffixes trimmed before matching. Crude, but it costs nothing and helps recall. */
    private val suffixes = listOf(
        // Tamil
        "ுக்கு", "க்கு", "இல்", "ில்", "ின்", "ும்", "ான", "ாக", "ை",
        // Hindi / Devanagari
        "ों", "ें", "ने", "को", "से", "का", "की", "के", "में",
        // Telugu: dative is -కి as often as -కు, and missing it costs real hits
        "కి", "కు", "లో", "ను", "తో", "గా", "లు", "పై", "నుండి",
        // English
        "ing", "ed", "es", "s"
    )

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(splitter)
            .filter { it.length > 1 }

    /** Token plus its trimmed stem, so both forms can match. */
    fun stems(token: String): Set<String> {
        val out = mutableSetOf(token)
        for (s in suffixes) {
            if (token.length > s.length + 1 && token.endsWith(s)) {
                out += token.removeSuffix(s)
            }
        }
        return out
    }

    fun expand(text: String): List<String> =
        tokenize(text).flatMap { stems(it) }
}
