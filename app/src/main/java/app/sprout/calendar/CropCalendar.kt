package app.sprout.calendar

import app.sprout.core.Lang
import app.sprout.data.Profile

/**
 * Turns a sowing date into "what should I be doing this week".
 *
 * This is the feature that makes the app proactive instead of purely reactive.
 * A farmer who does not know what to ask gets told anyway, which matters more
 * for the people this app is aimed at than for the people who build it.
 *
 * The stage windows below are indicative durations for the demo corpus, not
 * calibrated for any particular variety or agro-climatic zone. A real build
 * would read them from the same documents the advice comes from.
 */
data class Stage(
    val key: String,
    val fromDay: Int,
    val toDay: Int,
    val label: Map<String, String>,
    val action: Map<String, String>,
) {
    fun label(lang: Lang) = label[lang.code] ?: label["en"].orEmpty()
    fun action(lang: Lang) = action[lang.code] ?: action["en"].orEmpty()
    operator fun contains(day: Int) = day in fromDay..toDay
}

object CropCalendar {

    private fun stage(
        key: String, from: Int, to: Int,
        en: Pair<String, String>, ta: Pair<String, String>,
        hi: Pair<String, String>, te: Pair<String, String>,
    ) = Stage(
        key, from, to,
        mapOf("en" to en.first, "ta" to ta.first, "hi" to hi.first, "te" to te.first),
        mapOf("en" to en.second, "ta" to ta.second, "hi" to hi.second, "te" to te.second),
    )

    private val rice = listOf(
        stage("nursery", 0, 21,
            "Nursery" to "Keep the seedbed moist but never flooded. Seedlings lift at three to four weeks.",
            "நாற்றங்கால்" to "நாற்றங்காலை ஈரமாக வைக்கவும், தண்ணீர் தேங்கக் கூடாது. மூன்று முதல் நான்கு வாரங்களில் நாற்று பெயர்க்கலாம்.",
            "नर्सरी" to "बिचड़े को नम रखें पर पानी न भरें। तीन से चार सप्ताह में पौध उखाड़ें।",
            "నారుమడి" to "నారుమడిని తేమగా ఉంచండి, నీరు నిలవనివ్వకండి. మూడు నాలుగు వారాల్లో నారు తీయవచ్చు."),
        stage("transplant", 22, 35,
            "Transplanting" to "Transplant shallow, two or three seedlings per hill, and keep a thin film of water for the first week.",
            "நடவு" to "ஆழமில்லாமல், ஒரு குத்துக்கு இரண்டு மூன்று நாற்றுகள் நடவும்; முதல் வாரம் மெல்லிய நீர்ப்படலம் வைக்கவும்.",
            "रोपाई" to "उथली रोपाई करें, प्रति थान दो-तीन पौधे, पहले सप्ताह पतली जल परत रखें।",
            "నాటడం" to "లోతు లేకుండా, కుదురుకు రెండు మూడు నారు నాటండి; మొదటి వారం పలుచని నీటి పొర ఉంచండి."),
        stage("tillering", 36, 60,
            "Tillering" to "Alternate wetting and drying saves water now. Watch the lower leaves for the first blast spots.",
            "தூர் பிடித்தல்" to "இப்போது மாறி மாறி நனைத்தல் உலர்த்தல் முறை நீரைச் சேமிக்கும். கீழ் இலைகளில் குலை நோய்ப் புள்ளிகளைக் கவனியுங்கள்.",
            "कल्ले निकलना" to "अब गीला-सूखा चक्र पानी बचाता है। नीचे की पत्तियों पर झुलसा के धब्बे देखें।",
            "పిలక దశ" to "ఇప్పుడు తడి-ఆరు పద్ధతి నీటిని ఆదా చేస్తుంది. కింది ఆకులపై అగ్గి తెగులు మచ్చలు గమనించండి."),
        stage("panicle", 61, 85,
            "Panicle initiation" to "The crop is deciding your yield this fortnight. Do not let the field go dry.",
            "கதிர் உருவாகும் நிலை" to "இந்த இரண்டு வாரங்களில்தான் மகசூல் தீர்மானிக்கப்படுகிறது. வயலை உலர விடாதீர்கள்.",
            "बाली बनना" to "इन दो हफ़्तों में उपज तय होती है। खेत सूखने न दें।",
            "కంకి దశ" to "ఈ రెండు వారాల్లోనే దిగుబడి నిర్ణయమవుతుంది. పొలం ఆరిపోనివ్వకండి."),
        stage("flowering", 86, 105,
            "Flowering" to "Keep the field wet throughout flowering. If blast reaches the neck of the panicle, act at once.",
            "பூக்கும் நிலை" to "பூக்கும் காலம் முழுவதும் வயலை ஈரமாக வைக்கவும். குலை நோய் கதிரின் கழுத்தை எட்டினால் உடனே நடவடிக்கை எடுங்கள்.",
            "फूल आना" to "फूल आने तक खेत गीला रखें। झुलसा बाली की गर्दन तक पहुंचे तो तुरंत कार्रवाई करें।",
            "పూత దశ" to "పూత అంతా పొలం తడిగా ఉంచండి. అగ్గి తెగులు కంకి మెడకు చేరితే వెంటనే చర్య తీసుకోండి."),
        stage("maturity", 106, 140,
            "Maturity and harvest" to "Drain the field about ten days before harvest. Dry the grain properly before storing it.",
            "முதிர்ச்சியும் அறுவடையும்" to "அறுவடைக்கு சுமார் பத்து நாட்கள் முன்பு வயலை வடிக்கவும். சேமிப்பதற்கு முன் தானியத்தை நன்கு உலர்த்தவும்.",
            "पकना और कटाई" to "कटाई से लगभग दस दिन पहले खेत का पानी निकालें। भंडारण से पहले अनाज ठीक से सुखाएं।",
            "పక్వం, కోత" to "కోతకు సుమారు పది రోజుల ముందు పొలం నీరు తీసేయండి. నిల్వ ముందు ధాన్యం బాగా ఆరబెట్టండి."),
    )

