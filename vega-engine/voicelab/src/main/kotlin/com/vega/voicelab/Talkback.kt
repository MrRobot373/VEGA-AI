package com.vega.voicelab

import android.content.Context
import android.speech.tts.TextToSpeech
import com.vega.engine.voice.VoiceDecoder
import java.util.Locale

/**
 * What the assistant says back (idea: confirm every action out loud, in the driver's language).
 * In the real assistant this text comes *after* the capability gate, the slot check ("which door?") and the car's
 * own confirmation that it did it. In the lab nothing in the car moves, so the reply only shows what it would say.
 */
object Replies {
    // action -> (English, Hindi). Kept short: the driver hears it while driving.
    private val DONE = mapOf(
        "door.open" to ("Opening the door." to "दरवाज़ा खोल रहा हूँ।"), "door.lock" to ("Done, doors locked." to "ठीक है, दरवाज़े लॉक कर दिए।"),
        "door.safety" to ("Child lock updated." to "चाइल्ड लॉक बदल दिया।"), "door.extras" to ("Done." to "हो गया।"),
        "boot.set" to ("Opening the boot." to "डिक्की खोल रहा हूँ।"), "win.set" to ("Opening the window." to "खिड़की खोल रहा हूँ।"),
        "win.adjust" to ("Adjusting the window." to "खिड़की एडजस्ट कर रहा हूँ।"), "win.stop" to ("Stopped the window." to "खिड़की रोक दी।"),
        "win.correct" to ("Okay, the other one." to "ठीक है, दूसरी वाली।"), "sunroof.set" to ("Sunroof, done." to "सनरूफ़ कर दिया।"),
        "hvac.power" to ("AC on." to "एसी चालू कर दिया।"), "hvac.temp.set" to ("Temperature set." to "तापमान सेट कर दिया।"),
        "hvac.temp.adjust" to ("Changing the temperature." to "तापमान बदल रहा हूँ।"), "hvac.fan.set" to ("Fan speed set." to "पंखे की स्पीड सेट कर दी।"),
        "hvac.fan.adjust" to ("Changing the fan." to "पंखा बदल रहा हूँ।"), "hvac.auto" to ("Auto climate on." to "ऑटो क्लाइमेट चालू।"),
        "hvac.defrost" to ("Defrost on." to "डीफ़्रॉस्ट चालू।"), "hvac.mode" to ("Air flow changed." to "हवा की दिशा बदल दी।"),
        "hvac.air_source" to ("Air source changed." to "हवा का सोर्स बदल दिया।"), "hvac.extras" to ("Done." to "हो गया।"),
        "seat.heat" to ("Seat heating on." to "सीट गर्म कर रहा हूँ।"), "seat.vent" to ("Seat cooling on." to "सीट में हवा चालू।"),
        "seat.massage" to ("Massage on." to "मसाज चालू।"), "seat.move" to ("Moving the seat." to "सीट खिसका रहा हूँ।"),
        "seat.recline" to ("Reclining the seat." to "सीट पीछे कर रहा हूँ।"), "seat.fold" to ("Folding the seat." to "सीट मोड़ रहा हूँ।"),
        "seat.memory" to ("Seat position saved." to "सीट की पोज़िशन याद रख ली।"), "seat.fine_adjust" to ("Adjusting the seat." to "सीट एडजस्ट कर रहा हूँ।"),
        "steering.heat" to ("Steering heat on." to "स्टीयरिंग गर्म कर रहा हूँ।"), "steering.adjust" to ("Adjusting the steering." to "स्टीयरिंग एडजस्ट कर रहा हूँ।"),
        "mirror.fold" to ("Folding the mirrors." to "मिरर मोड़ रहा हूँ।"), "mirror.extras" to ("Done." to "हो गया।"),
        "wiper.set" to ("Wipers on." to "वाइपर चालू।"), "washer.spray" to ("Washing the glass." to "शीशे पर पानी डाल रहा हूँ।"),
        "light.exterior" to ("Lights on." to "लाइट चालू।"), "light.cabin" to ("Cabin light on." to "केबिन लाइट चालू।"),
        "light.ambient.power" to ("Ambient light on." to "एम्बिएंट लाइट चालू।"), "light.ambient.color" to ("Changing the ambient colour." to "एम्बिएंट लाइट का रंग बदल रहा हूँ।"),
        "light.ambient.brightness" to ("Ambient brightness changed." to "एम्बिएंट लाइट की चमक बदल दी।"), "light.extras" to ("Done." to "हो गया।"),
        "volume.set" to ("Volume set." to "आवाज़ सेट कर दी।"), "volume.adjust" to ("Changing the volume." to "आवाज़ बदल रहा हूँ।"),
        "volume.mute" to ("Sound off." to "आवाज़ बंद कर दी।"), "media.play" to ("Playing." to "चला रहा हूँ।"), "media.control" to ("Okay." to "ठीक है।"),
        "media.source" to ("Switching source." to "सोर्स बदल रहा हूँ।"), "media.select" to ("Playing that one." to "वो वाला चला रहा हूँ।"),
        "media.favorite" to ("Saved to favourites." to "पसंदीदा में जोड़ दिया।"), "media.app" to ("Opening it." to "खोल रहा हूँ।"),
        "media.audio_settings" to ("Sound settings changed." to "साउंड सेटिंग बदल दी।"),
        "nav.to" to ("Starting navigation." to "रास्ता शुरू कर रहा हूँ।"), "nav.saved" to ("Taking you there." to "वहाँ ले चलता हूँ।"),
        "nav.nearby" to ("Searching nearby." to "आसपास ढूँढ रहा हूँ।"), "nav.route" to ("Changing the route." to "रास्ता बदल रहा हूँ।"),
        "nav.stop" to ("Navigation stopped." to "नेविगेशन बंद कर दिया।"), "nav.select" to ("Okay, that one." to "ठीक है, वो वाला।"),
        "call.place" to ("Calling." to "कॉल लगा रहा हूँ।"), "call.dial" to ("Dialling." to "नंबर मिला रहा हूँ।"), "call.control" to ("Okay." to "ठीक है।"),
        "contact.select" to ("Calling that one." to "उन्हें कॉल कर रहा हूँ।"), "msg.draft" to ("What should the message say?" to "मैसेज में क्या लिखूँ?"),
        "msg.followup" to ("Okay." to "ठीक है।"), "app.open" to ("Opening it." to "खोल रहा हूँ।"), "app.close" to ("Closed." to "बंद कर दिया।"),
        "home.screen" to ("Home screen." to "होम स्क्रीन।"), "settings.open" to ("Opening settings." to "सेटिंग खोल रहा हूँ।"),
        "screen.brightness" to ("Brightness changed." to "स्क्रीन की चमक बदल दी।"), "display.mode" to ("Display changed." to "डिस्प्ले बदल दिया।"),
        "display.view" to ("Showing it." to "दिखा रहा हूँ।"), "camera.view" to ("Camera on." to "कैमरा चालू।"), "cabin.theme" to ("Theme changed." to "थीम बदल दी।"),
        "privacy.set" to ("Privacy mode changed." to "प्राइवेसी मोड बदल दिया।"), "security.mode" to ("Security mode changed." to "सिक्योरिटी मोड बदल दिया।"),
        "assistant.control" to ("Okay." to "ठीक है।"), "assistant.settings" to ("Assistant settings changed." to "असिस्टेंट सेटिंग बदल दी।"),
        "dialog.answer" to ("Okay." to "ठीक है।"), "trip.reset" to ("Trip reset." to "ट्रिप रीसेट कर दी।"),
        "ev.charge" to ("Charging updated." to "चार्जिंग बदल दी।"), "ev.charge_limit" to ("Charge limit set." to "चार्ज लिमिट सेट कर दी।"),
        "ev.charge_current" to ("Charging current set." to "चार्जिंग करंट सेट कर दिया।"), "ev.schedule" to ("Charging scheduled." to "चार्जिंग का समय सेट कर दिया।"),
        "ev.feature" to ("Done." to "हो गया।"), "hybrid.mode" to ("Drive mode changed." to "ड्राइव मोड बदल दिया।"), "cng.source" to ("Fuel switched." to "फ़्यूल बदल दिया।"),
        "engine.control" to ("Done." to "हो गया।"), "engine.auto_stop" to ("Auto stop changed." to "ऑटो स्टॉप बदल दिया।"),
        "powertrain.view" to ("Showing it." to "दिखा रहा हूँ।"),
        "manual.ask" to ("Here is what the manual says." to "मैनुअल में यह लिखा है।"), "weather.get" to ("Here is the weather." to "मौसम यह है।"),
        "assistant.smalltalk" to ("I'm here." to "मैं यहीं हूँ।"), "none" to ("Sorry, I can't do that yet." to "माफ़ कीजिए, यह मैं अभी नहीं कर सकता।"),
    )

