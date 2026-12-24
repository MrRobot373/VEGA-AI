package com.gemai.ivi2.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot

/** One thing on another app's screen: its words, its id in that app, where it is, and whether it can be pressed. */
data class Seen(val text: String, val id: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val press: Boolean, val node: Any? = null) {
    val x get() = (left + right) / 2
    val y get() = (top + bottom) / 2
    /** What this is called from one look to the next. */
    val key get() = if (id.isNotEmpty()) "#$id" else text.trim().lowercase()
}

/** The unit's phone app as it is on the screen now. */
data class Look(val pkg: String, val screen: String, val w: Int, val h: Int, val items: List<Seen>, /** Fills most of the screen, not a small window. */ val wide: Boolean = true) {
    val keys: Set<String> get() = items.mapNotNullTo(HashSet()) { i -> i.key.takeIf { it.isNotEmpty() && it.none(Char::isDigit) } }.apply { if (screen.isNotEmpty()) add("@$screen") }
}

/** A place on the phone app's screen that the driver showed once: the thing there, and where, as parts of the screen. */
data class Spot(val id: String, val text: String, val x: Float, val y: Float) {
    fun json(): JSONObject = JSONObject().put("id", id).put("text", text).put("x", x.toDouble()).put("y", y.toDouble())
    companion object {
        fun of(j: JSONObject?) = j?.let { Spot(it.optString("id"), it.optString("text"), it.optDouble("x").toFloat(), it.optDouble("y").toFloat()) }
        /** What lies under a touch; the smallest thing that can be pressed there, or only the place. */
        fun at(look: Look?, x: Int, y: Int, w: Int, h: Int): Spot {
            val s = look?.items?.filter { it.press && x in it.left..it.right && y in it.top..it.bottom && (it.right - it.left) < w * .7 }?.minByOrNull { (it.right - it.left) * (it.bottom - it.top) }
            return Spot(s?.id.orEmpty(), s?.text.orEmpty(), x.toFloat() / w, y.toFloat() / h)
        }
    }
}

/** What is known about this unit's phone app: found by itself, or shown by the driver. */
data class Learnt(
    val pkg: String,
    /** The call may show in a window of another app that belongs to it. */
    val also: Set<String> = emptySet(),
    val answer: Spot? = null, val end: Spot? = null,
    val one: Spot? = null, val hash: Spot? = null, val call: Spot? = null, val tab: Spot? = null,
    /** What the app shows without a call, while it rings, and while talking. */
    val idle: Set<String> = emptySet(), val ring: Set<String> = emptySet(), val talk: Set<String> = emptySet(),
    val takes: Boolean = false, val dials: Boolean = false,
) {
    val all: Set<String> get() = also + pkg
    fun json(): String = JSONObject().apply {
        put("pkg", pkg); put("also", JSONArray(also.toList()))
        for ((n, s) in listOf("answer" to answer, "end" to end, "one" to one, "hash" to hash, "call" to call, "tab" to tab)) if (s != null) put(n, s.json())
        put("idle", JSONArray(idle.toList())); put("ring", JSONArray(ring.toList())); put("talk", JSONArray(talk.toList())); put("takes", takes); put("dials", dials)
    }.toString()
    companion object {
        fun of(text: String): Learnt? = runCatching {
            val j = JSONObject(text)
            fun set(n: String): Set<String> = j.optJSONArray(n)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
            fun spot(n: String) = Spot.of(j.optJSONObject(n))
            Learnt(j.getString("pkg"), set("also"), spot("answer"), spot("end"), spot("one"), spot("hash"), spot("call"), spot("tab"), set("idle"), set("ring"), set("talk"), j.optBoolean("takes"), j.optBoolean("dials"))
        }.getOrNull()
    }
}

data class Reading(val phase: CallPhase?, val name: String, val number: String, val seconds: Int?, val answer: Seen?, val end: Seen?, val mute: Seen?,
    /** There is a call, but nothing on the screen tells ringing from talking. */
    val unsure: Boolean = false)

/** Reads the call out of a phone app nobody has described: by its buttons, its words, and what the driver showed. */
object PhoneScreen {
    private val ANSWER = setOf("answer", "accept", "pickup", "receive", "jieting", "接听", "接聽", "接受", "जवाब", "उठाएं", "उठाएँ", "स्वीकार", "ответить", "принять")
    private val END = setOf("hangup", "end", "endcall", "callend", "reject", "decline", "refuse", "disconnect", "terminate", "guaduan", "挂断", "掛斷", "拒接", "拒绝", "拒絕", "结束", "काटें", "अस्वीकार", "समाप्त", "завершить", "отклонить", "сбросить")
    private val CALL = setOf("call", "dial", "bohao", "拨号", "拨打", "呼叫", "撥號", "कॉल", "вызов", "позвонить")
    private val NOT_CALL = setOf("log", "logs", "history", "record", "records", "recent", "recents", "missed", "contacts", "tab", "title", "pad", "keypad", "通话记录", "记录")
    private val MUTE = setOf("mute", "静音", "靜音", "म्यूट")
    private val RINGS = Regex("incoming|is calling|来电|來電|呼入|इनकमिंग|आ रहा है|входящ", RegexOption.IGNORE_CASE)
    private val DIALS = Regex("^\\s*(?:calling|dial+ing|outgoing|connecting|正在呼叫|呼叫中|正在拨号|拨号中|去电|कॉल कर रहे|вызов)(?:\\b|[ .…]|$)", RegexOption.IGNORE_CASE)
    private val TIMER = Regex("^\\s*(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})\\s*$")
    private val NUMBER = Regex("^\\s*\\+?[\\d()\\-.\\s]{3,22}$")

