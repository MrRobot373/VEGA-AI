package com.gemai.gemvoice

import com.gemai.gemvoice.Words.W
import com.gemai.gemvoice.nlu.Parse
import com.gemai.gemvoice.nlu.Quantity

/**
 * Commands understood word by word. A sentence counts only when every word in it has a known meaning ([Words]) and together they
 * ask for one clear thing, so "AC on low", "एसी धीमा चलाओ" and "AC kam speed pe chalao" are the same request and a story about
 * an AC is none. Everything else goes on to the other readers.
 */
object Exact {
    private const val TEMP_LOW = 15f; private const val TEMP_HIGH = 28f
    private fun p(i: String, n: Float? = null, zone: String? = null, unit: String? = null) =
        Parse(i, zone = zone, quantities = if (n == null) emptyList() else listOf(Quantity(n.toDouble(), unit)), confidence = 1.0, source = "rules")

    private class S(all: List<W>) {
        val many = all.any { it.c == "many" }; val no = all.any { it.c == "no" }; val cooling = all.any { it.c == "cooling" }
        private val pane = all.any { it.c == "window" || it.c == "door" || it.c == "roof" } && all.none { it.c == "defog" || it.c == "steam" }
        // "Mere liye 21": mine, but "open the window for me" is nobody's in particular. "Band karo" shuts a window and stops everything else.
        /** "Pankha tez karo": faster, when nothing says how fast. */
        val fast = all.any { it.c == "fast" } && all.none { it.c == "high" }
        val car = all.any { it.c == "car" }
        val w = all.filter { it.c != "car" }.map { if (it.c == "fast") W("high") else it }.filter { it.c != "many" && it.c != "no" && (it.c != "forme" || all.any { n -> n.c == "n" } && all.any { n -> n.c == "pass" }) }
            .map { if (it.c == "cooling") W("cold") else if (it.c == "forme") W("me") else if (it.c == "close" && !pane) W("off") else it }
        val c: Set<String> = w.map { it.c }.toSet(); val n: List<W> = w.filter { it.c == "n" }
        fun has(vararg x: String) = x.all { it in c }; fun any(vararg x: String) = x.any { it in c }
        fun only(allowed: String): Boolean { val a = allowed.split(' ').toSet(); return c.all { it in a || it == "n" } }
        fun at(x: String) = w.indexOfFirst { it.c == x }; fun last(x: String) = w.indexOfLast { it.c == x }
        val one: Float? get() = n.singleOrNull()?.n
    }

    /** What [text] asks for, one thing after the other; null: not understood word by word. */
    fun read(text: String, rhd: Boolean = true): List<Parse>? = whole(text, rhd) ?: wish(text)?.let { whole(it, rhd) }

    /**
     * "Hawa aa rahi hai, aage ki windows band karo": a reason, then what is wanted. Only what is wanted; null when the first part
     * is a condition, a question, somebody's words or a no.
     */
    fun wish(text: String): String? {
        val t = text.trim(); if (NOT_A_REASON.containsMatchIn(com.gemai.gemvoice.nlu.Text.fold(t))) return null
        val at = t.lastIndexOf(',').takeIf { it > 0 }?.let { it + 1 } ?: REASON.findAll(t).lastOrNull()?.range?.last?.plus(1) ?: return null
        val first = t.substring(0, at).trim(' ', ','); val then = t.substring(at).trim(' ', ',')
        // "AC on karo, windows band karo": two commands, no reason.
        if (whole(first, true) != null || Said.one(first) != null) return null
        // "The passenger wants to get out, open her door": hers is the passenger's.
        if (HERS.containsMatchIn(then) && Words.read(first, loose = true)?.any { w -> w.c == "pass" } != true) return null
        val whose = HERS.replace(then, "passenger ")
        return whose.takeIf { it.split(' ').size >= 2 && first.split(' ').size in 2..8 }
    }
    private val HERS = Regex(com.gemai.gemvoice.nlu.Text.pattern("\\b(?:uska|uski|uske|unka|unki|unke|his|her|their)\\s|(?:उसका|उसकी|उसके|उनका|उनकी|उनके)\\s"), RegexOption.IGNORE_CASE)
    private val REASON = Regex(com.gemai.gemvoice.nlu.Text.pattern("(?<=\\s)(?:hai|hain|hoon|hun|gaye|gaya|gayi|है|हैं|हूँ|हूं|गए|गया|गई)(?=\\s+\\S+\\s+\\S)"), RegexOption.IGNORE_CASE)
    private val NOT_A_REASON = Regex(com.gemai.gemvoice.nlu.Text.pattern("\\b(?:if|when|whenever|after|before|until|till|unless|once|while|said|says|told|don'?t|do not|never|not|agar|jab|tab|toh?|jaise|bola|boli|kaha|kehna|mat|nahi|nahin|what|why|how|who|where|does|remind|yaad|message|whatsapp|call|play|search|note|likho|minutes?|ghante|baje|hours?|seconds?)\\b|अगर|(?:^|\\s)(?:जब|तो|कि|मत|नहीं|क्या|क्यों|कैसे|याद|बोला|कहा|मैसेज|कॉल|मिनट|घंटे|बजे|नोट)(?=\\s|$)"), RegexOption.IGNORE_CASE)

