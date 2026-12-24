package com.gemai.ivi2

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.platform.Contact
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Learnt
import com.gemai.ivi2.core.Look
import com.gemai.ivi2.core.PhoneScreen
import com.gemai.ivi2.core.Seen
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.UnitPhone
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.TimeUnit

private const val PKG = "com.unit.btphone"

/** How a unit's phone app may be built. */
private enum class Style { PLAIN, CHINESE, BOTH_ALWAYS, DRAWN, WORDLESS }

/** A phone app as units have them, with a paired phone behind it. */
private class FakePhone(val style: Style) : UnitPhone.Hands {
    var screen = "home"; var open = false; var typed = ""; var caller = "Mummy" to "9800000001"; var seconds = 0
    var blank = false; var mute = false; var deaf = false; var padHidden = false; val called = mutableListOf<String>(); var answered = 0; var ended = 0; var presses = 0; var taps = 0
    override val size = 1280 to 720

    private fun b(text: String, id: String, x: Int, y: Int, w: Int = 100, h: Int = 80, press: Boolean = true) = Seen(text, if (id.isEmpty() || style == Style.WORDLESS && press) "" else "$PKG:id/$id", x - w / 2, y - h / 2, x + w / 2, y + h / 2, press)
    private fun keys() = "123456789*0#".mapIndexed { i, c -> b(if (style == Style.CHINESE) "" else c.toString(), if (c.isDigit()) "num_$c" else if (c == '*') "num_star" else "num_jing", 300 + i % 3 * 120, 220 + i / 3 * 100) }
    private val zh = style == Style.CHINESE
    private val green = b(if (zh) "接听" else "", "iv_answer", 900, 600); private val red = b(if (zh) "挂断" else "", "iv_hangup", 1100, 600)
    /** What is on the screen, whether or not Android can tell. */
    private fun all(): List<Seen> {
        val tabs = listOf(b(if (zh) "通话记录" else "Call log", "tab_log", 60, 200, press = true), b(if (zh) "拨号" else "Keypad", "tab_pad", 60, 300))
        val both = if (style == Style.BOTH_ALWAYS) listOf(green, red) else emptyList()
        return when (screen) {
            "home" -> if (padHidden) tabs + both else tabs + keys() + b("", "btn_call", 420, 640) + b("", "btn_del", 700, 150) + (if (typed.isEmpty()) emptyList() else listOf(b(typed, "tv_number", 420, 120, 300, 60, press = false))) + both
            "ring" -> listOf(b(caller.first, "tv_name", 640, 200, 400, 70, press = false), b(caller.second, "tv_number", 640, 270, 300, 40, press = false), b(if (zh) "来电" else "Incoming call", "tv_state", 640, 320, 300, 30, press = false), green, red)
            else -> listOf(b(caller.first, "tv_name", 640, 200, 400, 70, press = false), b(caller.second, "tv_number", 640, 270, 300, 40, press = false), b(if (screen == "dial") (if (zh) "正在呼叫" else "Calling...") else "%02d:%02d".format(seconds / 60, seconds % 60), "tv_state", 640, 320, 300, 30, press = false), red) + (if (style == Style.BOTH_ALWAYS) listOf(green) else emptyList()) + b(if (zh) "静音" else "Mute", "btn_mute", 700, 600)
        }
    }
    override suspend fun look(pkgs: Set<String>?): List<Look> = if (mute) listOf(Look("", "", 1280, 720, emptyList())) else if (!open || pkgs != null && PKG !in pkgs) emptyList() else listOf(Look(PKG, if (screen == "home") "MainActivity" else "CallActivity", 1280, 720, if (style == Style.DRAWN || blank) emptyList() else all()))
    private fun hit(i: Seen?): Boolean {
        i ?: return false; if (deaf) return true
        when (i.id.substringAfterLast('/')) {
            "iv_answer" -> if (screen == "ring") { screen = "talk"; seconds = 1; answered++ }
            "iv_hangup" -> if (screen != "home") { screen = "home"; ended++ }
            "tab_pad" -> padHidden = false
            "btn_del" -> typed = typed.dropLast(1)
            "btn_call" -> if (typed.isNotEmpty()) { called += typed; typed = ""; screen = "dial" }
            else -> PhoneScreen.digit(i)?.let { typed += it }
        }
        return true
    }
    override suspend fun press(i: Seen): Boolean { presses++; return if (style == Style.DRAWN) false else hit(real(i.x, i.y)) }
    override suspend fun tap(x: Int, y: Int): Boolean { taps++; hit(real(x, y)); return true }
    // The app itself knows its buttons, whatever Android sees of them.
    private fun real(x: Int, y: Int): Seen? { val names = FakePhone(if (style == Style.WORDLESS || style == Style.DRAWN) Style.PLAIN else style).also { it.screen = screen; it.padHidden = padHidden; it.typed = typed }.let { if (it.style == style) all() else it.all() }; return names.firstOrNull { it.press && x in it.left..it.right && y in it.top..it.bottom } }
    override fun open(pkg: String): Boolean { if (pkg != PKG) return false; open = true; onOpen(); return true }
    var onOpen: () -> Unit = {}
    fun rings() { open = true; screen = "ring"; onOpen() }
}

