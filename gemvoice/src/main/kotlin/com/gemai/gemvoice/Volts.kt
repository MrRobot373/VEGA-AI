package com.gemai.gemvoice

import com.gemai.gemcar.CarState
import com.gemai.gemcar.Energy
import com.gemai.gemvoice.nlu.Text
import java.util.Locale
import kotlin.math.roundToInt

/** Words, times and sums around driving electric; [GemBrain] turns them into answers and actions. */
object Volts {
    private fun re(s: String) = Regex(Text.pattern(s), RegexOption.IGNORE_CASE)

    /** "Is this car electric?", "ye gaadi petrol hai ya electric": what it runs on. */
    val RUNS_ON = re("^(?:gem )?(?:is|was) (?:this|it|the|my|our|ye|yeh)(?: car| gaadi| vehicle| one)? (?:really )?(?:an? )?(?:fully |full |pure )?(?:electric|e ?v|petrol|diesel|hybrid)(?: (?:car|vehicle|one))?(?: or (?:an? )?(?:petrol|electric|diesel|hybrid|e ?v)(?: (?:car|vehicle|one))?)?$|^(?:kya )?(?:ye|yeh|yah|apni|meri)(?: gaa?di| car)? (?:electric|e ?v|petrol|diesel)(?: (?:gaa?di|car))?(?: (?:hai|he))?(?: ya (?:petrol|electric|diesel))?(?: (?:hai|he))?(?: kya)?$|^(?:क्या )?(?:ये|यह|यह मेरी|मेरी)(?: गाड़ी| कार)? (?:इलेक्ट्रिक|ईवी|पेट्रोल|डीज़ल)(?: (?:गाड़ी|कार))?(?: है)?(?: या (?:पेट्रोल|इलेक्ट्रिक))?(?: है)?(?: क्या)?$")
    /** Engine oil in a car that has none; other oils are not meant. */
    val ENGINE_OIL = re("^(?!.*\\b(?:gear\\w*|brake|reduction|hair|coconut|olive|cooking|massage|price|crude|recipe)\\b).*\\boil\\b.*\\b(?:change|check|level|due|top ?up|kab|badal\\w*|low|kam|dal\\w*|pressure|service)\\b|^(?!.*\\b(?:gear\\w*|brake|hair|cooking)\\b).*\\b(?:change|check|top ?up|badal\\w*|low|next|kab)\\b.*\\boil\\b|(?:इंजन ऑयल|ऑयल (?:कब|बदल|चेक|कम))")
    /** Will what is left take us there? The place, or "" for the running route; null: something else. */
    fun reach(t: String): String? {
        if (!LASTS.containsMatchIn(t)) return null
        for (r in REACH) r.find(t)?.let { m -> return m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim()?.replace(TAIL, "")?.trim().orEmpty().let { if (HERE.matches(it)) "" else it } }
        return null
    }
    private val LASTS = re("\\b(?:battery|charg\\w*|range|petrol|fuel|tank|one go)\\b|बैटरी|चार्ज|रेंज|पेट्रोल|टंकी")
    private val TAIL = re("\\b(?:without (?:charging|a charge|stopping|refuel\\w*|filling up)|on (?:this|one|the current|what'?s left).*|with (?:this|the current|what'?s left|the) .*|is (?:charge|battery) .*|bina .*|in one go|today|now)\\b.*$|बिना.*$")
    private val HERE = re("(?:there|it|the (?:end|destination)|my destination|destination|wahan|vahan|waha|मंज़िल|वहाँ|वहां|)")
    private val REACH = listOf(
        re("\\b(?:can|will|could|would|do) (?:i|we|it|this car|the car|you)(?: be able to| still)? (?:reach|make it(?: to)?|get to|go to|drive to|arrive (?:at|in))\\b ?(.*)$"),
        re("\\b(?:enough|sufficient)(?: (?:battery|charge|range|petrol|fuel))?(?: left)? (?:for|to (?:reach|get to|go to|make it to|drive to))\\b ?(.*)$"),
        re("\\b(?:battery|charge|range|petrol|fuel)\\b.*\\b(?:last|do|hold)(?: us| me)? (?:until|till|to|for)\\b ?(.*)$"),
        re("^(?:kya )?(?:hum |ham |main |mai |gaa?di )?(?:is |itni |itne )?(?:battery|charge|charging|petrol|range)(?: se| mein| me| pe| par)? (.+?) (?:tak )?(?:pahu[n]?ch\\w*|po[hn]*u?ch\\w*|chal\\w*|ja\\w*|nikal\\w*)"),
        re("^(?:kya )?(?:hum |ham |main |mai |gaa?di )?(.+?) (?:tak )?(?:pahu[n]?ch\\w*|po[hn]*u?ch\\w*|ja paa?\\w*|ja sak\\w*)\\b.*\\b(?:battery|charg\\w*|petrol|range)\\b"),
        re("^(?:क्या )?(?:हम |मैं |गाड़ी )?(?:इस |इतनी )?(?:बैटरी|चार्ज|पेट्रोल|रेंज)(?: से| में| पर)? (.+?) (?:तक )?(?:पहुँच|पहुंच|चल|जा)"),
        re("^(?:क्या )?(?:हम |मैं |गाड़ी )?(.+?) (?:तक )?(?:पहुँच|पहुंच|जा पा|जा सक).*(?:बैटरी|चार्ज|पेट्रोल)"))

