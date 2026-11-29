package com.vega.ivi.assistant

import com.vega.ivi.comms.Contact
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.core.CalEvent
import com.vega.ivi.core.UserSettings
import com.vega.ivi.vehicle.Outcome
import com.vega.ivi.vehicle.SeedProfiles
import com.vega.ivi.vehicle.Status
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.voice.nlu.Lang
import com.vega.ivi.voice.nlu.Nlu
import com.vega.ivi.voice.nlu.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/** Multi-turn dialogue against a fake environment (no Android). */
class AssistantDialogueTest {
    private class FakeEnv : AssistantEnv {
        override var settings = UserSettings()
        override var profile: VehicleProfile = SeedProfiles.list.first()
        val commands = mutableListOf<VehicleCommand>()
        val played = mutableListOf<Triple<String, String, Boolean>>()
        val navigated = mutableListOf<String>()
        var unreadList = listOf(VegaNotification("k1", "com.whatsapp", "WhatsApp", "Yash", "Reached the station, where are you?", 0L))
        val book = listOf(Contact("Yash", "+91 90000 00001"), Contact("Rahul", "+91 1"), Contact("Rahul Sharma", "+91 2"), Contact("Priya", "+91 3"))
        override fun vehicle(cmd: VehicleCommand): Outcome { commands += cmd; return Outcome(Status.DONE, "ok ${cmd.intent} ${cmd.zone}", "ठीक") }
        override fun contacts(spoken: String) = book.filter { Text.nameSimilarity(spoken, it.name) > 0.72 || Text.nameSimilarity(spoken, it.name.substringBefore(' ')) > 0.8 }
        override fun unread() = unreadList
        override fun markRead(keys: Collection<String>) { unreadList = unreadList.filter { it.key !in keys } }
        override fun notificationAccess() = true
        override fun playProvider(provider: String, query: String, artist: Boolean): Boolean { played += Triple(provider, query, artist); return true }
        override fun providerInstalled(provider: String) = true
        override fun playLocal(query: String?): Int { played += Triple("local", query ?: "", false); return if (query == "nobody") 0 else 3 }
        override fun media(action: String, value: Int?) = true
        override fun navigate(query: String, kind: String): Boolean { navigated += query; return true }
        override fun openApp(app: String) = true
        override fun openRoute(route: String) {}
        override fun focus(target: String) {}
        override fun setTheme(dark: Boolean) {}
        override fun setPrivacy(on: Boolean) { settings = settings.copy(privacyMode = on) }
        override fun now(): LocalDateTime = LocalDateTime.of(2026, 11, 28, 10, 30)
        override fun calendar() = emptyList<CalEvent>()
        override fun addEvent(title: String, at: LocalDateTime) {}
    }

    private lateinit var env: FakeEnv
    private lateinit var a: Assistant

    @Before fun setUp() {
        env = FakeEnv()
        a = Assistant(Nlu.load(File("src/main/assets/nlu/catalogue.json").readText()), env)
    }

    @Test fun callYashStartsCountdown() {
        val r = a.handle("Hey Vega, call Yash")
        val card = r.card as Card.CallCountdown
        assertEquals("Yash", card.contact.name)
    }

    @Test fun hindiCallRepliesInHindi() {
        val r = a.handle("यश को कॉल करो")
        assertEquals(Lang.HI, r.lang)
        assertTrue(r.hi.contains("कॉल"))
        assertTrue(r.card is Card.CallCountdown)
    }

    @Test fun ambiguousContactAsksThenResolves() { // T24
        val r = a.handle("call Rahul")
        assertEquals(Status.NEEDS_INFO, r.status)
        val r2 = a.handle("Rahul Sharma")
        assertEquals("Rahul Sharma", (r2.card as Card.CallCountdown).contact.name)
    }

    @Test fun messagePreviewThenConfirm() {
        val r = a.handle("message Yash that I am on my way")
        val preview = r.card as Card.MessagePreview
        assertEquals("I am on my way", preview.body)
        val r2 = a.handle("haan bhej do")
        assertEquals("ivi.send.confirmed", r2.intent)
    }

    @Test fun messageWithoutBodyAsksForIt() {
        a.handle("send a message to Priya")
        val r = a.handle("I will be late by ten minutes")
        assertEquals("I will be late by ten minutes", (r.card as Card.MessagePreview).body)
    }

    @Test fun readNotificationsPrivacyAndNormal() {
        env.settings = env.settings.copy(privacyMode = true)
        val p = a.handle("what is the notification, read it")
        assertTrue(p.en, p.en.contains("from Yash") && !p.en.contains("station"))
        env.unreadList = listOf(VegaNotification("k2", "com.whatsapp", "WhatsApp", "Yash", "Reached the station", 0L))
        env.settings = env.settings.copy(privacyMode = false)
        val n = a.handle("read my messages")
        assertTrue(n.en, n.en.contains("Reached the station"))
    }

    @Test fun privacyModeByVoice() {
        a.handle("turn on privacy mode")
        assertTrue(env.settings.privacyMode)
    }

    @Test fun openDoorAsksWhichThenOpensPassenger() { // T01
        val r = a.handle("open the door")
        assertEquals(Status.NEEDS_INFO, r.status)
        assertTrue(env.commands.isEmpty())
        a.handle("front passenger door")
        assertEquals("body.door.open", env.commands.last().intent)
        assertEquals("front_passenger", env.commands.last().zone)
    }

    @Test fun windowFollowUpWithHalf() { // example dialogue in master prompt §7
        a.handle("window neeche karo")
        a.handle("passenger wali, aadha")
        val c = env.commands.last()
        assertEquals("window.set", c.intent)
        assertEquals(50.0, c.quantities.first().value, 0.0)
    }

