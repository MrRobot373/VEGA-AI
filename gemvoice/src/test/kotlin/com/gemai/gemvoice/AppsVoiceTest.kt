package com.gemai.gemvoice

import org.junit.Assert.assertTrue
import org.junit.Test

/** A phone with contacts, chat apps and music apps, logging what Gem asks of it. */
class AppsEnv : BrainEnv by FakeEnv() {
    private val fe = FakeEnv()
    override val car get() = fe.car
    val log = mutableListOf<String>()
    private val people = listOf("Mom", "Rahul Sharma", "Priya", "Dad")
    override fun media(action: String, value: Int?, query: String?): Boolean { log += "media:$action:${value ?: ""}:${query ?: ""}"; return true }
    override fun navigate(kind: String, query: String?): Boolean { log += "nav:$kind:${query ?: ""}"; return true }
    override fun openApp(name: String): Boolean { log += "open:$name"; return true }
    override fun contact(spoken: String): String? {
        val w = spoken.lowercase().trim()
        return people.firstOrNull { p -> p.lowercase().split(" ").any { it == w } || p.equals(w, true) }
            ?: if (w in setOf("mummy", "maa", "mother", "mum")) "Mom" else if (w in setOf("papa", "father")) "Dad" else null
    }
    override fun call(name: String): Boolean { log += "call:$name"; return true }
    override fun callOn(name: String, app: String?, video: Boolean): Boolean { log += "callOn:$name:$app:$video"; return true }
    override fun dial(number: String): Boolean { log += "dial:$number"; return true }
    override fun recentCalls() = listOf("Priya" to true, "Mom" to false)
    override fun locationLink() = "https://maps.google.com/?q=28.6,77.2"
    override fun eta() = "Connaught Place in about 25 minutes"
    override fun sendMessage(name: String, body: String, app: String?): String { log += "send:$name:$app:$body"; return app ?: "sms" }
    override fun play(query: String?, provider: String?, kind: String): String { log += "play:$query:$provider:$kind"; return provider?.let { mapOf("spotify" to "Spotify", "ytmusic" to "YouTube Music", "youtube" to "YouTube")[it] ?: it } ?: "" }
    override fun addReminder(text: String, at: java.time.LocalDateTime?): Boolean { log += "rem:$text:${at?.toLocalTime()}"; return true }
    override fun setAlarm(at: java.time.LocalDateTime): Boolean { log += "alarm:${at.toLocalTime()}"; return true }
    override fun messages(app: String?) = listOf("Rahul Sharma" to "where are you")
}

class AppsVoiceTest {
    /** utterance(s) separated by " || " → what must appear in the log (or the reply when it starts with "say:"). */
    private val cases = listOf(
        // music apps: the title keeps its words, the app the driver named is used
        "play arijit singh on spotify" to "play:arijit singh:spotify:song",
        "play shape of you" to "play:shape of you:null:song",
        "play lofi on youtube music" to "play:lofi:ytmusic:song",
        "spotify pe arijit ke gaane bajao" to "play:arijit:spotify:artist",
        "spotify par arijit singh ke gaane chalao" to "play:arijit singh:spotify:artist",
        "youtube pe kesariya chalao" to "play:kesariya:youtube:song",
        "play songs by atif aslam on youtube music" to "play:atif aslam:ytmusic:artist",
        "play my liked songs on spotify" to "play:liked songs:spotify:liked",
        "play bollywood party playlist on spotify" to "play:bollywood party:spotify:playlist",
        "play podcast on spotify" to "play:podcasts:spotify:podcast",
        "shuffle my songs" to "media:shuffle:1:",
        "turn off shuffle" to "media:shuffle:0:",
        "put this song on repeat" to "media:repeat:1:",
        "like this song" to "media:like::",
        "song badlo" to "media:next::",
        // calls
        "call priya on whatsapp" to "callOn:Priya:whatsapp:false",
        "whatsapp call to rahul" to "callOn:Rahul Sharma:whatsapp:false",
        "rahul ko whatsapp call karo" to "callOn:Rahul Sharma:whatsapp:false",
        "video call mom" to "callOn:Mom:whatsapp:true",
        "call rahul on telegram" to "callOn:Rahul Sharma:telegram:false",
        "call 9876543210" to "dial:9876543210",
        "dial 100" to "dial:100",
        "call back" to "call:Priya",
        "who called me" to "say:Last call from Priya",
        // messages
        "message priya on telegram that I'll be late" to "send:Priya:telegram:I'll be late",
        "telegram par rahul ko message bhejo ki meeting cancel hai" to "send:Rahul Sharma:telegram:meeting cancel hai",
        "whatsapp pe priya ko bolo ki 5 minute mein pahunch raha hoon" to "send:Priya:whatsapp:5 minute mein pahunch raha hoon",
        "reply to rahul saying ok" to "send:Rahul Sharma:null:ok",
        "reply saying I'll call you later" to "send:Rahul Sharma:null:I'll call you later",
        "share my location with rahul" to "send:Rahul Sharma:null:I'm here: https://maps.google.com/?q=28.6,77.2",
        "send my eta to mom" to "send:Mom:null:I'm on my way to Connaught Place",
        "share my location || priya" to "send:Priya:null:I'm here",
        "send my live location to dad on whatsapp" to "send:Dad:whatsapp:I'm here",
        // maps
        "navigate to india gate using google maps" to "nav:place:india gate",
        "find coffee near me" to "nav:nearby:coffee",
        "pharmacy near me" to "nav:nearby:pharmacy",
        "i need coffee" to "nav:nearby:coffee",
        "how far is the airport" to "nav:route:airport",
        "how long to reach the airport" to "nav:route:airport",
        "find a petrol pump near me" to "nav:charge:",
        "what's my eta" to "say:Connaught Place in about 25 minutes",
        // alarms and reminders
        "set an alarm for 6:30 am" to "alarm:06:30",
        "wake me up at 7" to "alarm:07:00",
        "remind me to call mom at 5 pm" to "rem:Call mom:17:00",
        // two commands at once
        "call mom and play music" to "call:Mom",
        "turn on the ac and play arijit on spotify" to "play:arijit:spotify:song",
        // everyday talk that used to be misread
        "it's hot in here" to "say:Cooling you down",
        "i'm tired" to "say:keep you alert",
        "mujhe neend aa rahi hai" to "say:keep you alert",
        "good night" to "say:Drive safe",
        "turn off everything" to "say:What should I turn off",
    )

    @Test fun appsAndEverydayTalk() {
        val bad = mutableListOf<String>()
        for ((said, want) in cases) {
            val env = AppsEnv(); val b = brain(env)
            var last: Reply? = null
            for (u in said.split(" || ")) last = b.handle(u)
            val ok = if (want.startsWith("say:")) last!!.en.contains(want.removePrefix("say:")) else env.log.any { it.startsWith(want) }
            if (!ok) bad += "$said -> [${last!!.intent}] ${last.en} ${env.log}"
        }
        assertTrue("Misunderstood:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
