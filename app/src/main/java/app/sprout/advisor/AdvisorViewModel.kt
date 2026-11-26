package app.sprout.advisor

import android.graphics.Bitmap
import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import app.sprout.calendar.CropCalendar
import app.sprout.core.AppContainer
import app.sprout.core.Lang
import app.sprout.data.ChatStore
import app.sprout.data.Chunk
import app.sprout.data.Profile
import app.sprout.data.SavedTurn
import app.sprout.llm.AnswerFilter
import app.sprout.llm.GeminiEngine
import app.sprout.llm.LlmEngine
import app.sprout.llm.PromptBuilder
import app.sprout.llm.RetrievalOnlyEngine
import app.sprout.rag.Hit
import app.sprout.voice.Heard
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One exchange, kept so the screen can show the conversation. */
data class Turn(
    val question: String,
    val answer: String,
    val sources: List<Chunk>,
    val lang: Lang,
    val wasGenerated: Boolean,
    val hadImage: Boolean = false,
)

enum class Phase { IDLE, LISTENING, THINKING, SPEAKING }

data class AdvisorUi(
    val lang: Lang = Lang.ENGLISH,
    val phase: Phase = Phase.IDLE,
    /** Live transcription while the farmer speaks. */
    val heard: String = "",
    val micLevel: Float = 0f,
    val question: String = "",
    val answer: String = "",
    val sources: List<Chunk> = emptyList(),
    val history: List<Turn> = emptyList(),
    val error: String? = null,
    val attachedImage: Bitmap? = null,
    val modelLoaded: Boolean = false,
    val ttsVoiceMissing: Boolean = false,
    val profile: Profile = Profile(),
    /** Tappable starters, so a blank screen is never the whole interface. */
    val quickQuestions: List<String> = emptyList(),
    val textScale: Float = 1f,
    val conversationMode: Boolean = true,
)

/**
 * Orchestrates the whole loop: listen, retrieve, generate, speak.
 *
 * The ordering matters and is not obvious. We retrieve before we generate so
 * the prompt can carry the passages; we start speaking before generation
 * finishes so the farmer is not left in silence; and we keep the retrieved
 * chunks on the turn so the UI can always show what the answer came from, even
 * in reference mode where no model was involved at all.
 */
class AdvisorViewModel(private val c: AppContainer) : ViewModel() {

    private val _ui = MutableStateFlow(AdvisorUi())
    val ui: StateFlow<AdvisorUi> = _ui

    private var listenJob: Job? = null
    private var answerJob: Job? = null

    /** Whether the current exchange began with speech, so the loop can continue it. */
    private var lastInputWasVoice = false

    val history get() = c.chats.turns

    init {
        viewModelScope.launch { c.chats.load() }
        viewModelScope.launch {
            c.speaker.init()
            c.profiles.profile.collect { p ->
                _ui.update {
                    it.copy(
                        profile = p,
                        lang = p.lang,
                        textScale = p.textScale,
                        conversationMode = p.conversationMode,
                        quickQuestions = QuickQuestions.forCrop(p.primaryCrop, p.lang),
                    )
                }
                applyVoice(p.lang)
            }
        }
        _ui.update { it.copy(modelLoaded = c.generativeEngine != null) }

        // The phone has finished talking. Back to idle — and when the exchange
        // began by voice and the toggle is on, open the microphone again so the
        // farmer can answer back without touching the screen. This callback is
        // what turns a question-answer machine into a conversation.
        c.speaker.onQueueEmpty = {
            viewModelScope.launch {
                val s = _ui.value
                if (s.phase == Phase.SPEAKING && answerJob?.isActive != true) {
                    _ui.update { it.copy(phase = Phase.IDLE) }
                    if (s.conversationMode && lastInputWasVoice) startListening(auto = true)
                }
            }
        }
    }

    fun setLanguage(lang: Lang) {
        viewModelScope.launch { c.profiles.setLanguage(lang) }
        _ui.update {
            it.copy(lang = lang, quickQuestions = QuickQuestions.forCrop(it.profile.primaryCrop, lang))
        }
        applyVoice(lang)
    }

    fun setTextScale(scale: Float) {
        viewModelScope.launch { c.profiles.setTextScale(scale) }
        _ui.update { it.copy(textScale = scale) }
    }

    fun setConversationMode(on: Boolean) {
        viewModelScope.launch { c.profiles.setConversationMode(on) }
        _ui.update { it.copy(conversationMode = on) }
    }

    fun setApiKey(key: String) {
        viewModelScope.launch { c.profiles.setApiKey(key) }
    }

    fun toggleStar(id: Long) = viewModelScope.launch { c.chats.toggleStar(id) }
    fun deleteTurn(id: Long) = viewModelScope.launch { c.chats.delete(id) }
    fun clearHistory() = viewModelScope.launch { c.chats.clearUnstarred() }

