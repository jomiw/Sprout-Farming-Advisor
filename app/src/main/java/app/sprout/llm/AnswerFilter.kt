package app.sprout.llm

import app.sprout.core.Lang

/**
 * Cleans a small model's output stream before anyone sees or hears it.
 *
 * Small on-device models have two reliable failure modes: they drift into a
 * different language mid-answer, and they loop, saying the same sentence again
 * — often both at once, re-answering in Hindi what they just said in Tamil.
 * A 1B model cannot be prompted out of this; it has to be caught on the way
 * out. This filter judges the stream sentence by sentence:
 *
 *  - a sentence whose letters are mostly in the wrong script is dropped
 *  - two wrong-script sentences in a row means the model has drifted for good,
 *    so generation is stopped rather than filtered forever
 *  - a sentence we have already said stops generation (the loop never ends on
 *    its own)
 *  - a hard cap on sentences stops runaway answers; these are spoken aloud,
 *    and nobody wants a phone that won't stop talking
 *
 * Stopping early is cheap: cancelling the flow closes the inference session.
 */
class AnswerFilter(private val lang: Lang, private val maxSentences: Int = 6) {

    enum class Verdict { EMIT, DROP, STOP }
    data class Out(val text: String, val stop: Boolean)

    private val buffer = StringBuilder()
    private val seen = HashSet<String>()
    private var sentences = 0
    private var wrongScriptStreak = 0
    var stopped = false
        private set

    /** Unjudged tail, shown live on screen so streaming still feels alive. */
    val pendingText: String get() = buffer.toString()

    fun feed(piece: String): Out {
        if (stopped) return Out("", true)
        buffer.append(piece)
        return drain(force = false)
    }

    /** Call when the stream ends; judges whatever never got a full stop. */
    fun finish(): Out {
        if (stopped) return Out("", true)
        return drain(force = true)
    }

    private fun drain(force: Boolean): Out {
        val out = StringBuilder()
        while (true) {
            val cut = nextSentenceEnd() ?: break
            val sentence = buffer.substring(0, cut + 1)
            buffer.delete(0, cut + 1)
            when (judge(sentence)) {
                Verdict.EMIT -> out.append(sentence)
                Verdict.DROP -> Unit
                Verdict.STOP -> { stop(); return Out(out.toString(), true) }
            }
        }
        // A model that emits no punctuation at all would otherwise stall the
        // screen forever; evaluate oversized buffers as a chunk.
        if (buffer.length > 280) {
            val chunk = buffer.toString()
            buffer.clear()
            when (judge(chunk)) {
                Verdict.EMIT -> out.append(chunk)
                Verdict.DROP -> Unit
                Verdict.STOP -> { stop(); return Out(out.toString(), true) }
            }
        }
        if (force && buffer.isNotEmpty()) {
            val tail = buffer.toString()
            buffer.clear()
            if (judge(tail) == Verdict.EMIT) out.append(tail)
        }
        return Out(out.toString(), stopped)
    }

    private fun stop() {
        stopped = true
        buffer.clear()
    }

    private fun judge(raw: String): Verdict {
        val s = raw.trim()
        if (s.isEmpty()) return Verdict.DROP

        val letters = s.filter { it.isLetter() }
        if (letters.length >= 4 && isWrongLanguage(letters)) {
            // One stray sentence gets dropped; two in a row means the model
            // has switched languages and everything after this is junk too.
            wrongScriptStreak += 1
            return if (wrongScriptStreak >= 2) Verdict.STOP else Verdict.DROP
        }
        wrongScriptStreak = 0

        // Digits stay in the key: "valid 7 minutes" and "valid 9 minutes" are
        // different sentences, not a loop.
        val normalized = s.filter { it.isLetterOrDigit() }.lowercase()
        if (normalized.length > 12 && !seen.add(normalized)) return Verdict.STOP

        sentences += 1
        if (sentences > maxSentences) return Verdict.STOP
        return Verdict.EMIT
    }

    /**
     * Two distinct drift patterns, judged separately.
     *
     * A sentence in another Indic script — Devanagari inside a Tamil answer —
     * is wrong the moment that script is the majority. Latin is trickier:
     * crop names, brand names and words like "drip" legitimately appear
     * untranslated inside Indic sentences, so Latin as a minority is fine,
     * but a sentence with no target-script letters at all and a run of Latin
     * is the model restating itself in English — the most common drift there
     * is, and the one the first version of this filter let straight through.
     */
    private fun isWrongLanguage(letters: String): Boolean {
        val latin = letters.count { it in 'a'..'z' || it in 'A'..'Z' }
        if (lang == Lang.ENGLISH) return latin * 2 < letters.length

        val range = when (lang) {
            Lang.TAMIL -> 0x0B80..0x0BFF
            Lang.HINDI -> 0x0900..0x097F
            Lang.TELUGU -> 0x0C00..0x0C7F
            Lang.ENGLISH -> return false // unreachable
        }
        val target = letters.count { it.code in range }
        val otherScript = letters.length - target - latin

        if (otherScript * 2 > letters.length) return true   // e.g. Hindi in a Tamil answer
        if (target == 0 && latin >= 6) return true          // a fully English sentence
        return false
    }

    private fun nextSentenceEnd(): Int? {
        for (i in buffer.indices) {
            val ch = buffer[i]
            if (ch == '\n') return i
            if (ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '॥') {
                if (i == buffer.lastIndex || buffer[i + 1].isWhitespace()) return i
            }
        }
        return null
    }
}
