package com.gemai.ivi2.core

import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * FM radio. The tuner sits on the unit's own board, and Android has no common way to it: only the unit's own radio app
 * can turn it. So this opens that app, reads the frequency on its screen and presses its buttons until it is right, then
 * comes back to this screen while the radio plays on.
 */
class Radio(private val ivi: Ivi) {
    companion object {
        const val LOW = 87.5f; const val HIGH = 108f
        /** The big Indian networks where they are in most cities; the driver changes them for theirs. */
        val USUAL = listOf("Radio City" to 91.1f, "Big FM" to 92.7f, "Red FM" to 93.5f, "Radio Mirchi" to 98.3f, "AIR FM Rainbow" to 102.6f, "AIR FM Gold" to 106.4f)
        private val SHOWN = Regex("(?<![\\d.])(8[7-9]|9\\d|10[0-8])[.,](\\d{1,2})(?!\\d)")
        fun text(mhz: Float) = "%.1f".format(java.util.Locale.US, mhz)
        fun round(mhz: Float) = ((mhz * 10).roundToInt() / 10f).coerceIn(LOW, HIGH)
        /** The frequency the radio app shows: the biggest one on its screen that isn't a station button. */
        fun reading(k: Look): Float? = k.items.mapNotNull { i -> SHOWN.find(i.text)?.let { m -> i to "${m.groupValues[1]}.${m.groupValues[2]}".toFloat() } }.filter { it.second in LOW..HIGH }
            .maxByOrNull { (i, _) -> (i.bottom - i.top) * 2 + (if (i.press) 0 else 1000) }?.second
        private val FORWARD = setOf("next", "up", "right", "forward", "add", "plus", "increase", "inc", "seekup", "+", ">", ">>", "▶", "»"); private val BACKWARD = setOf("prev", "previous", "pre", "down", "left", "backward", "sub", "minus", "decrease", "dec", "reduce", "seekdown", "-", "<", "<<", "◀", "«")
        private val POWER = setOf("power", "off", "close", "switch", "stop")
        private fun has(i: Seen, w: Set<String>) = i.press && (i.text.trim().lowercase() in w || (i.text.lowercase().split(Regex("[^a-z]+")) + PhoneScreen.tokens(i.id)).any { it in w })
        fun forward(k: Look): Seen? = k.items.filter { has(it, FORWARD) && !has(it, BACKWARD) }.maxByOrNull { score(it) }
        fun backward(k: Look): Seen? = k.items.filter { has(it, BACKWARD) && !has(it, FORWARD) }.maxByOrNull { score(it) }
        fun power(k: Look): Seen? = k.items.firstOrNull { has(it, POWER) }
        /** Small steps are safer than a search for the next strong station. */
        private fun score(i: Seen): Int = PhoneScreen.tokens(i.id).let { t -> (if (t.any { it in setOf("freq", "frequency", "step", "fine", "add", "sub", "plus", "minus") }) 3 else 0) + (if (t.any { it in setOf("volume", "vol", "page", "list") }) -9 else 0) }
        fun button(k: Look, mhz: Float): Seen? = k.items.firstOrNull { i -> i.press && SHOWN.find(i.text)?.let { abs("${it.groupValues[1]}.${it.groupValues[2]}".toFloat() - mhz) < .05f } == true }
        fun looksLike(label: String, pkg: String) = Regex("(?:^|[^a-z])(?:fm|radio|tuner)(?:[^a-z]|$)|रेडियो|收音机", RegexOption.IGNORE_CASE).containsMatchIn(label) && !Regex("garden|online|internet|gaana|podcast", RegexOption.IGNORE_CASE).containsMatchIn(label) || Regex("\\.(?:fm|radio|tuner|fmradio)(?:\\.|$)", RegexOption.IGNORE_CASE).containsMatchIn(pkg)
    }
    enum class State { OFF, TUNING, ON, NEARLY, OPENED, NO_APP }
    var state by mutableStateOf(State.OFF); private set
    val on get() = state == State.ON || state == State.NEARLY || state == State.TUNING || state == State.OPENED
    var mhz by mutableFloatStateOf(ivi.text("radioMhz").toFloatOrNull() ?: 98.3f); private set
    val stations = mutableStateListOf<Pair<String, Float>>()
    private var job: Job? = null

