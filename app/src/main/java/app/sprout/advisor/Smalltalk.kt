package app.sprout.advisor

import app.sprout.core.Lang
import app.sprout.rag.Tokenizer

/**
 * Handles the things people say that are not questions about farming.
 *
 * Without this, saying "hello" runs a retrieval that finds nothing and gets
 * answered with "I don't have information on that, ask your agriculture
 * officer" — which is both rude and makes the app feel broken. People open an
 * assistant and greet it. Thanking it, asking what it can do, and asking who it
 * is are all normal first moves, and all of them deserve an answer rather than
 * a lookup failure.
 *
 * This runs before retrieval and before the model, so it costs nothing and
 * replies instantly even on a phone with no model installed.
 */
object Smalltalk {

    enum class Kind { GREETING, THANKS, FAREWELL, IDENTITY, CAPABILITY, HOW_ARE_YOU, AFFIRM }

    private val patterns: Map<Kind, List<String>> = mapOf(
        Kind.GREETING to listOf(
            "hi", "hey", "hello", "helo", "good morning", "good evening", "good afternoon",
            "வணக்கம்", "ஹாய்", "ஹலோ",
            "नमस्ते", "नमस्कार", "हैलो", "हाय", "राम राम",
            "నమస్కారం", "హాయ్", "హలో", "ఏమండీ",
        ),
        Kind.THANKS to listOf(
            "thanks", "thank you", "thank u", "nice", "good", "great", "super",
            "நன்றி", "ரொம்ப நன்றி", "நல்லது",
            "धन्यवाद", "शुक्रिया", "बहुत अच्छा", "अच्छा",
            "ధన్యవాదాలు", "థాంక్స్", "బాగుంది",
        ),
        Kind.FAREWELL to listOf(
            "bye", "goodbye", "see you", "ok bye",
            "போய் வருகிறேன்", "சரி போகிறேன்",
            "अलविदा", "चलता हूँ", "ठीक है बाय",
            "వెళ్ళొస్తాను", "సరే బై",
        ),
        Kind.IDENTITY to listOf(
            "who are you", "what is your name", "your name", "what are you",
            "நீ யார்", "உன் பெயர் என்ன", "நீங்கள் யார்",
            "तुम कौन हो", "आप कौन हैं", "तुम्हारा नाम क्या है",
            "నువ్వు ఎవరు", "మీరు ఎవరు", "నీ పేరు ఏమిటి",
        ),
        Kind.CAPABILITY to listOf(
            "what can you do", "help", "how to use", "what do you do", "features",
            "என்ன செய்ய முடியும்", "உதவி", "எப்படி பயன்படுத்துவது",
            "क्या कर सकते हो", "मदद", "कैसे इस्तेमाल करें",
            "ఏమి చేయగలవు", "సహాయం", "ఎలా వాడాలి",
        ),
        Kind.HOW_ARE_YOU to listOf(
            "how are you", "how r u",
            "எப்படி இருக்கிறாய்", "சுகமா",
            "कैसे हो", "कैसे हैं आप",
            "ఎలా ఉన్నావు", "ఎలా ఉన్నారు",
        ),
        Kind.AFFIRM to listOf(
            "ok", "okay", "yes", "sure", "hmm", "achha",
            "சரி", "ஆம்", "ஆமாம்",
            "हाँ", "ठीक है", "अच्छा",
            "సరే", "అవును",
        ),
    )

    /**
     * Only fires on short inputs. "Hi" is a greeting; "hi, my paddy leaves have
     * grey spots" is a farming question that happens to start with a greeting,
     * and sending that to a canned reply would be worse than useless.
     */
    fun detect(input: String): Kind? {
        val text = input.trim().lowercase().trimEnd('.', '!', '?', '।')
        if (text.isEmpty()) return null
        val wordCount = Tokenizer.tokenize(text).size
        if (wordCount > 5) return null

        for ((kind, phrases) in patterns) {
            for (phrase in phrases) {
                val p = phrase.lowercase()
                if (text == p) return kind
                // Allow "ok thanks" or "hello sir" without matching long sentences.
                if (wordCount <= 3 && (text.startsWith("$p ") || text.endsWith(" $p"))) return kind
            }
        }
        return null
    }

