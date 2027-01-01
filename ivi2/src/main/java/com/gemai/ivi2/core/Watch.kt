package com.gemai.ivi2.core

import com.gemai.gemcar.CarAlert
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.Rider
import com.gemai.gemcar.Weather
import com.gemai.gemcar.WindowPos
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.Reply
import com.gemai.gemvoice.Volts
import com.gemai.gemvoice.nlu.Text
import kotlin.math.roundToInt

/**
 * Gem speaks first: it keeps an eye on the car and says something when it matters (a belt, a door, rain, misted glass, a
 * tyre, speed, a long drive, somebody left in the back). Where it can help it offers to, and a "yes" is enough.
 * [Eyes] holds the rules and knows nothing of the screen; this class gives it the car and says what it finds.
 */
class Watch(private val ivi: Ivi) {
    enum class What(val title: String, val hint: String) {
        CAR("Car faults", "What the car itself reports, such as an engine too hot"),
        LEFT("Child or pet left behind", "When you lock the car and walk away"),
        BELT("Seat belts", "When somebody isn't buckled up"),
        OPEN("Open doors", "Doors, boot, bonnet or flap when you drive off"),
        MIST("Misted glass", "Offers to clear the windscreen"),
        RAIN("Rain", "When a window or the sunroof is open"),
        TYRE("Tyre pressure", "Which tyre is low, and where to go"),
        SPEED("Too fast", "Above the speed you choose"),
        BREAK("Long drives", "A tea break after two hours"),
        ROUTE("Enough for the route", "When battery or fuel won't last to the end"),
        ENERGY("Low battery or fuel", "Offers to find a charger or a pump"),
        CHARGED("Charging finished", "When the battery is as full as you want it"),
    }
    /** What must be fitted for it; a car without the sensor says nothing. */
    private fun fitted(w: What) = when (w) { What.LEFT -> "cabin_sensor"; What.BELT -> "belts"; What.MIST, What.RAIN -> "rain_sensor"; What.TYRE -> "tpms"; else -> null }?.let { ivi.garage.has(it) } ?: true
    fun offered(): List<What> = What.entries.filter { fitted(it) && (it != What.CHARGED || ivi.garage.electric) }
    /** What a "yes" does. */
    enum class Act { CLOSE_OPEN, CLOSE_GLASS, DEMIST, TYRE_SHOP, TEA, REFILL }
    class Sight(val what: What, val en: String, val hi: String, val act: Act? = null, val shot: Shot? = null, val alert: CarAlert? = null)

    val eyes = Eyes({ ivi.option("watch", true) && ivi.option("watch." + it.name, true) && fitted(it) }, { ivi.people.current?.takeIf { n -> n != People.GUEST && n != People.VALET } }, { ivi.limit }, { ivi.m.pref("pressureUnit") == "PSI" })
    private var offer: Sight? = null; private var offeredAt = 0L
    /** Gem switched these on to clear the glass and switches them off again once it is clear. */
    private var frontByGem = false; private var rearByGem = false
    private val clock get() = android.os.SystemClock.elapsedRealtime()

    /** Call a few times a second. */
    fun look() {
        val m = ivi.m; val c = m.vehicle.state.value; val t = clock
        clear(c)
        val s = eyes.see(c, t, ivi.maps.km) ?: return
        val urgent = s.what == What.LEFT; val grave = s.alert != null && s.alert < CarAlert.ABS
        if (Calls.live.isNotEmpty() || m.sosAt != null || !urgent && !grave && (ivi.typing != null || ivi.busy) || !m.voice.free) return
        if (!m.voice.speakerOn) { eyes.said(s, t); ivi.tell(s.en); shown(s); return }
        if (urgent) { help(c); if (m.volume < 60) m.setVol(60) }
        val choices = s.act?.let { a -> listOf(Reply.Choice(YES.getValue(a).first, YES.getValue(a).second, "yes"), Reply.Choice("No", "नहीं", "no")) }.orEmpty()
        if (!m.voice.announce(s.en, s.hi, listenAfter = s.act != null && ivi.micAllowed(), soft = true, choices = choices)) return
        eyes.said(s, t); offer = s.takeIf { it.act != null }; offeredAt = t; shown(s)
    }
    private fun shown(s: Sight) { s.shot?.let { ivi.glance(it, if (s.act == null) 7000 else 14_000) } }