    internal fun whole(text: String, rhd: Boolean): List<Parse>? {
        val s = S(Words.read(text) ?: return null)
        // "No, the passenger window": a correction, not a wish for none.
        if (s.no && Regex("^\\s*no\\s*(?:,|(?:no|the|my|that|this|i)\\b)", RegexOption.IGNORE_CASE).containsMatchIn(text)) return null
        if (s.w.size < 2 && !(s.n.size == 1 && s.one!! % 1f == .5f && s.one!! in TEMP_LOW..TEMP_HIGH && Words.split(text).size > 2)) return null
        return locks(s) ?: seats(s, rhd) ?: panes(s, rhd) ?: climate(s) ?: mood(s)
    }

    /** "Lock the car", "doors locked": all of them lock together. */
    private fun locks(s: S): List<Parse>? = if (s.has("lock") != s.has("unlock") && s.only("lock unlock door all on") && (s.car || s.has("door")) && s.n.isEmpty()) listOf(p(if (s.has("lock")) "body.lock.lock" else "body.lock.unlock")) else null

    // ------------------------------------------------------------------ climate
    private const val ZONES = "me driver pass side only both all"
    private fun level(s: S): Float? = when { s.has("low") && !s.any("med", "high", "max") -> 1f; s.has("med") && !s.any("low", "high") -> 2f; s.has("high") && !s.any("low", "med") -> 3f; s.has("max") -> 3f; s.has("min") -> 1f; else -> null }
    private fun climate(s: S): List<Parse>? {
        if (s.any("q", "seat", "door", "mirror", "but") || s.has("other") && s.n.size != 2 || s.has("window") && !s.any("defog", "steam")) return null
        val warm = s.any("hot", "heat"); val cold = s.has("cold")
        // The air and the glass.
        if (s.has("recirc") && s.only("recirc on off air ac")) return if (s.has("ac") && !s.has("off")) listOf(p("hvac.ac.on", zone = "start"), p("hvac.recirc.on")) else listOf(p(if (s.has("off")) "hvac.recirc.off" else "hvac.recirc.on"))
        if (s.has("ac", "air", "fresh", "off") && s.only("ac on off air fresh here")) return if (s.at("ac") < s.at("air") && s.has("on")) listOf(p("hvac.ac.on", zone = "start"), p("hvac.recirc.on")) else null
        if (s.has("air", "fresh") && !s.has("off") && s.only("air fresh on open here state")) return if (s.has("state")) null else listOf(p("hvac.recirc.off"))
        if (s.has("ac", "air", "here", "on") && s.only("ac air here on") && s.at("ac") < s.at("air")) return listOf(p("hvac.ac.on", zone = "start"), p("hvac.recirc.on"))
        if (s.has("air", "here") && s.any("on") && s.only("air here on only")) return listOf(p("hvac.recirc.on"))
        if (s.has("air", "face", "feet") && s.only("air face feet both on front")) return listOf(p("hvac.mode.mixed"))
        if (s.has("air", "feet") && s.only("air feet on side down")) return listOf(p("hvac.mode.feet"))
        if (s.has("air", "face") && s.only("air face front on up")) return listOf(p("hvac.mode.face"))
        if (s.has("defog") || s.has("steam", "off") && s.any("glass", "window")) if (s.only("defog steam glass window front rear on off all clean") && (s.has("front") != s.has("rear") || s.has("glass") && !s.has("rear"))) {
            val off = if (s.has("defog")) s.has("off") && !s.has("steam") else false; val rear = s.has("rear")
            return listOf(p("hvac.${if (rear) "rear_defrost" else "front_defrost"}.${if (off) "off" else "on"}"))
        }
        if (s.has("auto") && s.any("climate", "ac") && s.only("auto climate ac on off temp")) return listOf(p(if (s.has("off")) "hvac.auto.off" else "hvac.auto.on"))
        val temps = s.n.filter { it.n!! in 10f..40f }
        // "21 on my side, 25 on the other", "mujhe 21 aur passenger ko 25": the one that isn't named is the other one.
        if (s.n.size == 2 && temps.size == 2 && s.any("me", "driver") != s.has("pass") && s.only("me driver pass other side temp deg ac on climate")) {
            val named = s.w.indexOfFirst { it.c == "me" || it.c == "driver" || it.c == "pass" }; val a = s.w.indexOf(temps[0]); val b = s.w.indexOf(temps[1])
            val first = if (s.has("other")) named < s.at("other") else kotlin.math.abs(named - a) < kotlin.math.abs(named - b) || named < a
            val who = if (s.has("pass")) "passenger" else "driver"; val else_ = if (who == "driver") "passenger" else "driver"
            return listOf(p("hvac.temp.set", temps[0].n, if (first) who else else_, "degree"), p("hvac.temp.set", temps[1].n, if (first) else_ else who, "degree")).sortedBy { it.zone }
        }
        // Two sides, two temperatures: said in the same order.
        if (s.n.size == 2 && temps.size == 2 && s.any("me", "driver") && s.has("pass") && s.only("me driver pass side temp deg ac on climate")) {
            val who = s.w.filter { it.c == "me" || it.c == "driver" || it.c == "pass" }.map { if (it.c == "pass") "passenger" else "driver" }.distinct()
            return who.zip(temps).map { (z, t) -> p("hvac.temp.set", t.n, z, "degree") }
        }
        if (s.has("fan") && !s.any("light", "screen", "mood")) return fan(s)
        val about = s.any("temp", "deg", "ac", "climate") || warm || cold
        if (s.n.size > 1 || !about && !(s.n.size == 1 && (s.one!! % 1f == .5f && s.one!! in TEMP_LOW..TEMP_HIGH || s.any("me", "driver", "pass") && s.one!! in TEMP_LOW..TEMP_HIGH || s.has("here") && s.one!! in 10f..45f))) return null
        if (!s.only("$ZONES temp deg ac climate on off low med high max min up down little hot heat cold here speed air state too")) return null
        val zone = if (s.any("me", "driver") && !s.any("pass", "both", "all") && s.any("side", "only", "driver")) "driver" else if (s.has("pass") && !s.any("me", "driver", "both", "all")) "passenger" else null
        val off = s.has("off"); val v = s.one
        if (v != null) {
            if (off || s.any("low", "med", "high", "max", "min", "state", "too")) return null
            // "3 degrees warmer", "temperature 2 neeche": by so much. "Up to 24" and "24 tak badhao": to it.
            val more = s.has("up") || s.has("hot"); val less = s.has("down") || s.has("cold")
            // "Have the car cool by 8": a time.
            if (s.car && !s.any("temp", "deg", "ac") && !s.n[0].to) return null
            if (v < 13f && v > 0f && more != less && !s.n[0].to && (s.any("temp", "deg") || warm || cold)) return listOf(p(if (more) "hvac.relative.warmer" else "hvac.relative.cooler", v, zone))
            if (s.has("ac") && v in 1f..3f && v % 1f == 0f && !s.any("deg", "temp", "up", "down")) return listOf(p("hvac.ac.set", v))
            if (v < 10f || v > 99f || warm && cold) return null
            if (s.has("ac")) return listOf(p("hvac.ac.at", v, zone, "degree"))
            return listOf(p("hvac.temp.set", v, zone, "degree"))
        }
        if (s.any("state", "too")) return null
        // "My side a bit cooler", "passenger side thodi garam": only that half.
        if (s.has("side") && s.n.isEmpty() && s.has("hot") != s.has("cold") && (s.any("me", "driver") || s.has("pass")) && s.only("me driver pass side hot cold little temp")) return listOf(p(if (s.has("hot")) "hvac.relative.warmer" else "hvac.relative.cooler", null, if (s.has("pass")) "passenger" else "driver"))
        if (s.has("hot", "up") && !cold && s.only("hot heat up little temp ac here")) return listOf(p("hvac.relative.warmer", null, zone))
        if (s.has("climate") && s.only("climate on off")) return listOf(p(if (s.has("off")) "hvac.climate.off" else "hvac.climate.on")).takeIf { s.any("on", "off") }
        // The coldest and the warmest there is.
        if (!off && s.any("max", "min") && !s.any("low", "med", "high", "little")) {
            if (!s.any("temp", "deg") && zone == null && s.has("max") && (s.cooling && !warm || s.has("heat") && !cold)) return listOf(p(if (cold) "hvac.mode.max_cool" else "hvac.mode.max_heat"))
            if (s.has("temp") || warm || cold) {
                val high = when { warm && !cold -> true; cold && !warm -> false; s.has("min") || s.has("down") -> false; else -> true }
                return if (s.has("ac") && !high) listOf(p("hvac.ac.at", TEMP_LOW, zone, "degree")) else listOf(p("hvac.temp.set", if (high) TEMP_HIGH else TEMP_LOW, zone, "degree"))
            }
            if (s.has("ac")) return listOf(if (s.has("max") || s.has("speed")) (if (s.has("min")) p("hvac.ac.set", 1f) else p("hvac.mode.max_cool")) else p("hvac.ac.set", 1f))
            return null
        }
        if (s.has("ac") && !s.any("temp", "hot", "heat", "cold")) {
            if (off) return if (s.any("low", "med", "high", "up", "down")) null else if (s.only("ac off on")) listOf(p("hvac.ac.off")) else null
            val l = level(s) ?: if (s.has("little") && s.only("ac little on")) 1f else if (s.has("down", "speed")) 1f else if (s.has("up", "speed")) 3f else null
            return l?.let { listOf(p("hvac.ac.set", it)) }
        }
        return null
    }

