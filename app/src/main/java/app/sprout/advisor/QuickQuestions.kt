package app.sprout.advisor

import app.sprout.core.Lang

/**
 * Tappable starter questions.
 *
 * Two reasons these exist. A farmer who has never used an assistant does not
 * know what it can be asked, and a blank screen with a microphone gives no
 * clue. And someone who cannot read still benefits, because tapping one plays
 * the answer aloud without any typing or speaking at all.
 *
 * They change with the crop, so what is offered is relevant to the field the
 * farmer actually has.
 */
object QuickQuestions {

    private data class Q(val en: String, val ta: String, val hi: String, val te: String)

    private val general = listOf(
        Q("How do I take a soil sample?",
          "மண் மாதிரி எப்படி எடுப்பது?",
          "मिट्टी का नमूना कैसे लें?",
          "భూసార నమూనా ఎలా తీయాలి?"),
        Q("When should I sow after rain?",
          "மழைக்குப் பின் எப்போது விதைப்பது?",
          "बारिश के बाद कब बोएं?",
          "వర్షం తరువాత ఎప్పుడు విత్తాలి?"),
        Q("How do I store grain without losses?",
          "இழப்பின்றி தானியம் எப்படி சேமிப்பது?",
          "बिना नुकसान अनाज कैसे रखें?",
          "నష్టం లేకుండా ధాన్యం ఎలా నిల్వ చేయాలి?"),
        Q("How do I use farmyard manure properly?",
          "தொழு உரத்தை எப்படி சரியாகப் பயன்படுத்துவது?",
          "गोबर खाद का सही उपयोग कैसे करें?",
          "పశువుల ఎరువును సరిగ్గా ఎలా వాడాలి?"),
    )

    private val byCrop: Map<String, List<Q>> = mapOf(
        "rice" to listOf(
            Q("How much water does paddy need?",
              "நெல்லுக்கு எவ்வளவு தண்ணீர் வேண்டும்?",
              "धान को कितना पानी चाहिए?",
              "వరికి ఎంత నీరు కావాలి?"),
            Q("How do I prepare a paddy nursery?",
              "நெல் நாற்றங்கால் எப்படி தயாரிப்பது?",
              "धान की नर्सरी कैसे तैयार करें?",
              "వరి నారుమడి ఎలా తయారు చేయాలి?"),
            Q("There are grey spots on my paddy leaves",
              "என் நெல் இலைகளில் சாம்பல் புள்ளிகள் உள்ளன",
              "मेरे धान के पत्तों पर धूसर धब्बे हैं",
              "నా వరి ఆకులపై బూడిద మచ్చలు ఉన్నాయి"),
        ),
        "cotton" to listOf(
            Q("When should I sow cotton?",
              "பருத்தி எப்போது விதைப்பது?",
              "कपास कब बोएं?",
              "పత్తి ఎప్పుడు విత్తాలి?"),
            Q("How do I check for bollworm?",
              "காய்ப்புழுவை எப்படி கண்டறிவது?",
              "सुंडी की जांच कैसे करें?",
              "కాయతొలుచు పురుగును ఎలా గుర్తించాలి?"),
        ),
        "groundnut" to listOf(
            Q("When do I apply gypsum to groundnut?",
              "நிலக்கடலைக்கு ஜிப்சம் எப்போது இடுவது?",
              "मूंगफली में जिप्सम कब डालें?",
              "వేరుశనగకు జిప్సం ఎప్పుడు వేయాలి?"),
        ),
        "tomato" to listOf(
            Q("My tomato leaves have dark patches",
              "என் தக்காளி இலைகளில் கரும் திட்டுகள்",
              "मेरे टमाटर के पत्तों पर गहरे धब्बे हैं",
              "నా టమాటా ఆకులపై ముదురు మచ్చలు"),
        ),
        "sugarcane" to listOf(
            Q("How do I plant sugarcane setts?",
              "கரும்பு சல்லி எப்படி நடுவது?",
              "गन्ने के टुकड़े कैसे लगाएं?",
              "చెరకు ముచ్చెలు ఎలా నాటాలి?"),
        ),
    )

    private fun Q.text(lang: Lang) = when (lang) {
        Lang.TAMIL -> ta; Lang.HINDI -> hi; Lang.TELUGU -> te; Lang.ENGLISH -> en
    }

    /** Crop-specific questions first, topped up with general ones. */
    fun forCrop(crop: String, lang: Lang, limit: Int = 5): List<String> {
        val key = crop.lowercase().trim()
        val matched = byCrop.entries.firstOrNull { (k, _) ->
            k == key || app.sprout.rag.CropLexicon.detect(crop).contains(k)
        }?.value.orEmpty()
        return (matched + general).map { it.text(lang) }.distinct().take(limit)
    }
}
