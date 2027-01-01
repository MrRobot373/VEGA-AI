package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Loanwords
import com.gemai.gemvoice.nlu.Text

/**
 * Words and what they mean in a car, in English, Hindi and Hindi typed in English letters. Hindi is matched by its sound, so
 * "khidki", "खिड़की" and "khirki" need not all be listed. [read] is strict: null when one word of the sentence is not known.
 */
object Words {
    /** One meaning: [c] its name; a number has its [n]. [to]: "to 22", "22 tak": where to, not by how much. */
    class W(val c: String, val n: Float? = null, val to: Boolean = false)

    /** Little words that are typed another way than they are written. */
    private val SPELT = mapOf("में" to "mein", "हैं" to "hain", "हूँ" to "hoon", "हूं" to "hoon", "मैं" to "main", "नहीं" to "nahi", "पर" to "par", "यही" to "yahi", "वही" to "wahi", "कौन" to "kaun", "कहाँ" to "kahan", "यहाँ" to "yahan", "क्या" to "kya", "सा" to "sa", "एकदम" to "ekdum", "तैयार" to "taiyaar", "पिछला" to "pichla", "पिछली" to "pichli", "पिछले" to "pichle", "अगला" to "agla", "चमकदार" to "chamakdar", "पहचानो" to "pehchano", "बाद" to "baad", "रहने" to "rehne", "रह" to "reh", "उम्र" to "umar", "ढूँढने" to "dhoondne", "ढूंढने" to "dhoondne", "बहुत" to "bahut", "रुपए" to "rupaye", "गए" to "gaye", "गई" to "gayi", "दोबारा" to "dobara", "हम" to "hum", "हमें" to "humein", "हमको" to "humko", "खत्म" to "khatam", "ख़त्म" to "khatam", "जलती" to "jalti", "उतरने" to "utarne", "निकलने" to "nikalne", "कितनी" to "kitni", "कितने" to "kitne", "कितना" to "kitna").mapKeys { Text.fold(it.key) }
    /** Worked out once for each word: the lists say the same few hundred words again and again, and a car's computer is slow. */
    private val keys = java.util.concurrent.ConcurrentHashMap<String, String>()