    /** "One pedal driving on", "set regen to high", "रीजेन कम करो": the level wanted, 1..3, or how to change it; null: not about that. */
    fun regen(t: String, now: Int): Int? {
        if (!REGEN.containsMatchIn(t) || re("^(?:what|how|why|when|explain|kya hai|tell me|does|is)\\b|क्या (?:है|होता)|kya (?:hai|hota)").containsMatchIn(t)) return null
        val off = re("\\b(?:off|disable|band|bandh|stop|hatao|deactivate)\\b|बंद|हटा").containsMatchIn(t)
        if (re("\\b(?:one|single|ek|1)[ -]?pedal\\b|वन पेडल|एक पेडल").containsMatchIn(t)) return if (off) 2 else 3
        return when {
            re("\\b(?:high\\w*|strong\\w*|max\\w*|full|tez|zyada|jyada|sabse)\\b|ज़्यादा|ज्यादा|तेज़|हाई|फुल").containsMatchIn(t) -> 3
            re("\\b(?:low\\w*|weak\\w*|min\\w*|halk\\w*|light|soft)\\b|हल्का|हल्की|लो\\b").containsMatchIn(t) || off -> 1
            re("\\b(?:normal|standard|medium|default|beech)\\b|नॉर्मल|सामान्य|मीडियम").containsMatchIn(t) -> 2
            re("\\b(?:increase|more|raise|up|badh\\w*)\\b|बढ़ा").containsMatchIn(t) -> (now + 1).coerceAtMost(3)
            re("\\b(?:decrease|less|reduce|lower|down|kam|ghata\\w*)\\b|कम|घटा").containsMatchIn(t) -> (now - 1).coerceAtLeast(1)
            else -> null
        }
    }
    private val REGEN = re("\\bregen\\w*\\b|\\benergy recovery\\b|\\b(?:one|single|ek|1)[ -]?pedal\\b|रीजेन|वन पेडल|एक पेडल")
    val REGEN_NAMES = listOf("low" to "कम", "normal" to "नॉर्मल", "one pedal" to "वन पेडल")