    fun reply(kind: Kind, lang: Lang, farmerName: String?, crop: String? = null): String {
        val name = farmerName?.trim()?.takeIf { it.isNotEmpty() }?.split(" ")?.first()
        val c = crop?.trim()?.takeIf { it.isNotEmpty() }
        return when (kind) {
            Kind.GREETING -> when (lang) {
                Lang.TAMIL -> when {
                    name != null && c != null -> "வணக்கம் $name! $c எப்படி இருக்கிறது? என்ன கேட்க வேண்டும்?"
                    name != null -> "வணக்கம் $name! உங்கள் பயிரைப் பற்றி என்ன கேட்க வேண்டும்?"
                    else -> "வணக்கம்! உங்கள் பயிரைப் பற்றி எது வேண்டுமானாலும் கேளுங்கள்."
                }
                Lang.HINDI -> when {
                    name != null && c != null -> "नमस्ते $name! $c कैसी चल रही है? क्या पूछना है?"
                    name != null -> "नमस्ते $name! अपनी फसल के बारे में क्या जानना है?"
                    else -> "नमस्ते! अपनी फसल के बारे में कुछ भी पूछिए।"
                }
                Lang.TELUGU -> when {
                    name != null && c != null -> "నమస్కారం $name! $c ఎలా ఉంది? ఏమి అడగాలి?"
                    name != null -> "నమస్కారం $name! మీ పంట గురించి ఏమి తెలుసుకోవాలి?"
                    else -> "నమస్కారం! మీ పంట గురించి ఏదైనా అడగండి."
                }
                Lang.ENGLISH -> when {
                    name != null && c != null -> "Hello $name! How is the $c doing? What would you like to ask?"
                    name != null -> "Hello $name! What would you like to know about your crop?"
                    else -> "Hello! Ask me anything about your crop."
                }
            }
            Kind.THANKS -> when (lang) {
                Lang.TAMIL -> "மகிழ்ச்சி! வேறு ஏதாவது கேட்க வேண்டுமா?"
                Lang.HINDI -> "खुशी हुई! और कुछ पूछना है?"
                Lang.TELUGU -> "సంతోషం! ఇంకేమైనా అడగాలా?"
                Lang.ENGLISH -> "Glad to help. Anything else?"
            }
            Kind.FAREWELL -> when (lang) {
                Lang.TAMIL -> "சரி, பயிர் நல்லா வளரட்டும். தேவைப்படும்போது கேளுங்கள்."
                Lang.HINDI -> "ठीक है, फसल अच्छी रहे। जब ज़रूरत हो पूछिए।"
                Lang.TELUGU -> "సరే, పంట బాగుండాలి. అవసరమైనప్పుడు అడగండి."
                Lang.ENGLISH -> "Take care, and good luck with the crop. Ask me whenever you need."
            }
            Kind.IDENTITY -> when (lang) {
                Lang.TAMIL -> "நான் Sprout. உங்கள் தொலைபேசியிலேயே இயங்கும் வேளாண் உதவியாளர். இணையம் இல்லாவிட்டாலும் வேலை செய்வேன்."
                Lang.HINDI -> "मैं Sprout हूँ। आपके फ़ोन में ही चलने वाला खेती सहायक। इंटरनेट न हो तब भी काम करता हूँ।"
                Lang.TELUGU -> "నేను Sprout. మీ ఫోన్‌లోనే పనిచేసే వ్యవసాయ సహాయకుడిని. ఇంటర్నెట్ లేకపోయినా పనిచేస్తాను."
                Lang.ENGLISH -> "I'm Sprout, a farming assistant that runs entirely on your phone. I work without internet."
            }
            Kind.CAPABILITY -> when (lang) {
                Lang.TAMIL -> "பயிர் நோய், பூச்சி, நீர், உரம், விதைப்பு, அறுவடை, சேமிப்பு — எது பற்றியும் கேளுங்கள். படம் எடுத்தும் காட்டலாம். உங்கள் நிலத்தைப் பதிவு செய்தால் ஒவ்வொரு வாரமும் என்ன செய்வது என்று சொல்வேன்."
                Lang.HINDI -> "फसल रोग, कीट, पानी, खाद, बुवाई, कटाई, भंडारण — कुछ भी पूछिए। तस्वीर दिखाकर भी पूछ सकते हैं। अपना खेत दर्ज करें तो हर हफ़्ते बताऊंगा क्या करना है।"
                Lang.TELUGU -> "పంట తెగుళ్ళు, పురుగులు, నీరు, ఎరువులు, విత్తడం, కోత, నిల్వ — ఏదైనా అడగండి. ఫోటో చూపించి కూడా అడగవచ్చు. మీ పొలం నమోదు చేస్తే ప్రతి వారం ఏం చేయాలో చెబుతాను."
                Lang.ENGLISH -> "Ask me about crop disease, pests, water, fertiliser, sowing, harvest or storage. You can also show me a photo. Add your field and I'll tell you what to do each week."
            }
            Kind.HOW_ARE_YOU -> when (lang) {
                Lang.TAMIL -> "நான் நல்லா இருக்கேன், நன்றி! உங்கள் பயிர் எப்படி இருக்கு?"
                Lang.HINDI -> "मैं ठीक हूँ, धन्यवाद! आपकी फसल कैसी है?"
                Lang.TELUGU -> "నేను బాగున్నాను, ధన్యవాదాలు! మీ పంట ఎలా ఉంది?"
                Lang.ENGLISH -> "I'm well, thank you. How is your crop doing?"
            }
            Kind.AFFIRM -> when (lang) {
                Lang.TAMIL -> "சரி. அடுத்து என்ன கேட்க வேண்டும்?"
                Lang.HINDI -> "ठीक है। आगे क्या पूछना है?"
                Lang.TELUGU -> "సరే. తరువాత ఏమి అడగాలి?"
                Lang.ENGLISH -> "Alright. What next?"
            }
        }
    }
}