    private const val EN = """
_ = bhai, भाई, please, pls, can you, could you, would you, will you, can we, i want you to, i want to, i'd like to, i would like to, i need to, i want, i'd like, i need, let us, lets, let, the, a, an, for us, for, properly, now, right now, just, then, and, with, it, its, this, that, there, hey, gem, ok, okay, to, at, of, in, by, is, are, be, set, put, make, turn, switch, change, keep, run, get, have, me to, mode, position, setting, settings, level, number, wanna, go, move, bring, crank, come, as, give me, give, we, i, am, im, them, some, has, from, where, they, take, leave, shall, need, want, wants, would, like, more or less
me = me, my, mine, i'm sitting in
here = in here, here, in this car, in the car, in the cabin, inside the car
ac = ac, a c, a/c, aircon, air con, air conditioner, air conditioning
climate = climate, climate control, climate system
temp = temperature, temp, temperatures
deg = degree, degrees, celsius
pct = percent, per cent
fresh air off = outside air out
down = right down, right down to, back down
up = right up, right up to, back up
noneed = no need to, no need
water = water
clean = clean, clear, clearing
car = car, vehicle, the car
forme = for me
fan = fan, blower, fans
speed = speed
low = low, gentle, slow, slowly, lower speed
med = medium, mid, middle, normal, standard, moderate, mid level
high = high, fast, strong, hard
max = max, maximum, full, highest, full blast, blast, all the way up, as high as it goes, as high as possible, fully
min = min, minimum, lowest, all the way down, as low as it goes, as low as possible
max cold = its coldest, coldest, as cold as it gets, as cold as possible, as cold as it goes, really cold, ice cold, as cool as it gets, as cool as possible
max hot = warmest, hottest, as warm as it gets, as hot as it gets, as warm as possible, as hot as possible
up = up, increase, raise, more, higher, turn up, bump up, bump
down = down, decrease, reduce, lower, less, turn down, drop, bring down, roll down
little = a bit, bit, a little, little, slightly, a tiny bit, tiny bit, a touch, a tad, a little bit, a crack, crack, partly, somewhat, slight
half = half, halfway, half way, midway
hot = hot, warm, warmer, warming, warm up, toasty
heat = heat, heating, heater, heat up, seat warmer, heated, heaters
cooling = cooling
cold = cold, cool, cooler, cool down, chilled, chilly
vent = ventilation, ventilate, ventilated, vent
sweat = my back is sweating, my back is sweaty, my back is wet, i'm sweating, back is sweating, sweaty
too = too, very, so, way too, really
on = on, start, activate, enable, switch on, turn on
off no = no, no more, enough of
off = off, stop, kill, disable, switch off, turn off, cancel, end, exit, without, don't need, don't want, get rid of, cut
close = close, shut, closed, roll up, shutting
open = open, opened, opening
unlock = unlock, unlocked, release, let go of
lock = lock, locked
driver = driver, drivers, driver's, driving seat
pass = my passenger, my passengers, my passenger's, passenger, passengers, passenger's, co driver, co driver's, co-driver, co-driver's, copilot
front = front, in front
rear = rear, back
left = left, left hand
right = right, right hand
both = both, the two
both window many = two windows
both seat = two seats
wswitch = window switch, window switches, windows switch
wlock = window lock, windows lock, window child lock
all = all, every, all four, four, everyone's
other = other, others, rest, other three, three others
but = except, but, except for, apart from, other than, but not, excluding, not
only = only, alone
side = side, sides
behindme = behind me
behindpass = behind the passenger, behind passenger, behind the co driver
seat = seat, seats
behindme seat = seat behind me
behindpass seat = seat behind the passenger, seat behind passenger
window = window, windowpane
window many = windows
roof = sunroof, roof, sun roof, moonroof
door = door, gate
door many = doors, gates
later = later, baad, बाद
boot = boot, trunk, tailgate
mood = mood light, mood lights, mood lighting, ambient light, ambient lights, ambient lighting, mood
dash = dashboard, dash, dashboard light, dashboard lights, dash light, dash lights
light = light, lights, lighting, glow
cabin = cabin, interior, inside
bright = bright, brighter, brightness, brighten
dim = dim, dimmer, fainter, dark, darker, softer, soft, dimmed
screen = screen, display
colour = colour, color, colours, colors
c:red = red
c:blue = blue
c:green = green
c:yellow = yellow
c:orange = orange
c:purple = purple, violet
c:pink = pink
c:white = white
air = air
recirc = recirculation, recirculate, recirculating, recirculated, recirc
fresh = fresh, outside, from outside
face = face, my face
feet = feet, my feet, foot, legs
glass = windscreen, windshield, glass
defog = defrost, defroster, defogger, demister, defog, defrosting, demist
steam = fog, foggy, mist, misty, fogged, fogged up, steam, misted
auto = auto, automatic, automatically, by itself, itself, control itself, on its own
forward = forward, forwards, closer, ahead
backward = backward, backwards, further back, slide back
recline = recline, lean, lean back, lie back, tilt back
upright = upright, straight, up straight
back = backrest, seat back
height = height
q = what, what's, how, which
state = is, are, did, does
"""
    private const val HI = """
_ = zara, jara, yaar, abhi, ab, karo, kar, kardo, do, de, dena, dijiye, kijiye, karna, karke, ko, ka, ke, ki, hai, hain, par, pe, mein, me, se, to, na, mujhe, main, hum, humko, hume, aur, phir, wala, wali, wale, ji, ho, rakho, rakhna, rakh do, rakh, hi, koi, ek, jaise, le, lo, jao, ja, sa, si, dijiyega, isko, ise, number, mod, chahiye, daalo, daal, daalna, lena, humein, kuch, theek se, thik se, ke saath, ke liye, lijiye, dijiyega, karwa
forme = mere liye, humare liye
here = andar, yahan, gaadi mein, gaadi ke andar
me = meri, mera, mere, apni, apna
climate = klaimet
temp = tapmaan, taapmaan, tempreture
fan = pankha, pankhe, blovar
speed = raftaar, raftar
low = dheema, dheemi, dheeme, dheere, halka, halki, halke
med = beech, beech ki, beech mein, beech wala, saamaanya, normal
fast = tez, tej
max = sabse high, sabse zyada, sabse jyada, poora, poori, sabse upar, ekdum upar, ekdum full, sabse tez
min = sabse kam, sabse neeche, ekdum neeche, ekdum kam, sabse dheema
max cold = jitna thanda ho sake utna, jitna thanda ho sake, sabse cool, sabse thanda, sabse thandi, ekdum thanda, ekdum thandi, bilkul thanda, sabse zyada thanda
max hot = jitna garam ho sake utna, jitna garam ho sake, sabse garam, ekdum garam, sabse zyada garam
up = badhao, badha, badhana, upar, zyada, jyada, aur badhao, badhaiye
down = kam, ghatao, ghata, neeche, niche, ghatana
little = thoda, thodi, thode, thoda sa, thodi si, zara sa, zara si, halka sa, thoda aur, thodi aur, halki si
half = aadha, aadhi, aadhe
hot = garam, garm, garmi
cold = thanda, thandi, thande, thandak
vent = hawa wali, hawadar
back = peeth, backrest
clean = saaf, saaf karne ke liye, saaf karne
car = gaadi, gaari
sweat = peeth pe paseena aa raha hai, peeth par paseena aa raha hai, paseena aa raha hai, paseena
too = bahut, bohot, kaafi, itna, itni
on = chalao, chala, chalana, chaloo, lagwao, chalu, lagao, laga, lagana, shuru, jalao, jala, chalne
off = band, bandh, hatao, hata, hatana, nahi chahiye, ki zaroorat nahi hai, zaroorat nahi, ki zaroorat nahi, khatam, bujhao, bujha, roko, rok
close = band karo
open = kholo, khol, kholna, khulwao
driver = draivar, chalane wale
pass = bagal wali, bagal, bagal wale, saath wali, paisenjar
front = aage, saamne
rear = peeche, pichhli, pichhla, pichhle, pichli
left = बाईं, बाएँ, बायाँ, बायीं, बाएं, baayin, baayi, baayan, baayen, ulte haath, baai
right = दाईं, दाएँ, दायाँ, दायीं, दाएं, daayin, daayi, daayan, daayen, seedhe haath, daai
both = dono
all = sab, sabhi, saari, saare, saara, chaaro, charon, charo
other = baaki, baki, baaki teeno, baki ki, baaki teenon
but = sivay, sivaay, chhodkar, chhod kar, chhod ke, chhod, ke alawa, ke siwa, nahi, chhodke
only = sirf, keval, bas
side = taraf, saaid
behindme = mere peeche, mere peeche wali, mere peeche ki
behindpass = passenger ke peeche, passenger ke peeche wali
seat = seeten, seeton
window = khidki, sheesha, khirki
window many = khidkiyan, khidkiyon, sheeshe, sheeshon
roof = chhat
door = darwaza, get
door many = darwaze, darwazon
boot = dikki
light = batti, battiyan, roshni
dim = maddham, madhham, dheema dheema
bright = chamak, chamakdar, chamkao
c:red = laal, lal
c:blue = neela, neeli, neele
c:green = hara, hari, hare
c:yellow = peela, peeli, peele
c:orange = narangi
c:purple = baingani, jamuni
c:pink = gulabi
c:white = safed
colour = rang
air = hawa
fresh = taazi, bahar, bahar ki
face = munh, chehre, chehra
feet = pair, pairon, pao
steam = bhaap, dhundh, dhundhla, kohra
auto = apne aap, khud
forward = aage
recline = letao, lita, litao, jhukao, jhuka, jhuki, jhuki hui, leta
upright = khadi, seedhi, seedha
height = oonchai, unchai
up = oonchi, ooncha, oonche, chadha, chadhao, chadhana
high = khoob
down = neechi, neecha
state = hain na, hai na, hai kya, hain kya, khula, khule, khuli
q = क्या, kya, kitna, kitni, kaisa, kaisi
"""
    /** Loan words a Hindi ear writes, besides those of [Loanwords]. */
    private val MORE = mapOf("एआई" to "ai", "एसएमएस" to "sms", "तार" to "cable", "बैग" to "bag", "ट्रैफ़िक" to "traffic", "मद्धम" to "dim", "उल्टे" to "ulte", "ब्राउज़र" to "browser", "सर्च" to "search", "चेसिस" to "chassis", "लाइटों" to "lights", "ऑफ़िस" to "office", "वार्निंग" to "warning", "बैकरेस्ट" to "backrest", "एक्सेप्ट" to "accept", "डिक्लाइन" to "decline", "ऑक्टेन" to "octane", "आउटलेट" to "outlet", "ऑटोमैटिक" to "automatic", "स्विच" to "switch", "पॉइंट" to "point", "वर्कशॉप" to "workshop", "मैकेनिक" to "mechanic", "गेस्ट" to "guest", "कैंप" to "camp", "पेट" to "pet", "वैले" to "valet", "सिक्योरिटी" to "security", "ड्यू" to "due", "साइज़" to "size", "बार" to "baar", "ओशन" to "ocean", "रिलैक्स" to "relax", "एवरेज" to "average", "माइलेज" to "mileage", "कम्फर्ट" to "comfort", "एंबियंट" to "ambient", "इमरजेंसी" to "emergency", "डिपर" to "dipper", "वॉइस" to "voice", "नोट" to "note", "फ़ैन" to "fan", "ब्लोअर" to "blower", "क्लाइमेट" to "climate", "कंट्रोल" to "control", "टेंप्रेचर" to "temperature", "टेम्प" to "temp", "मीडियम" to "medium", "नॉर्मल" to "normal", "स्टैंडर्ड" to "standard", "डिफॉगर" to "defogger", "डीफॉगर" to "defogger",
        "डिफ्रॉस्टर" to "defroster", "डिफॉग" to "defog", "कूलिंग" to "cooling", "वार्म" to "warm", "येलो" to "yellow", "पर्पल" to "purple", "पिंक" to "pink", "ऑरेंज" to "orange", "एम्बिएंट" to "ambient", "ब्राइट" to "bright", "ब्राइटनेस" to "brightness", "डार्क" to "dark", "डिम" to "dim", "स्क्रीन" to "screen", "डिस्प्ले" to "display",
        "डैश" to "dash", "डैशबोर्ड" to "dashboard", "साइड" to "side", "गेट" to "gate", "लाइट" to "light", "लाइट्स" to "lights", "लाइटें" to "lights", "रीसर्कुलेशन" to "recirculation", "हेडलाइट" to "headlight", "हुड" to "hood", "बोनट" to "bonnet", "मैनुअल" to "manual", "ऑफ़लाइन" to "offline", "हाइब्रिड" to "hybrid", "इंटरनेट" to "internet",
        "व्हाट्सऐप" to "whatsapp", "अलार्म" to "alarm", "टाइमर" to "timer", "शेड्यूल" to "schedule", "रीजन" to "regen", "रीजेन" to "regen", "केबल" to "cable", "सॉकेट" to "socket", "करंट" to "current", "एम्पियर" to "ampere", "नोट्स" to "notes", "रैंडम" to "random", "रेडियो" to "radio", "इंग्लिश" to "english", "गूगल" to "google", "यूट्यूब" to "youtube",
        "ट्रिप" to "trip", "प्लेलिस्ट" to "playlist", "एल्बम" to "album", "सेंटर" to "center", "स्टेपनी" to "stepney", "ओके" to "ok", "बाय" to "bye", "रेडी" to "ready", "पार्क" to "park", "यूनिट" to "unit", "लीटर" to "litre", "रेट" to "rate", "पोज़िशन" to "position", "रिकवरी" to "recovery", "एनर्जी" to "energy", "रीजनरेटिव" to "regenerative", "ब्रेकिंग" to "braking", "फ्लैप" to "flap", "लिड" to "lid", "फैंस" to "fans", "कैंसिल" to "cancel", "एसओएस" to "sos", "बीम" to "beam", "एआई" to "ai", "एसएमएस" to "sms", "तार" to "cable", "बैग" to "bag", "ट्रैफ़िक" to "traffic", "मद्धम" to "dim", "उल्टे" to "ulte", "ब्राउज़र" to "browser", "सर्च" to "search", "चेसिस" to "chassis", "लाइटों" to "lights", "ऑफ़िस" to "office", "वार्निंग" to "warning", "बैकरेस्ट" to "backrest", "एक्सेप्ट" to "accept", "डिक्लाइन" to "decline", "ऑक्टेन" to "octane", "आउटलेट" to "outlet", "ऑटोमैटिक" to "automatic", "स्विच" to "switch", "पॉइंट" to "point", "वर्कशॉप" to "workshop", "मैकेनिक" to "mechanic", "गेस्ट" to "guest", "कैंप" to "camp", "पेट" to "pet", "वैले" to "valet", "सिक्योरिटी" to "security", "ड्यू" to "due", "साइज़" to "size", "बार" to "baar", "ओशन" to "ocean", "रिलैक्स" to "relax", "एवरेज" to "average", "माइलेज" to "mileage", "कम्फर्ट" to "comfort", "एंबियंट" to "ambient", "इमरजेंसी" to "emergency", "डिपर" to "dipper", "वॉइस" to "voice", "नोट" to "note", "मैप" to "map", "ट्रंक" to "trunk", "पंचर" to "puncture", "लिस्ट" to "list", "हिस्ट्री" to "history",
        "पैसेंजर" to "passenger", "किलोमीटर" to "kilometer", "मिनट" to "minute", "मिनिट" to "minute", "सनसेट" to "sunset", "साइन" to "sign", "फॉलो" to "follow", "मी" to "me", "होम" to "home", "मीटर" to "meter", "ई20" to "e20", "रुपए" to "rupees", "रुपये" to "rupees", "रुपया" to "rupees", "सर्विसिंग" to "servicing", "स्पेस" to "space", "सूटकेस" to "suitcase", "मिक्स" to "mix", "व्यू" to "view", "शेयर" to "share", "सेटिंग" to "setting", "सेटिंग्स" to "settings", "प्रोफ़ाइल" to "profile", "डीज़ल" to "diesel", "वायरिंग" to "wiring", "वॉश" to "wash", "किलोवाट" to "kilowatt", "पॉडकास्ट" to "podcast", "नंबर" to "number", "नम्बर" to "number", "मैसेज" to "message", "हीटिंग" to "heating", "टेम्परेचर" to "temperature", "बैटरी" to "battery", "ड्राइवर" to "driver", "फ्रंट" to "front", "विंडो" to "window", "सिग्नल" to "signal", "ब्लिंकर" to "blinker", "रीडिंग" to "reading", "थीम" to "theme", "नाइट" to "night", "हैंड" to "hand", "केडब्ल्यूएच" to "kwh", "सिस्टम" to "system", "एयरबैग" to "airbag", "ऐप" to "app", "ऐसी" to "aisi")
        .mapKeys { Text.fold(it.key) }

