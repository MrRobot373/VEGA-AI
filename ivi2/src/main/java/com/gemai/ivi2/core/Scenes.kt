package com.gemai.ivi2.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Rider
import com.gemai.gemcar.Turn
import com.gemai.gemcar.Zone
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.Reply
import com.gemai.ivi2.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** The lamps of the picture at one moment, 0 (out) .. 1. [night]: how dark it is around the car. [mood] below 0: as the car has it. */
class Lamps { var night = 0f; var drl = 0f; var low = 0f; var high = 0f; var fog = 0f; var left = 0f; var right = 0f; var tail = 0f; var mood = -1f }
/** A course of light over [length] seconds. */
class Course(val length: Float, val at: (Float, Lamps) -> Unit)

/** Several things that belong together, from one sentence or one event: getting in, leaving, a nap, a light show. */
class Scenes(private val ivi: Ivi) {
    enum class Play { ARRIVE, LEAVE, NAP, SHOW }
    /** What is on now; the panels make room for it. */
    var play by mutableStateOf<Play?>(null); private set
    var course by mutableStateOf<Course?>(null); private set
    /** The words of the scene, over the picture. */
    var title by mutableStateOf(""); private set
    var line by mutableStateOf(""); private set
    class Nap(val began: Long, val until: Long, internal val before: CarState, internal val moodLevel: Float, internal val volume: Int, internal val played: Boolean, internal val cabin: Any?)
    var nap by mutableStateOf<Nap?>(null); private set
    private var job: Job? = null
    private val m get() = ivi.m; private val v get() = m.vehicle
    private val me get() = ivi.people.current?.takeIf { it != People.GUEST && it != People.VALET }
    private fun now() = System.currentTimeMillis()
    private fun run(p: Play, block: suspend () -> Unit) { job?.cancel(); play = p; job = ivi.run { block() } }
    private fun over() { play = null; course = null; title = ""; line = "" }

    // ------------------------------------------------------------------ getting in and leaving

    /** The car wakes: indicators blink, the lamps come up, the mirrors open, the cabin glows. */
    fun arrive(top: String, main: String) {
        val mirrors = m.flag("foldMirrors"); val lit = v.state.value.mood.on
        title = main; line = top
        run(Play.ARRIVE) {
            ivi.tab = Tab.CAR; ivi.shot = Shot.FRONT; course = ARRIVE; delay(900)
            if (mirrors) m.changeSetting("foldMirrors", false)
            delay(2500); ivi.shot = Shot.CABIN; course = Course(2.6f) { t, l -> l.night = .72f * (1 - ease((t - 1.6f) / 1f)); l.mood = if (lit) -1f else ease(t / .9f) * (1 - ease((t - 1.8f) / .8f)) }
            delay(2500); over(); ivi.shot = ivi.carShot()
        }
    }

    /** Everything shut and dark: the lamps blink once, the mirrors fold, and the screen goes to sleep until somebody comes. */
    fun leave(lock: Boolean = true) {
        // Somebody small is still inside: that comes first, and Gem says so.
        if (v.state.value.comfort.rider != Rider.NONE) { if (lock) v.setLocked(true); m.syncCar(); return }
        if (lock && !v.state.value.body.locked) v.setLocked(true)
        m.syncCar(); ivi.people.keep()
        title = "Goodbye" + (me?.let { ", $it" } ?: ""); line = if (v.state.value.energy.charging) "Locked, charging to ${v.state.value.energy.chargeLimit}%" else "Locked"
        run(Play.LEAVE) {
            ivi.panelOpen = false; ivi.tab = Tab.CAR; ivi.shot = Shot.FRONT; course = LEAVE; delay(700)
            if (ivi.option("autoMirrors", true)) m.changeSetting("foldMirrors", true)
            if (ivi.now.playing) ivi.media("pause", null, null)
            delay(5200); title = ""; line = ""; ivi.people.left()
        }
    }
    val asleep get() = play == Play.LEAVE

