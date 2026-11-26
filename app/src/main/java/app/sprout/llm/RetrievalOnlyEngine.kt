package app.sprout.llm

import android.graphics.Bitmap
import app.sprout.core.Lang
import app.sprout.data.Chunk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * What the app uses when no model file is present.
 *
 * It reads back the best matching passage in the farmer's own language, which
 * is genuinely useful: the corpus is already written in plain language, and a
 * verbatim passage is more trustworthy than a generated paraphrase, just less
 * conversational. Everything else in the app — voice, language switching,
 * retrieval, the calendar — behaves identically.
 *
 * It streams sentence by sentence so the voice layer sees the same shape of
 * data it gets from a real model.
 */
class RetrievalOnlyEngine(
    private val lang: () -> Lang,
    private val hits: () -> List<Chunk>,
    private val noAnswerText: (Lang) -> String,
) : LlmEngine {

    /** A short human opener so the passage does not arrive out of nowhere. */
    private fun leadIn(lang: Lang, title: String) = when (lang) {
        Lang.TAMIL -> "$title பற்றி சொல்கிறேன்."
        Lang.HINDI -> "$title के बारे में बताता हूँ।"
        Lang.TELUGU -> "$title గురించి చెబుతాను."
        Lang.ENGLISH -> "Here's what I have on $title."
    }

    override val label = "Offline reference mode"
    override val isGenerative = false

    override fun generate(prompt: String, image: Bitmap?): Flow<String> = flow {
        val language = lang()
        val found = hits()

        if (found.isEmpty()) {
            emit(noAnswerText(language))
            return@flow
        }

        val top = found.first()
        emit(leadIn(language, top.title(language)))
        emit(" ")
        val body = top.text(language)
        // Emit in sentence-sized pieces so downstream speech starts immediately
        // rather than waiting for the whole passage.
        for (sentence in body.splitSentences()) {
            emit(sentence)
            delay(40)
        }

        if (image != null) {
            emit(" ")
            emit(photoNote(language))
        }
    }

    private fun photoNote(lang: Lang) = when (lang) {
        Lang.TAMIL -> "புகைப்படத்தைப் பார்த்துச் சொல்ல மொழி மாதிரி தேவை. அமைப்புகளில் அதைப் பதிவிறக்கவும்."
        Lang.HINDI -> "तस्वीर देखकर बताने के लिए भाषा मॉडल चाहिए। सेटिंग्स में जाकर उसे डाउनलोड करें।"
        Lang.TELUGU -> "ఫోటో చూసి చెప్పాలంటే భాషా మోడల్ కావాలి. సెట్టింగ్స్‌లో దాన్ని డౌన్‌లోడ్ చేయండి."
        Lang.ENGLISH -> "Reading the photo needs the language model. Download it from Settings."
    }
}

/** Splits on sentence enders, keeping the Devanagari danda alongside the full stop. */
internal fun String.splitSentences(): List<String> =
    split(Regex("(?<=[.!?।])\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