    /** "लो" is "low", unless a verb stands before it: "लिख लो", "मोड़ लो". */
    private val TAKE = setOf("लिख", "ले", "रख", "कर", "मोड़", "सुन", "उठा", "खोल", "देख", "बना", "लगा", "बदल", "पढ़", "चला", "निकाल", "जान", "मान", "याद", "अंदर", "हवा", "पानी", "मैं").map { Text.fold(it) }.toSet()
    private val LOW = Text.fold("लो")

    private val NUM_EN = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ').withIndex().associate { it.value to it.index } +
        "twenty thirty forty fifty sixty seventy eighty ninety".split(' ').withIndex().associate { it.value to (it.index + 2) * 10 }
    private val NUM_HI: Map<String, Int> = buildMap {
        ("1 ek 2 do 3 teen 4 chaar 5 paanch 6 chhe 6 chhah 7 saat 9 nau 10 das 19 unnees 20 bees 21 ikkees 22 baees 23 tees_ 23 teyis 24 chaubees 25 pachchees 25 pachees " +
            "26 chhabbees 27 sattaees 28 atthaees 29 unatees 30 tees 31 ikattees 32 battees 33 taintees 34 chauntees 35 paintees 36 chhattees 37 saintees 38 adtees 39 untalees 40 chaalees 45 paintalees 50 pachaas 55 pachpan 60 saath 65 painsath 70 sattar 75 pachhattar 80 assi 85 pachaasi 90 nabbe 95 pachaanve 98 atthaanve 100 sau")
            .split(' ').chunked(2).forEach { (n, w) -> put(key(w), n.toInt()) }
        mapOf("पाँच" to 5, "छह" to 6, "छः" to 6, "तेईस" to 23, "बाईस" to 22, "सत्ताईस" to 27, "अट्ठाईस" to 28, "साठ" to 60, "सात" to 7, "पच्चीस" to 25, "पैंतीस" to 35, "सत्तर" to 70, "पचास" to 50, "दस" to 10, "नौ" to 9).forEach { (w, n) -> put(key(w), n) }
    }
    private val EXACT_HI = mapOf("साठ" to 60, "सात" to 7, "saath" to 60, "saat" to 7, "sath" to 60, "दो" to 2, "do" to 2, "एक" to 1, "ek" to 1, "aath" to 8, "ath" to 8, "आठ" to 8, "gyarah" to 11, "gyaarah" to 11, "ग्यारह" to 11, "barah" to 12, "baarah" to 12, "बारह" to 12, "terah" to 13, "तेरह" to 13, "chaudah" to 14, "चौदह" to 14, "pandrah" to 15, "pandhra" to 15, "pandra" to 15, "पंद्रह" to 15, "पन्द्रह" to 15, "solah" to 16, "सोलह" to 16, "satrah" to 17, "सत्रह" to 17, "atharah" to 18, "athaarah" to 18, "अठारह" to 18).mapKeys { Text.fold(it.key) }