/** Calls of a phone on the unit's own Bluetooth, taken and made through the unit's phone app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class UnitPhoneTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var ivi: Ivi
    private lateinit var f: FakePhone
    private val scope = MainScope()

    private fun pass(ms: Long) { repeat((ms / 50).toInt()) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); if (f.screen == "talk" && it % 20 == 19) f.seconds++ } }
    private fun unit(style: Style, l: Learnt? = Learnt(PKG, idle = kotlinx.coroutines.runBlocking { FakePhone(style).apply { open = true }.look(null) }.first().keys, takes = true, dials = true)) {
        Ivi.forget(); Calls.live.clear(); f = FakePhone(style)
        ReflectionHelpers.getField<MutableMap<*, *>>(Calls, "real").clear()      // calls another test left on the line
        app.getSharedPreferences("ivi2", 0).edit().putString("unitPhone", l?.json().orEmpty()).commit()
        ivi = Ivi.get(app); ivi.visible = true; UnitPhone.with(f, scope)
        f.onOpen = { ivi.visible = false }      // its window comes in front of ours
        ReflectionHelpers.callInstanceMethod<Any>(ivi.m, "setContacts", ReflectionHelpers.ClassParameter.from(List::class.java, listOf(Contact("Mummy", "+91 98000 00001", true), Contact("Priya Mehta", "+91 98000 00002"))))
    }
    /** Android tells the app that something moved on the phone app's screen. */
    private fun moved() { UnitPhone.event(android.view.accessibility.AccessibilityEvent().apply { packageName = PKG }); pass(300) }
    @Before fun ready() { }
    @After fun after() { UnitPhone.with(null, scope); scope.cancel() }

    @Test fun `a call rings, is answered and ended in our own look`() {
        for (s in listOf(Style.PLAIN, Style.CHINESE, Style.BOTH_ALWAYS)) {
            unit(s); f.caller = "+91 98000 00001" to "9800000001"
            f.rings(); moved()
            val c = Calls.ringing!!; assertEquals("$s: the name comes from the contacts", "Mummy", c.name); assertEquals("Phone", c.via)
            assertTrue("our screen lies in front of the unit's", UnitPhone.covering)
            assertTrue(ivi.answer()); pass(700)
            assertEquals("$s", 1, f.answered); assertEquals(CallPhase.TALKING, Calls.main!!.phase); assertTrue(Calls.main!!.since > 0); assertEquals(Tab.PHONE, ivi.tab)
            pass(3000); assertEquals("the unit's own clock counts", CallPhase.TALKING, Calls.main!!.phase); assertTrue(System.currentTimeMillis() - Calls.main!!.since in 2000..7000)
            assertTrue(ivi.hangUp()); pass(900); assertEquals(1, f.ended); assertEquals(CallPhase.ENDED, Calls.live.single().phase)
            pass(2500); assertTrue("$s", Calls.live.isEmpty()); assertFalse(UnitPhone.covering)
        }
    }

    @Test fun `the caller hangs up first, or the driver declines`() {
        unit(Style.PLAIN); f.caller = "Raj" to ""
        f.rings(); moved(); assertEquals("Raj", Calls.ringing!!.name)
        f.screen = "home"; pass(1500); assertEquals(CallPhase.ENDED, Calls.live.single().phase); pass(2000); assertTrue(Calls.live.isEmpty())
        f.rings(); moved(); ivi.intercept("no, not now"); pass(1500); assertEquals(1, f.ended); pass(2500); assertTrue(Calls.live.isEmpty())
    }

    @Test fun `calling out types the number and presses call`() {
        for (s in listOf(Style.PLAIN, Style.CHINESE, Style.BOTH_ALWAYS)) {
            unit(s); f.typed = "55"          // left over from before
            assertTrue(ivi.call("Mummy", "+91 98000 00001")); pass(100); assertEquals(CallPhase.DIALLING, Calls.main!!.phase)
            pass(6000); assertEquals("$s", listOf("9800000001"), f.called); assertEquals(CallPhase.DIALLING, Calls.main!!.phase); assertTrue(UnitPhone.covering)
            f.screen = "talk"; f.seconds = 1; pass(1500); assertEquals(CallPhase.TALKING, Calls.main!!.phase); assertEquals("Mummy", Calls.main!!.name)
            f.screen = "home"; pass(1500); assertEquals(CallPhase.ENDED, Calls.live.single().phase); pass(3000); assertTrue(Calls.live.isEmpty())
        }
    }

    @Test fun `the keypad may be behind a tab`() {
        unit(Style.PLAIN); f.padHidden = true
        UnitPhone.with(f, scope); ReflectionHelpers.callInstanceMethod<Any>(UnitPhone, "save", ReflectionHelpers.ClassParameter.from(Learnt::class.java, UnitPhone.learnt!!.copy(tab = com.gemai.ivi2.core.Spot("$PKG:id/tab_pad", "Keypad", .05f, .42f))))
        ivi.call("Priya Mehta", "98000 00002"); pass(7000); assertEquals(listOf("9800000002"), f.called)
    }

    @Test fun `a digit that got lost is pressed again`() {
        unit(Style.PLAIN); var n = 0
        val h = object : UnitPhone.Hands by f { override suspend fun press(i: Seen) = if (PhoneScreen.digit(i) != null && ++n == 4) true else f.press(i) }
        UnitPhone.with(h, scope); ivi.call("Mummy", "9800000001"); pass(9000); assertEquals(listOf("9800000001"), f.called)
    }

    @Test fun `nobody is called with a wrong number`() {
        unit(Style.PLAIN); f.typed = "5"; f.deaf = false
        // A phone app whose delete key is missing keeps the old digit: the number would be wrong.
        val h = object : UnitPhone.Hands by f { override suspend fun press(i: Seen) = if (i.id.endsWith("btn_del")) true else f.press(i) }
        UnitPhone.with(h, scope); ivi.call("Mummy", "9800000001"); var why = ""; repeat(50) { pass(200); why = Calls.live.firstOrNull()?.ended?.ifEmpty { null } ?: why }
        assertTrue(f.called.isEmpty()); assertEquals("The number didn't go in right, so nobody was called", why)
    }

    @Test fun `when a button doesn't react the unit's own screen is shown`() {
        unit(Style.PLAIN); f.rings(); moved(); assertTrue(UnitPhone.covering)
        f.deaf = true; ivi.answer(); pass(6500)
        assertFalse("not hidden any more", UnitPhone.covering); assertTrue("both ways were tried", f.presses > 0 && f.taps > 0); assertEquals(CallPhase.RINGING, Calls.main!!.phase)
        f.screen = "talk"; f.seconds = 3; pass(1500); assertEquals("answered by hand there", CallPhase.TALKING, Calls.main!!.phase)
    }

    @Test fun `another app in front doesn't end the call`() {
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(1000)
        ivi.launchedAt = android.os.SystemClock.elapsedRealtime() + 10; UnitPhone.stepAside(); f.open = false; pass(4000)
        assertEquals("maps lies in front of it", CallPhase.TALKING, Calls.main!!.phase); assertFalse(UnitPhone.covering)
        ivi.hangUp(); pass(2500); assertEquals("brought back and ended", 1, f.ended)
    }

    @Test fun `a screen that is drawn anew is the same call`() {
        unit(Style.PLAIN); f.caller = "Raj" to "98111 22233"; f.rings(); moved(); val id = Calls.ringing!!.id; assertEquals("98111 22233", Calls.ringing!!.number)
        f.blank = true; moved(); pass(900); f.blank = false; f.screen = "talk"; f.seconds = 1; moved()
        assertEquals("one call, not two", listOf(id), Calls.live.map { it.id }); assertEquals(CallPhase.TALKING, Calls.main!!.phase)
        f.blank = true; pass(1200); assertTrue(UnitPhone.covering); pass(2500); assertFalse("the driver sees for themselves", UnitPhone.covering); assertEquals("not called over", CallPhase.TALKING, Calls.main!!.phase)
        f.blank = false; pass(900); assertTrue(UnitPhone.covering); f.screen = "home"; pass(3500); assertTrue(Calls.live.isEmpty())
    }

    @Test fun `a phone app that doesn't answer for a while keeps its call`() {
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(900); assertEquals(CallPhase.TALKING, Calls.main!!.phase); val id = Calls.main!!.id
        f.mute = true; pass(9000); assertEquals("still the call", CallPhase.TALKING, Calls.main!!.phase); f.mute = false; pass(900); assertEquals(id, Calls.main!!.id)
        f.screen = "home"; pass(3500); assertTrue(Calls.live.isEmpty())
    }

    @Test fun `a call is never called over while it goes on`() {
        // Just when the driver wants to hang up the phone app can't be read: the button is pressed where it was.
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(900); f.mute = true; pass(700)
        ivi.hangUp(); pass(6000); assertEquals("pressed all the same", 1, f.ended); f.mute = false; pass(3500); assertTrue(Calls.live.isEmpty())
        // And when even that has no effect, the call stays on the screen, on the unit's own.
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(900); f.mute = true; f.deaf = true; pass(700)
        ivi.hangUp(); pass(16_000); assertEquals("talk", f.screen); assertEquals(CallPhase.TALKING, Calls.main!!.phase); assertFalse(UnitPhone.covering)
    }

    @Test fun `the call window closes and this screen is back`() {
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(1000); ivi.hangUp(); f.open = false; ivi.visible = true; pass(4500)
        assertTrue("over, not hidden behind us", Calls.live.isEmpty())
        // The same when the other side hangs up.
        ivi.visible = false; f.rings(); moved(); ivi.answer(); pass(1000); f.open = false; ivi.visible = true; pass(5000); assertTrue(Calls.live.isEmpty())
    }

    @Test fun `the driver goes home during a call`() {
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(1000)
        UnitPhone.stepAside(); ivi.back(Tab.CAR); f.open = false; ivi.visible = true; pass(5000); assertEquals("goes on", CallPhase.TALKING, Calls.main!!.phase)
    }

    @Test fun `another app is never touched in its place`() {
        unit(Style.PLAIN); f.rings(); moved(); ivi.answer(); pass(1000)
        ivi.launchedAt = android.os.SystemClock.elapsedRealtime() + 10; UnitPhone.stepAside(); f.open = false; pass(2000)
        val h = object : UnitPhone.Hands by f { override fun open(pkg: String) = false }; UnitPhone.with(h, scope); val n = f.presses + f.taps
        ivi.hangUp(); pass(1500); assertEquals("maps lies there", n, f.presses + f.taps); assertEquals(CallPhase.TALKING, Calls.main!!.phase); assertTrue(ivi.notice!!.contains("unit's own screen"))
    }

    @Test fun `opening the phone app is no call`() {
        for (s in Style.entries) { unit(s); f.open = true; ivi.visible = false; moved(); pass(1500); assertTrue("$s", Calls.live.isEmpty()); assertFalse(UnitPhone.covering) }
    }

    @Test fun `without the app set up nothing is touched`() {
        unit(Style.PLAIN, null); f.rings(); moved(); assertTrue(Calls.live.isEmpty()); assertFalse(ivi.call("Mummy", "9800000001")); assertEquals(0, f.presses)
    }

    private fun strip() = UnitPhone.strip?.text.orEmpty()
    private fun until(text: String, ms: Long = 12_000) { var t = 0L; while (text !in strip() && t < ms) { pass(200); t += 200 }; assertTrue("expected \"$text\", on the screen: \"${strip()}\"", text in strip()) }
    private fun touch(x: Int, y: Int) { pass(100); UnitPhone.catching!!.complete(x to y); pass(100) }

    @Test fun `the lesson finds everything by itself`() {
        for (s in listOf(Style.PLAIN, Style.CHINESE, Style.BOTH_ALWAYS)) {
            unit(s, Learnt(PKG)); UnitPhone.teach()
            until("Now call the paired phone"); assertTrue("$s: number keys", UnitPhone.learnt!!.dials)
            f.rings(); until("is ringing. Shall Gem answer"); UnitPhone.tapped(0)
            until("That worked"); assertEquals(1, f.answered); UnitPhone.tapped(0)
            until("Done."); assertEquals(1, f.ended); UnitPhone.tapped(0); pass(500)
            assertNull(UnitPhone.strip); assertTrue(UnitPhone.takes && UnitPhone.dials)
            assertEquals("kept for the next start", UnitPhone.learnt, Learnt.of(app.getSharedPreferences("ivi2", 0).getString("unitPhone", "")!!))
        }
    }

    @Test fun `an app that draws its own keys is shown by touching them`() {
        for (s in listOf(Style.DRAWN, Style.WORDLESS)) {
            unit(s, Learnt(PKG)); UnitPhone.teach()
            if (s == Style.DRAWN) { until("Do you see number keys"); UnitPhone.tapped(0); until("Touch the key 1"); touch(300, 220); until("key #"); touch(540, 520); until("green key"); touch(420, 640) }
            until("Now call the paired phone"); f.rings(); pass(1000); UnitPhone.tapped(0)
            until("Answer button"); touch(905, 610); until("connected now"); assertEquals("$s", 1, f.answered); UnitPhone.tapped(0)
            until("ends the call"); touch(1100, 590); until("Has the call ended"); assertEquals(1, f.ended); UnitPhone.tapped(0); until("Done."); UnitPhone.tapped(0); pass(2500)

            // From now on it works like any other.
            ivi.visible = true; f.rings(); UnitPhone.event(android.view.accessibility.AccessibilityEvent.obtain(32).apply { packageName = PKG; className = "$PKG.CallActivity" }); pass(400)
            assertEquals("$s", CallPhase.RINGING, Calls.main?.phase)
            ivi.answer(); pass(1200); assertEquals(2, f.answered); assertEquals(CallPhase.TALKING, Calls.main!!.phase)
            ivi.hangUp(); pass(3000); assertEquals(2, f.ended); pass(3000); assertTrue(Calls.live.isEmpty())
            ivi.call("Mummy", "+91 98000 00001"); pass(9000); assertEquals("$s", listOf("9800000001"), f.called)
        }
    }

    @Test fun `numbers and names are read, clocks and keys are not`() {
        fun s(text: String, id: String = "", press: Boolean = false, y: Int = 100, h: Int = 40) = Seen(text, id, 500, y, 800, y + h, press)
        fun read(vararg i: Seen, l: Learnt? = null) = PhoneScreen.read(Look("p", "X", 1280, 720, i.toList()), l)
        val end = s("", "p:id/btn_end_call", true, 600)
        assertNull("a clock and a list of past calls", read(s("12:45"), s("Incoming"), s("Missed calls"), s("Asha")).phase)
        assertNull("the button that sends", read(s("Send", "p:id/btn_send", true)).phase)
        read(s("Anita Rao", y = 200, h = 60), s("+91 98765-43210", y = 280), s("00:42", y = 330), end).let { assertEquals(CallPhase.TALKING, it.phase); assertEquals("Anita Rao", it.name); assertEquals("+91 98765-43210", it.number); assertEquals(42, it.seconds) }
        assertEquals(3723, PhoneScreen.seconds("1:02:03")); assertNull(PhoneScreen.seconds("Today 10:12"))
        read(s("राज", y = 200, h = 60), s("जवाब", "", true, 600), s("अस्वीकार", "", true, 600)).let { assertEquals(CallPhase.RINGING, it.phase); assertEquals("राज", it.name) }
        assertEquals(CallPhase.DIALLING, read(s("Dialing…"), s("Raj"), end).phase)
        assertEquals("9800000001", UnitPhone.plain("+91 98000 00001")); assertEquals("0044207", UnitPhone.plain("+44 207")); assertEquals("112", UnitPhone.plain("112"))
        assertTrue(PhoneScreen.looksLike("Bluetooth Phone", "com.unit.bt") > PhoneScreen.looksLike("Phone", "com.android.dialer")); assertEquals(4, PhoneScreen.looksLike("BT", "com.szchoiceway.btsuite")); assertEquals(3, PhoneScreen.looksLike("蓝牙电话", "com.x.car")); assertEquals(0, PhoneScreen.looksLike("Calendar", "com.android.calendar")); assertEquals(0, PhoneScreen.looksLike("Subtitles", "com.x.subtitle"))
    }
}