    init { runCatching { val a = JSONArray(ivi.text("radioStations")); for (i in 0 until a.length()) a.getJSONObject(i).let { stations += it.getString("n") to it.getDouble("f").toFloat() } }; if (stations.isEmpty()) stations += USUAL }
    private fun store() = ivi.keep("radioStations", JSONArray().apply { stations.forEach { (n, f) -> put(JSONObject().put("n", n).put("f", f.toDouble())) } }.toString())
    fun nameOf(f: Float): String? = stations.firstOrNull { abs(it.second - f) < .05f }?.first
    fun star(name: String? = null) { val f = round(mhz); if (nameOf(f) == null) { stations += (name ?: "FM ${text(f)}") to f; stations.sortBy { it.second }; store() } }
    fun unstar(f: Float) { stations.removeAll { abs(it.second - f) < .05f }; store() }

    /** The unit's radio app: the one the driver chose, or the likeliest. */
    val pkg: String? get() = ivi.text("radioApp").ifBlank { null } ?: ivi.m.appList.firstOrNull { it.installed && it.pkg != null && looksLike(it.label, it.pkg!!) }?.pkg
    private fun open(p: String): Boolean = ivi.app.packageManager.getLaunchIntentForPackage(p)?.let { ivi.launch(it.setPackage(p)) } ?: false
    fun show() { pkg?.let { if (open(it)) state = State.OPENED } }

    fun tune(to: Float) = go { h, p -> turn(h, p, round(to)) }.also { mhz = round(to) }
    fun start() = tune(mhz)
    /** The next or previous saved station; a radio nobody has set stations for steps along the band. */
    fun step(by: Int) { val s = stations.map { it.second }.sorted(); if (s.isEmpty()) tune(mhz + by * .1f) else tune(if (by > 0) s.firstOrNull { it > mhz + .05f } ?: s.first() else s.lastOrNull { it < mhz - .05f } ?: s.last()) }
    fun nudge(by: Int) = tune(mhz + by * .1f)
    fun off() { job?.cancel(); val p = pkg; val h = UnitPhone.reach; state = State.OFF
        // Another sound takes over: the unit then silences its radio, as for any app.
        ivi.silenceOthers()
        if (p != null && h != null) job = ivi.run { open(p); if (waitFor(h, p) != null) power(h.look(setOf(p)).firstOrNull { it.pkg == p } ?: return@run)?.let { h.press(it) }; delay(300); ivi.back(Tab.MEDIA) } }

    private fun go(act: suspend (UnitPhone.Hands, String) -> State) { job?.cancel()
        val p = pkg ?: run { state = State.NO_APP; return }
        ivi.soundStarts(); ivi.keep("radioMhz", mhz.toString())
        val h = UnitPhone.reach
        if (h == null) { state = if (open(p)) State.OPENED else State.NO_APP; return }
        state = State.TUNING
        job = ivi.run { UnitPhone.alsoWatch(p); state = if (open(p)) act(h, p) else State.NO_APP; if (state != State.NO_APP) { ivi.keep("radioMhz", mhz.toString()); delay(350); ivi.back(Tab.MEDIA) } }
    }
    private suspend fun waitFor(h: UnitPhone.Hands, p: String, ms: Long = 6000): Look? { val end = SystemClock.elapsedRealtime() + ms; while (SystemClock.elapsedRealtime() < end) { h.look(setOf(p)).firstOrNull { it.pkg == p && it.items.isNotEmpty() }?.let { return it }; delay(150) }; return null }

    /** Turns the tuner to [to] by the buttons on the radio app's screen. */
    internal suspend fun turn(h: UnitPhone.Hands, p: String, to: Float): State {
        var k = waitFor(h, p) ?: return State.OPENED
        suspend fun look() { delay(180); h.look(setOf(p)).firstOrNull { it.pkg == p }?.let { k = it } }
        fun there() = reading(k)?.let { abs(it - to) < .06f } == true
        if (there()) return done(to)
        button(k, to)?.let { h.press(it); repeat(8) { look(); if (there()) return done(to) } }
        var best = reading(k) ?: return State.OPENED; var still = 0; var turned = 0
        val up = to > best
        repeat(230) {
            val now = reading(k) ?: return State.OPENED
            if (abs(now - to) < abs(best - to)) best = now
            if (abs(now - to) < .06f) return done(to)
            // Past it: the buttons jump from station to station. Once back, and then the nearest one is what there is.
            val dir = to > now; if (dir != up) turned++
            if (turned > 2) return done(now, State.NEARLY)
            h.press((if (dir) forward(k) else backward(k)) ?: return State.OPENED); look()
            if (reading(k) == now) { if (++still > 12) return done(now, State.NEARLY) } else still = 0
        }
        return done(best, State.NEARLY)
    }
    private fun done(f: Float, s: State = State.ON): State { mhz = round(f); return s }
}