    /** "com.x:id/btnAnswerCall" → btn, answer, call. */
    fun tokens(id: String): List<String> = id.substringAfterLast('/').replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
    private fun means(i: Seen, words: Set<String>): Int {
        val t = i.text.trim().lowercase(); val k = tokens(i.id)
        return when {
            t in words -> 4
            k.any { it in words } || k.zipWithNext().any { (a, b) -> a + b in words } -> 3
            t.length <= 24 && Regex("[\\p{L}\\p{M}]+").findAll(t).any { it.value in words } -> 2
            else -> 0
        }
    }
    private fun find(look: Look, words: Set<String>, not: Set<String> = emptySet()): Seen? = look.items.filter { it.press && (not.isEmpty() || means(it, not) == 0) }.maxByOrNull { means(it, words) }?.takeIf { means(it, words) > 0 }

    /** The thing the driver showed, if it is on the screen: by its id, else by its words, near where it was. */
    fun find(look: Look, s: Spot?): Seen? {
        s ?: return null
        fun near(i: Seen) = hypot(i.x.toFloat() / look.w - s.x, i.y.toFloat() / look.h - s.y)
        return look.items.filter { s.id.isNotEmpty() && it.id == s.id || s.id.isEmpty() && s.text.isNotBlank() && it.text == s.text }.minByOrNull(::near)
    }

    fun seconds(text: String): Int? = TIMER.find(text)?.destructured?.let { (h, m, s) -> (h.toIntOrNull() ?: 0) * 3600 + m.toInt() * 60 + s.toInt() }?.takeIf { text.trim().substringAfterLast(':').toInt() < 60 }

    fun read(look: Look, l: Learnt?): Reading {
        val idle = l?.idle.orEmpty()
        val answer = find(look, l?.answer) ?: find(look, ANSWER, END)
        val end = find(look, l?.end) ?: find(look, END, ANSWER)
        // Some apps show both buttons all the time, also without a call: then only the rest of the screen tells.
        val answers = answer != null && answer.key !in idle; val ends = end != null && end.key !in idle
        val fresh = look.items.filter { it.text.isNotBlank() && it.key !in idle }
        val time = if (end == null && look.keys.none { it in l?.talk.orEmpty() }) null else fresh.firstNotNullOfOrNull { i -> seconds(i.text)?.takeIf { i.text.trim().startsWith("0") || i.text.count { c -> c == ':' } == 2 || i.id.isNotEmpty() && tokens(i.id).any { it in setOf("time", "timer", "duration", "chronometer") } } }
        val rings = fresh.any { RINGS.containsMatchIn(it.text) }; val dials = fresh.any { DIALS.containsMatchIn(it.text) }
        val keys = look.keys; val asRing = l?.ring.orEmpty().count { it in keys }; val asTalk = l?.talk.orEmpty().count { it in keys }
        val sure = answer != null || end != null || asRing + asTalk > 0
        val phase = when {
            time != null && !answers -> CallPhase.TALKING
            // Lists of past calls say "incoming" too: those words only count on a call screen.
            answers || rings && sure -> CallPhase.RINGING
            dials && sure -> CallPhase.DIALLING
            ends -> if (asRing > asTalk) CallPhase.RINGING else CallPhase.TALKING
            asRing + asTalk > 0 -> if (asRing > asTalk) CallPhase.RINGING else CallPhase.TALKING
            else -> null
        }
        if (phase == null) return Reading(null, "", "", null, answer, end, null)
        fun button(i: Seen) = means(i, ANSWER) + means(i, END) + means(i, MUTE) > 0
        // The field may be the one that shows a number being typed: on a call screen it counts all the same.
        val number = (fresh + look.items).firstOrNull { NUMBER.matches(it.text) && it.text.count(Char::isDigit) >= 3 && seconds(it.text) == null && digit(it) == null }
        val name = fresh.filter { i -> i !== number && !button(i) && i.text.trim().length in 2..40 && i.text.any(Char::isLetter) && !RINGS.containsMatchIn(i.text) && !DIALS.containsMatchIn(i.text) && digit(i) == null && !(i.press && i.id.isNotEmpty() && tokens(i.id).any { it == "btn" || it == "button" }) }
            .maxByOrNull { i -> (if (tokens(i.id).any { it in setOf("name", "caller", "contact") }) 1000 else 0) + (i.bottom - i.top) - (number?.let { abs(it.y - i.y) / 4 } ?: 0) }
        return Reading(phase, name?.text?.trim().orEmpty(), number?.text?.trim().orEmpty(), time, answer, end, find(look, MUTE), unsure = time == null && !answers && !ends && !rings && !dials && asRing == asTalk)
    }