    @Test fun adjustMySeatAsksAxisThenMoves() {
        val r = a.handle("adjust my seat")
        assertEquals(Status.NEEDS_INFO, r.status)
        a.handle("aage karo")
        assertEquals("seat.forward", env.commands.last().intent)
        assertEquals("driver", env.commands.last().zone)
    }

    @Test fun mediaProviders() {
        a.handle("play Hanuman Chalisa on YouTube")
        assertEquals(Triple("youtube", "Hanuman Chalisa", false), env.played.last())
        a.handle("play Badshah song on Spotify")
        assertEquals("spotify", env.played.last().first)
        assertEquals("Badshah", env.played.last().second)
        val r = a.handle("play music locally on Mohammed Rafi")
        assertEquals(Triple("local", "Mohammed Rafi", false), env.played.last())
        assertEquals(Status.DONE, r.status)
    }

    @Test fun navigationToRailwayStation() {
        val r = a.handle("open the maps from my location to railway station")
        assertEquals("railway station", env.navigated.last())
        assertEquals(Status.DONE, r.status)
    }

    @Test fun greetingAndSmallTalk() {
        assertTrue(a.handle("hello").en.startsWith("Good morning"))
        assertEquals(Lang.HI, a.handle("namaste").lang)
        assertTrue(a.handle("who are you").en.contains("VEGA"))
    }

    @Test fun compoundCommandRunsEachPart() { // T18
        a.handle("close all windows and turn on the AC")
        assertEquals(listOf("window.close", "hvac.ac.on"), env.commands.map { it.intent })
    }

    @Test fun unknownIsHonest() {
        val r = a.handle("blorptastic frobnicate the zib")
        assertEquals(Status.REJECTED, r.status)
    }

    @Test fun offTopicQuestionsNeverTouchTheCar() {
        for (q in listOf("who won the cricket match yesterday", "what is the capital of France", "my phone battery is low", "aaj ka match kaun jeeta")) {
            val r = a.handle(q)
            assertTrue("$q -> ${r.intent}", r.status == Status.REJECTED || r.status == Status.NEEDS_INFO)
        }
        assertTrue(env.commands.isEmpty())
    }

    @Test fun weakGuessAsksBeforeActing() {
        val r = a.handle("mera mood kharab hai")
        assertEquals(Status.NEEDS_INFO, r.status)
        assertTrue(r.en, r.en.startsWith("Did you mean"))
        assertTrue("nothing done before confirmation", env.commands.isEmpty())
        a.handle("nahi")
        assertTrue("'no' cancels", env.commands.isEmpty())
        a.handle("mera mood kharab hai")
        a.handle("haan")
        assertEquals(1, env.commands.size)
        assertTrue(env.commands.last().intent.startsWith("cabin.light.ambient"))
    }

    @Test fun tiedGuessCanPickTheOtherOption() {
        val r = a.handle("mera mood kharab hai") // ambient light on vs off are tied
        assertTrue(r.en, r.en.contains(", or "))
        a.handle("doosra")
        assertEquals("cabin.light.ambient.off", env.commands.single().intent)
    }

    private class FakeLlm(val reply: String) : com.vega.ivi.assistant.llm.LocalLlm {
        override val name = "fake"
        val asked = mutableListOf<String>()
        override fun complete(system: String, user: String, examples: List<Pair<String, String>>): String { asked += user; return reply }
    }

    @Test fun localModelAnswersOnlyEnglishChatNothingElseMatched() {
        val llm = FakeLlm("The capital of France is Paris.")
        a.llm = llm
        val r = a.handle("what is the capital of France")
        assertTrue(a.wantsModel(r))
        val m = a.askModel("what is the capital of France", r)
        assertEquals("The capital of France is Paris.", m.en)
        assertEquals("assistant.llm", m.intent)
        assertFalse("Hindi never goes to the model", a.wantsModel(a.handle("aaj ka match kaun jeeta")))
        assertFalse("known commands never go to the model", a.wantsModel(a.handle("open the driver door")))
        assertTrue(env.commands.none { it.intent.startsWith("cabin") || it.intent.startsWith("seat") })
    }

    @Test fun unusableModelReplyFallsBack() {
        a.llm = FakeLlm("CMD B")
        val r = a.handle("explain quantum physics")
        assertEquals(r, a.askModel("explain quantum physics", r))
        a.llm = null
        assertFalse(a.wantsModel(a.handle("explain quantum physics")))
    }

    @Test fun whatsappAndTelegramCallsKeepTheApp() {
        val r = a.handle("call Yash on WhatsApp")
        assertEquals(com.vega.ivi.core.MessagingApp.WHATSAPP, (r.card as Card.CallCountdown).via)
        assertTrue(r.en, r.en.contains("WhatsApp"))
        val h = a.handle("Yash ko telegram par call karo")
        assertEquals(com.vega.ivi.core.MessagingApp.TELEGRAM, (h.card as Card.CallCountdown).via)
        assertEquals(null, (a.handle("call Yash").card as Card.CallCountdown).via)
        a.handle("call Rahul on whatsapp") // two Rahuls: the choice keeps WhatsApp
        val pick = a.handle("Rahul Sharma")
        assertEquals(com.vega.ivi.core.MessagingApp.WHATSAPP, (pick.card as Card.CallCountdown).via)
    }

    @Test fun languageEquivalence() { // T26
        listOf("Open driver door", "ड्राइवर वाला दरवाज़ा खोलो", "driver door kholo").forEach { a.handle(it) }
        assertEquals(3, env.commands.size)
        assertTrue(env.commands.all { it.intent == "body.door.open" && it.zone == "driver" })
    }
}
