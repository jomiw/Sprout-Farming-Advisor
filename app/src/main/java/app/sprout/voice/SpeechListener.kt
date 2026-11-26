package app.sprout.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.sprout.core.Lang
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

sealed interface Heard {
    /** Live text while the farmer is still speaking. Shown, never submitted. */
    data class Partial(val text: String) : Heard
    data class Final(val text: String) : Heard
    data class Volume(val rms: Float) : Heard
    data class Failed(val code: Int, val message: String) : Heard
    data object Ready : Heard
    data object EndOfSpeech : Heard
}

/**
 * Speech recognition using whatever engine the handset already has.
 *
 * This is the whole reason the voice feature costs nothing. Android ships a
 * recogniser with the system, it supports Tamil, Hindi and Telugu with Indian
 * region tags, and on most modern handsets it works offline once the language
 * pack is present. We ship no speech model and pay no per-minute fee.
 *
 * The one thing worth knowing: offline-only mode fails hard when the language
 * pack is not installed, which on a fresh phone it never is. So by default we
 * do NOT force offline — with a connection the online recogniser answers, and
 * without one Android falls back to whatever pack exists. Forcing offline was
 * how "I spoke and nothing happened" reports are made.
 */
class SpeechListener(private val context: Context) {

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun listen(lang: Lang, preferOffline: Boolean = false): Flow<Heard> = callbackFlow {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(Heard.Failed(-1, "No speech recognition service on this device"))
            close()
            return@callbackFlow
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.sttTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOffline && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            // Farmers pause mid-sentence more than app testers do. The defaults
            // cut people off halfway through a question.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { trySend(Heard.Ready) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { trySend(Heard.Volume(rmsdB)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { trySend(Heard.EndOfSpeech) }

            override fun onError(error: Int) {
                trySend(Heard.Failed(error, describe(error)))
                close()
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                trySend(Heard.Final(text))
                close()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.let { trySend(Heard.Partial(it)) }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        recognizer.startListening(intent)

        awaitClose {
            runCatching {
                recognizer.stopListening()
                recognizer.destroy()
            }
        }
    }

    private fun describe(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone problem"
        SpeechRecognizer.ERROR_CLIENT -> "Recognition stopped"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "This language is not downloaded for offline use"
        SpeechRecognizer.ERROR_NO_MATCH -> "Nothing was recognised"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recogniser is busy"
        SpeechRecognizer.ERROR_SERVER -> "Speech server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard"
        12, 13 -> "This language is not available on this phone" // LANGUAGE_NOT_SUPPORTED / UNAVAILABLE (API 31+)
        else -> "Could not understand ($code)"
    }
}
