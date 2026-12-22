package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Text

/**
 * Has the driver finished speaking? Decided from the *words*, not only from silence (idea from the
 * ai-car-voice-assistant reference, which does this for Vietnamese sentence-final particles).
 *
 * Hindi and Hinglish commands end in the verb: "AC band karo", "window khol do", "gaana chalao". Once the transcript
 * ends like that and has stopped changing for a moment, waiting for the recogniser's own 1.2 s of silence only adds
 * delay. A trailing filler or connector ("aur", "matlab", "umm", "and") means the driver is still going.
 * Pure function: the caller measures how long the partial transcript has been stable and runs its own timer.
 */
object Endpoint {
    enum class Decision { WAIT, COMMIT }

    /** How long a partial must be unchanged before an early commit (partials arrive every ~200–500 ms). */
    const val STABLE_MS = 400L

    /** Words after which more is certainly coming. */
    private val CONTINUES = setOf(
        "aur", "और", "ya", "या", "matlab", "मतलब", "woh", "wo", "वो", "वह", "ki", "की", "ke", "के", "ka", "का", "ko", "को",
        "se", "से", "mein", "में", "pe", "पे", "par", "पर", "jo", "जो", "kyunki", "क्योंकि", "lekin", "लेकिन", "phir", "फिर",
        "umm", "um", "uh", "hmm", "अं", "उम्म", "and", "or", "the", "to", "a", "an", "of", "with", "for", "my", "is", "then",
        "aage", "peeche", "thoda", "zara", "ज़रा", "जरा",
    )

    /** Verbs a Hindi/Hinglish command ends with (imperative / polite forms), in both scripts after [Text.fold]. */
    private val COMPLETES = setOf(
        "karo", "kar", "kariye", "kijiye", "kijie", "karna", "kholo", "kholiye", "chalao", "chalaiye", "chala", "lagao", "lagaiye",
        "badhao", "badhaiye", "ghatao", "ghataiye", "bajao", "bajaiye", "dikhao", "dikhaiye", "batao", "bataiye", "bhejo",
        "bhejiye", "sunao", "sunaiye", "rakho", "hatao", "roko", "rokiye", "chalo", "jao", "le", "lo", "do", "dijiye", "hai",
        "please", "plz", "pls",
        "करो", "कर", "करिए", "कीजिए", "खोलो", "खोलिए", "चलाओ", "चलाइए", "लगाओ", "बढ़ाओ", "बढाओ", "घटाओ", "बजाओ", "दिखाओ",
        "बताओ", "भेजो", "सुनाओ", "रखो", "हटाओ", "रोको", "चलो", "दो", "दीजिए", "है",
    )

    /** Little words that only occur in Hindi sentences, which put the verb last: until it comes, more is coming. */
    private val HINDI_GRAMMAR = setOf("ka", "ki", "ke", "ko", "ne", "mein", "par", "pe", "aur", "taaki", "taki", "kyunki", "wala", "wale", "wali",
        "का", "की", "के", "को", "ने", "में", "पर", "पे", "से", "और", "ताकि", "क्योंकि", "वाला", "वाले", "वाली").map(Text::fold).toSet()
    /** How a Hindi verb ends: खोलो, कीजिए, लगेगा, करना; band/chalu/on/off, as in "AC ko on". */
    private val VERB_END = Regex("(?:ो|ओ|िए|इए|िये|ाये|ाए|ेगा|ेगी|ेगे|ूंगा|ूंगी|ऊंगा|ना)$|(?:iye|iyega|ega|egi|enge|unga|ungi|ao|dena|lena|karna|jana|rakhna)$")
    private val VERBS = setOf("hai", "hain", "hun", "hoon", "ho", "tha", "thi", "the", "de", "den", "le", "len", "raha", "rahi", "rahe", "gaya", "gayi", "gaye", "kya", "nahi", "nahin",
        "na", "chahiye", "sakta", "sakte", "sakti", "on", "off", "band", "bandh", "chalu", "chaloo", "kam", "zyada", "jyada", "kholo", "khol", "laga", "bata", "suna", "dikha", "bhej", "hata", "bula", "mila", "abhi", "jaldi", "yaar", "bhai", "gem",
        "है", "हैं", "हूं", "हूँ", "हो", "था", "थी", "थे", "दे", "दें", "ले", "लें", "रहा", "रही", "रहे", "गया", "गई", "गए", "क्या", "नहीं", "चाहिए", "सकता", "सकते", "सकती", "ऑन", "ऑफ", "ऑफ़", "बंद", "चालू", "कम",
        "ज़्यादा", "ज्यादा", "खोल", "लगा", "बता", "सुना", "दिखा", "चला", "भेज", "हटा", "बुला", "मिला", "अभी", "जल्दी", "यार", "भाई", "जेम", "प्लीज", "प्लीज़").map(Text::fold).toSet()

    private fun words(text: String) = Text.fold(text).split(' ', ',', '.', '?', '!', '।').filter { it.isNotBlank() }

    /**
     * Clearly not finished, whatever the first words already mean: it ends in a connector, or it is a Hindi sentence
     * whose verb hasn't come ("AC ka temperature 22 ...", "headlight band kar do aur fog light ...").
     */
    fun unfinished(text: String): Boolean {
        val w = words(text); val last = w.lastOrNull() ?: return false
        if (last in CONTINUES) return true
        return w.dropLast(1).any { it in HINDI_GRAMMAR } && last !in COMPLETES && last !in VERBS && !VERB_END.containsMatchIn(last)
    }

    /**
     * [partial]: the latest partial transcript. [stableMs]: how long it has been unchanged.
     * [understood]: true when the command engine already parses it as a confident command (covers English, whose
     * imperatives put the verb first, so the last word says little).
     */
    fun evaluate(partial: String, stableMs: Long, understood: (String) -> Boolean = { false }): Decision {
        val words = words(partial)
        if (words.isEmpty() || stableMs < STABLE_MS) return Decision.WAIT
        val last = words.last()
        if (unfinished(partial)) return Decision.WAIT
        if (words.size >= 2 && last in COMPLETES) return Decision.COMMIT
        return if (understood(partial)) Decision.COMMIT else Decision.WAIT
    }
}