    /** The sound of a word: the same for both scripts and for most ways of typing it. */
    fun key(w: String): String = keys[w] ?: sounding(w).also { if (keys.size < 8000) keys[w] = it }
    private fun sounding(w: String): String {
        if (w.any(Char::isDigit)) return w
        val k = Text.phoneticKey(if (Text.hasDevanagari(w)) SPELT[Text.fold(w)] ?: Text.hinglish(w) else w).replace(Regex("rh$"), "r")
        return if (w == "off") w else if (k.length > 3) k.replace("aie", "ae").replace(Regex("(?<=[aeiou])n$"), "") else k
    }

    /** The words of a sentence, loan words in English letters, without signs. */
    fun split(text: String, loans: Boolean = true): List<String> = Text.fold(text).replace('’', '\'').replace(Regex("(\\d)\\s*%"), "$1 percent").replace(Regex("(\\d)\\s*°\\s*c?"), "$1 degree").replace(Regex("(?<=\\d),(?=\\d{3})"), "")
        .replace(Regex("(\\d)\\s*(am|pm|a|amps?|kw|kwh|km|degrees?|percent|litres?|fm)\\b"), "$1 $2").replace(Regex("(?<=\\d)[:.](?=\\d)"), "\u0001").replace(Regex("[-–]"), " ").replace(Regex("[^\\p{L}\\p{M}\\d'/\u0001 ]"), " ").replace('\u0001', '.')
        .split(' ').filter { it.isNotBlank() && it != "'" && it != "/" }.let { l -> if (!loans) l else l.mapIndexed { i, w -> if (w == LOW && l.getOrNull(i - 1) !in TAKE && i > 0) "low" else w } }.map { w -> if (w == "taar") "cable" else if (loans && Text.hasDevanagari(w)) MORE[w] ?: Loanwords.english(w) ?: w else w }