    private val cotton = listOf(
        stage("establishment", 0, 25,
            "Establishment" to "Check for gaps in the first fortnight and fill them. A patchy stand never catches up.",
            "நிலைபெறும் நிலை" to "முதல் இரண்டு வாரங்களில் இடைவெளிகளைப் பார்த்து நிரப்புங்கள். சீரற்ற பயிர் ஒருபோதும் ஈடுகட்டாது.",
            "स्थापना" to "पहले पखवाड़े में खाली जगह देखकर भरें। असमान फसल कभी बराबरी नहीं कर पाती।",
            "స్థిరపడే దశ" to "మొదటి పక్షంలో ఖాళీలు చూసి పూడ్చండి. అసమాన పంట ఎప్పటికీ సరిపోదు."),
        stage("squaring", 26, 60,
            "Squaring" to "Put up pheromone traps now and count the catch weekly. That count is your early warning.",
            "மொட்டு விடும் நிலை" to "இப்போதே இனக்கவர்ச்சி பொறிகளை வைத்து, வாரந்தோறும் எண்ணுங்கள். அந்த எண்ணிக்கையே உங்கள் முன்னறிவிப்பு.",
            "कली बनना" to "अब फेरोमोन ट्रैप लगाएं और साप्ताहिक गिनती करें। वही गिनती आपकी चेतावनी है।",
            "మొగ్గ దశ" to "ఇప్పుడే లింగాకర్షక బుట్టలు పెట్టి వారానికోసారి లెక్కించండి. ఆ లెక్కే మీ హెచ్చరిక."),
        stage("flowering", 61, 110,
            "Flowering and boll set" to "Walk the field weekly. Look for entry holes on young bolls and for green bolls dropping.",
            "பூ மற்றும் காய் பிடிக்கும் நிலை" to "வாரந்தோறும் வயலில் நடங்கள். இளம் காய்களில் துளைகளும், பச்சைக் காய்கள் உதிர்வதையும் பாருங்கள்.",
            "फूल और गूलर बनना" to "हर सप्ताह खेत में घूमें। छोटे गूलरों पर छेद और हरे गूलर गिरना देखें।",
            "పూత, కాయ దశ" to "ప్రతి వారం పొలంలో తిరగండి. లేత కాయలపై రంధ్రాలు, పచ్చి కాయలు రాలడం చూడండి."),
        stage("boll-development", 111, 160,
            "Boll development" to "Water stress now costs you weight in every boll. Keep moisture steady.",
            "காய் வளரும் நிலை" to "இப்போது ஏற்படும் நீர்ப் பற்றாக்குறை ஒவ்வொரு காயின் எடையையும் குறைக்கும். ஈரப்பதத்தைச் சீராக வைக்கவும்.",
            "गूलर विकास" to "अब पानी की कमी हर गूलर का वज़न घटाती है। नमी स्थिर रखें।",
            "కాయ పెరుగుదల" to "ఇప్పుడు నీటి ఒత్తిడి ప్రతి కాయ బరువును తగ్గిస్తుంది. తేమ స్థిరంగా ఉంచండి."),
    )