    /** The car was locked or opened, by a key, by voice or on the screen. */
    fun moved(was: CarState, now: CarState) {
        if (now.gear != Gear.P || now.speedKmh > 0) { if (play == Play.LEAVE || play == Play.SHOW) stop(); if (nap != null) wake(early = true); return }
        if (was.body.locked != now.body.locked) {
            val empty = !now.comfort.occupied[0]
            if (now.body.locked && empty && play != Play.LEAVE) leave(lock = false)
            else if (!now.body.locked && (play == Play.LEAVE || empty && now.comfort.rider == Rider.NONE)) { over(); ivi.greet(now = true) }
            else if (play == null && ivi.option("autoMirrors", true) && m.flag("foldMirrors") != now.body.locked) m.changeSetting("foldMirrors", now.body.locked)
        } else if (play == Play.LEAVE && !was.comfort.occupied[0] && now.comfort.occupied[0]) { over(); ivi.greet(now = true) }
    }

    /** A touch, or a word: the scene makes way. */
    fun stop() {
        val p = play ?: return
        if (p == Play.NAP) { wake(early = true); return }
        job?.cancel(); if (p == Play.SHOW) showEnds()
        over(); ivi.shot = ivi.carShot()
    }

    // ------------------------------------------------------------------ a nap

    /** Seat back, windows shut, lights down, soft music, and somebody to wake you. */
    fun nap(seconds: Int): Pair<String, String> {
        val c = v.state.value; val t = now(); val n = ivi.now
        nap = Nap(t, t + seconds * 1000L, nap?.before ?: c, nap?.moodLevel ?: ivi.moodLevel, nap?.volume ?: m.volume, nap?.played ?: n.playing, nap?.cabin ?: m.pref("domeLights"))
        v.setWindow(null, 0f); if (c.body.sunroofOpen) v.setSunroofOpen(false); v.setLocked(true)
        // Fresh air comes in from outside, never the same air again and again.
        v.setClimateOn(true); v.setRecirculate(false); v.setTemperature(Zone.DRIVER, 24f); v.setTemperature(Zone.PASSENGER, 24f); v.setFan(1)
        v.setSeat(Zone.DRIVER, -.7f, com.gemai.gemcar.Seats.RECLINE_MAX * .94f)
        v.setMoodLight(true, 0xFF8A3D); if (m.pref("domeLights") != "Off") m.changeSetting("domeLights", "Off")
        ivi.moodLevel = .15f; m.syncCar()
        title = ""; line = ""
        run(Play.NAP) {
            ivi.tab = Tab.SEATS; ivi.seat = Zone.DRIVER; ivi.shot = Shot.SIDE; course = null; delay(6500)
            if (m.hasLocalMusic || n.playing) { m.setVol(minOf(m.volume, 14)); if (!n.playing || n.from == From.TUBE) ivi.music.calm()?.let { g -> m.playAmong(g.first(), g) } ?: ivi.media("play", null, null) }
            ivi.shot = Shot.CABIN; course = Course(1e6f) { s, l -> l.night = .9f * ease(s / 3f) }
            while (now() < (nap?.until ?: 0L)) delay(250)
            wake(early = false)
        }
        val at = java.time.Instant.ofEpochMilli(t + seconds * 1000L).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm", java.util.Locale.ENGLISH))
        val (e, h) = length(seconds)
        return "Rest well. The seat is going back and the lights are down. I'll wake you in $e${if (seconds >= 120) ", at $at" else ""}." to "आराम कीजिए। सीट पीछे कर रही हूँ और लाइट कम। $h बाद${if (seconds >= 120) ", $at बजे," else ""} जगा दूँगी।"
    }
    /** Light, music and seat come back slowly; Gem speaks until somebody answers. */
    fun wake(early: Boolean): Pair<String, String>? {
        val n = nap ?: return null; nap = null; job?.cancel()
        val b = n.before; val slept = ((now() - n.began) / 1000).toInt()
        v.setSeat(Zone.DRIVER, b.seats.driverPosition, b.seats.driverRecline); v.setFan(b.climate.fan); v.setTemperature(Zone.DRIVER, b.climate.driverTemp); v.setTemperature(Zone.PASSENGER, b.climate.passengerTemp); v.setRecirculate(b.climate.recirculate); if (!b.climate.on) v.setClimateOn(false)
        v.setMoodLight(true, 0xFFE2B8); m.syncCar(); ivi.moodLevel = .8f; n.cabin?.let { m.changeSetting("domeLights", it) }
        val (e, h) = length(slept.coerceAtLeast(1)); val (g, gh) = Welcome.time(java.time.LocalTime.now())
        run(Play.ARRIVE) {
            title = g + (me?.let { ", $it" } ?: ""); line = "You rested for $e"
            ivi.tab = Tab.CAR; ivi.shot = Shot.CABIN; course = Course(4f) { s, l -> l.night = .9f * (1 - ease(s / 3.6f)) }
            for (k in 1..4) { delay(350); m.setVol(m.volume + (n.volume.coerceIn(30, 60) - m.volume) * k / 4) }
            if (!n.played && ivi.now.playing) ivi.media("pause", null, null)
            val from = ivi.touchedAt
            if (!early) repeat(3) { i ->
                m.voice.announce(if (i == 0) "$g${me?.let { ", $it" } ?: ""}. It's been $e. Time to wake up." else "${me ?: "Hello"}, time to wake up.", if (i == 0) "$gh${me?.let { " $it" } ?: ""}। $h हो गए। उठने का समय हो गया।" else "${me ?: "सुनिए"}, उठ जाइए।", listenAfter = false)
                if (i == 0) { delay(5000); over(); ivi.shot = ivi.carShot() }
                for (w in 0..28) { delay(500); if (ivi.touchedAt != from) return@run }
            } else { delay(3200); over(); ivi.shot = ivi.carShot() }
            v.setMoodLight(b.mood.on, b.mood.rgb); ivi.moodLevel = n.moodLevel; m.syncCar()
        }
        return "Good to have you back. You rested for $e." to "वापस स्वागत है। आपने $h आराम किया।"
    }