    /** "Electricity is 8 rupees a unit": the price of one unit. */
    fun price(t: String): Float? = PRICE.firstNotNullOfOrNull { r -> r.find(t)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.toFloatOrNull() }?.takeIf { it in 1f..60f }
    /** With the cable in: on with it. */
    val AGAIN = re("^(?:please |now |ok |okay )?(?:(?:charge|(?:start|resume|continue|restart) (?:the )?charging)(?: (?:it|the car|my car))?(?: (?:again|now|once more))?|charge (?:it )?(?:again|once more)|(?:phir ?se|dobara|wapas|firse) charg\\w* (?:karo|kar do|shuru karo|chalu karo)|charg\\w* (?:phir ?se|dobara|wapas|firse) (?:karo|kar do|shuru karo|shuru kar do|chalu karo|chalu kar do)|(?:फिर से|दोबारा|वापस) चार्ज\\S* .*|चार्जिंग (?:फिर से|दोबारा|वापस) .*)(?: please)?$")
    /** Petrol by the litre. */
    fun fuelPrice(t: String): Float? = FUEL_PRICE.firstNotNullOfOrNull { r -> r.find(t)?.groupValues?.getOrNull(1)?.toFloatOrNull() }?.takeIf { it in 40f..250f }
    private val FUEL_PRICE = listOf(re("\\b(?:petrol|fuel|gas|tel)\\b.{0,24}?(\\d{2,3}(?:\\.\\d+)?) ?(?:rupees?|rs\\.?|rupaye|rupay|rupaiya|₹|per|a|ka|ek)\\b"), re("(\\d{2,3}(?:\\.\\d+)?) ?(?:rupees?|rs\\.?|rupaye|rupay|rupaiya|₹)? ?(?:per|a|an|ek|prati) ?(?:litre|liter|ltr)"), re("(?:पेट्रोल|लीटर).{0,24}?(\\d{2,3}(?:\\.\\d+)?) ?(?:रुपए|रुपये|रुपया|₹)"))
    val BATTERY_RANGE = re("\\b(?:battery|electric) (?:ki |ka )?range\\b|\\brange (?:of|on) the battery\\b|बैटरी (?:की )?रेंज")
    private val PRICE = listOf(re("(\\d+(?:\\.\\d+)?) ?(?:rupees?|rs\\.?|rupaye|rupay|rupaiya|₹) ?(?:per |a |an |ek |prati |ka |ki |each )?(?:unit|kwh)"), re("\\b(?:electricity|bijli|unit|current|charging|power)\\b.{0,24}?\\b(?:price|rate|cost\\w*|is|are|ka|ke|ki|hai)\\b\\D{0,24}?(\\d+(?:\\.\\d+)?) ?(?:rupees?|rs|rupaye|rupay|rupaiya|₹|per|a unit)"), re("(\\d+(?:\\.\\d+)?) ?(?:rupees?|rs\\.?|rupaye|rupay|₹)? ?(?:per|a|an|each|for a|for one|ek|prati) ?(?:unit|kwh|kilowatt)"),
        re("(?:बिजली|यूनिट).{0,24}?(\\d+(?:\\.\\d+)?) ?(?:रुपए|रुपये|रुपया|₹)"))

    val TIMER_SET = re("\\b(?:set|change|choose|pick)\\b.*\\bcharging (?:start )?(?:time|timer)\\b|\\bcharging (?:start )?(?:time|timer) (?:set|badlo|change|lagao)\\b")
    val TIMER_OFF = re("\\b(?:cancel|remove|delete|clear|stop|turn off|switch off|disable|forget|drop|scrap|skip|get rid of)\\b.*\\bcharg\\w*\\b.*\\b(?:timer|schedule|time)\\b|\\bcharg\\w*\\b.*\\b(?:timer|schedule)\\b.*\\b(?:off|band|bandh|hata\\w*|cancel)\\b|चार्जिंग.*(?:टाइमर|समय).*(?:बंद|हटा|रद्द)")
    /** "Midnight", "noon": times that are said without a number. */
    fun named(t: String): Int? = if (re("\\bmidnight\\b|\\baa?dhi raat\\b|आधी रात").containsMatchIn(t)) 0 else if (re("\\bnoon\\b(?! \\d)").containsMatchIn(t)) 720 else null

    /** "By 8", "before 7:30": a bare number after such a word is a time. */
    fun by(t: String, night: Boolean): Int? = re("\\b(?:by|before|around|till|until|for|at)\\b (\\d{1,2})(?:[:.](\\d\\d))?(?= |$)(?! ?(?:am|pm|a m|p m|percent|amp|%|baje|degrees?|minutes?|hours?|rupees?|kwh|units?))").find(t)?.let { m -> val h = m.groupValues[1].toInt(); if (h in 1..23) minute(t, h, m.groupValues[2].toIntOrNull() ?: 0, night) else null }

