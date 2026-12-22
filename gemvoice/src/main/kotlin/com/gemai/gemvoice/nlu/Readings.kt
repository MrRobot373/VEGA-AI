package com.gemai.gemvoice.nlu

/**
 * Which reading of the car a question is about, where one word more changes it: the battery's voltage, its temperature and
 * its charge are three answers, "how much does the tank hold" is not "how much is in it", and "trip B" is not the range.
 */
internal object Readings {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private fun w(words: String) = "(?:\\b(?:$words)\\b)"
    private val BATTERY = w("battery|batteries|batri|traction pack") + "|बैटरी"
    private val SMALL = w("12 ?v(?:olts?)?|twelve volts?|small|little|chhoti|chhota|auxiliary|low.voltage") + "|बारह वोल्ट|12 वोल्ट|छोटी"
    private val HOW = w("how|what|what'?s|is|are|was|has|have|did|do|does|am|which|when|tell|show|check|kitn[aei]|kya|kaun|kaunsa|kaise|kaisi|kaisa|kab|batao|bata|bataiye|dikhao|dekho|hai|hain|nahi") + "|कितन|क्या|कौन|कैस|कब|बता|दिखा|है|हैं"
    private val FINE = w("ok|okay|fine|all right|alright|good|working|works?|problem|issue|fault|faulty|wrong|healthy|theek|thik|sahi|dikkat|kharab|kharabi|gadbad|chal rah[aei]|kaam") + "|ठीक|सही|दिक्कत|खराब|गड़बड़|काम|समस्या"
    /** Something to do, not something to know. */
    private val DO = w("saaf kar\\w*|clean it|warm it|heat (?:it|the)|preheat|precondition|prepare|get the|turn|switch|start|stop|open|close|set|reset|navigate|remind|garam kar\\w*|chalu|band|kar do|kar dijiye|karo") + "|चालू|बंद|कर दो|करो|गरम कर"

    private class R(val intent: String, vararg val need: String, val not: String? = null, val car: Char? = null) {
        private val all = need.map { Regex(Text.pattern(it), setOf(RegexOption.IGNORE_CASE)) }; private val no = not?.let { Regex(Text.pattern(it), setOf(RegexOption.IGNORE_CASE)) }
        fun fits(f: String, ev: Boolean) = (car == null || (car == 'e') == ev) && all.all { it.containsMatchIn(f) } && no?.containsMatchIn(f) != true
    }