    // ------------------------------------------------------------------ the light show

    private var lampsBefore: CarState? = null; private var foldedBefore = false; private var fogBefore = false; private var player: android.media.MediaPlayer? = null
    /** Lamps, mirrors and colours in time with the music; also on the car behind the CAN bus. */
    fun show() {
        lampsBefore = v.state.value; foldedBefore = m.flag("foldMirrors"); fogBefore = ivi.frontFog
        if (ivi.now.playing) ivi.media("pause", null, null)
        title = ""; line = ""
        run(Play.SHOW) {
            ivi.panelOpen = false; ivi.tab = Tab.CAR; ivi.shot = Shot.FRONT; course = SHOW
            // Gem's own "here we go" first, then the beat.
            for (i in 0..40) { if (m.voice.free) break; delay(100) }
            course = null; course = Course(SHOW.length, SHOW.at)
            player = runCatching { android.media.MediaPlayer.create(m.getApplication(), R.raw.show)?.apply { start() } }.getOrNull()
            val began = now(); var last = -1
            while (true) {
                val t = (now() - began) / 1000f; if (t >= SHOW.length) break
                val beat = floor(t * 2).toInt()
                if (beat != last) { last = beat; beat(beat) }
                delay(20)
            }
            showEnds(); over(); ivi.shot = ivi.carShot()
        }
    }
    private fun beat(n: Int) {
        SHOTS.lastOrNull { it.first <= n }?.let { ivi.shot = it.second }
        val col = COLOURS[n / 2 % COLOURS.size]
        if (n % 2 == 0) { v.setMoodColours(col, COLOURS[(n / 2 + 2) % COLOURS.size]); v.setTurn(if (n % 4 == 0) Turn.LEFT else Turn.RIGHT) }
        if (n >= 16) v.setHighBeam(n % 2 == 0) else v.setHeadlights(if (n % 4 < 2) HeadlightMode.ON else HeadlightMode.PARKING)
        if (n in FOLDS) m.changeSetting("foldMirrors", FOLDS.indexOf(n) % 2 == 0)
        m.syncCar()
    }
    private fun showEnds() {
        player?.runCatching { stop(); release() }; player = null
        lampsBefore?.let { b -> v.setHighBeam(b.lights.highBeam); v.setHeadlights(b.lights.headlights); v.setTurn(Turn.OFF); if (b.mood.on) v.setMoodColours(b.mood.rgb, b.mood.doors, b.mood.flow) else v.setMoodLight(false, b.mood.rgb) }
        lampsBefore = null; if (m.flag("foldMirrors") != foldedBefore) m.changeSetting("foldMirrors", foldedBefore); m.syncCar()
    }