    private fun fan(s: S): List<Parse>? {
        if (s.has("state")) return null
        if (s.has("ac") || s.any("temp", "deg")) {
            // "AC at 20 and fan 3": the number beside the fan is the fan's.
            if (!s.only("ac fan speed temp deg on climate low med high max")) return null
            val f = s.at("fan"); val t = s.n.firstOrNull { it.n!! in 10f..40f } ?: return null
            val after = s.w.drop(f + 1).takeWhile { it !== t }.firstOrNull { it.c == "n" }; val l = (after ?: s.n.firstOrNull { it !== t })?.n ?: level(s) ?: return null
            if (l !in 1f..9f || s.n.size > 2) return null
            return listOf(p(if (s.has("ac")) "hvac.ac.at" else "hvac.temp.set", t.n, null, "degree"), p("hvac.fan.set", l))
        }
        if (!s.only("fan speed low med high max min on off up down little air front")) return null
        val v = s.one
        // "The fan up one": by one step.
        if (v != null && s.has("up") != s.has("down") && v in 1f..2f && !s.n[0].to && !s.has("off")) return List(v.toInt()) { p(if (s.has("up")) "hvac.relative.fan_up" else "hvac.relative.fan_down") }
        if (v != null) return if (s.any("off", "up", "down") || v !in 0f..10f) null else listOf(p("hvac.fan.set", v))
        if (s.has("off")) return if (s.any("low", "med", "high", "max", "min", "up", "down", "little")) null else listOf(p("hvac.fan.set", 0f))
        if (s.fast && s.only("fan speed high on")) return listOf(p("hvac.relative.fan_up"))
        if (s.has("little") || s.any("up", "down") && level(s) == null) return if (s.has("up") || s.has("high")) listOf(p("hvac.relative.fan_up")) else if (s.has("down") || s.has("low")) listOf(p("hvac.relative.fan_down")) else null
        return level(s)?.let { listOf(p("hvac.fan.set", it)) }
    }

