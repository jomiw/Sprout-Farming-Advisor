package app.sprout.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.sprout.core.Lang
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Speaks answers aloud using the engine already on the phone.
 *
 * The important part of this class is [speakStreaming]. A mid-range handset
 * generates an answer at roughly six to ten tokens a second, so a four-sentence
 * reply takes ten to twenty seconds to finish. Waiting for all of it before
 * saying anything leaves the farmer holding a silent phone, and in testing that
 * reads as a crash.
 *
 * Instead we buffer the token stream, and the moment a complete sentence
 * arrives we queue it for speech while the model keeps working on the next one.
 * Perceived latency drops to roughly the time of the first sentence. The
 * sentence is also the right unit for prosody — speaking half-clauses as they
 * arrive sounds robotic.
 */
class Speaker(context: Context) {

    private val appContext = context.applicationContext

    private var tts: TextToSpeech? = null
    private var ready = false
    private var counter = 0

    /** Carries over from one chunk to the next until a sentence ender shows up. */
    private val pending = StringBuilder()

    /**
     * Fired every time the speech queue drains to empty. This is the heartbeat
     * of the conversation loop: it is how the app knows it has finished talking
     * and may start listening again. Without it the UI sat in "Speaking…"
     * forever after the first answer, and speaking at the phone did nothing —
     * the single biggest "this assistant is fake" bug this app shipped with.
     */
    @Volatile var onQueueEmpty: (() -> Unit)? = null

    suspend fun init(): Boolean = suspendCancellableCoroutine { cont ->
        tts = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) attachQueueListener()
            if (cont.isActive) cont.resume(ready)
        }
    }

    private fun attachQueueListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                // Fires per sentence; only the last one leaves the queue empty.
                if (tts?.isSpeaking != true) onQueueEmpty?.invoke()
            }
            @Deprecated("Required by the abstract class")
            override fun onError(utteranceId: String?) {
                if (tts?.isSpeaking != true) onQueueEmpty?.invoke()
            }
        })
    }

    /**
     * @return false when the engine has no voice for this language, which is
     * common for Telugu and Tamil on handsets where the user has never
     * downloaded them. The caller should then show the answer as text and offer
     * a link to the system voice settings rather than failing silently.
     */
    fun setLanguage(lang: Lang): Boolean {
        val engine = tts ?: return false
        val result = engine.setLanguage(lang.locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back to generic Indian English so something is still spoken.
            engine.setLanguage(Locale("en", "IN"))
            return false
        }
        // Slightly below default. The stock rate is tuned for people who read
        // the same language fluently, and it is too fast for spoken advice.
        engine.setSpeechRate(0.92f)
        return true
    }

    /**
     * Feed this every chunk from [app.sprout.llm.LlmEngine.generate].
     * It speaks whole sentences as they complete and holds the remainder.
     */
    fun speakStreaming(chunk: String) {
        pending.append(chunk)
        while (true) {
            val cut = nextSentenceEnd(pending) ?: break
            val sentence = pending.substring(0, cut + 1).trim()
            pending.delete(0, cut + 1)
            if (sentence.isNotEmpty()) enqueue(sentence)
        }
    }

    /** Call when the stream ends, to speak whatever never got a full stop. */
    fun flush() {
        val tail = pending.toString().trim()
        pending.clear()
        if (tail.isNotEmpty()) enqueue(tail)
    }

    fun speakNow(text: String) {
        stop()
        enqueue(text)
    }

    private fun enqueue(text: String) {
        if (!ready) return
        counter += 1
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "sprout-$counter")
    }

    /**
     * Finds the first sentence terminator. Includes the Devanagari danda, which
     * is what actually ends a Hindi sentence — matching only on "." leaves the
     * whole Hindi answer sitting in the buffer until flush().
     */
    private fun nextSentenceEnd(sb: StringBuilder): Int? {
        for (i in sb.indices) {
            when (sb[i]) {
                '.', '!', '?', '।', '॥' -> {
                    // Require a following space or end of buffer, so decimals
                    // and abbreviations do not split a sentence in half.
                    if (i == sb.lastIndex || sb[i + 1].isWhitespace()) return i
                }
            }
        }
        return null
    }

    val isSpeaking: Boolean get() = tts?.isSpeaking == true

    fun stop() {
        pending.clear()
        tts?.stop()
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