    /** Status and information questions: the real assistant reads the car's live value here. */
    private fun info(action: String) = ("Here is the ${action.substringBefore('.').replace('_', ' ')} status." to "यह रही जानकारी।")

    fun forDecision(d: VoiceDecoder.Decision, hindi: Boolean): String {
        fun pick(p: Pair<String, String>) = if (hindi) p.second else p.first
        return when (d.kind) {
            VoiceDecoder.Decision.Kind.ACT -> pick(DONE[d.actions[0]] ?: info(d.actions[0]))
            VoiceDecoder.Decision.Kind.SHOW_TOP3 -> if (hindi) "आपका मतलब इनमें से कौन सा है? एक, दो या तीन बोलिए।" else "Did you mean one of these? Say one, two or three."
            VoiceDecoder.Decision.Kind.ASK_AGAIN -> if (hindi) "माफ़ कीजिए, फिर से बोलिए।" else "Sorry, please say that again."
        }
    }

    fun forConfirmed(action: String, hindi: Boolean) = (DONE[action] ?: info(action)).let { if (hindi) it.second else it.first }
}

/** Android's own text-to-speech (offline voices must be installed on the head unit: hi-IN and en-IN). */
class Speaker(ctx: Context) {
    @Volatile private var ready = false
    var hindiVoice = false; private set
    private lateinit var tts: TextToSpeech
    init {
        tts = TextToSpeech(ctx.applicationContext) { st ->
            ready = st == TextToSpeech.SUCCESS
            if (ready) hindiVoice = runCatching { tts.isLanguageAvailable(Locale("hi", "IN")) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
        }
    }
    fun say(text: String, hindi: Boolean) {
        if (!ready) return
        tts.language = if (hindi && hindiVoice) Locale("hi", "IN") else Locale("en", "IN")
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vega")
    }
    fun shutdown() = tts.shutdown()
}