    /** "I leave at 7 tomorrow", "gaadi subah aath baje tak thandi rakhna": the car should be ready then. */
    val READY_BY = re("^(?!.*\\b(?:remind\\w*|yaad|alarm|meeting|flight|call|wake|jaga\\w*)\\b)(?!.*याद)(?:.*\\b(?:car|gaa?di|cabin|ac)\\b.*\\b(?:cool\\w*|warm\\w*|ready|than[dh]+\\w*|garam|tayy?ar|taiyaa?r)\\b.*\\b(?:by|at|before|for|until|baje|bajey)\\b.*|.*\\b(?:car|gaa?di|cabin)\\b.*\\bbaje\\b.*\\b(?:than[dh]+\\w*|garam|cool|ready|tayy?ar|taiyaa?r)\\b.*|.*\\b(?:have|get|keep|make) (?:the |my )?(?:car|cabin)\\b.*\\b(?:cool|warm|ready)\\b.*\\b(?:by|at|before|for)\\b.*|(?:i|we)(?:'m| am| are|'ll| will)? (?:leave|leaving|going|start|starting|set(?:ting)? off|head(?:ing)? out|have to leave|need to leave)\\b.*\\b(?:at|by|around)\\b \\d.*|.*\\b(?:departure)\\b.*\\d.*|.*\\bbaje\\b.*\\bnikal\\w*\\b.*)$|(?:गाड़ी|कार|केबिन).*बजे.*(?:ठंड|तैयार|गर्म|गरम)|बजे.*निकल")

    // ------------------------------------------------------------------ times of the day
    /** The minute of the day meant by hour [h] and minute [m]: "at 7" is the morning for leaving, "at 11" the night for charging. */
    fun minute(t: String, h: Int, m: Int, night: Boolean): Int {
        val x = h % 12
        // At night: ten in the evening, but one in the morning; twelve is midnight.
        if (re("\\b(?:midnight|night|raat)\\b|रात").containsMatchIn(t)) return (if (x in 7..11) x + 12 else x) * 60 + m
        if (re("\\b(?:am|pm|a\\.m|p\\.m|morning|evening|afternoon|noon|subah|shaam|dopahar)\\b|सुबह|शाम|दोपहर|\\b(?:1[3-9]|2[0-3])(?=[:. ]|$)").containsMatchIn(t)) return (h * 60 + m).mod(1440)
        return (if (night) (if (x in 8..11) x + 12 else x) else if (x in 4..11) x else x + 12).times(60).plus(m).mod(1440)
    }
    fun en(minute: Int): String = Energy.clock(minute).replace(":00 ", " ")
    fun hi(minute: Int): String { val h = minute / 60; val m = minute % 60; val part = when (h) { in 4..11 -> "सुबह"; in 12..15 -> "दोपहर"; in 16..19 -> "शाम"; else -> "रात" }
        return "$part ${(h + 11) % 12 + 1} बजे" + if (m > 0) "कर $m मिनट" else "" }

    // ------------------------------------------------------------------ sums
    fun length(minutes: Int): Pair<String, String> = if (minutes < 60) "$minutes minute${if (minutes == 1) "" else "s"}" to "$minutes मिनट" else { val h = minutes / 60; val m = minutes % 60
        ("$h hour${if (h == 1) "" else "s"}" + if (m > 0) " $m minutes" else "") to ("$h घंटे" + if (m > 0) " $m मिनट" else "") }
    /** What charging from now to the limit costs at [price] a unit, with a tenth lost on the way; rupees, units. */
    fun cost(e: Energy, price: Float): Pair<Int, Int> { val units = (e.chargeLimit - e.batteryPct).coerceAtLeast(0f) / 100f * e.kwh * 1.1f; return (units * price).roundToInt() to units.roundToInt() }
    fun perKm(e: Energy, price: Float): String = "%.1f".format(Locale.US, e.kwh * 1.1f * price / e.fullRangeKm)
    /** How full it will be after [km]; below zero it doesn't last. */
    fun after(s: CarState, km: Int): Int = (s.energy.batteryPct - km / s.energy.kmPerPct).roundToInt()
}