    // ------------------------------------------------------------------ said to Gem

    private var quiet: Triple<Int, Float, Int>? = null
    /** One of the sentences below. */
    fun knows(text: String): Boolean = Talk.plain(text).let { t -> Talk.napOf(text) != null || listOf(Talk.SHOW, Talk.LEAVING, Talk.BABY, Talk.BABY_UP, Talk.TRIP, Talk.SINCE).any { it.containsMatchIn(t) } || Talk.READY.matches(t) }
    fun answer(text: String): Reply? {
        val t = Talk.plain(text); val c = v.state.value; val lang = Talk.lang(text)
        fun r(p: Pair<String, String>, kind: Kind = Kind.ACTION, screen: String? = "stay") = Reply(p.first, p.second, lang = lang, kind = kind, intent = "scene", screen = screen)
        if (nap != null && (Talk.AWAKE.containsMatchIn(t) || Talk.STOP.matches(t))) return wake(early = true)?.let { r(it) }
        if (play == Play.SHOW && (Talk.STOP.matches(t) || Talk.SHOW.containsMatchIn(t) && Talk.STOPS.containsMatchIn(t))) { stop(); return r("That was the show." to "शो बंद कर दिया।") }
        Talk.napOf(text)?.let { n -> val s = n.seconds
            if (!c.parked) return r("Not while we're on the road. Stop somewhere safe and tell me again, and I'll look after the rest." to "चलती गाड़ी में नहीं। कहीं सुरक्षित रुककर फिर बोलिए, बाकी मैं संभाल लूँगी।", Kind.REFUSED)
            return r(nap(s ?: 1200))
        }
        if (Talk.SHOW.containsMatchIn(t) && !Talk.STOPS.containsMatchIn(t)) {
            if (!c.parked) return r("The light show is for when we're parked." to "लाइट शो गाड़ी पार्क होने पर ही चलेगा।", Kind.REFUSED)
            show(); return r("Lights, please!" to "लीजिए, लाइट शो!")
        }
        if (Talk.LEAVING.containsMatchIn(t) && c.parked) { ivi.later(2600) { leave() }; return r("Goodbye${me?.let { ", $it" } ?: ""}. I'll close and lock everything." to "अलविदा${me?.let { ", $it" } ?: ""}। सब बंद और लॉक कर देती हूँ।") }
        if (Talk.READY.matches(t)) return r(ready(), screen = "car")
        if (Talk.BABY.containsMatchIn(t)) {
            if (quiet == null) quiet = Triple(m.volume, ivi.moodLevel, c.climate.fan)
            m.setVol(minOf(m.volume, 12)); ivi.moodLevel = .2f; if (c.climate.on) v.setFan(1); if (m.pref("domeLights") != "Off") m.changeSetting("domeLights", "Off")
            v.setWindow(com.gemai.gemcar.WindowPos.REAR_LEFT, 0f); v.setWindow(com.gemai.gemcar.WindowPos.REAR_RIGHT, 0f)
            return r("Shh. The music, the fan and the lights are down." to "श्श। म्यूज़िक, पंखा और लाइट कम कर दी।")
        }
        if (Talk.BABY_UP.containsMatchIn(t)) quiet?.let { (vol, mood, fan) -> quiet = null; m.setVol(vol); ivi.moodLevel = mood; if (c.climate.on) v.setFan(fan.coerceAtLeast(1)); return r("Good morning, little one. Everything is back as it was." to "गुड मॉर्निंग! सब पहले जैसा कर दिया।") }
        if (Talk.TRIP.containsMatchIn(t)) return r(trip(c), Kind.ANSWER, "energy")
        if (Talk.SINCE.containsMatchIn(t)) { val s = c.trip.sinceBreak.toInt().coerceAtLeast(0)
            return r(if (s < 60) "You've only just set off." to "अभी तो चले हैं।" else length(s).let { (e, h) -> "You've been driving for $e without a break." to "$h से बिना रुके गाड़ी चल रही है।" }, Kind.ANSWER, "energy") }
        return null
    }

