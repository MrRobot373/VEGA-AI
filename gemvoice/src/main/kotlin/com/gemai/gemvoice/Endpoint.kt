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

    /**
     * [partial]: the latest partial transcript. [stableMs]: how long it has been unchanged.
     * [understood]: true when the command engine already parses it as a confident command (covers English, whose
     * imperatives put the verb first, so the last word says little).
     */
    fun evaluate(partial: String, stableMs: Long, understood: (String) -> Boolean = { false }): Decision {
        val words = Text.fold(partial).split(' ', ',', '.', '?', '!').filter { it.isNotBlank() }
        if (words.isEmpty() || stableMs < STABLE_MS) return Decision.WAIT
        val last = words.last()
        if (last in CONTINUES) return Decision.WAIT
        if (words.size >= 2 && last in COMPLETES) return Decision.COMMIT
        return if (understood(partial)) Decision.COMMIT else Decision.WAIT
    }
}