    // ------------------------------------------------------------------ seats
    private fun seats(s: S, rhd: Boolean): List<Parse>? {
        if (!s.has("seat") || s.has("q") || s.n.size > 1 || !s.only("seat fan deg behindme behindpass $ZONES left right front rear hot heat cold vent sweat too state on off low med high max min up down little pct forward backward recline upright back air height")) return null
        val rear = s.has("rear") && !s.has("upright"); val zones: List<String> = when {
            s.any("behindme", "behindpass") -> listOf(if (s.has("behindme") == rhd) "rear_right" else "rear_left")
            s.any("me", "driver") && s.has("pass") && !rear -> listOf("driver", "passenger")
            rear -> if (s.has("left") == s.has("right")) listOf("rear") else listOf(if (s.has("left")) "rear_left" else "rear_right")
            s.has("front") && (s.any("both", "all")) || s.has("both") && !s.has("rear") -> listOf("driver", "passenger")
            s.has("pass") -> listOf("passenger"); else -> listOf("driver") }
        // "Heat my seat put the fan on low", "meri seat garam karo 24 degree karo": two wishes, and not for here.
        if (s.has("fan") && s.any("hot", "heat", "cold", "vent", "sweat") || s.has("deg") && !s.has("back")) return null
        val warm = s.any("hot", "heat"); val cool = s.any("cold", "vent", "sweat", "fan"); val v = s.one; val off = s.has("off")
        val named = s.any("me", "driver", "pass", "front", "rear", "both", "behindme", "behindpass")
        if (warm || cool) {
            if (s.any("recline", "upright", "forward", "backward", "pct", "height")) return null
            // "My seat is too cold, heat it up": what is asked comes last; "too hot, heating off" is the heating's.
            val heat = if (s.any("vent", "fan")) false else if (s.any("sweat") && s.has("cold")) false else if (warm && cool) maxOf(s.last("hot"), s.last("heat")) > s.last("cold") else warm
            if (s.has("too") || s.has("state")) { if (!(warm && cool) && !off && !s.has("sweat") && !s.has("on")) return null }
            val kind = if (heat) "heat" else "vent"
            if (!named && !off) return null
            if (off) return if (v != null || level(s) != null || s.any("up", "down")) null else if (!named) null else zones.map { p("seat.$kind.off", zone = it) }
            val l = v ?: level(s)
            if (l == null) return if (s.any("up", "down") && !(warm && s.has("up"))) null else zones.map { p("seat.$kind.on", zone = it) }
            return if (l !in 0f..5f) null else zones.map { p(if (l == 0f) "seat.$kind.off" else "seat.$kind.set", l, it, "level") }
        }
        if (s.has("upright") && s.has("recline") && s.only("seat me driver pass recline upright too state")) return listOf(p("seat.upright", zone = if (s.has("pass")) "passenger" else "driver"))
        if (s.any("state", "too") || off || zones.size != 1 || s.has("rear") && !s.any("front", "pass", "me", "driver")) return null
        val z = if (s.has("pass")) "passenger" else "driver"
        if (v != null) return if (s.has("height")) listOf(p("seat.height.set", v, z, "percent")) else if (s.has("back") && v in 0f..60f && !s.has("pct") && s.only("seat back me driver pass deg")) listOf(p("seat.recline.set", v, z, "degree")) else if (v in 0f..100f && (s.has("pct") || v > 10f) && !s.has("deg") && s.only("seat me driver pass pct")) listOf(p("seat.slide.set", v, z, "percent")) else null
        if (s.has("recline")) return listOf(p("seat.recline_more", zone = z))
        if (s.has("upright") && !s.has("back")) return listOf(p("seat.upright", zone = z))
        if (s.w.count { it.c == "rear" } == 2 && s.has("pass") && s.only("seat pass rear little")) return listOf(p("seat.recline_more", zone = z))
        if (s.has("back") && s.has("rear")) return listOf(p("seat.recline_more", zone = z))
        if (s.has("up") != s.has("down") && s.only("seat me driver pass up down little height")) return listOf(p(if (s.has("up")) "seat.raise" else "seat.lower", zone = z))
        return null
    }

