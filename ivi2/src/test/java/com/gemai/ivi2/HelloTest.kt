package com.gemai.ivi2

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.webkit.WebView
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.Zone
import com.gemai.ivi2.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowWebView
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Who drives, hello, the radio and the web: from the words to what happens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class HelloTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var ivi: Ivi
    private fun idle(ms: Long = 200) = repeat(3) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS) }
    @Before fun unit() { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(app); ivi.visible = true; ShadowWebView.setCurrentWebViewPackage(PackageInfo().apply { packageName = "com.google.android.webview" }) }
    private fun say(t: String) { ivi.m.voice.handle(t); idle() }
    private val en get() = ivi.m.voice.reply!!.en

    /** Voices as numbers: each person's sound is one direction. */
    private fun voice(i: Int) = FloatArray(16000) { i.toFloat() }
    private fun family() { ivi.people.ear = { pcm -> VoiceId.unit(FloatArray(4) { if (it == pcm[0].toInt()) 1f else .1f }) }
        val v = ivi.m.vehicle
        ivi.people.add("Asha"); v.setSeat(Zone.DRIVER, -.5f, .2f); v.setTemperature(Zone.DRIVER, 24f); v.setMoodColours(0x4D9DFF, null, false); ivi.m.syncCar(); ivi.m.setVol(30)
        ivi.people.add("Vikram"); v.setSeat(Zone.DRIVER, .7f, 0f); v.setTemperature(Zone.DRIVER, 19f); v.setMoodColours(0xFF9A4D, null, false); ivi.m.syncCar(); ivi.m.setVol(60); ivi.people.keep()
        for ((n, i) in listOf("Asha" to 0, "Vikram" to 1)) { val k = ivi.people.all.indexOfFirst { it.name == n }; ivi.people.all[k] = ivi.people.all[k].copy(voice = VoiceId.unit(FloatArray(4) { if (it == i) 1f else .1f })) }
    }
    private fun speak(t: String, who: Int) { ivi.people.heard(t, voice(who)); idle(); say(t) }

    @Test fun `hi makes the car hers, and his again`() {
        family(); assertEquals("Vikram", ivi.people.current)
        speak("hi", 0); assertEquals("Asha", ivi.people.current); assertTrue(en, "Asha" in en)
        assertEquals(-.5f, ivi.m.car.seats.driverPosition, .01f); assertEquals(24f, ivi.m.driverTemp); assertEquals(0x4D9DFF, ivi.m.car.mood.rgb); assertEquals(30, ivi.m.volume)
        speak("hello gem", 1); assertEquals("Vikram", ivi.people.current); assertEquals(.7f, ivi.m.car.seats.driverPosition, .01f); assertEquals(19f, ivi.m.driverTemp)
    }
    @Test fun `a passenger's command doesn't take the seat away`() { family(); speak("open the boot", 0); assertEquals("Vikram", ivi.people.current); assertTrue(ivi.m.car.body.trunkOpen) }
    @Test fun `the first command after getting in tells who it is`() {
        family(); ivi.people.left(); assertNull(ivi.people.current); assertTrue(ivi.people.needsVoice)
        speak("open the boot", 0); assertTrue(ivi.m.car.body.trunkOpen); assertEquals("Asha", ivi.people.current); assertFalse(ivi.people.needsVoice)
    }
    @Test fun `a strange voice is asked for its name`() { family(); ivi.people.left(); speak("hi", 3); assertNull(ivi.people.current); assertTrue(en, "not sure" in en); say("I'm Asha"); assertEquals("Asha", ivi.people.current) }
    @Test fun `who am I`() { family(); speak("who am I", 1); assertTrue(en, "Vikram" in en); speak("who am I", 3); assertTrue(en, "not sure" in en) }
    @Test fun `by name`() { family(); say("switch to Asha's profile"); assertEquals("Asha", ivi.people.current); say("Vikram ki profile lagao"); assertEquals("Vikram", ivi.people.current) }
    @Test fun `the seat stays where it is while driving`() { family(); ivi.m.vehicle.drive(com.gemai.gemcar.Gear.D, 40); ivi.m.syncCar(); speak("hi", 0); assertEquals("Asha", ivi.people.current); assertEquals(.7f, ivi.m.car.seats.driverPosition, .01f); assertEquals(24f, ivi.m.driverTemp) }

    @Test fun `valet mode hides what is private and ends with the PIN`() {
        family(); ivi.people.setPin("4711"); say("turn on valet mode"); assertTrue(ivi.people.valet)
        say("read my messages"); assertTrue(en, "private" in en); say("call mom"); assertTrue(en, "private" in en)
        say("set the temperature to 23"); assertEquals(23f, ivi.m.driverTemp)
        speak("hi", 1); assertTrue("a voice is no key", ivi.people.valet)
        say("turn off valet mode"); assertTrue(ivi.people.valet); assertEquals("pin", ivi.typing)
        assertFalse(ivi.people.pin("1234")); assertTrue(ivi.people.pin("4711")); assertEquals("Vikram", ivi.people.current); assertEquals("the valet's 23 degrees are not his", 19f, ivi.m.driverTemp)
    }
    @Test fun `a guest changes nothing for the others`() { family(); say("turn on guest mode"); assertEquals(People.GUEST, ivi.people.current); ivi.m.vehicle.setTemperature(Zone.DRIVER, 28f); ivi.m.syncCar(); say("turn off guest mode"); assertEquals("Vikram", ivi.people.current); assertEquals(19f, ivi.m.driverTemp) }

    @Test fun `voices are told apart, or not at all`() {
        val a = Person("A", floatArrayOf(1f, 0f)); val b = Person("B", floatArrayOf(.0f, 1f))
        assertEquals("A", VoiceId.who(VoiceId.unit(floatArrayOf(1f, .2f)), listOf(a, b))?.name); assertNull("in between", VoiceId.who(VoiceId.unit(floatArrayOf(1f, .98f)), listOf(a, b))); assertNull("nobody", VoiceId.who(floatArrayOf(-1f, 0f), listOf(a, b)))
        assertNull("two people read", VoiceId.learn(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(1f, 0f)))); assertNotNull(VoiceId.learn(listOf(floatArrayOf(1f, 0f), VoiceId.unit(floatArrayOf(1f, .2f)))))
    }

    @Test fun `the greeting knows the time and the day`() {
        fun w(d: String, t: Int, n: String? = null, low: Boolean = false) = Welcome.words("Gem", n, LocalDate.parse(d), LocalTime.of(t, 0), low).en
        assertEquals("Good morning. Welcome to Gem.", w("2027-02-03", 8)); assertEquals("Good evening, Asha. Welcome to Gem.", w("2027-02-03", 20, "Asha")); assertEquals("Happy New Year. Welcome to Gem.", w("2027-01-01", 9)); assertEquals("Happy Diwali, Asha. Welcome to Gem.", w("2027-10-29", 19, "Asha")); assertTrue("fuel" in w("2027-02-03", 8, null, true))
        ivi.keep("brand", "Aurora"); ivi.greet(now = true); assertEquals("with the car waking up", "Welcome to Aurora", ivi.scenes.title); idle(2500); assertNull("it goes by itself", ivi.scenes.play)
        ivi.keep("welcomeCar", false); ivi.greet(now = true); assertEquals("Welcome to Aurora", ivi.welcome!!.main); assertNull(ivi.scenes.play); idle(2500); assertNull("it goes by itself", ivi.welcome)
    }

    // ---- radio
    private class Tuner(var mhz: Float, val by: Float = .1f, val presets: List<Float> = emptyList(), val only: List<Float>? = null) : UnitPhone.Hands {
        var presses = 0
        override suspend fun look(pkgs: Set<String>?) = listOf(Look("fm", "", 1280, 720, listOf(Seen("%.1f".format(mhz), "tv_freq", 400, 100, 800, 260, false), Seen("", "btn_freq_add", 900, 100, 1000, 200, true), Seen("", "btn_freq_sub", 200, 100, 300, 200, true)) + presets.map { Seen("FM $it", "", 0, 500, 100, 560, true, it) }))
        override suspend fun press(i: Seen): Boolean { presses++
            when { i.node is Float -> mhz = i.node as Float; only != null -> mhz = (if ("add" in i.id) only.firstOrNull { it > mhz + .01f } ?: only.first() else only.lastOrNull { it < mhz - .01f } ?: only.last()); else -> mhz += if ("add" in i.id) by else -by }; return true }
        override suspend fun tap(x: Int, y: Int) = true
        override fun open(pkg: String) = true
        override val size = 1280 to 720
    }
    @Test fun `the tuner is turned to the station`() = runBlocking {
        val a = Tuner(97.5f); assertEquals(Radio.State.ON, ivi.radio.turn(a, "fm", 98.3f)); assertEquals(98.3f, a.mhz, .01f); assertEquals(8, a.presses)
        val b = Tuner(97.5f, presets = listOf(91.1f, 98.3f)); assertEquals(Radio.State.ON, ivi.radio.turn(b, "fm", 98.3f)); assertEquals("its own button", 1, b.presses)
        val c = Tuner(91.1f, only = listOf(91.1f, 93.5f, 98.0f, 102.6f)); assertEquals("it only jumps between stations", Radio.State.NEARLY, ivi.radio.turn(c, "fm", 98.3f)); assertTrue("${c.presses}", c.presses < 12)
    }
    private fun radioApp() { shadowOf(app.packageManager).run { installPackage(PackageInfo().apply { packageName = "com.unit.fmradio"; applicationInfo = ApplicationInfo().apply { packageName = "com.unit.fmradio"; name = "FM Radio" } }); @Suppress("DEPRECATION") addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.unit.fmradio"), ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.unit.fmradio"; name = "Main" } }) }; ivi.keep("radioApp", "com.unit.fmradio") }
    @Test fun `radio by voice`() {
        say("play 98.3 FM"); assertTrue(en, "radio app" in en)
        radioApp(); say("play 93.5 FM"); assertEquals(93.5f, ivi.radio.mhz, .01f); assertEquals("Red FM, 93.5 FM.", en); assertTrue(ivi.radioOpen && ivi.tab == Tab.MEDIA)
        say("next station"); assertEquals(98.3f, ivi.radio.mhz, .01f); say("Radio City lagao"); assertEquals(91.1f, ivi.radio.mhz, .01f); say("रेडियो बंद करो"); assertFalse(ivi.radio.on)
    }
    @Test fun `what is said to the radio`() {
        val s = Radio.USUAL
        for ((t, f) in listOf("98.3 FM lagao" to 98.3f, "tune to 104.8" to null, "FM 98 point 3" to 98.3f, "radio 93.5 chalao" to 93.5f, "९८.३ एफएम लगाओ" to 98.3f, "set FM frequency to 98.3 MHz" to 98.3f)) assertEquals(t, f?.let { Talk.Radio.Tune(it) }, Talk.radio(t, s))
        for (t in listOf("turn on the radio", "radio chalao", "FM chalu karo", "रेडियो चलाओ", "play FM radio")) assertEquals(t, Talk.Radio.On, Talk.radio(t, s))
        assertEquals(Talk.Radio.Station("Radio Mirchi"), Talk.radio("radio mirchi chalao", s)); assertEquals(Talk.Radio.Save, Talk.radio("save this station", s)); assertEquals(Talk.Radio.Next, Talk.radio("agla station", s))
        for (t in listOf("take me to the railway station", "find a petrol station", "nearest metro station", "set the temperature to 22")) assertNull(t, Talk.radio(t, s))
    }

    // ---- web
    @Test fun `the web by voice`() {
        say("search the web for best biryani in Pune"); assertEquals(Tab.WEB, ivi.tab); assertTrue(ivi.web.address, ivi.web.address.startsWith("https://www.google.com/search?q=best%20biryani")); assertTrue(ivi.web.open)
        say("open wikipedia dot org"); assertEquals("https://wikipedia.org", ivi.web.address)
        say("close the browser"); assertFalse(ivi.web.open)
        ivi.m.vehicle.drive(com.gemai.gemcar.Gear.D, 40); ivi.m.syncCar(); say("google cricket score"); assertFalse(ivi.web.open); assertTrue(en, "stopped" in en)
    }
    @Test fun `what is said to the browser`() {
        for ((t, w) in listOf("google virat kohli" to "virat kohli", "internet par aaj ka mausam search karo" to "aaj ka mausam", "search for hotels in Goa on google" to "hotels in goa", "गूगल पर ताजमहल खोजो" to "ताजमहल", "look up train timings online" to "train timings")) assertEquals(t, w, (Talk.web(t, false) as? Talk.Web.Search)?.what?.lowercase())
        assertEquals(Talk.Web.Open, Talk.web("open the web browser", false)); assertEquals(Talk.Web.Down, Talk.web("scroll down", true)); assertNull(Talk.web("scroll down", false)); assertNull(Talk.web("open google maps", false)); assertNull(Talk.web("go back", false)); assertEquals(Talk.Web.Back, Talk.web("go back", true))
        assertEquals("https://example.com", Web.target("http://example.com")); assertEquals("https://ndtv.com/news", Web.target("ndtv.com/news")); assertTrue(Web.target("javascript:alert(1)").startsWith("https://www.google.com/search"))
    }

    /** None of the 1,360 everyday sentences is taken away from the command engine by the new phrases. */
    @Test fun `everyday sentences stay what they are`() {
        val t = Regex("\"text\": \"([^\"]+)\"").findAll(java.io.File("../voicetest/src/main/assets/sentences.json").readText()).map { it.groupValues[1] }.distinct().toList(); assertTrue(t.size > 1300)
        val taken = t.mapNotNull { s -> val r = Talk.radio(s, Radio.USUAL); val w = Talk.web(s, false); val n = Talk.name(Talk.plain(s)); if (r != null || w != null || n != null || Talk.aboutMe(s)) "$s -> ${r ?: w ?: n ?: "about me"}" else null }
        java.io.File("build/taken.txt").writeText(taken.joinToString("\n")); println(taken)
        val wrong = taken.filter { l -> !Regex("radio|\\bfm\\b|रेडियो|browser|google|web|^(?:Hey Gem, )?(?:hi|hello|hey|good (?:morning|evening|afternoon)|namaste|नमस्ते|हे जेम, नमस्ते|हैलो|हाय)\\b", RegexOption.IGNORE_CASE).containsMatchIn(l) }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
