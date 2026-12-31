package com.gemai.ivi2.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.demoui.platform.GemAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Calls of a phone that is paired with the unit's own Bluetooth. Many head units have a second Bluetooth chip for the
 * phone, which Android knows nothing about: only the unit's own phone app sees those calls. Once the driver has chosen
 * that app, this follows its call screen, shows the call in this app's look in front of it, and presses its buttons.
 * Whenever a press has no effect, the unit's own screen is shown instead, so a call can always be taken or ended.
 */
@SuppressLint("StaticFieldLeak")
object UnitPhone : GemAccess.Watch {
    /** How this sees and touches the other app; replaced in tests. All of it waits for another app, so none of it may hold up the screen. */
    interface Hands {
        /** The windows of [pkgs] now on the screen, the front one first; null: of every other app. */
        suspend fun look(pkgs: Set<String>?): List<Look>
        suspend fun press(i: Seen): Boolean
        suspend fun tap(x: Int, y: Int): Boolean
        fun open(pkg: String): Boolean
        val size: Pair<Int, Int>
    }

    private lateinit var ivi: Ivi
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var service: AccessibilityService? = null
    private var hands: Hands? = null
    /** The same eyes and hands for the unit's radio app. */
    internal val reach: Hands? get() = hands
    private var other: String? = null
    internal fun alsoWatch(pkg: String) { if (other != pkg) { other = pkg; follow() } }
    /** The names of the screens the phone app opened last, by app. */
    private val screens = HashMap<String, String>()

    var learnt by mutableStateOf<Learnt?>(null); private set
    /** Android lets this app see and press the other one's buttons. */
    var allowed by mutableStateOf(false); private set
    /** What our windows in front of the unit's call screen belong to. */
    val window: android.content.Context? get() = service
    val takes get() = allowed && learnt?.takes == true
    val dials get() = allowed && learnt?.dials == true

    /** This app's own screen is drawn in front of the unit's call screen. */
    var covering by mutableStateOf(false); private set
    /** Our windows let a touch through to the app below, for the moment one is made for it. */
    var through by mutableStateOf(false); private set

    fun attach(i: Ivi) {
        ivi = i; learnt = Learnt.of(i.text("unitPhone")); if (learnt != null || service == null) forget(); GemAccess.watch = this
    }
    private fun forget() { watching?.cancel(); watching = null; working?.cancel(); teaching?.cancel(); teaching = null; strip = null; catching = null; call = null; covering = false; aside = false; stuck = false }
    /** Tests bring their own eyes and hands, and their own clock. */
    internal fun with(h: Hands?, s: CoroutineScope) { scope = s; hands = h; allowed = h != null }