    /** Nobody stays behind in a hot, locked car: air on, and a child's doors open. */
    private fun help(c: CarState) {
        val v = ivi.m.vehicle; v.setClimateOn(true); v.setAc(true)
        if (c.comfort.rider == Rider.CHILD) v.setLocked(false) else { v.setTemperature(com.gemai.gemcar.Zone.DRIVER, 22f); v.setTemperature(com.gemai.gemcar.Zone.PASSENGER, 22f) }
        ivi.m.syncCar(); ivi.flash(show = false)
    }
    private fun clear(c: CarState) {
        val v = ivi.m.vehicle
        if (frontByGem && c.weather.fogFront <= .01f) { frontByGem = false; if (c.climate.frontDefrost) v.setFrontDefrost(false); ivi.m.syncCar(); if (!rearByGem) ivi.tell("The glass is clear again") }
        if (rearByGem && c.weather.fogRear <= .01f) { rearByGem = false; if (c.climate.rearDefrost) v.setRearDefrost(false); ivi.m.syncCar(); if (!frontByGem) ivi.tell("The glass is clear again") }
    }

    /** This answers what Gem has just offered. */
    fun waitsFor(text: String) = offer?.let { heard(text, it.act!!) != null } == true

    /** "Yes", "haan band kar do", "no" after something Gem offered; null when it isn't about that. */
    fun answer(text: String): Reply? {
        val s = offer ?: return null
        if (clock - offeredAt > 40_000) { offer = null; return null }
        val a = heard(text, s.act!!) ?: run { offer = null; return null }
        offer = null
        fun r(en: String, hi: String, kind: Kind = Kind.ACTION, screen: String? = null) = Reply(en, hi, lang = Talk.lang(text).let { if (text.trim().contains(' ')) it else ivi.m.voice.speaks }, kind = kind, intent = "watch", screen = screen)
        if (!a) { eyes.no(s.what); return r("Okay.", "ठीक है।", Kind.CHAT) }
        val m = ivi.m; val v = m.vehicle; val c = v.state.value
        return when (s.act) {
            Act.CLOSE_OPEN -> { c.body.openDoors.forEach { v.setDoorOpen(it, false) }; if (c.body.trunkOpen) v.setTrunkOpen(false); if (c.body.bonnetOpen) v.setBonnetOpen(false); if (c.body.frunkOpen) v.setFrunkOpen(false); if (c.body.fuelFlapOpen) v.setFuelFlapOpen(false); if (c.body.chargePortOpen) v.setChargePortOpen(false); r("Closed. Have a good drive.", "बंद कर दिया। आराम से चलिए।") }
            Act.CLOSE_GLASS -> { v.setWindow(null, 0f); if (c.body.sunroofOpen) v.setSunroofOpen(false); r("Closed, everyone stays dry.", "बंद कर दिया, अब कोई नहीं भीगेगा।") }
            Act.DEMIST -> { if (c.weather.fogFront > .05f && !c.climate.frontDefrost) { v.setFrontDefrost(true); frontByGem = true }; if (c.weather.fogRear > .05f && !c.climate.rearDefrost) { v.setRearDefrost(true); rearByGem = true }
                if (!c.climate.on) v.setClimateOn(true); r("Clearing the glass now.", "शीशा साफ़ कर रही हूँ।") }
            Act.TYRE_SHOP -> if (ivi.maps.nearby("tyre shop")) r("Here are tyre shops nearby. Drive gently until then.", "पास की टायर की दुकानें ये रहीं। तब तक आराम से चलिए।", screen = "map") else r("I can't open the map here. Please have the tyre checked soon.", "यहाँ मैप नहीं खुल रहा। टायर जल्दी दिखा लीजिए।", Kind.UNSUPPORTED)
            Act.TEA -> if (ivi.maps.nearby("tea and coffee")) r("Here are places for a tea nearby.", "पास में चाय की जगहें ये रहीं।", screen = "map") else r("I can't open the map here, but do take a break soon.", "यहाँ मैप नहीं खुल रहा, पर थोड़ा रुक ज़रूर लीजिए।", Kind.UNSUPPORTED)
            Act.REFILL -> if (ivi.maps.nearby(if (c.energy.fuel) "petrol pump" else Ivi.CHARGERS)) (if (c.energy.fuel) r("Here are petrol pumps nearby.", "पास के पेट्रोल पंप ये रहे।", screen = "map") else r("Here are chargers nearby.", "पास के चार्जर ये रहे।", screen = "map")) else r("I can't open the map here. Please " + (if (c.energy.fuel) "fill up" else "charge") + " soon.", "यहाँ मैप नहीं खुल रहा। जल्द " + (if (c.energy.fuel) "पेट्रोल भरवा लीजिए।" else "चार्ज कर लीजिए।"), Kind.UNSUPPORTED)
            null -> null
        }
    }