    private val TABLE = listOf(
        R("body.door.get", w("(?:which|what|kaun ?s[aei]|kitne) (?:doors?|darwa+z\\w*|gates?)") + "|कौन ?स[ाे] (?:दरवाज़|गेट)", w("open|khul\\w*|closed|band|shut|unlocked") + "|खुल|बंद"),
        R("status.battery12.get", BATTERY, SMALL, not = w("key|remote") + "|चाबी"),
        R("ev.eta.get", w("charg\\w*|battery") + "|चार्ज|बैटरी", w("full|fully|poor[ai]|complete|done|charged|100") + "|फुल|पूर[ाी]", w("how long|when|kab|kitni der|kitna time|kitna samay") + "|कब|कितनी देर|कितना (?:समय|टाइम)", not = w("wall ?box|charger|usually|normally|from (?:zero|empty)|last|chalegi") + "|आमतौर", car = 'e'),
        R("ev.charge_power.get", w("charging|charge ho rah[aei]") + "|चार्जिंग|चार्ज हो रह", w("how fast|speed|kilowatts?|kw|power|kitni tez\\w*") + "|किलोवाट|कितनी तेज़?|स्पीड", not = w("station|charger|max\\w*|can|support\\w*"), car = 'e'),
        R("ev.voltage.get", BATTERY, w("voltage|volts?") + "|वोल्टेज|वोल्ट", car = 'e'),
        R("ev.current.get", BATTERY, w("current|amps?|amperes?|ampere") + "|करंट|एम्पीयर", not = w("charging|charge|current (?:level|status|charge|state|percentage)") + "|चार्ज", car = 'e'),
        R("ev.temperature.get", BATTERY, w("hot|heating up|overheat\\w*|temperature|temp|garam|garmi|warm|cold|thand[ai]") + "|गरम|गर्म|तापमान|ठंडी", not = w("weather|winter|summer|range|drain\\w*|while|before") + "|मौसम", car = 'e'),
        R("ev.capacity.get", BATTERY, w("how (?:big|large)|size|capacity|kwh|kilowatt hours?|kitni badi|unit") + "|किलोवाट आवर|कितनी बड़ी|क्षमता|कैपेसिटी", not = w("left|bach[aie]|remaining|abhi") + "|बच|अभी", car = 'e'),
        R("ev.soh.get", BATTERY, w("health|healthy|weak\\w*|degrad\\w*|worn|kamzor|purani|aged?|getting old|life") + "|कमज़?ोर|पुरानी|हेल्थ|सेहत", not = SMALL, car = 'e'),
        R("ice.fuel_capacity.get", w("tank|tanki|fuel tank") + "|टंकी|टैंक", w("hold|holds|capacity|how big|size|kitni badi|kitne litre (?:ki|ka)|litre ki|liter ki") + "|लीटर की|कितनी बड़ी|क्षमता|कैपेसिटी", not = w("left|bach[aie]|remaining|baaki|baki") + "|बच|बाकी"),
        R("ice.fuel_used.get", w("fuel|petrol|diesel|tel|litres?|liters?") + "|पेट्रोल|तेल|फ्यूल|ईंधन|लीटर", w("used|burnt|burned|consumed|take|took|go through|gone through|kharch\\w*|lag[ai]|kha gay[ai]|jala") + "|खर्च|लगा|लगी|जला", w("trip|drive|journey|today|so far|safar|abhi tak|aaj") + "|सफ़?र|ट्रिप|आज|अभी तक", not = w("light|batti") + "|लाइट"),
        R("ice.instant_economy.get", w("mileage|average|economy|consumption") + "|माइलेज|एवरेज", w("right now|this moment|at the moment|instant\\w*|is waqt|abhi|currently") + "|इस वक्त|अभी"),
        R("ice.oil_life.get", w("engine oil|motor oil|the oil|oil") + "|इंजन ऑयल|ऑयल", w("life|chalega|last|kab badal\\w*|badalna|need changing|be changed|change due") + "|चलेगा|कब बदल|बदलना", not = w("gear\\w*|gearbox|transmission|brake|level|pressure|temperature") + "|गियर|ब्रेक|लेवल", car = 'p'),
        R("ice.economy.get", w("mileage|average|fuel economy") + "|माइलेज|एवरेज", HOW, not = w("speed|improve|increase|better") + "|स्पीड", car = 'p'),
        R("hvac.air_quality.get", w("air|hawa|pollution|pradushan|aqi") + "|हवा|प्रदूषण", w("inside|cabin|andar|in here|in the car") + "|अंदर|केबिन", w("how|how'?s|quality|clean enough|kais[aei]|kitna|safe|breathe|pradushan|pollution|aqi") + "|कैस|कितना", not = w("filter|tyres?|tires?|temperature|pressure|humid\\w*") + "|फ़?िल्टर|टायर"),
        R("ice.engine_status.get", w("engine") + "|इंजन", w("(?:on|running) or (?:off|not)|chal rah[aei] hai ya|on hai ya|band hai ya|band ho gay[ai]|switch(?:ed)? off|still running|still on") + "|चल रहा है या|चालू है या|बंद है या|बंद हो गया", not = w("light|please|every") + "|लाइट|हर"),
        R("ice.coolant.get", w("engine|coolant|radiator") + "|इंजन|कूलेंट", w("hot|overheat\\w*|temperature|temp|garam") + "|गरम|गर्म|तापमान", not = w("oil|light") + "|ऑयल|तेल|लाइट"),
        R("status.trip_a.get", "\\btrip a\\b|ट्रिप ए", HOW, not = w("reset|zero|naya|shuru") + "|रीसेट|ज़ीरो"), R("status.trip_b.get", "\\btrip b\\b|ट्रिप बी", HOW, not = w("reset|zero|naya|shuru") + "|रीसेट|ज़ीरो"),
        R("ivi.distance", w("kilomet(?:re|er)s?|km|kms|distance|how far") + "|किलोमीटर|दूरी", w("still|more|left|remaining|to go|baaki|baki|aur|bach[aei]") + "|बाकी|और|बच", w("reach|destination|get there|to go|manzil|pahunch\\w*|pohonch\\w*|jaana|jana") + "|मंज़?िल|पहुँच|पहुंच|जाना", not = w("charge|battery|fuel|petrol|tank|service|chal\\w*") + "|चार्ज|बैटरी|पेट्रोल|चल"),
        R("status.gear.get", w("(?:in )?(?:drive|reverse|neutral) or (?:in )?(?:park|drive|reverse|neutral)|(?:in )?park or (?:in )?(?:drive|reverse|neutral)|which gear|what gear|kaun ?s[aei] gear|gear kaun ?s[aei]") + "|कौन ?सा गियर|गियर कौन|कौन ?से गियर", not = w("oil|should|how|speed|fast") + "|तेल|गति|स्पीड|रफ़?्तार"),
        R("status.drive_mode.get", w("(?:sport|eco|comfort|normal) or (?:in )?(?:sport|eco|comfort|normal)|which (?:drive |driving )?mode|what (?:drive |driving )mode|kaun ?s[aei] (?:drive |driving )?mode") + "|कौन ?स[ाे] (?:ड्राइव )?मोड", not = w("ac|climate|wipers?|light|air|pet|camp") + "|एसी|वाइपर|लाइट"),
        R("status.abs.get", w("abs|anti.?lock\\w*") + "|एबीएस", FINE, not = w("what|how|mean\\w*|kaise|matlab") + "|कैसे|मतलब"), R("status.airbag.get", w("air ?bags?") + "|एयर ?बैग", FINE, not = w("what|how|mean\\w*|light|child|kaise|matlab") + "|कैसे|मतलब|लाइट|बच्च"),
        R("status.brake_fluid.get", w("brake (?:fluid|oil|ka tel)") + "|ब्रेक (?:फ्लूइड|ऑयल|का तेल)", w("low|kam|enough|okay|ok|fine|theek|level|status|left") + "|कम|ठीक|लेवल|स्तर", not = w("which|what (?:type|kind)|kaun\\w*|change|replace|if") + "|कौन|बदल|अगर"),
        R("status.vin.get", w("vin|chassis (?:number|no)|vehicle identification number") + "|चेसिस नंबर|चेसिस नम्बर|वीआईएन"),
        R("status.ota.get", w("update|updates|upgrade") + "|अपडेट", w("car|software|system|gaadi|gadi|vehicle|is there|any|new|naya|aaya|available") + "|गाड़ी|सॉफ्टवेयर|नया|आया", HOW, not = w("traffic|weather|news|score|map|mausam|phone|app|message|calendar") + "|मौसम|ट्रैफ़?िक|मैसेज"),
        R("status.software.get", w("software") + "|सॉफ़?्टवेयर", w("version|which|running|kaun\\w*") + "|वर्जन|वर्ज़न|कौन|संस्करण", not = w("update") + "|अपडेट"),
        R("mirror.status.get", w("mirrors?") + "|मिरर", w("folded or|open or|fold hain ya|khule hain ya|unfolded or|are (?:the|my) (?:side )?mirrors? (?:folded|open)|khule hain kya|mude hain") + "|खुले हैं या|मुड़े|मुड़े हैं"),
        R("hvac.humidity.get", w("humid|humidity|nami") + "|नमी|ह्यूमिडिटी", HOW, not = w("reduce|lower|kam") + "|कम कर"),
        R("status.occupancy.get", w("(?:which|how many) (?:seats?|people|passengers|persons?)(?: are| is)?(?: \\S+){0,3} (?:taken|occupied|in the car|inside|on board|sitting|aboard)|kitne log|kaun ?s[iae] seat\\w* (?:par|pe) koi") + "|कितने लोग|कौन ?सी सीट पर कोई", not = w("fit|can|baith sakte|capacity|messages?|call") + "|सकते"),
        R("washer.level.get", w("wipers?|washers?|windscreen|windshield|sheesh[ae]") + "|वाइपर|वॉशर|शीशे", w("water|fluid|pa+ni|liquid") + "|पानी|फ्लूइड", w("how much|level|refill|top up|left|low|empty|full|enough|kitna|bach[aie]|khatam|hai kya|khali") + "|कितना|बचा|खत्म|ख़त्म|खाली|लेवल", not = w("add|which|what kind|spray|maar\\w*|chala\\w*|se saaf") + "|मार|चला|साफ"),
    )

    /** "The 12 volt battery", "chhoti battery": not the one that drives the car. */
    fun smallBattery(said: String): Boolean = Regex(Text.pattern(SMALL), opt).containsMatchIn(Text.fold(said))
    /** The reading [said] asks for, or null when no single one stands out. [ev]: the car runs on a battery alone. */
    fun of(said: String, ev: Boolean): String? {
        val f = " " + Text.fold(said).lowercase().replace(Regex("[?!.,;।]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        if (!HOW_.containsMatchIn(f)) return null
        // "Are my mirrors folded or open", "is the engine on or off": "open" and "off" are answers here, not orders.
        val either = EITHER.containsMatchIn(f)
        if (DO_.containsMatchIn(f) && !either) return null
        return TABLE.firstOrNull { it.fits(f, ev) }?.intent
    }
    private val EITHER = Regex("^ (?:is|are|was|did|do|does)\\b.*\\bor\\b|\\b(?:hai|hain|he) ya\\b|(?:है|हैं) या", opt)
    private val HOW_ = Regex(Text.pattern(HOW), opt)
    private val DO_ = Regex(Text.pattern(DO), opt)
}