    // ------------------------------------------------------------------ windows, doors, sunroof
    private fun panes(s: S, rhd: Boolean): List<Parse>? {
        if (s.has("q") || s.has("state") || s.no) return null
        // The switches of the rear windows.
        if (s.has("wlock")) return if (s.only("wlock rear on off lock unlock all")) listOf(p(if (s.any("off", "unlock")) "body.window_lock.off" else "body.window_lock.on")) else null
        if (s.has("wswitch")) return if (!s.only("wswitch rear on off lock unlock all window")) null else if (s.has("rear") && s.any("on", "off", "lock", "unlock") || s.any("on", "off")) listOf(p(if (s.w.any { it.c == "lock" } || s.has("off") && s.has("rear")) "body.window_lock.on" else if (s.has("rear") || s.has("off")) "body.window_lock.off" else "body.window_lock.on")) else null
        if (s.has("roof") && !s.has("window")) {
            if (!s.only("roof open close off half little pct up down on")) return null
            if (s.has("half") || s.has("little") && s.any("open", "on") || s.one != null && s.one!! in 1f..99f) return listOf(p("body.sunroof.part"))
            return null
        }
        val rest = s.any("but", "other") && s.any("me", "driver", "pass") && s.any("open", "close") && !s.any("door", "seat"); val pane = s.has("glass") && !s.any("front", "clean", "defog", "steam", "wswitch") && s.any("me", "driver", "pass", "left", "right", "rear", "all", "side"); val door = s.has("door"); if (!rest && !pane && door == s.has("window") || s.any("mood", "light", "steam", "defog", "clean") || s.has("glass") && !pane) return null
        if (!s.only("window glass door me driver pass front rear left right both all other but only side behindme behindpass open close off on up down half little pct max unlock lock")) return null
        // Locking the rear windows is a switch of its own.
        if (s.any("lock", "unlock")) return if (!door && s.has("rear") && s.only("window rear all both lock unlock")) listOf(p(if (s.has("unlock")) "body.window_lock.off" else "body.window_lock.on")) else null
        val closing = s.any("close", "off") || s.has("up") && !s.has("open"); val opening = s.any("open", "down")
        if (closing == opening && !(opening && s.has("close").not() && s.one != null)) { if (!(s.one != null && !closing)) return null }
        val zone = zone(s, rhd) ?: return null
        if (door) { if (s.any("up", "down", "little", "half", "pct", "on") || s.n.isNotEmpty() || zone.startsWith("but_")) return null; return listOf(p(if (closing) "body.door.close" else "body.door.open", zone = zone)) }
        val v = s.one
        if (s.n.size > 1) return null
        if (v != null) return if (v !in 0f..100f || !s.has("pct") && v < 5f) null else if (closing && s.has("close")) null else listOf(p("window.set", v, zone, "percent"))
        if (s.has("half")) return listOf(p("window.set", 50f, zone, "percent"))
        if (s.has("little")) return listOf(if (closing) p("window.relative", -25f, zone, "percent") else if (s.has("open")) p("window.vent", zone = zone) else p("window.relative", 20f, zone, "percent"))
        return listOf(p(if (closing) "window.close" else "window.open", zone = zone))
    }
    /** Which ones: "driver", "rear_left", "front", "left_side", "all", "but_driver" …; null when that wasn't said. */
    private fun zone(s: S, rhd: Boolean): String? {
        fun side(left: Boolean) = if (left == rhd) "front_passenger" else "driver"
        if (s.has("behindme")) return if (rhd) "rear_right" else "rear_left"
        if (s.has("behindpass")) return if (rhd) "rear_left" else "rear_right"
        val one = if (s.any("me", "driver")) "driver" else if (s.has("pass")) "front_passenger" else null
        if (s.any("but", "other")) return if (one != null && !(s.any("me", "driver") && s.has("pass")) && !s.any("left", "right", "front", "rear") && (s.has("but") || s.any("all", "other"))) "but_$one" else if (s.has("other") && one == null && !s.any("left", "right", "front", "rear", "but")) "but_driver" else null
        if (one != null && s.has("pass") && s.any("me", "driver")) return if (s.any("rear", "left", "right", "all")) null else "front"
        if (s.has("left") && s.has("right")) return if (s.has("rear")) "rear" else if (s.has("front")) "front" else null
        val side = if (s.has("left")) true else if (s.has("right")) false else null
        if (side != null) return if (one != null) null else if (s.has("rear")) (if (side) "rear_left" else "rear_right") else if (s.has("front")) side(side) else if (s.any("all", "both") || s.has("side") && s.many || s.many) (if (side) "left_side" else "right_side") else side(side)
        if (s.has("front") && s.has("rear")) return if (one == null) "all" else null
        if (s.has("rear")) return if (one == null) "rear" else null
        if (one != null) return if (s.has("all")) null else one
        if (s.has("front")) return "front"
        return if (s.has("all") || s.many && !s.has("both")) "all" else null
    }