    companion object {
        private val YES = mapOf(Act.CLOSE_OPEN to ("Close" to "बंद करो"), Act.CLOSE_GLASS to ("Close" to "बंद करो"), Act.DEMIST to ("Clear it" to "साफ़ करो"), Act.TYRE_SHOP to ("Find one" to "ढूँढो"), Act.TEA to ("Find a place" to "ढूँढो"), Act.REFILL to ("Find one" to "ढूँढो"))
        private fun re(s: String) = Regex(Text.pattern(s), RegexOption.IGNORE_CASE)
        private val SAYS_YES = re("^(?:yes|yeah|yep|yup|ya|ok|okay|sure|please|please do|do it|go ahead|of course|haan?|ha|haa|haanji|ji|ji haan?|theek hai|thik hai|kar do|kar de|karo|kardo)\\b|^(?:हाँ|हां|हा|जी|ठीक है|कर दो|करो|कर दीजिए|ओके|यस)(?=\\s|$)")
        private val SAYS_NO = re("\\b(?:no|nope|nah|don'?t|do not|not now|later|leave it|never ?mind|nahi+n?|nai|mat|rehne do|baad mein|chhodo|chodo)\\b|नहीं|नही|मत|रहने दो|बाद में|छोड़ो")
        private val ALSO = mapOf(
            Act.CLOSE_OPEN to re("\\b(?:close|shut|band|bandh)\\b|बंद"), Act.CLOSE_GLASS to re("\\b(?:close|shut|band|bandh)\\b|बंद"), Act.DEMIST to re("\\b(?:clear|clean|saaf|defrost|defog|demist)\\b|साफ|डिफ्रॉस्ट|डीफॉग"),
            Act.TYRE_SHOP to re("\\b(?:find|show|search|dhoondh?o|dhundh?o|dikhao|le chalo)\\b|ढूँढ|ढूंढ|दिखा|ले चलो"), Act.TEA to re("\\b(?:find|show|search|dhoondh?o|dhundh?o|dikhao|le chalo|chai|tea)\\b|ढूँढ|ढूंढ|दिखा|ले चलो|चाय"),
            Act.REFILL to re("\\b(?:find|show|search|dhoondh?o|dhundh?o|dikhao|le chalo|charger|pump)\\b|ढूँढ|ढूंढ|दिखा|ले चलो|चार्जर|पंप"))
        /** true: yes. false: no. null: something else was said. */
        fun heard(text: String, act: Act): Boolean? {
            val t = Talk.plain(text); val n = t.split(' ').size
            return when { n > 8 -> null; SAYS_NO.containsMatchIn(t) -> false; ALSO.getValue(act).containsMatchIn(t) && n <= 6 -> true
                // "Haan, gaana bajao" is a yes to nothing: the rest is another wish.
                SAYS_YES.containsMatchIn(t) && n <= 4 -> true; else -> null }
        }
        val PLACES = mapOf(WindowPos.FRONT_LEFT to ("driver's" to "ड्राइवर का"), WindowPos.FRONT_RIGHT to ("front passenger's" to "आगे के यात्री का"), WindowPos.REAR_LEFT to ("rear left" to "पीछे का बायाँ"), WindowPos.REAR_RIGHT to ("rear right" to "पीछे का दायाँ"))
        private val SEATS = listOf("driver" to "ड्राइवर", "front passenger" to "आगे का यात्री", "rear left" to "पीछे बाएँ", "rear middle" to "पीछे बीच में", "rear right" to "पीछे दाएँ")
        private val COUNT = listOf("No", "One", "Two", "Three", "Four", "Five"); private val COUNT_HI = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच")
        private fun and(l: List<String>, w: String) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " $w " + l.last()
    }

    /** The rules: what is worth saying about a car in this state, at this time. [see] proposes, [said] records that it was spoken. */
    class Eyes(private val on: (What) -> Boolean, private val name: () -> String?, private val limit: () -> Int, private val psi: () -> Boolean = { false }) {
        private class Case { var since = -1L; var said = 0; var at = NEVER; var no = false }
        private val cases = What.entries.associateWith { Case() }
        private var thanks = false