    // ------------------------------------------------------------------ the number keys

    private val KEY = Regex("^\\s*([0-9*#＊＃])\\s*(?:[A-Za-z]{2,4}|\\+)?\\s*$")
    private val KEY_ID = Regex("(?:^|[a-z_])([0-9])$")
    /** Which number key this is. */
    fun digit(i: Seen): Char? {
        if (!i.press) return null
        KEY.find(i.text)?.let { return when (val c = it.groupValues[1][0]) { '＊' -> '*'; '＃' -> '#'; else -> c } }
        if (i.text.isNotBlank()) return null
        val id = i.id.substringAfterLast('/').lowercase()
        if (tokens(id).any { it in setOf("star", "asterisk", "xing", "xinghao") }) return '*'
        if (tokens(id).any { it in setOf("pound", "hash", "sharp", "jing", "jinghao") }) return '#'
        return KEY_ID.find(id)?.groupValues?.get(1)?.get(0)
    }
    /** All ten digits, when the app shows them as keys of their own. */
    fun pad(look: Look): Map<Char, Seen>? {
        val m = HashMap<Char, Seen>(); for (i in look.items) digit(i)?.let { d -> val b = m[d]; if (b == null || (i.right - i.left) * (i.bottom - i.top) > (b.right - b.left) * (b.bottom - b.top)) m[d] = i }
        return m.takeIf { ('0'..'9').all(m::containsKey) && m.getValue('1').y < m.getValue('7').y && m.getValue('1').x < m.getValue('3').x }
    }
    /** The key that starts the call: by its name, near the number keys, or whatever is right below the zero. */
    fun callKey(look: Look, pad: Map<Char, Seen>): Seen? {
        val zero = pad.getValue('0'); val mid = (pad.getValue('1').x + pad.getValue('3').x) / 2
        val free = look.items.filter { it.press && digit(it) == null }
        return free.filter { means(it, CALL) > 0 && means(it, NOT_CALL) == 0 && means(it, END) == 0 }.minByOrNull { hypot((it.x - mid).toFloat(), (it.y - zero.bottom).toFloat()) }
            ?: free.filter { it.top >= zero.bottom - 4 && it.left <= mid && it.right >= mid && it.right - it.left < look.w / 2 }.minByOrNull { it.top }
    }
    /** Where a key is when the app draws its keys itself: "1" and "#" were shown, the rest lies between them. */
    fun between(one: Spot, hash: Spot, d: Char): Pair<Float, Float>? {
        val i = "123456789*0#".indexOf(d); if (i < 0) return null
        return (one.x + (hash.x - one.x) * (i % 3) / 2f) to (one.y + (hash.y - one.y) * (i / 3) / 3f)
    }
    /** What the app shows as typed so far, or null when it can't be read. */
    fun typed(look: Look): String? = look.items.filter { !(it.press && digit(it) != null) && it.text.isNotBlank() && Regex("[+*#\\d\\s()\\-]+").matches(it.text) && it.text.any(Char::isDigit) }.maxByOrNull { it.bottom - it.top }?.text?.filter { it.isDigit() || it in "+*#" }

    // ------------------------------------------------------------------ which app it is

    private val BT = Regex("bluetooth|蓝牙|藍牙|(?:^|[._])bt|bt(?:phone|call|dial|hfp|music)", RegexOption.IGNORE_CASE)
    private val PHONE = Regex("phone|dial|call|电话|電話|फ़ोन|फोन|телефон", RegexOption.IGNORE_CASE)
    /** Phone apps of units we know by name: the GT6's (ZXW), and two other makers' whose units share many parts. */
    val KNOWN = listOf("com.szchoiceway.btsuite", "com.syu.bt", "com.wits.ksw.bt")
    /** How much an app looks like the unit's Bluetooth phone; 0: not at all. */
    fun looksLike(label: String, pkg: String): Int {
        if (pkg in KNOWN) return 4
        if (pkg.startsWith("com.google.") || pkg.startsWith("com.gemai.") || pkg.startsWith("com.whatsapp")) return 0
        val bt = BT.containsMatchIn(label) || BT.containsMatchIn(pkg); val ph = PHONE.containsMatchIn(label) || PHONE.containsMatchIn(pkg.substringAfter('.'))
        return if (bt && ph) 3 else if (PHONE.containsMatchIn(label)) 2 else if (bt || ph) 1 else 0
    }
}