    private val exact = HashMap<String, String>(); private val sounds = HashMap<String, String>()
    private val LONGEST = 7
    /** Hindi words of different meanings that sound alike; the first one wins. For the tests. */
    internal val alike = ArrayList<String>()
    init {
        fun rows(t: String) = t.trim().lines().map { it.substringBefore(" = ").trim() to it.substringAfter(" = ").split(',').map(String::trim) }
        for ((c, l) in rows(EN)) for (p in l) exact[Text.fold(p)] = c
        for ((c, l) in rows(HI)) for (p0 in l) { val p = Text.fold(p0); exact.putIfAbsent(p, c); val k = p.split(' ').joinToString(" ", transform = ::key); val was = sounds.putIfAbsent(k, c); if (was != null && was != c) alike += "$p: $was, not $c" }
        // Which one "aage" and "peeche" mean is for the rule to say: a place first.
        exact["aage"] = "front"; sounds[key("aage")] = "front"
    }

    /** The numbers in [w] from [i]: how much, and how many words it took. */
    private fun number(w: List<String>, i: Int): Pair<Float, Int>? {
        fun small(j: Int): Int? { val x = w.getOrNull(j) ?: return null; return NUM_EN[x] ?: if (x in EXACT_HI) EXACT_HI[x] else if (x.length < 3 && !Text.hasDevanagari(x)) null else NUM_HI[key(x)]?.takeIf { x !in exact } }
        val x = w[i]
        x.toFloatOrNull()?.let { v -> var n = 1; var r: Float = v
            if (w.getOrNull(i + 1) == "and" && w.getOrNull(i + 2) == "a" && w.getOrNull(i + 3) == "half") { r += .5f; n = 4 } else if (w.getOrNull(i + 1) == "point") small(i + 2)?.let { r += it / 10f; n = 3 }
            return r to n }
        when (key(x)) { key("saadhe"), key("साढ़े") -> return (w.getOrNull(i + 1)?.toFloatOrNull() ?: small(i + 1)?.toFloat())?.let { it + .5f to 2 }; key("dedh"), key("डेढ़") -> return 1.5f to 1 }
        if (x == "dhaai" || x == "dhai" || x == "ढाई") return 2.5f to 1
        // "Kar do", "khol do": give, not two. Two when something is set to it.
        if (x == "do" || x == "दो" || x == "ek" || x == "एक") { val a = w.getOrNull(i + 1)?.let(::key); val b = w.getOrNull(i - 1)?.let(::key)
            val counted = a in TAKES || b in TAKEN; if (!counted) return null
            if ((x == "do" || x == "दो") && b in GIVE) return null }
        if ((x == "saath" || x == "sath" || x == "साथ") && w.getOrNull(i - 1)?.let(::key) == "ke") return null
        var v = small(i) ?: if (x == "hundred") return 100f to 1 else return null; var n = 1
        if (x in NUM_EN && v >= 20 && v % 10 == 0) small(i + 1)?.takeIf { it in 1..9 && w[i + 1] in NUM_EN }?.let { v += it; n++ }
        if (v in 1..9 && w.getOrNull(i + n)?.let { it == "hundred" || key(it) == key("sau") } == true) { v *= 100; n++; if (w.getOrNull(i + n) == "and") n++; if (i + n < w.size) number(w, i + n)?.let { (r, k) -> if (r < 100) { v += r.toInt(); n += k } } }
        var r = v.toFloat()
        if (w.getOrNull(i + n) == "and" && w.getOrNull(i + n + 1) == "a" && w.getOrNull(i + n + 2) == "half") { r += .5f; n += 3 } else if (w.getOrNull(i + n) == "point") small(i + n + 1)?.let { r += it / 10f; n += 2 }
        return r to n
    }
    private val LEVEL_WORDS = setOf("level", "speed", "number")
    private val TAKES = setOf("sau", "सौ", "degree", "percent", "number", "level", "pe", "par", "पर", "kar", "karo", "कर", "करो", "ampere", "baje", "बजे").map(::key).toSet()
    private val TAKEN = setOf("pankha", "पंखा", "blower", "speed", "level", "memory", "fan", "heating", "ventilation", "cooling", "number", "fan").map(::key).toSet()
    private val GIVE = setOf("kar", "khol", "laga", "chala", "de", "rakh", "badha", "ghata", "bana", "hata", "bata", "jala", "कर", "खोल", "लगा", "चला", "रख", "बढ़ा", "घटा", "बना", "हटा", "बता", "जला").map(::key).toSet()