        fun said(s: Sight, t: Long) { val k = cases.getValue(s.what); if (s === thank) { thank = null; return }; if (s.alert != null) { told += s.alert; k.since = -1; return }; k.said++; k.at = t }
        /** Faults that were spoken about, until they have passed. */
        private val told = HashSet<CarAlert>()
        /** The driver doesn't want it: not again until it has passed and come back. */
        fun no(w: What) { cases.getValue(w).no = true }
        private var thank: Sight? = null; private var thankAt = 0L

        /** [settle]: how long it must be so. [again]: the pauses before saying it once more. [rest]: the least time between two occasions. */
        private fun due(w: What, holds: Boolean, t: Long, settle: Long, vararg again: Long, rest: Long = 8000): Boolean {
            val k = cases.getValue(w)
            if (!holds) { k.since = -1; k.said = 0; k.no = false; return false }
            if (k.since < 0) k.since = t
            if (!on(w) || k.no || t - k.since < settle) return false
            return if (k.said == 0) t - k.at >= rest else k.said <= again.size && t - k.at >= again[k.said - 1]
        }

        fun see(c: CarState, t: Long, km: Int? = null): Sight? {
            val me = name(); val driving = c.speedKmh > 0; val away = !c.comfort.occupied[0]
            val left = c.comfort.rider != Rider.NONE && c.parked && away && (c.body.locked || cases.getValue(What.LEFT).said > 0)
            val belts = c.comfort.occupied.indices.filter { c.comfort.occupied[it] && !c.comfort.belted[it] }
            val beltWas = cases.getValue(What.BELT).said
            if (beltWas > 0 && belts.isEmpty() && driving && !thanks) { thanks = true; thankAt = t; thank = Sight(What.BELT, if (me != null) "Thank you, $me." else "Thank you.", if (me != null) "धन्यवाद, $me।" else "धन्यवाद।", shot = Shot.BELTS) }
            if (belts.isNotEmpty()) thanks = false
            if (thank != null && t - thankAt > 12_000) thank = null
            val open = c.body.openDoors.sortedBy { it.ordinal }.map { PLACES.getValue(it).let { (e, h) -> "$e door" to "$h दरवाज़ा" } } + listOfNotNull(("boot" to "डिक्की").takeIf { c.body.trunkOpen }, ("bonnet" to "बोनट").takeIf { c.body.bonnetOpen }, ("front boot" to "आगे की डिक्की").takeIf { c.body.frunkOpen }, ("fuel flap" to "पेट्रोल का ढक्कन").takeIf { c.body.fuelFlapOpen }, ("charge port" to "चार्ज पोर्ट").takeIf { c.body.chargePortOpen && !c.energy.plugged })
            val glass = WindowPos.entries.filter { c.windows.of(it) > 0f }.map { PLACES.getValue(it).let { (e, h) -> "$e window" to h.replace(" का ", " की ").replace("ड्राइवर का", "ड्राइवर की").replace("यात्री का", "यात्री की").replace("बायाँ", "बाईं").replace("दायाँ", "दाईं") + " खिड़की" } }
            val front = c.weather.fogFront >= Weather.FOGGED && !c.climate.frontDefrost && !(c.climate.on && c.comfort.airWindshield); val rear = c.weather.fogRear >= Weather.FOGGED && !c.climate.rearDefrost
            val fast = c.speedKmh > limit() + (if (cases.getValue(What.SPEED).since >= 0) -3 else 2)

            val low = c.energy.batteryPct <= LOW && !c.energy.plugged && !away && (driving || c.gear != Gear.P)

            // Every rule is asked every time, so that each one notices when its own matter is over.
            told.retainAll(c.alerts); val alert = c.alerts.sorted().firstOrNull { it.en != null && it !in told }
            val now = mapOf(
                What.CAR to due(What.CAR, alert != null, t, 800, rest = 0),
                What.LEFT to due(What.LEFT, left, t, 900, 12_000, 12_000, 15_000, 20_000, 30_000, 60_000),
                What.BELT to due(What.BELT, belts.isNotEmpty() && c.speedKmh >= 5, t, 1200, 25_000, 60_000),
                What.OPEN to due(What.OPEN, open.isNotEmpty() && (c.gear != Gear.P || driving), t, 700, 30_000, 60_000),
                What.MIST to due(What.MIST, (front || rear) && !away, t, 1500, 120_000),
                What.RAIN to due(What.RAIN, c.weather.rain > 0 && (glass.isNotEmpty() || c.body.sunroofOpen), t, 1200, 90_000),
                What.TYRE to due(What.TYRE, c.tyres.low && !away, t, 1500, 1_200_000),
                What.SPEED to due(What.SPEED, fast, t, 2500, 60_000, 120_000, rest = 45_000),
                What.BREAK to due(What.BREAK, c.trip.sinceBreak >= 7200f && driving, t, 1500, 3_600_000),
                What.ROUTE to due(What.ROUTE, km != null && driving && !low && Volts.after(c, km) < 5, t, 4000, 1_800_000),
                What.ENERGY to due(What.ENERGY, low, t, 1500, 1_200_000),
                What.CHARGED to due(What.CHARGED, c.energy.plugged && !c.energy.charging && c.energy.batteryPct >= c.energy.chargeLimit - .05f && !away, t, 900),
            )
            val w = What.entries.firstOrNull { now.getValue(it) } ?: return thank
            val nth = cases.getValue(w).said
            return when (w) {
                What.CAR -> Sight(w, alert!!.en!!, alert.hi!!, Act.TEA.takeIf { alert == CarAlert.TIRED }, alert = alert)
                What.LEFT -> if (c.comfort.rider == Rider.CHILD) Sight(w, "Wait! There's still a child in the back. The car is unlocked and the air is on.", "रुकिए! पीछे की सीट पर बच्चा है। गाड़ी अनलॉक है और एसी चालू है।", shot = Shot.BELTS)
                    else if (nth == 0) Sight(w, "Your pet is still in the car. I'll keep it cool at 22 degrees until you're back.", "आपका पालतू अभी गाड़ी में है। आपके आने तक अंदर 22 डिग्री रखूँगी।", shot = Shot.BELTS) else null
                What.BELT -> belts(belts, me, nth)
                What.OPEN -> { val one = open.size == 1; val names = and(open.map { it.first }, "and the")
                    val only = open.first().second
                    Sight(w, "The $names ${if (one) "is" else "are"} still open. Shall I close ${if (one) "it" else "them"}?", if (one) "$only अभी ${if ("डिक्की" in only) "खुली" else "खुला"} है। बंद कर दूँ?" else "${and(open.map { it.second }, "और")} खुले हैं। बंद कर दूँ?", Act.CLOSE_OPEN,
                        if (c.body.openDoors.isNotEmpty()) Shot.TOP else if (c.body.trunkOpen) Shot.REAR else if (c.body.bonnetOpen || c.body.frunkOpen) Shot.BONNET else Shot.FUEL) }
                What.MIST -> if (front) Sight(w, "The windscreen is misting up. Shall I clear it?", "सामने का शीशा धुंधला हो रहा है। साफ़ कर दूँ?", Act.DEMIST, Shot.CABIN) else Sight(w, "The rear window is misted. Shall I clear it?", "पीछे का शीशा धुंधला है। साफ़ कर दूँ?", Act.DEMIST, Shot.REAR)
                What.RAIN -> { val roof = c.body.sunroofOpen; val one = glass.size + (if (roof) 1 else 0) == 1
                    val en = when { glass.isEmpty() -> "the sunroof is open"; one -> "the ${glass[0].first} is open"; roof -> "the sunroof and ${if (glass.size == 1) "a window are" else "the windows are"} open"; else -> "the windows are open" }
                    val hi = when { glass.isEmpty() -> "सनरूफ खुला है"; one -> "${glass[0].second} खुली है"; roof -> "सनरूफ और खिड़कियाँ खुली हैं"; else -> "खिड़कियाँ खुली हैं" }
                    Sight(w, "It's raining and $en. Shall I close ${if (one) "it" else "them"}?", "बारिश हो रही है और $hi। बंद कर दूँ?", Act.CLOSE_GLASS, if (glass.isEmpty()) Shot.TOP else if (c.windows.fl > 0 || c.windows.rr > 0) Shot.WR else Shot.WL) }
                What.TYRE -> { val y = c.tyres; val (v, n) = listOf(y.fl to ("front left" to "आगे के बाएँ"), y.fr to ("front right" to "आगे के दाएँ"), y.rl to ("rear left" to "पीछे के बाएँ"), y.rr to ("rear right" to "पीछे के दाएँ")).minBy { it.first }
                    val p = if (psi()) "${Math.round(v * 14.5038f)} psi" to "${Math.round(v * 14.5038f)} पीएसआई" else "%.1f".format(java.util.Locale.US, v).let { "$it bar" to "$it बार" }
                    Sight(w, "The ${n.first} tyre is low, at ${p.first}. Shall I find a tyre shop nearby?", "${n.second} टायर में हवा कम है, ${p.second}। पास में टायर की दुकान ढूँढूँ?", Act.TYRE_SHOP, Shot.TOP) }
                What.SPEED -> Sight(w, if (nth == 0) "You're above ${limit()}${me?.let { ", $it" }.orEmpty()}. A little slower, please." else "Still above ${limit()}. Please take it easy.", if (nth == 0) "रफ़्तार ${limit()} से ऊपर है। थोड़ा धीरे चलिए।" else "रफ़्तार अभी भी ${limit()} से ऊपर है। आराम से चलिए।")
                What.BREAK -> { val h = (c.trip.sinceBreak / 3600).toInt().coerceIn(2, 5); Sight(w, "You've been driving for ${COUNT[h].lowercase()} hours. How about a tea break? I can find a place nearby.", "${COUNT_HI[h]} घंटे से गाड़ी चल रही है। चाय के लिए रुकें? पास में कोई जगह ढूँढूँ?", Act.TEA) }
                What.ROUTE -> { val r = c.energy.rangeKm; if (c.energy.fuel) Sight(w, "It's $km kilometres to go, and the fuel lasts for about $r. Shall I find a petrol pump?", "अभी $km किलोमीटर बाकी हैं और पेट्रोल लगभग $r किलोमीटर का है। पेट्रोल पंप ढूँढूँ?", Act.REFILL, Shot.FUEL)
                    else Sight(w, "It's $km kilometres to go, and the battery lasts for about $r. Shall I find a charger?", "अभी $km किलोमीटर बाकी हैं और बैटरी लगभग $r किलोमीटर चलेगी। चार्जर ढूँढूँ?", Act.REFILL, Shot.PACK) }
                What.ENERGY -> { val p = c.energy.batteryPct.toInt(); val r = c.energy.rangeKm; if (c.energy.fuel) Sight(w, "The fuel is low, enough for about $r kilometres. Shall I find a petrol pump?", "पेट्रोल कम है, लगभग $r किलोमीटर का। पेट्रोल पंप ढूँढूँ?", Act.REFILL, Shot.FUEL)
                    else Sight(w, "The battery is at $p percent, about $r kilometres. Shall I find a charger?", "बैटरी $p प्रतिशत है, लगभग $r किलोमीटर। चार्जर ढूँढूँ?", Act.REFILL, Shot.PACK) }
                What.CHARGED -> Sight(w, "Charging is finished: ${c.energy.batteryPct.roundToInt()} percent, about ${c.energy.rangeKm} kilometres.", "चार्जिंग पूरी हो गई: ${c.energy.batteryPct.roundToInt()} प्रतिशत, लगभग ${c.energy.rangeKm} किलोमीटर।", shot = Shot.FUEL)
            }
        }

