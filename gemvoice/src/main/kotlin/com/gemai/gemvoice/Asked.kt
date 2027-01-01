package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Text

/**
 * What drivers ask most, in the words they use. The answers are in the car's own manual, in the chapters [EN] and [HI],
 * as "question | answer", so each car (and each client) has its own; a question whose row is missing is looked up as before.
 */
internal object Asked {
    const val EN = "Questions drivers ask"; const val HI = "ड्राइवर के सवाल"
    private class Q(val en: String, val hi: String, vararg said: String) { val said = said.map { Regex(Text.pattern(it), RegexOption.IGNORE_CASE) } }
    private const val HOW = "(?:how (?:do|can|should|would) (?:i|we|you)|how to|what'?s the (?:best )?way to|can (?:i|you) (?:tell me|show me|explain) how to|kaise|kaisay|tarika|कैसे|तरीका|तरीक़ा)"
    private fun how(what: String) = "^(?=.*$HOW)(?=.*(?:$what))"

    private val LIST = listOf(
        Q("How do I change the wiper blades?", "वाइपर ब्लेड कैसे बदलें?", how("wipers? blades?|wiper rubber|(?:change|replace|bada?l\\w*|बदल\\S*).{0,20}(?:wiper|वाइपर)|(?:wiper|वाइपर).{0,24}(?:change|replace|bada?l\\w*|बदल\\S*)")),
        Q("What do I do if the car overheats?", "गाड़ी ज़्यादा गर्म हो जाए तो क्या करें?", "\\b(?:car|engine|gaa?di|battery|it)\\b.{0,24}\\b(?:overheat\\w*|too hot|getting hot|boiling)\\b(?!.*\\b(?:seat|ac|cabin|inside)\\b)", "\\bengine\\b.{0,16}\\b(?:garam|heat)\\b", "\\bgaa?di\\b.{0,16}\\b(?:garam|heat)\\b.{0,16}\\b(?:ho|hui|gaya|gayi|jaye|raha|rahi|rha|rhi)\\b(?=.*\\b(?:kya|kyo?u?n?)\\b)(?!.*\\b(?:andar|ac)\\b)", "(?:गाड़ी|इंजन) .{0,16}(?:गर्म|गरम) हो(?!.*अंदर)"),
        Q("How much luggage fits in?", "कितना सामान आता है?", "\\bhow (?:much|many).{0,24}(?:luggage|bags?|suitcases?|stuff|cargo)\\b", "\\bhow (?:big|large) is the (?:boot|trunk|dickey|dikki)\\b", "\\b(?:boot|trunk|luggage|cargo|dikki|dickey) (?:space|volume|capacity|size)\\b", "\\bkitna sama?an\\b|\\bsama?an kitna\\b", "कितना सामान|सामान कितना|डिक्की कितनी बड़ी"),
        Q("How do I connect my phone?", "फ़ोन कैसे जोड़ें?", "^(?:please |i want to |help me |can you )?(?:connect|pair|link) (?:my |the |a )?(?:phone|mobile|bluetooth)(?: please)?$", how("(?:connect|pair|link|jod\\w*).{0,16}\\b(?:phone|mobile|bluetooth)\\b|\\b(?:phone|mobile|bluetooth)\\b.{0,16}(?:connect|pair|link|jod\\w*)|(?:फ़ोन|फोन|मोबाइल|ब्लूटूथ).{0,12}(?:कनेक्ट|जोड़|पेयर)")),
        Q("What is the top speed?", "सबसे तेज़ कितनी चलती है?", "\\b(?:top|max|maximum|highest) speed\\b(?!.*\\b(?:trip|today|fan|wiper|so far|limit)\\b)", "\\bhow fast (?:can|does|will) (?:it|this(?: car)?|the car|she) (?:go|drive|run)\\b", "\\bkitn[ai] tez (?:chal|bhaag|ja)\\w*", "टॉप स्पीड|कितनी तेज़ (?:चल|भाग|जा)"),
        Q("How do I clean the seats?", "सीटें कैसे साफ़ करें?", how("(?:clean|wash|saa?f).{0,20}\\b(?:seats?|upholstery|leather)\\b|\\bseats?\\b.{0,16}(?:clean|wash|saa?f)|सीट.{0,10}साफ")),
        Q("How do I open the bonnet by hand?", "बोनट हाथ से कैसे खोलें?", how("\\b(?:bonnet|hood|front boot|frunk)\\b.{0,24}\\b(?:by hand|manually|haath se)\\b|बोनट.{0,10}हाथ से")),
        Q("Can I use a car wash?", "क्या कार वॉश में ले जा सकते हैं?", "\\b(?:can|may|should|is it (?:ok|okay|safe|alright)|allowed)\\b.{0,40}\\bcar ?wash\\b", how("wash (?:the|my|this) car|car ?wash"), "\\bcar ?wash\\b.{0,20}\\b(?:safe|ok|okay|allowed|sakt\\w*)\\b", "कार वॉश.{0,24}(?:सकत|ठीक)"),
        Q("How do I refuel?", "पेट्रोल कैसे भरें?", how("\\b(?:refuel|fill (?:it |the (?:tank|car) )?up|fill (?:petrol|fuel|the tank)|put (?:petrol|fuel) in|(?:petrol|tel|fuel)\\b.{0,10}\\b(?:bhar\\w*|daal\\w*|dal\\w*))\\b|(?:पेट्रोल|तेल).{0,10}(?:भर|डाल)")),
        Q("How do I charge at home?", "घर पर चार्ज कैसे करें?", how("charg\\w*.{0,20}\\b(?:at home|ghar)\\b|\\b(?:at home|ghar)\\b.{0,20}charg\\w*|घर.{0,10}चार्ज"), "\\bcan i charge (?:it |the car |this car )?at home\\b|\\bghar (?:pe|par|me|mein) charge (?:ho|kar) sakt\\w*|घर (?:पर|में) चार्ज.{0,8}सकत"),
        Q("What if the battery runs empty?", "बैटरी ख़त्म हो जाए तो?", "\\b(?:what|agar|if)\\b.{0,30}\\bbattery\\b.{0,20}\\b(?:empty|flat|dead|dies|die|runs? out|zero|khatam|khatm|discharged?)\\b", "\\bbattery (?:khatam|khatm|dead|flat) (?:ho (?:jaye|gayi|gaya|jayegi)|hui) to\\b", "बैटरी (?:ख़त्म|खत्म|ज़ीरो) हो .{0,8}तो"),
        Q("What if I run out of petrol?", "पेट्रोल ख़त्म हो जाए तो?", "\\b(?:what|agar|if)\\b.{0,30}\\b(?:run|runs|running|ran) out of (?:petrol|fuel|gas)\\b", "\\b(?:petrol|tel|fuel) (?:khatam|khatm) ho (?:jaye|gaya|jayega) to\\b", "(?:पेट्रोल|तेल) (?:ख़त्म|खत्म) हो .{0,8}तो"),
        Q("Can I drive in heavy rain?", "क्या तेज़ बारिश में चला सकते हैं?", "\\b(?:can|may|should|is it (?:ok|okay|safe|alright))\\b.{0,30}\\b(?:drive|driving|go)\\b.{0,20}\\b(?:rain|monsoon|storm)\\b", how("drive.{0,16}\\b(?:rain|monsoon)\\b"), "\\b(?:tez|bhaa?ri) baa?rish (?:me|mein)\\b.{0,20}\\b(?:chala|drive)\\w*", "बारिश में .{0,16}(?:चला|ड्राइव)"),
    )
    /** Other words for something the manual already explains well. */
    private val SAME = listOf(Regex(Text.pattern("^(?=.*$HOW)(?=.*(?:(?:change|replace|fix|repair|bada?l\\w*|बदल\\S*).{0,16}(?:flat|punctured?|the|a|my)? ?(?:tyre|tire|wheel|टायर)|(?:tyre|tire|टायर).{0,12}(?:change|replace|bada?l\\w*|बदल\\S*)))|\\b(?:flat|burst) (?:tyre|tire)\\b|\\b(?:tyre|tire) (?:burst|flat ho)\\b"), RegexOption.IGNORE_CASE) to "I have a puncture, what should I do",
        Regex(Text.pattern("^(?=.*$HOW)(?=.*(?:fit|put|fix|attach|install|mount|laga\\w*|लगा\\S*))(?=.*(?:(?:child|baby|booster|bachc?h?[ae]\\w*) (?:ki )?(?:car )?seat|isofix|(?:बच्चे|चाइल्ड) (?:की )?सीट))"), RegexOption.IGNORE_CASE) to "how do I install a child seat")

    fun same(t: String): String? = SAME.firstOrNull { it.first.containsMatchIn(t) }?.second
    /** The answer in English and in Hindi, from the chapters of this car's manual. */
    fun answer(t: String, manual: List<ManualTopic>): Pair<String, String>? {
        val q = LIST.firstOrNull { it.said.any { r -> r.containsMatchIn(t) } } ?: return null
        fun row(title: String, q: String) = manual.firstOrNull { it.title == title }?.body?.lineSequence()?.firstOrNull { it.substringBefore(" | ") == q }?.substringAfter(" | ")
        return row(EN, q.en)?.let { it to (row(HI, q.hi) ?: it) }
    }
}
