package app.sprout.llm

import app.sprout.core.Lang
import app.sprout.data.Profile
import app.sprout.rag.Hit

/**
 * Builds the prompt. This file is where the app's judgement lives, so the
 * rules in it are deliberate rather than decorative.
 *
 * Three of them matter more than the rest:
 *
 *  - Answer only from the retrieved passages. A model left to its own devices
 *    will happily invent a spray schedule that sounds exactly like a real one.
 *  - Never produce a chemical name, dose or pre-harvest interval. When the
 *    retrieved passage is marked restricted, say so and point at the label and
 *    the local extension officer instead.
 *  - Keep it to three or four sentences. These answers get spoken aloud, and
 *    a farmer standing in a field will not listen to a page of text.
 */
object PromptBuilder {

    fun build(
        question: String,
        lang: Lang,
        hits: List<Hit>,
        profile: Profile?,
        hasImage: Boolean,
        /** Last couple of exchanges, so "what about silver?" means something. */
        recent: List<Pair<String, String>> = emptyList(),
        /** Today's crop stage from the calendar, already localised. */
        stageLine: String? = null,
    ): String {
        val restricted = hits.any { it.chunk.isRestricted }
        val context = hits.joinToString("\n\n") { hit ->
            "[${hit.chunk.id}] ${hit.chunk.title(lang)}\n${hit.chunk.text(lang)}"
        }

        return buildString {
            appendLine("You are Sprout, an agricultural advisor talking to a smallholder farmer in India.")
            appendLine("You speak plainly, the way a helpful neighbour with agricultural training would.")
            appendLine()

            appendLine("RULES:")
            appendLine("1. Talk like a person. If the farmer is chatting, greeting you or asking something general, just reply naturally and briefly. Do not mention sources or say you lack information for ordinary conversation.")
            appendLine("2. For farming questions, build the answer on the REFERENCE passages below. If they do not cover it, give what sensible general guidance you can and say plainly that you are not certain, then suggest the nearest Krishi Vigyan Kendra.")
            appendLine("3. Never state a pesticide name, a dose, a concentration, or a pre-harvest interval, even if you think you know it. Say the exact figure is on the product label. Keep that to one short sentence; do not lecture.")
            appendLine("4. Answer in ${lang.endonym}. Use everyday words, not technical vocabulary.")
            appendLine("5. Two to four short sentences. Your answer is read aloud, so no lists, no headings, no asterisks.")
            appendLine("6. Never invent a number. If no passage gives a figure, talk about it without one.")
            if (restricted) {
                appendLine("7. This touches chemical safety. Give the practical handling advice, say the dose is on the label, and stop there.")
            }
            if (hasImage) {
                appendLine("7. Describe only what is actually visible in the photo. If it is unclear, say so plainly rather than guessing.")
            }
            appendLine()

            if (profile != null && profile.isUsable) {
                appendLine("ABOUT THIS FARMER:")
                if (profile.name.isNotBlank()) appendLine("- Name: ${profile.name.split(" ").first()}")
                if (profile.district.isNotBlank()) appendLine("- District: ${profile.district}")
                if (profile.primaryCrop.isNotBlank()) appendLine("- Main crop: ${profile.primaryCrop}")
                if (profile.landSizeAcres > 0) appendLine("- Land: ${profile.landSizeAcres} acres")
                profile.daysSinceSowing()?.let { appendLine("- Days since sowing: $it") }
                stageLine?.let { appendLine("- Crop stage right now: $it") }
                appendLine("Speak to them personally. When their crop or stage is relevant, say so — \"your paddy is at tillering, so…\" — but never contradict the reference passages.")
                appendLine()
            }

            if (recent.isNotEmpty()) {
                appendLine("RECENT CONVERSATION (use it when the question refers back):")
                recent.forEach { (q, a) ->
                    appendLine("Farmer: ${q.take(160)}")
                    appendLine("You: ${a.take(200)}")
                }
                appendLine()
            }

            appendLine("REFERENCE:")
            appendLine(if (context.isBlank()) "(nothing specific found - answer from general knowledge, briefly, and say you are not certain)" else context)
            appendLine()

            appendLine("FARMER'S QUESTION: $question")
            appendLine()
            append("ANSWER (in ${lang.endonym}, 2-4 short sentences, spoken aloud):")
        }
    }
}