    // ------------------------------------------------------------------ mood light
    private fun mood(s: S): List<Parse>? {
        if (s.any("q", "seat", "window", "screen", "ac", "fan") || s.n.isNotEmpty() || s.has("state") && !s.has("too")) return null
        val cols = s.w.filter { it.c.startsWith("c:") }.map { it.c.drop(2) }
        fun lit(x: S) = x.c.filter { it != "on" && it != "up" && !it.startsWith("c:") }
        if (cols.size == 2 && s.has("dash", "door") && lit(s).all { it in "dash door light mood colour cabin".split(' ') }) {
            // The colour that stands nearest to its place.
            val at = s.w.indexOfFirst { it.c == "dash" }; val dt = s.w.indexOfFirst { it.c == "door" }; val ci = s.w.indices.filter { s.w[it].c.startsWith("c:") }
            val dashFirst = at < dt; val (a, b) = cols; return if (dashFirst) listOf(two(a, b)) else listOf(two(b, a))
        }
        if (cols.size == 1) {
            if (s.has("door") && (s.any("light", "only", "on") || s.w.size <= 3) && lit(s).all { it in "door light mood colour only".split(' ') }) return listOf(p("cabin.color.door.set").copy(color = cols[0]))
            if (s.any("mood", "cabin", "light") && !s.has("door") && lit(s).all { it in "mood light cabin colour here air".split(' ') } && (s.has("mood") || s.has("cabin") || s.has("light") && s.w.size <= 4)) return listOf(p("cabin.color.ambient.set").copy(color = cols[0]))
            return null
        }
        if (!s.has("mood")) return null
        if (!s.only("mood light on off up down little bright dim high low too max min cabin state")) return null
        if (s.has("off")) return if (s.any("up", "down", "bright", "dim", "high", "low", "too", "max", "min")) null else listOf(p("cabin.light.ambient.off"))
        val less = s.any("dim", "down", "low", "min") || s.has("too") && s.any("bright", "high", "up"); val more = !less && s.any("bright", "up", "high", "max")
        return if (less) listOf(p("cabin.brightness.ambient.down")) else if (more) listOf(p("cabin.brightness.ambient.up")) else null
    }
    private fun two(dash: String, doors: String) = p("cabin.color.both.set").copy(color = dash, slots = mapOf("doors" to doors))
}