        private fun belts(l: List<Int>, me: String?, nth: Int): Sight {
            val w = What.BELT
            if (l.size > 1) return Sight(w, "${COUNT[l.size]} seat belts are ${if (nth > 0) "still " else ""}open: ${and(l.map { SEATS[it].first }, "and")}. Please buckle up.", "${COUNT_HI[l.size]} सीट बेल्ट ${if (nth > 0) "अभी भी " else ""}खुली हैं: ${and(l.map { SEATS[it].second }, "और")}। कृपया लगा लीजिए।", shot = Shot.BELTS)
            return when (val i = l[0]) {
                0 -> if (nth == 0) Sight(w, (me?.let { "$it, please" } ?: "Please") + " put on your seat belt.", (me?.let { "$it, " } ?: "") + "कृपया सीट बेल्ट लगा लीजिए।", shot = Shot.BELTS)
                    else Sight(w, (me?.let { "$it, your" } ?: "Your") + " seat belt is still open. Please put it on, for your safety.", (me?.let { "$it, " } ?: "") + "सीट बेल्ट अभी भी खुली है। अपनी सुरक्षा के लिए लगा लीजिए।", shot = Shot.BELTS)
                1 -> Sight(w, "The front passenger isn't buckled up yet. Please put on your seat belt.", "आगे बैठे यात्री, कृपया सीट बेल्ट लगा लीजिए।", shot = Shot.BELTS)
                else -> Sight(w, "The seat belt at the ${SEATS[i].first} is ${if (nth > 0) "still " else ""}open. Please buckle up.", "${SEATS[i].second} सीट बेल्ट खुली है। कृपया लगा लीजिए।", shot = Shot.BELTS)
            }
        }
        private companion object { const val NEVER = Long.MIN_VALUE / 2; /** Percent of battery or tank at which it's time to look for more. */ const val LOW = 15f }
    }
}