    /** "Let's go": what still stands open is shut, the seat comes up, the mirrors out, and Gem says how the car is. */
    private fun ready(): Pair<String, String> {
        val c = v.state.value; val did = ArrayList<Pair<String, String>>()
        if (c.body.doorsOpen || c.body.trunkOpen || c.body.bonnetOpen || c.body.frunkOpen || c.body.fuelFlapOpen || c.body.chargePortOpen && !c.energy.plugged) { v.setDoorsOpen(false); v.setTrunkOpen(false); if (c.body.bonnetOpen) v.setBonnetOpen(false); if (c.body.frunkOpen) v.setFrunkOpen(false); if (c.body.fuelFlapOpen) v.setFuelFlapOpen(false); if (c.body.chargePortOpen && !c.energy.plugged) v.setChargePortOpen(false); did += "everything is closed" to "सब बंद कर दिया" }
        if (c.seats.driverRecline > .3f) { v.setSeat(Zone.DRIVER, 0f, 0f); did += "your seat is up" to "सीट सीधी कर दी" }
        if (m.flag("foldMirrors")) { m.changeSetting("foldMirrors", false); did += "the mirrors are out" to "मिरर खोल दिए" }
        val belts = c.comfort.unbeltedOccupants; val low = c.tyres.low; val fuel = c.energy.batteryPct <= 12; val ev = !c.energy.fuel
        val worry = listOfNotNull(("somebody isn't buckled up yet" to "किसी की सीट बेल्ट खुली है").takeIf { belts }, ("a tyre is low" to "एक टायर में हवा कम है").takeIf { low }, (if (ev) "the battery is low" to "बैटरी कम है" else "the fuel is low" to "पेट्रोल कम है").takeIf { fuel }, ("the charging cable is still in" to "चार्जिंग केबल अभी लगी है").takeIf { c.energy.plugged })
        val a = did.joinToString(", ") { it.first }.replaceFirstChar(Char::uppercase); val ah = did.joinToString(", ") { it.second }
        return if (worry.isEmpty()) ((if (a.isEmpty()) "All set: doors closed, belts on, tyres fine." else "$a. Belts and tyres are fine.") + " Have a good drive${me?.let { ", $it" } ?: ""}.") to ((if (ah.isEmpty()) "सब तैयार है: दरवाज़े बंद, बेल्ट लगी, टायर ठीक।" else "$ah। बेल्ट और टायर ठीक हैं।") + " आराम से चलिए।")
            else ((if (a.isEmpty()) "Almost ready, but " else "$a, but ") + worry.joinToString(" and ") { it.first } + ".") to ((if (ah.isEmpty()) "बस एक बात: " else "$ah, पर ") + worry.joinToString(" और ") { it.second } + "।")
    }