    private val generic = listOf(
        stage("early", 0, 40,
            "Early growth" to "Keep the field weed free this month; weeds take the most from the crop early on.",
            "ஆரம்ப வளர்ச்சி" to "இந்த மாதம் வயலைக் களையின்றி வைக்கவும்; ஆரம்பத்தில்தான் களைகள் பயிரிடமிருந்து அதிகம் எடுக்கின்றன.",
            "प्रारंभिक वृद्धि" to "इस महीने खेत को खरपतवार मुक्त रखें; शुरुआत में ही खरपतवार सबसे ज़्यादा लेते हैं।",
            "ప్రారంభ పెరుగుదల" to "ఈ నెల పొలాన్ని కలుపు లేకుండా ఉంచండి; ప్రారంభంలోనే కలుపు ఎక్కువ తీసుకుంటుంది."),
        stage("mid", 41, 90,
            "Mid season" to "Walk the field weekly and look under the leaves, not just across the top of the crop.",
            "நடுப் பருவம்" to "வாரந்தோறும் வயலில் நடந்து, பயிரின் மேற்புறம் மட்டுமல்ல, இலைகளின் அடிப்பக்கத்தையும் பாருங்கள்.",
            "मध्य मौसम" to "हर सप्ताह खेत में घूमें और सिर्फ ऊपर नहीं, पत्तियों के नीचे भी देखें।",
            "మధ్య కాలం" to "ప్రతి వారం పొలంలో తిరిగి, పై భాగమే కాక ఆకుల కిందా చూడండి."),
        stage("late", 91, 180,
            "Late season" to "Plan harvest and drying now. Most storage losses are decided before the grain reaches the store.",
            "பிற்பருவம்" to "இப்போதே அறுவடையையும் உலர்த்தலையும் திட்டமிடுங்கள். சேமிப்பு இழப்புகள் பெரும்பாலும் தானியம் கிடங்கை அடைவதற்கு முன்பே தீர்மானிக்கப்படுகின்றன.",
            "पछेता मौसम" to "अब कटाई और सुखाने की योजना बनाएं। भंडारण के अधिकांश नुकसान अनाज के गोदाम पहुंचने से पहले ही तय हो जाते हैं।",
            "చివరి కాలం" to "ఇప్పుడే కోత, ఆరబెట్టడం ప్రణాళిక వేయండి. నిల్వ నష్టాలు చాలావరకు ధాన్యం గిడ్డంగికి చేరకముందే నిర్ణయమవుతాయి."),
    )

    private fun stagesFor(crop: String): List<Stage> = when (crop.lowercase().trim()) {
        "rice", "paddy", "நெல்", "धान", "వరి" -> rice
        "cotton", "பருத்தி", "कपास", "పత్తి" -> cotton
        else -> generic
    }

    /** Null when we have no sowing date, which is the honest answer. */
    fun currentStage(profile: Profile): Stage? {
        val day = profile.daysSinceSowing() ?: return null
        return stagesFor(profile.primaryCrop).firstOrNull { day in it }
    }

    fun allStages(crop: String): List<Stage> = stagesFor(crop)
}