    /** [w] with its numbers taken together: each number, or null for another word, and where it starts. Long ones (phone numbers) stay as written. */
    fun numbers(w: List<String>): List<Pair<Float?, Int>> { val out = ArrayList<Pair<Float?, Int>>(); var i = 0
        while (i < w.size) { val n = if (w[i].length > 6 && w[i].all(Char::isDigit)) null else number(w, i); out += (n?.first to i); i += n?.second ?: 1 }
        return out }

    /** Every word's meaning, fillers left out; null when a word is unknown. [loose]: unknown words come as "?word" instead. */
    fun read(text: String, loose: Boolean = false): List<W>? {
        val w = split(text); if (w.isEmpty() || w.size > 22) return null
        val out = ArrayList<W>(); var i = 0
        loop@ while (i < w.size) {
            for (len in minOf(LONGEST, w.size - i) downTo 2) {
                val p = w.subList(i, i + len); val c = exact[p.joinToString(" ")] ?: sounds[p.joinToString(" ", transform = ::key)]
                if (c != null) { for (x in c.split(' ')) if (x != "_") out += W(x); i += len; continue@loop }
            }
            val num = number(w, i)
            if (num != null) { val (v, n) = num; out += W("n", v, w.getOrNull(i - 1) == "to" || w.getOrNull(i - 2) == "to" && w[i - 1] in LEVEL_WORDS || w.getOrNull(i + n).let { it == "tak" || it == "तक" } || w.getOrNull(i + n + 1).let { it == "tak" || it == "तक" }); i += n; if (w.getOrNull(i).let { it == "tak" || it == "तक" }) i++; continue@loop }
            val x = w[i]; val c = exact[x] ?: sounds[key(x)]?.takeIf { x.length > 2 || Text.hasDevanagari(x) }
            if (c == null) { if (x == "tak" || x == "तक") { i++; continue }; if (!loose) return null; out += W("?$x") } else c.split(' ').forEach { if (it != "_") out += W(it) }
            i++
        }
        // "All doors closed?": asked. "Can you open my window?" is not.
        if (text.trimEnd().endsWith('?') && w[0] !in MAY) out += W("state")
        return out
    }
    private val MAY = setOf("can", "could", "will", "would", "please")
}