    override fun on(service: AccessibilityService) { this.service = service; hands = Real(service); allowed = true; follow(); scope.launch { see() } }
    override fun off() { service = null; hands = null; allowed = false; forget() }
    override fun event(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString()
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != null) e.className?.toString()?.takeIf { "." in it && !it.startsWith("android.widget") && !it.startsWith("android.view") }?.let { screens[pkg] = it.substringAfterLast('.') }
        val l = learnt ?: return
        if (pkg != null && pkg !in l.all) return
        soon?.cancel(); soon = scope.launch { delay(90); see() }
    }
    private var soon: Job? = null

    /** Only the chosen app is followed, next to the two chats Gem sends messages in; every app only while it is being shown. */
    private fun follow() {
        val s = service ?: return
        val info = s.serviceInfo ?: return
        info.packageNames = if (teaching != null) null else (setOf("com.whatsapp", "org.telegram.messenger") + learnt?.all.orEmpty() + listOfNotNull(other)).toTypedArray()
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED
        runCatching { s.serviceInfo = info }
    }

    private fun save(l: Learnt?) { learnt = l; ivi.keep("unitPhone", l?.json().orEmpty()); follow() }
    fun choose(pkg: String?) { save(pkg?.let { p -> learnt?.takeIf { it.pkg == p } ?: Learnt(p) }) }

    /** The unit's apps that look like its Bluetooth phone, the likeliest first. */
    fun candidates(): List<Pair<String, String>> {
        val pm = ivi.app.packageManager
        // The unit may keep its phone app out of the app list.
        val known = PhoneScreen.KNOWN.mapNotNull { p -> runCatching { p to pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrNull() }
        return (known + ivi.m.appList.filter { it.installed && it.pkg != null }.map { it.pkg!! to it.label }).distinctBy { it.first }.map { it to PhoneScreen.looksLike(it.second, it.first) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
    /** Opens an app that has no entry in the app list by the screen of it that sounds most like a phone. */
    private fun entry(pkg: String): Intent? {
        val pm = ivi.app.packageManager
        pm.getLaunchIntentForPackage(pkg)?.let { return it }
        val all = runCatching { pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_ACTIVITIES).activities.orEmpty().filter { it.exported && it.enabled } }.getOrDefault(emptyList())
        val a = all.maxByOrNull { a -> val n = a.name.substringAfterLast('.').lowercase(); listOf("dial" to 4, "phone" to 3, "main" to 3, "call" to 1, "bt" to 1).sumOf { (w, v) -> if (w in n) v else 0 } } ?: return null
        return Intent().setClassName(pkg, a.name)
    }

    // ------------------------------------------------------------------ a call going on

    private class Now(val id: String) {
        var name = ""; var number = ""; var phase = CallPhase.RINGING; var since = 0L; var placed = false; var answered = false
        /** Its buttons as last seen, for when the screen can't be read at the moment they are needed. */
        var answer: Seen? = null; var end: Seen? = null
        var seenAt = 0L; var missed = 0; val began = SystemClock.elapsedRealtime(); var ours = false; var over: String? = null
    }
    private var call: Now? = null
    private var count = 0
    private var watching: Job? = null
    private var working: Job? = null
    /** The driver went to another app, or a press failed: the unit's screen isn't covered. */
    private var aside = false
    private var stuck = false
    /** Keeps the cover up while a number is being dialled. */
    private var curtain = false
    private var last: Reading? = null
    /** The phone app shows its ordinary screen, or no window at all: there is no call. Not being able to read it is not that. */
    private var gone = false

    private suspend fun looks() = learnt?.let { l -> hands?.look(l.all) }.orEmpty()
    /** One look at a time, so that an older one never comes in after a newer one. */
    private val eyes = Mutex()

    /** Looks at the phone app and brings our own screens in line with it. */
    private suspend fun see(): Reading? = eyes.withLock { if (hands == null || teaching != null) null else learnt?.let { l -> took(l, looks()) } }
    private fun took(l: Learnt, all: List<Look>): Reading? {
        if (teaching != null) return null
        val hit = all.map { it to PhoneScreen.read(it, l) }.firstOrNull { it.second.phase != null }
        val now = SystemClock.elapsedRealtime(); val clock = System.currentTimeMillis()
        if (hit == null) {
            last = null; gone = all.isEmpty() || all.any { ordinary(l, it) }
            val c = call ?: return null
            if (curtain) return null
            // The driver put this screen or another app in front of the call: it goes on, only out of sight. When this
            // screen comes back by itself, that is because the phone app closed its own.
            val behind = all.isEmpty() && ivi.launchedAt > c.seenAt
            if (behind) { covering = false; return null }
            val since = (now - maxOf(c.seenAt, c.began)) / minOf(slow, 4)
            if (++c.missed < 2) return null
            // Its ordinary screen is back, or its window is closed: the call is over. Nobody is told so for any other
            // reason, as the other side may still be listening.
            if (gone) { if (since > (if (all.isEmpty()) 1800 else 500)) finish() }
            // It is there but can't be read (it draws itself anew, is too busy, or shows something else): the driver
            // soon sees it as it is. Read again, it is covered again.
            else { if (since > 2500) covering = false; if (since > 40_000) finish() }
            return null
        }
        val (look, r) = hit; last = r; gone = false
        val c = call ?: Now("u:${++count}").also { n ->
            if (!l.takes || Calls.busyWithReal) return r
            call = n; n.ours = ivi.visible || now - ivi.hiddenAt < 4000; n.over = ivi.frontApp; aside = false; stuck = false; watch()
        }
        c.seenAt = now; c.missed = 0; r.answer?.let { c.answer = it }; r.end?.let { c.end = it }
        c.phase = when {
            r.unsure -> if (c.answered) CallPhase.TALKING else if (c.placed) CallPhase.DIALLING else CallPhase.RINGING
            // Without a clock on the screen there is no telling whether the other side picked up: "Calling" for a while.
            c.placed && r.phase != CallPhase.RINGING && r.seconds == null && c.since == 0L && now - c.began < 25_000 -> CallPhase.DIALLING
            c.placed && r.phase == CallPhase.RINGING -> CallPhase.DIALLING
            else -> r.phase!!
        }
        if (c.phase == CallPhase.TALKING) c.since = r.seconds?.let { clock - it * 1000L }?.let { t -> if (kotlin.math.abs(t - c.since) > 1500) t else c.since } ?: c.since.takeIf { it > 0 } ?: clock
        if (!c.placed) { if (r.number.isNotBlank()) c.number = r.number; c.name = Calls.byNumber(c.number) ?: r.name.ifBlank { c.name } }
        Calls.fromUnit(LiveCall(c.id, c.name.ifBlank { c.number.ifBlank { "Phone call" } }, c.number, c.phase, since = c.since, via = "Phone", canKeypad = false, canMute = r.mute != null))
        covering = !ivi.visible && !aside && !stuck && look.wide
        return r
    }

    /** What the phone app shows without a call. */
    private fun ordinary(l: Learnt, k: Look): Boolean { val keys = k.keys; return (k.items.isNotEmpty() || l.idle.size <= 1) && l.idle.count { it in keys } * 2 > l.idle.size }
    private fun watch() { watching?.cancel(); watching = scope.launch { while (call != null) { delay(650); see() } } }

    private fun finish(why: String = "") {
        val c = call ?: return
        call = null; last = null; curtain = false; watching?.cancel(); watching = null
        Calls.unitOver(c.id, why)
        // Back to where the driver was: the phone app may still be in front with its lists.
        scope.launch {
            delay(if (why.isEmpty()) 900 else 1800)
            if (call != null) return@launch
            // Only over its ordinary screen: if a call should be there after all, it stays in sight.
            val l = learnt
            if (l != null && looks().any { ordinary(l, it) } && !ivi.visible && !stuck) { if (c.ours || c.over == null) ivi.back(really = true) else hands?.open(c.over!!); delay(500) }
            covering = false; stuck = false
        }
    }

    /** The driver opens another app: the unit's call screen stays behind it. */
    fun stepAside() { if (call != null) { aside = true; covering = false } }
    fun returnTo() { if (call != null && aside) { aside = false; scope.launch { if (see() == null) summon() } } }

    /** Android's own word for how slow a device is (1 on ordinary ones). */
    private val slow: Int by lazy { runCatching { Class.forName("android.os.SystemProperties").getMethod("getInt", String::class.java, Int::class.javaPrimitiveType).invoke(null, "ro.hw_timeout_multiplier", 1) as Int }.getOrDefault(1).coerceIn(1, 10) }
    private suspend fun until(limit: Long, test: suspend () -> Boolean): Boolean { val end = SystemClock.elapsedRealtime() + limit * slow; while (SystemClock.elapsedRealtime() < end) { if (test()) return true; delay(150) }; return test() }
    /** Brings the phone app back to the front to press something in it. */
    private suspend fun summon(): Boolean {
        val l = learnt ?: return false
        if (looks().any { it.pkg.isNotEmpty() }) return until(4000) { see() != null }
        aside = false; curtain = true       // until it is there, nothing on the screen says anything about the call
        try { if (hands?.open(l.pkg) != true) return false; ivi.launchedAt = 0; return until(4000) { see() != null } } finally { curtain = false }
    }

    fun answer(): Boolean = act(true)
    fun end(): Boolean = act(false)
    private fun act(answer: Boolean): Boolean {
        val c = call ?: return false; val h = hands ?: return false
        working?.cancel()
        working = scope.launch {
            curtain = false
            if (see() == null) { summon(); if (call !== c) return@launch; if (gone && looks().isNotEmpty()) { finish(); return@launch } }
            // Never a touch into another app: only while the phone app's window is there.
            val there = last != null || looks().isNotEmpty()
            fun done() = call !== c || (if (answer) last?.phase.let { it != null && it != CallPhase.RINGING } else gone)
            if (there) for (way in 0..1) {
                val b = if (answer) last?.answer ?: c.answer else last?.end ?: c.end; val s = if (answer) learnt?.answer else learnt?.end
                val ok = way == 0 && b != null && h.press(b) || touch(b, s)
                if (ok) { if (answer) c.answered = true; if (last?.unsure == true && answer) { see(); return@launch }; if (until(2400) { see(); done() }) return@launch }
            }
            // It didn't work: hand the unit's own screen to the driver.
            c.answered = false; stuck = true; covering = false
            ivi.tell("Please use the buttons on the unit's own screen for this call")
        }
        return true
    }
    fun mute() { last?.mute?.let { b -> scope.launch { hands?.press(b) } } }

    /** Touches the place itself, for buttons that aren't ones as far as Android can tell. */
    private suspend fun touch(b: Seen?, s: Spot?): Boolean {
        val h = hands ?: return false; val (w, ht) = h.size
        val (x, y) = if (b != null) b.x to b.y else if (s != null) (s.x * w).toInt() to (s.y * ht).toInt() else return false
        through = true; delay(90)
        return try { h.tap(x, y) } finally { delay(60); through = false }
    }

    // ------------------------------------------------------------------ calling out

    /** Types the number into the unit's phone app and presses its call key, behind our own "Calling" screen. */
    fun dial(name: String, number: String): Boolean {
        val l = learnt ?: return false; val h = hands ?: return false
        if (!dials || call != null) return false
        val digits = plain(number); if (digits.isEmpty()) return false
        val c = Now("u:${++count}"); c.placed = true; c.name = name; c.number = number; c.phase = CallPhase.DIALLING; c.ours = ivi.visible || ivi.frontApp == null; c.over = ivi.frontApp
        call = c; aside = false; stuck = false; curtain = true; last = null
        Calls.fromUnit(LiveCall(c.id, name, number, CallPhase.DIALLING, via = "Phone", canKeypad = false))
        working?.cancel()
        working = scope.launch {
            val ok = try { enter(l, h, digits) } catch (e: CancellationException) { throw e } catch (_: Exception) { "This unit's phone app can't be used right now" }
            if (call !== c) return@launch
            if (ok != null) { finish(ok); covering = false; ivi.tell(ok); return@launch }
            val began = until(9000) { see() != null }
            curtain = false
            if (began) watch() else if (l.talk.isEmpty() && l.ring.isEmpty() && l.end == null) watch() else { finish("The unit's phone app didn't start the call") }
        }
        return true
    }

    /** Null when the call key was pressed, else what went wrong. Nothing is called with a number that isn't the one asked for. */
    private suspend fun enter(l: Learnt, h: Hands, digits: String): String? {
        val out = "This unit's phone app didn't open"
        if (!h.open(l.pkg)) return out
        covering = !ivi.visible
        var look: Look? = null
        suspend fun front() = h.look(setOf(l.pkg)).firstOrNull { it.pkg == l.pkg }.also { look = it }
        if (!until(7000) { front() != null }) return out
        covering = true
        until(1500) { front()?.let { PhoneScreen.pad(it) != null } == true || l.one != null }
        var pad = look?.let(PhoneScreen::pad)
        if (l.tab != null && pad == null) { val t = look?.let { PhoneScreen.find(it, l.tab) }; if (t == null || !h.press(t)) touch(null, l.tab); delay(350); until(1500) { front()?.let { PhoneScreen.pad(it) != null } == true || l.one != null }; pad = look?.let(PhoneScreen::pad) }
        if (pad == null && (l.one == null || l.hash == null)) return "The number keys of the unit's phone app aren't showing"
        // What was typed before goes away first.
        look?.let { k -> if (!PhoneScreen.typed(k).isNullOrEmpty()) k.items.firstOrNull { i -> i.press && PhoneScreen.tokens(i.id).any { it in DELETE } }?.let { d -> repeat(20) { if (PhoneScreen.typed(front() ?: return@let).isNullOrEmpty()) return@let; h.press(d); delay(70) } } }
        // Where the app shows the number, each digit is waited for, and pressed again if it got lost.
        var readable = pad != null
        for ((i, d) in digits.withIndex()) {
            val key = pad?.get(d)
            // Some apps draw all keys anew after each one: then the key is looked up again.
            val ok = if (key != null) h.press(key) || front()?.let(PhoneScreen::pad)?.also { pad = it }?.get(d)?.let { h.press(it) || touch(it, null) } ?: touch(key, null) else { val p = PhoneScreen.between(l.one ?: return out, l.hash ?: return out, d); p != null && touch(null, Spot("", "", p.first, p.second)) }
            if (!ok) return "The number couldn't be typed"
            suspend fun shows(n: Int) = until(700) { front()?.let(PhoneScreen::typed).orEmpty() == digits.take(n) }
            if (!readable) delay(110)
            else if (!shows(i + 1)) { if (i > 0 && look?.let(PhoneScreen::typed) == digits.take(i)) { pad?.get(d)?.let { h.press(it) }; shows(i + 1) } else readable = false }
        }
        delay(250)
        val k = front() ?: return out
        val typed = PhoneScreen.typed(k)
        if (typed != null && typed != digits && plain(typed) != digits) return "The number didn't go in right, so nobody was called"
        val green = PhoneScreen.find(k, l.call) ?: pad?.let { PhoneScreen.callKey(k, it) }
        return if (green != null && h.press(green) || touch(green, l.call)) null else "The call key couldn't be pressed"
    }
    private val DELETE = setOf("del", "delete", "backspace", "clear", "shanchu", "remove", "erase")
    /** Indian numbers as they are dialled here; "+" becomes 00 elsewhere. */
    internal fun plain(number: String): String { val n = number.filter { it.isDigit() || it in "+*#" }; return if (n.startsWith("+91") && n.length == 13) n.drop(3) else if (n.startsWith("+")) "00" + n.drop(1).filter { it != '+' } else n.replace("+", "") }

    // ------------------------------------------------------------------ the driver shows the app once

    data class Strip(val text: String, val buttons: List<String> = emptyList())
    /** What to do next, on top of whatever is on the screen. */
    var strip by mutableStateOf<Strip?>(null); private set
    /** The next touch anywhere shows where a button is. */
    var catching by mutableStateOf<CompletableDeferred<Pair<Int, Int>>?>(null); private set
    var teaching by mutableStateOf<Job?>(null); private set
    private var reply: CompletableDeferred<Int>? = null
    fun tapped(i: Int) { reply?.complete(i) }
    fun stop() { teaching?.cancel() }

    private suspend fun ask(text: String, vararg buttons: String): Int { val r = CompletableDeferred<Int>(); reply = r; strip = Strip(text, buttons.toList()); return r.await() }
    private suspend fun shown(text: String): Pair<Int, Int> { val r = CompletableDeferred<Pair<Int, Int>>(); strip = Strip(text); catching = r; return try { r.await() } finally { catching = null; delay(120) } }
    /** The front window of another app at a place. */
    private suspend fun under(x: Int, y: Int) = hands?.look(null)?.firstOrNull { it.pkg.isNotEmpty() && ( it.items.isEmpty() || it.wide || it.items.any { i -> x in i.left..i.right && y in i.top..i.bottom }) }

    fun teach() {
        val l0 = learnt ?: return; val h = hands ?: return
        teaching?.cancel()
        teaching = scope.launch {
            try {
                follow()
                val (w, ht) = h.size; val name = ivi.m.appList.firstOrNull { it.pkg == l0.pkg }?.label ?: "The phone app"
                strip = Strip("Opening $name")
                if (!h.open(l0.pkg) || !until(8000) { h.look(setOf(l0.pkg)).any { it.pkg == l0.pkg } }) { ask("$name didn't open", "Close"); return@launch }
                delay(1800)
                suspend fun front() = h.look(setOf(l0.pkg)).firstOrNull { it.pkg == l0.pkg }
                var l = Learnt(l0.pkg, idle = front()?.keys.orEmpty())

                // First calling out: the number keys and the green key.
                var pad = front()?.let(PhoneScreen::pad)
                while (pad == null) when (ask("Do you see number keys?", "Yes", "No", "Skip")) {
                    0 -> { val a = shown("Touch the key 1"); val b = shown("Now the key #, at the bottom right"); val g = shown("And the green key that calls"); l = l.copy(one = Spot.at(front(), a.first, a.second, w, ht), hash = Spot.at(front(), b.first, b.second, w, ht), call = Spot.at(front(), g.first, g.second, w, ht), dials = true); break }
                    1 -> { val t = shown("Touch the button that opens the number keys"); val s = Spot.at(front(), t.first, t.second, w, ht); l = l.copy(tab = s); touch(null, s); delay(1200); l = l.copy(idle = l.idle + front()?.keys.orEmpty()); pad = front()?.let(PhoneScreen::pad) }
                    else -> break
                }
                if (pad != null) {
                    if (front()?.let { PhoneScreen.callKey(it, pad) } == null) { val g = shown("Touch the green key that calls"); l = l.copy(call = Spot.at(front(), g.first, g.second, w, ht)) }
                    l = l.copy(dials = true)
                }
                l = l.copy(idle = l.idle + front()?.keys.orEmpty()); save(l)

                // Then a real call: who is calling, answering, ending.
                val r = CompletableDeferred<Int>(); reply = r
                strip = Strip("Now call the paired phone from another phone, and wait", listOf("It is ringing", "Skip"))
                var hit: Pair<Look, Reading>? = null
                suspend fun ringing() = h.look(null).filter { it.pkg != "com.android.systemui" || it.items.size > 3 }.map { it to PhoneScreen.read(it, l) }.firstOrNull { (_, x) -> x.phase == CallPhase.RINGING && x.answer != null && x.end != null }
                while (!r.isCompleted) { hit = ringing(); if (hit != null) break; delay(400) }
                if (hit == null && r.await() == 1) { save(l); finished(l); return@launch }
                val found = hit
                if (found != null) {
                    l = l.copy(also = l.also + found.first.pkg - l.pkg); save(l)
                    if (ask("${found.second.name.ifBlank { found.second.number.ifBlank { "A call" } }} is ringing. Shall Gem answer it?", "Answer", "Stop") == 1) return@launch
                    val b = found.second.answer!!
                    if (h.press(b)) delay(300)
                    suspend fun talking() = h.look(l.all).map { PhoneScreen.read(it, l) }.firstOrNull { it.phase == CallPhase.TALKING || it.phase == CallPhase.DIALLING }
                    var t = if (until(3000) { talking() != null }) talking() else null
                    if (t == null) { touch(b, null); t = if (until(3000) { talking() != null }) talking() else null }
                    if (t != null) {
                        if (ask("That worked. Shall Gem end the call now?", "End the call", "Stop") == 1) return@launch
                        val e = t.end; val pressed = e != null && h.press(e)
                        if (pressed && until(3000) { talking() == null } || e != null && touch(e, null) && until(3000) { talking() == null }) { l = l.copy(takes = true); save(l); finished(l); return@launch }
                    }
                }
                // Its buttons can't be read: the driver points at them.
                do {
                    val a = shown("Touch the middle of the unit's Answer button"); val k = under(a.first, a.second)
                    l = l.copy(also = l.also + setOfNotNull(k?.pkg) - l.pkg, answer = Spot.at(k, a.first, a.second, w, ht), ring = k?.keys.orEmpty() - l.idle)
                    touch(null, l.answer); delay(1500)
                } while (ask("Is the call connected now?", "Yes", "No, again") == 1)
                do {
                    val e0 = shown("Touch the middle of the button that ends the call"); val k = under(e0.first, e0.second)
                    l = l.copy(end = Spot.at(k, e0.first, e0.second, w, ht), talk = k?.keys.orEmpty() - l.idle)
                    touch(null, l.end); delay(1500)
                } while (ask("Has the call ended?", "Yes", "No, again") == 1)
                l = l.copy(takes = true); save(l); finished(l)
            } finally { strip = null; catching = null; reply = null; teaching = null; follow(); ivi.page = "phone"; ivi.front(Tab.SETTINGS) }
        }
    }
    private suspend fun finished(l: Learnt) {
        val text = when { l.takes && l.dials -> "Done. Calls now show in Gem's look, and \"call Mummy\" works"; l.takes -> "Done. Incoming calls now show in Gem's look"; l.dials -> "Done. \"Call Mummy\" now works. Incoming calls aren't set up yet"; else -> "Nothing was set up" }
        ask(text, "OK")
    }

    // ------------------------------------------------------------------ the real eyes and hands

    private class Real(private val s: AccessibilityService) : Hands {
        override val size: Pair<Int, Int> get() { val p = Point(); @Suppress("DEPRECATION") s.getSystemService(WindowManager::class.java).defaultDisplay.getRealSize(p); return maxOf(p.x, p.y) to minOf(p.x, p.y) }

        override suspend fun look(pkgs: Set<String>?): List<Look> = withContext(Dispatchers.Default) { runCatching {
            val (w, h) = size
            s.windows.filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY && it.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD }.sortedByDescending { it.layer }.mapNotNull { win ->
                val root = win.root ?: return@mapNotNull if (win.type == AccessibilityWindowInfo.TYPE_APPLICATION) Look("", "", w, h, emptyList()) else null
                val pkg = root.packageName?.toString() ?: return@mapNotNull null
                if (pkg == s.packageName || pkgs != null && pkg !in pkgs) return@mapNotNull null
                val box = Rect().also(win::getBoundsInScreen)
                val out = ArrayList<Seen>(); collect(root, 0, false, out)
                Look(pkg, screens[pkg].orEmpty(), w, h, out, wide = box.width().toLong() * box.height() > w.toLong() * h * 6 / 10)
            }
        }.getOrDefault(emptyList()) }

        private fun collect(n: AccessibilityNodeInfo, depth: Int, above: Boolean, out: ArrayList<Seen>) {
            if (out.size > 400 || depth > 40 || !n.isVisibleToUser) return
            val press = n.isClickable
            val text = (n.text ?: n.contentDescription)?.toString().orEmpty(); val id = n.viewIdResourceName.orEmpty()
            if (text.isNotBlank() || press || id.isNotEmpty()) { val r = Rect(); n.getBoundsInScreen(r); if (r.width() > 1 && r.height() > 1) out += Seen(text.take(80), id, r.left, r.top, r.right, r.bottom, press || above, n) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, depth + 1, press && n.childCount <= 4, out) }
        }

        override suspend fun press(i: Seen): Boolean = withContext(Dispatchers.Default) { var n = i.node as? AccessibilityNodeInfo; var up = 0; while (n != null && !n.isClickable && up++ < 3) n = n.parent; n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true }

        override suspend fun tap(x: Int, y: Int): Boolean = suspendCancellableCoroutine { c ->
            val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(x.toFloat(), y.toFloat()); lineTo(x + 1f, y.toFloat()) }, 0, 60)).build()
            val ok = s.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) { if (c.isActive) c.resume(true) }
                override fun onCancelled(d: GestureDescription?) { if (c.isActive) c.resume(false) }
            }, null)
            if (!ok && c.isActive) c.resume(false)
        }

        override fun open(pkg: String): Boolean = runCatching { s.startActivity(entry(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)); true }.getOrDefault(false)
    }
}
