package app.sprout.rag

/**
 * Crop names in every language we support, including the colloquial forms
 * people actually say rather than the textbook term.
 *
 * This exists because pure BM25 kept losing crop-specific questions to generic
 * ones. "When should I sow cotton" and "when should I sow after rain" share
 * almost every token except the crop, and the generic chunk has more of those
 * shared tokens, so it won. Naming the crop is the strongest intent signal a
 * farmer gives us, and the ranking has to treat it that way.
 */
object CropLexicon {

    private val aliases: Map<String, List<String>> = mapOf(
        "rice" to listOf(
            "rice", "paddy",
            "நெல்", "நெல்லு", "பச்சரிசி", "அரிசி",
            "धान", "चावल",
            "వరి", "ధాన్యం", "బియ్యం",
        ),
        "cotton" to listOf(
            "cotton", "kapas",
            "பருத்தி",
            "कपास", "रुई",
            "పత్తి",
        ),
        "groundnut" to listOf(
            "groundnut", "peanut",
            "நிலக்கடலை", "கடலை",
            "मूंगफली",
            "వేరుశనగ", "పల్లీ",
        ),
        "tomato" to listOf(
            "tomato",
            "தக்காளி",
            "टमाटर",
            "టమాటా", "టమోటా",
        ),
        "sugarcane" to listOf(
            "sugarcane", "cane",
            "கரும்பு",
            "गन्ना", "ईख",
            "చెరకు",
        ),
    )

    /** Every crop named anywhere in the query. Usually zero or one. */
    fun detect(query: String): Set<String> {
        val tokens = Tokenizer.expand(query).toSet()
        return aliases.filterValues { names ->
            names.any { alias -> Tokenizer.expand(alias).any { it in tokens } }
        }.keys
    }

    fun displayName(crop: String): String = crop.replaceFirstChar { it.uppercase() }
}