    companion object {
        fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        /** "20 minutes", "1 hour 5 minutes", in both languages. */
        fun length(seconds: Int): Pair<String, String> {
            if (seconds < 60) return "$seconds second${if (seconds == 1) "" else "s"}" to "$seconds सेकंड"
            val all = (seconds + 30) / 60; val h = all / 60; val min = all % 60
            val e = listOfNotNull(if (h > 0) "$h hour${if (h > 1) "s" else ""}" else null, if (min > 0) "$min minute${if (min > 1) "s" else ""}" else null).joinToString(" ")
            return e to listOfNotNull(if (h > 0) "$h घंटे" else null, if (min > 0) "$min मिनट" else null).joinToString(" ")
        }
        fun trip(c: CarState): Pair<String, String> {
            val t = c.trip; if (t.metres < 100) return "We haven't driven yet on this trip." to "इस ट्रिप में अभी हम चले नहीं हैं।"
            val km = if (t.km < 10) "%.1f".format(java.util.Locale.US, t.km).removeSuffix(".0") else "${Math.round(t.km)}"; val (e, h) = length(t.seconds.toInt().coerceAtLeast(60))
            val pace = if (t.averageKmh > 0) " That's ${t.averageKmh} kilometres an hour on average${if (t.topKmh > t.averageKmh) ", ${t.topKmh} at the fastest" else ""}." to " औसत रफ़्तार ${t.averageKmh}${if (t.topKmh > t.averageKmh) ", सबसे तेज़ ${t.topKmh}" else ""}।" else "" to ""
            return "You've driven $km kilometre${if (km == "1") "" else "s"} in $e.${pace.first} The ${if (c.energy.fuel) "tank is ${c.energy.batteryPct.toInt()} percent full" else "battery is at ${c.energy.batteryPct.toInt()} percent"}." to "$h में $km किलोमीटर चले।${pace.second} ${if (c.energy.fuel) "टंकी ${c.energy.batteryPct.toInt()} प्रतिशत भरी है" else "बैटरी ${c.energy.batteryPct.toInt()} प्रतिशत है"}।"
        }

        private fun blink(t: Float, from: Float, times: Int, on: Float = .26f, off: Float = .24f): Float { val x = t - from; if (x < 0 || x >= times * (on + off)) return 0f; val y = x % (on + off); return if (y < on) minOf(1f, y / .05f) else (1 - (y - on) / .07f).coerceAtLeast(0f) }
        val ARRIVE = Course(3.6f) { t, l ->
            l.night = .94f * (1 - ease((t - 1.5f) / 1.9f)); val b = blink(t, .25f, 2); l.left = b; l.right = b
            l.drl = ease((t - .9f) / .9f); l.low = .55f * ease((t - 1.5f) / .7f) * (1 - ease((t - 2.8f) / .7f)) }
        val LEAVE = Course(1e6f) { t, l -> val b = blink(t, .15f, 1, .34f); l.left = b; l.right = b; l.drl = 1 - ease((t - 1.6f) / 1.8f); l.low = .5f * (1 - ease((t - .9f) / 1.4f)); l.night = 1f * ease((t - .6f) / 3f) }
        /** Two beats a second, as the music has it: shot changes by beat, folding mirrors, and the lamps. */
        val SHOTS = listOf(0 to Shot.FRONT, 14 to Shot.CABIN, 20 to Shot.REAR, 28 to Shot.FRONT, 40 to Shot.CABIN, 44 to Shot.FRONT)
        val FOLDS = listOf(30, 34, 46, 49)
        val COLOURS = listOf(0xFF5FA8, 0x4D9DFF, 0x5BE38A, 0xA07BFF, 0xFF9A4D)
        val SHOW = Course(26f) { t, l ->
            val beat = t * 2; val i = floor(beat).toInt(); val x = beat - i; val hit = (1 - x) * (1 - x); val eighth = floor(beat * 2).toInt(); val e = 1 - (beat * 2 - eighth); val wave = .5f + .5f * sin(t * PI.toFloat())
            l.night = .93f * ease(t / .5f) * (1 - ease((t - 24.6f) / 1.3f)); l.mood = .35f + .65f * hit; l.tail = .3f
            when {
                t < 8 -> { l.drl = .25f + .75f * wave; if (i % 2 == 0) l.left = hit else l.right = hit; if (i % 8 >= 6) l.fog = e }
                t < 14 -> { l.drl = 1f; if (i % 4 < 2) l.low = hit else l.high = hit * .8f; l.left = if (eighth % 4 == 0) e else 0f; l.right = if (eighth % 4 == 2) e else 0f; l.tail = .25f + .75f * hit }
                t < 20 -> { val s = eighth % 6; l.drl = if (s == 0) e else .15f; l.fog = if (s == 1 || s == 5) e else 0f; l.low = if (s == 2 || s == 4) e else 0f; l.high = if (s == 3) e else 0f; l.left = if (i % 2 == 0) hit else 0f; l.right = if (i % 2 == 1) hit else 0f; l.tail = hit }
                t < 24 -> { val s16 = floor(beat * 4).toInt(); val q = 1 - (beat * 4 - s16); l.drl = q; l.low = if (s16 % 2 == 0) q else 0f; l.high = if (s16 % 4 == 3) q else 0f; l.fog = if (s16 % 2 == 1) q else 0f; l.left = if (s16 % 4 < 2) q else 0f; l.right = if (s16 % 4 >= 2) q else 0f; l.tail = q }
                else -> { val a = 1 - ease((t - 24f) / 1.4f); l.drl = 1f; l.low = a; l.high = a * .7f; l.fog = a; l.left = a; l.right = a; l.tail = maxOf(a, .3f) }
            }
        }
    }
}