    private fun applyVoice(lang: Lang) {
        val ok = c.speaker.setLanguage(lang)
        _ui.update { it.copy(ttsVoiceMissing = !ok) }
    }

    fun attachImage(bitmap: Bitmap?) = _ui.update { it.copy(attachedImage = bitmap) }

    /* ------------------------------------------------------------ listening */

    fun startListening(auto: Boolean = false) {
        if (_ui.value.phase == Phase.LISTENING) return
        c.speaker.stop()
        _ui.update { it.copy(phase = Phase.LISTENING, heard = "", error = null, answer = "") }

        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            c.speech.listen(_ui.value.lang).collect { event ->
                when (event) {
                    is Heard.Partial -> _ui.update { it.copy(heard = event.text) }
                    is Heard.Volume -> _ui.update { it.copy(micLevel = event.rms) }
                    is Heard.Final -> {
                        _ui.update { it.copy(heard = event.text, micLevel = 0f) }
                        if (event.text.isBlank()) {
                            _ui.update { it.copy(phase = Phase.IDLE) }
                        } else {
                            ask(event.text, fromVoice = true)
                        }
                    }
                    is Heard.Failed -> {
                        // A microphone the app opened by itself hearing only
                        // silence is a conversation ending normally, not a
                        // problem to report in red.
                        val silence = event.code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            event.code == SpeechRecognizer.ERROR_NO_MATCH
                        _ui.update {
                            it.copy(
                                phase = Phase.IDLE, micLevel = 0f,
                                error = if (auto && silence) null
                                else speechErrorText(event.code, it.lang) ?: event.message,
                            )
                        }
                    }
                    Heard.Ready, Heard.EndOfSpeech -> Unit
                }
            }
        }
    }

    fun stopListening() {
        listenJob?.cancel()
        _ui.update { it.copy(phase = Phase.IDLE, micLevel = 0f) }
    }

    /** Tap while the phone is talking: it stops mid-word and listens instead. */
    fun interruptAndListen() {
        answerJob?.cancel()
        c.speaker.stop()
        startListening()
    }

    /* -------------------------------------------------------------- asking */

    /** Thrown from collect to end a generation the output filter has rejected. */
    private class StopStreaming : RuntimeException()

    fun ask(question: String, speakAnswer: Boolean = true, fromVoice: Boolean = false) {
        if (question.isBlank()) return
        answerJob?.cancel()
        lastInputWasVoice = fromVoice

        val lang = _ui.value.lang
        val attached = _ui.value.attachedImage

        _ui.update {
            it.copy(phase = Phase.THINKING, question = question, answer = "", sources = emptyList(), error = null)
        }

        // Greetings and chit-chat never touch retrieval or the model. Running a
        // lookup on "hello" finds nothing and answers with a refusal, which is
        // the single fastest way to make an assistant feel broken.
        if (attached == null) {
            Smalltalk.detect(question)?.let { kind ->
                val p = _ui.value.profile
                val reply = Smalltalk.reply(kind, lang, p.name, p.primaryCrop)
                answerJob = viewModelScope.launch {
                    _ui.update { it.copy(answer = reply, phase = Phase.SPEAKING) }
                    if (speakAnswer) c.speaker.speakNow(reply)
                    record(question, reply, lang, emptyList(), generated = false)
                }
                return
            }
        }

        answerJob = viewModelScope.launch {
            val hits: List<Hit> = c.retriever.search(question)
            _ui.update { it.copy(sources = hits.map { h -> h.chunk }) }

            // Engine routing, in order of what actually works on real phones.
            //
            // Photos: the cloud first when a key is configured, because running
            // a 3GB vision model beside an image encoder exceeds a budget
            // handset's memory and Android kills the app mid-answer — observed,
            // not theoretical. Local vision is the fallback for the offline
            // case on phones with the headroom for it.
            //
            // Text: always local first. Free, offline, private — the point of
            // the app. The cloud only answers text when no model is installed.
            val key = _ui.value.profile.apiKey.trim().ifEmpty { null }
            val local = c.generativeEngine
            val cloud = key?.let { GeminiEngine(it) }
            val visionCapable = cloud ?: local?.takeIf { it.supportsVision }

            val engine: LlmEngine
            val image: Bitmap?
            if (attached != null && visionCapable != null) {
                engine = visionCapable
                image = attached
            } else {
                engine = local ?: cloud ?: fallbackEngine(hits)
                image = null
            }
            val visionNote = if (attached != null && image == null) photoUnsupported(lang) else null

            val profile = _ui.value.profile
            val stage = CropCalendar.currentStage(profile)
                ?.let { "${'$'}{it.label(lang)} — ${'$'}{it.action(lang)}" }
            val recent = _ui.value.history.takeLast(2).map { it.question to it.answer }

            val prompt = PromptBuilder.build(
                question = question,
                lang = lang,
                hits = hits,
                profile = profile.takeIf { it.isUsable },
                hasImage = image != null,
                recent = recent,
                stageLine = stage,
            )

            if (speakAnswer) c.speaker.stop()
            val builder = StringBuilder()

            // Small models drift languages and loop; curated passages do not.
            val filter = if (engine.isGenerative) AnswerFilter(lang) else null

            fun put(text: String) {
                if (text.isEmpty()) return
                builder.append(text)
                if (speakAnswer) c.speaker.speakStreaming(text)
            }

            visionNote?.let { put(it + " ") }
            _ui.update { it.copy(answer = builder.toString(), phase = Phase.SPEAKING) }

            try {
                engine.generate(prompt, image)
                    .catch { t ->
                        _ui.update { it.copy(phase = Phase.IDLE, error = t.message ?: "Could not produce an answer") }
                    }
                    .onCompletion {
                        filter?.finish()?.let { out -> put(out.text) }
                        if (builder.toString().isBlank()) {
                            // The filter can reject an entire answer that came
                            // back in the wrong language. Honest fallback.
                            put(noAnswer(lang))
                        }
                        if (speakAnswer) {
                            c.speaker.flush()
                            _ui.update { it.copy(answer = builder.toString(), phase = Phase.SPEAKING) }
                        } else {
                            _ui.update { it.copy(answer = builder.toString(), phase = Phase.IDLE) }
                        }
                        val finished = builder.toString().trim()
                        if (finished.isNotEmpty()) {
                            _ui.update { s ->
                                s.copy(
                                    history = s.history + Turn(
                                        question = question,
                                        answer = finished,
                                        sources = s.sources,
                                        lang = lang,
                                        wasGenerated = engine.isGenerative,
                                        hadImage = attached != null,
                                    ),
                                    attachedImage = null,
                                )
                            }
                            record(question, finished, lang, _ui.value.sources.map { it.title(lang) }, engine.isGenerative)
                        }
                    }
                    .collect { piece ->
                        if (filter == null) {
                            put(piece)
                            _ui.update { it.copy(answer = builder.toString(), phase = Phase.SPEAKING) }
                        } else {
                            val out = filter.feed(piece)
                            put(out.text)
                            // Screen shows accepted text plus the still-unjudged
                            // tail, so streaming keeps its live feel; only clean
                            // sentences ever reach the speaker.
                            _ui.update { it.copy(answer = builder.toString() + filter.pendingText, phase = Phase.SPEAKING) }
                            if (out.stop) throw StopStreaming()
                        }
                    }
            } catch (stop: StopStreaming) {
                // Expected: the filter ended a drifting or looping generation.
                // Cancelling the flow closed the inference session.
            }
        }
    }

    /** Reads the retrieved passage aloud: no model, no key, still useful. */
    private fun fallbackEngine(hits: List<Hit>): LlmEngine =
        RetrievalOnlyEngine(
            lang = { _ui.value.lang },
            hits = { hits.map { it.chunk } },
            noAnswerText = ::noAnswer,
        )

    fun stopSpeaking() {
        c.speaker.stop()
        _ui.update { it.copy(phase = Phase.IDLE) }
    }

    /** Read any text aloud. Used by History to replay a saved answer. */
    fun speak(text: String) {
        lastInputWasVoice = false
        c.speaker.speakNow(text)
        _ui.update { it.copy(phase = Phase.SPEAKING) }
    }

    fun repeatLast() {
        val last = _ui.value.history.lastOrNull() ?: return
        lastInputWasVoice = false
        c.speaker.speakNow(last.answer)
        _ui.update { it.copy(phase = Phase.SPEAKING) }
    }

    fun refreshModelState() {
        val loaded = c.tryLoadModel()
        _ui.update { it.copy(modelLoaded = loaded) }
    }

    fun clearError() = _ui.update { it.copy(error = null) }

    /** Everything asked goes to disk, so the farmer can find it again later. */
    private fun record(
        question: String,
        answer: String,
        lang: Lang,
        sourceTitles: List<String>,
        generated: Boolean,
    ) {
        viewModelScope.launch {
            c.chats.add(
                SavedTurn(
                    id = System.currentTimeMillis(),
                    question = question,
                    answer = answer,
                    langCode = lang.code,
                    sourceTitles = sourceTitles,
                )
            )
        }
    }

    /**
     * Said aloud when a photo is attached but the loaded model cannot see.
     * Honest beats impressive: the farmer learns what to install instead of
     * being told their laptop is a crop field.
     */
    private fun photoUnsupported(lang: Lang): String = when (lang) {
        Lang.TAMIL -> "இப்போதைய அமைப்பில் படங்களைப் பார்க்க முடியாது. அமைப்புகளில் இலவச API key சேர்க்கவும், அல்லது Gemma 3n மாதிரியைப் பயன்படுத்தவும். உங்கள் கேள்விக்கு உரை அடிப்படையில் பதில் சொல்கிறேன்."
        Lang.HINDI -> "मौजूदा सेटअप में तस्वीरें नहीं देखी जा सकतीं। सेटिंग्स में मुफ़्त API key जोड़ें, या Gemma 3n मॉडल लगाएं। आपके सवाल का जवाब लिखित जानकारी से देता हूँ।"
        Lang.TELUGU -> "ప్రస్తుత అమరికలో ఫోటోలు చూడలేను. సెట్టింగ్స్‌లో ఉచిత API key జోడించండి, లేదా Gemma 3n మోడల్ వాడండి. మీ ప్రశ్నకు టెక్స్ట్ ఆధారంగా సమాధానం చెబుతాను."
        Lang.ENGLISH -> "Photos cannot be seen with the current setup. Add a free API key in Settings, or use a Gemma 3n model. I will answer your question from text."
    }

    /**
     * Microphone failures explained in the farmer's own language. The raw
     * recogniser messages are English and written for developers; "ERROR_NO_MATCH"
     * helps nobody standing in a field.
     */
    private fun speechErrorText(code: Int, lang: Lang): String? = when (code) {
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> when (lang) {
            Lang.TAMIL -> "எதுவும் கேட்கவில்லை. பொத்தானை அழுத்தி மீண்டும் பேசுங்கள்."
            Lang.HINDI -> "कुछ सुनाई नहीं दिया। बटन दबाकर फिर बोलिए।"
            Lang.TELUGU -> "ఏమీ వినిపించలేదు. బటన్ నొక్కి మళ్ళీ మాట్లాడండి."
            Lang.ENGLISH -> "I didn't hear anything. Press the button and speak again."
        }
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, 12, 13 -> when (lang) {
            Lang.TAMIL -> "குரல் உள்ளீட்டுக்கு ஒருமுறை இணையம் தேவை, அல்லது Google குரல் அமைப்புகளில் இந்த மொழியைப் பதிவிறக்கவும்."
            Lang.HINDI -> "आवाज़ पहचान के लिए एक बार इंटरनेट चाहिए, या Google वॉइस सेटिंग्स में यह भाषा डाउनलोड करें।"
            Lang.TELUGU -> "వాయిస్ గుర్తింపుకు ఒకసారి ఇంటర్నెట్ కావాలి, లేదా Google వాయిస్ సెట్టింగ్స్‌లో ఈ భాషను డౌన్‌లోడ్ చేయండి."
            Lang.ENGLISH -> "Voice input needs internet once, or download this language in Google voice settings."
        }
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> when (lang) {
            Lang.TAMIL -> "மைக்ரோஃபோன் அனுமதி தேவை. செயலி அமைப்புகளில் அனுமதிக்கவும்."
            Lang.HINDI -> "माइक्रोफ़ोन की अनुमति चाहिए। ऐप सेटिंग्स में अनुमति दें।"
            Lang.TELUGU -> "మైక్రోఫోన్ అనుమతి కావాలి. యాప్ సెట్టింగ్స్‌లో అనుమతించండి."
            Lang.ENGLISH -> "Microphone permission is needed. Allow it in app settings."
        }
        else -> null
    }

    private fun noAnswer(lang: Lang): String = when (lang) {
        Lang.TAMIL -> "இதைப் பற்றி என்னிடம் தெளிவான தகவல் இல்லை. வேறு வார்த்தைகளில் கேட்டுப் பாருங்கள், அல்லது அருகிலுள்ள வேளாண் அலுவலரிடம் கேளுங்கள்."
        Lang.HINDI -> "इस बारे में मेरे पास साफ़ जानकारी नहीं है। दूसरे शब्दों में पूछकर देखिए, या नज़दीकी कृषि अधिकारी से पूछिए।"
        Lang.TELUGU -> "దీని గురించి నా దగ్గర స్పష్టమైన సమాచారం లేదు. వేరే మాటల్లో అడిగి చూడండి, లేదా దగ్గరలోని వ్యవసాయ అధికారిని అడగండి."
        Lang.ENGLISH -> "I don't have anything clear on that. Try asking it a different way, or check with your local agriculture officer."
    }

    override fun onCleared() {
        listenJob?.cancel()
        answerJob?.cancel()
        c.speaker.stop()
    }

    class Factory(private val c: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            AdvisorViewModel(c) as T
    }
}
