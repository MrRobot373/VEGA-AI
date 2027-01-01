package com.gemai.ivi2.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.gemcar.Zone
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.PeopleNames
import com.gemai.gemvoice.Reply
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import kotlinx.coroutines.Job
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.sqrt

/** Someone who drives this car: the name, how they like it, and (when they want) what their voice is like. */
data class Person(val name: String, val voice: FloatArray? = null, val likes: JSONObject = JSONObject())

/**
 * Who a voice belongs to. 3D-Speaker's CAM++ (Apache-2.0) turns speech into numbers that are alike for the same person.
 * Measured on 110 speakers of Indian English, three to a family: from 1.6 seconds of speech the right one was named 96
 * times in 100, a wrong one never, and otherwise "not sure"; a stranger was taken for one of the family 1.5 times in 100.
 * In a noisy car it is less often sure (68 in 100), not more often wrong. Good enough for a seat and a song; not a lock.
 */
object VoiceId {
    const val SURE = .45f
    const val AHEAD = .08f
    /** Below this it is clearly another person. */
    const val STRANGER = .25f
    fun unit(v: FloatArray): FloatArray { val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat(); return if (n < 1e-6f) v else FloatArray(v.size) { v[it] / n } }
    fun alike(a: FloatArray, b: FloatArray): Float { if (a.size != b.size) return 0f; var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s }
    /** The one of [people] this is, or null when it isn't clear enough. */
    fun who(v: FloatArray, people: List<Person>): Person? {
        val s = people.mapNotNull { p -> p.voice?.let { p to alike(v, it) } }.sortedByDescending { it.second }
        val best = s.firstOrNull() ?: return null
        return best.first.takeIf { best.second >= SURE && best.second - (s.getOrNull(1)?.second ?: -1f) >= AHEAD }
    }
    /** One voice out of several samples; null when they don't sound like one person. */
    fun learn(samples: List<FloatArray>): FloatArray? {
        if (samples.isEmpty()) return null
        val mean = unit(FloatArray(samples[0].size) { i -> samples.sumOf { it[i].toDouble() }.toFloat() })
        return mean.takeIf { samples.all { s -> alike(s, mean) >= .5f } }
    }
}

/** The people of this car: whose turn it is, their settings, and how they are recognised. Everything stays on this unit, encrypted. */
class People(private val ivi: Ivi) {
    companion object {
        const val GUEST = "Guest"
        const val VALET = "Valet"
        /** Read aloud to get to know a voice: every sound once or twice, in both languages. */
        val LINES = listOf("Hey Gem, good morning. It is nice to drive with you today.", "हे जेम, आज मौसम बहुत अच्छा है, चलो घूमने चलते हैं।", "Please turn on the air conditioning and play my favourite songs.", "मेरी सीट थोड़ी पीछे करो और खिड़की बंद कर दो।", "Take me home by the fastest road, and call my family.")
        private const val TAG = "GemPeople"
    }
    val all = mutableStateListOf<Person>()
    /** Whose settings the car has now: a name, [GUEST], [VALET], or null while nobody is known. */
    var current by mutableStateOf<String?>(null); private set
    val valet get() = current == VALET
    private var before: String? = null
    /** Somebody has been recognised or chosen since the car was started. */
    private var known = false
    private var heard: Person? = null; private var heardAt = 0L
    private val file = File(ivi.app.filesDir, "people")

    init {
        Vault.open(file)?.let { t -> runCatching { val a = JSONArray(t); for (i in 0 until a.length()) a.getJSONObject(i).let { o -> all += Person(o.getString("name"), o.optJSONArray("voice")?.let { v -> FloatArray(v.length()) { v.getDouble(it).toFloat() } }, o.optJSONObject("likes") ?: JSONObject()) } }.onFailure { Log.w(TAG, "people not read", it) } }
        // Valet mode outlives a restart. Of several people nobody is taken for granted: the voice or a tap will tell.
        val last = ivi.text("person")
        current = when { last == VALET -> VALET; all.size == 1 && all[0].voice == null -> all[0].name; else -> null }
        known = current != null
        before = ivi.text("personBefore").ifBlank { null }
        current?.let { ivi.m.profileName = it }
    }
    private fun save() = Vault.write(file, JSONArray().apply { all.forEach { p -> put(JSONObject().put("name", p.name).put("likes", p.likes).apply { p.voice?.let { v -> put("voice", JSONArray().apply { v.forEach { put(it.toDouble()) } }) } }) } }.toString())
    fun find(name: String): Person? = all.firstOrNull { it.name.equals(name.trim(), true) } ?: PeopleNames.find(name, all.map { it.name })?.let { n -> all.first { it.name == n } }
    private fun put(p: Person) { val i = all.indexOfFirst { it.name == p.name }; if (i >= 0) all[i] = p else all += p; save() }

    fun add(name: String): Boolean {
        val n = name.trim().take(24).replaceFirstChar(Char::uppercase)
        if (n.isBlank() || n == GUEST || n == VALET || all.any { it.name.equals(n, true) } || all.size >= 6) return false
        keep(); put(Person(n, null, likes())); current = n; settled(); return true
    }
    fun remove(name: String) { all.removeAll { it.name == name }; if (current == name) { current = null; settled(); known = all.none { it.voice != null } }; save() }
    fun forgetVoice(name: String) { find(name)?.let { put(it.copy(voice = null)) } }

    // ------------------------------------------------------------------ how somebody likes the car

    private fun likes() = JSONObject().apply { val m = ivi.m; val c = m.car
        put("temp", c.climate.driverTemp.toDouble()); put("temp2", c.climate.passengerTemp.toDouble()); put("fan", c.climate.fan); put("ac", c.climate.ac)
        put("seat", c.seats.driverPosition.toDouble()); put("back", c.seats.driverRecline.toDouble()); put("height", c.seats.driverHeight.toDouble())
        put("heat", c.comfort.heatDriver); put("vent", c.comfort.ventDriver); put("wheel", c.comfort.steeringHeat)
        put("mood", c.mood.on); put("rgb", c.mood.rgb); c.mood.doors?.let { put("doors", it) }; put("flow", c.mood.flow); put("level", ivi.moodLevel.toDouble())
        put("volume", m.volume)
        val n = ivi.now
        when { ivi.radio.on && n.from == From.NONE -> put("radio", ivi.radio.mhz.toDouble()); n.from == From.LOCAL -> put("song", n.title); n.from == From.TUBE && ivi.tube.query.isNotBlank() -> put("tube", ivi.tube.query)
            else -> find(current.orEmpty())?.likes?.let { old -> for (k in listOf("radio", "song", "tube")) if (old.has(k)) put(k, old.get(k)) } }
    }
    /** Writes down how the one who drives has it now; a guest's and the valet's ways are not kept. */
    fun keep() { val p = find(current.orEmpty()) ?: return; if (current == p.name) { val l = likes(); if (l.toString() != p.likes.toString()) put(p.copy(likes = l)) } }

    /** The car as [name] likes it. The seat moves only while the car stands. */
    private fun apply(l: JSONObject) { val m = ivi.m; val v = m.vehicle
        if (!l.has("temp")) return
        v.setTemperature(Zone.DRIVER, l.getDouble("temp").toFloat()); v.setTemperature(Zone.PASSENGER, l.optDouble("temp2", l.getDouble("temp")).toFloat())
        if (m.car.climate.on) { v.setFan(l.optInt("fan", 2).coerceAtLeast(1)); v.setAc(l.optBoolean("ac", true)) }
        if (m.car.parked) { v.setSeat(Zone.DRIVER, l.optDouble("seat").toFloat(), l.optDouble("back").toFloat()); if (m.has("seat_height")) v.setSeatHeight(Zone.DRIVER, l.optDouble("height", .3).toFloat()) }
        v.setSeatHeat(Zone.DRIVER, l.optInt("heat")); v.setSeatVentilation(Zone.DRIVER, l.optInt("vent")); if (m.has("steering_heat")) v.setSteeringHeat(l.optBoolean("wheel"))
        if (l.optBoolean("mood")) v.setMoodColours(l.optInt("rgb"), if (l.has("doors")) l.getInt("doors") else null, l.optBoolean("flow")) else v.setMoodLight(false)
        ivi.moodLevel = l.optDouble("level", .8).toFloat(); m.setVol(l.optInt("volume", m.volume)); m.syncCar()
    }
    /** What they heard last goes on, unless something plays already. */
    private fun music(l: JSONObject) { if (ivi.now.playing || !ivi.option("myMusic", true)) return
        when { l.has("song") -> ivi.m.library.indexOfFirst { it.title == l.getString("song") }.takeIf { it >= 0 }?.let { ivi.m.selectSong(it) }; l.has("radio") -> ivi.radio.tune(l.getDouble("radio").toFloat()); l.has("tube") -> ivi.tube.search(l.getString("tube"), play = true) }
    }

    /** Makes [name] the one who drives; false when valet mode is locked with a PIN. */
    fun use(name: String, sure: Boolean = false, play: Boolean = false): Boolean {
        if (name == current) return true
        if (valet && !sure && ivi.text("valetPin").isNotBlank()) return false
        keep()
        if (name == GUEST || name == VALET) { if (current != GUEST && current != VALET) before = current; current = name; if (name == VALET) hide() }
        else { val p = find(name) ?: return back(); current = p.name; apply(p.likes); if (play) ivi.later(5200) { if (current == p.name) music(p.likes) } }
        settled(); return true
    }
    /** Guest or valet mode ends: whoever was there before. */
    fun back(sure: Boolean = false): Boolean {
        if (valet && !sure && ivi.text("valetPin").isNotBlank()) return false
        val b = before; current = null; before = null
        if (b != null && find(b) != null) return use(b, true)
        settled(); return true
    }
    private fun settled() { known = true; ivi.m.profileName = current ?: "Driver 1"; ivi.keep("person", current.orEmpty()); ivi.keep("personBefore", before.orEmpty()) }
    /** Nothing private stays on the screen when the keys are handed over. */
    private fun hide() { ivi.web.close(); ivi.tube.close(); if (ivi.tab in Ivi.PRIVATE) ivi.open(Tab.CAR) }
    fun pin(entered: String): Boolean = (entered.isNotBlank() && code(entered) == ivi.text("valetPin")).also { if (it) back(true) }

    fun setPin(p: String) = ivi.keep("valetPin", if (p.isBlank()) "" else code(p))
    private fun code(p: String) = java.security.MessageDigest.getInstance("SHA-256").digest("gem-valet-$p".toByteArray()).joinToString("") { "%02x".format(it) }

    /** The car was left: who comes next is open again. */
    fun left() { keep(); if (!valet && all.any { it.voice != null }) { current = null; known = false; ivi.m.profileName = "Driver 1" } }

    // ------------------------------------------------------------------ by voice

    /** What turns sound into a voice's numbers; replaced in tests. */
    internal var ear: ((FloatArray) -> FloatArray?)? = null
    private val extractor by lazy { runCatching { SpeakerEmbeddingExtractor(ivi.app.assets, SpeakerEmbeddingExtractorConfig("ear/who.onnx", 2, false, "cpu")) }.onFailure { Log.w(TAG, "voices can't be told apart", it) }.getOrNull() }
    private fun numbers(pcm: FloatArray): FloatArray? = ear?.let { it(pcm) } ?: extractor?.let { x -> runCatching { val s = x.createStream(); try { s.acceptWaveform(pcm, 16000); s.inputFinished(); VoiceId.unit(x.compute(s)) } finally { s.release() } }.getOrNull() }
    private val voices get() = all.any { it.voice != null }
    /** The next thing said should be heard on this unit itself, where the voice can be told. */
    val needsVoice get() = voices && !known && !valet

    /** Something was said (on the listening thread, before Gem looks at the words). Only looked into when it matters. */
    fun heard(text: String, pcm: FloatArray) {
        if (!voices || known && !Talk.aboutMe(text) && !valet) { if (voices && known && !valet && ivi.option("voiceSide", true)) ivi.io { side(pcm) }; return }
        val p = numbers(pcm)?.let { VoiceId.who(it, all) }
        ivi.ui { heard = p; heardAt = android.os.SystemClock.elapsedRealtime()
            // The first words of a drive were a command: it is done, and the car becomes theirs.
            if (p != null && !known && !valet && !Talk.aboutMe(text)) { use(p.name, play = true); ivi.tell("Hello ${p.name}. The car is set for you.") } }
    }
    /** Whose voice it was, for the light on their side: the driver's own, or clearly somebody else's. */
    private fun side(pcm: FloatArray) {
        if (pcm.size < 12_000) return
        val mine = find(current.orEmpty())?.voice ?: return; val v = numbers(pcm) ?: return
        val s = side(v, mine, VoiceId.who(v, all)?.name, current!!); ivi.ui { ivi.speaker = s }
    }
    private fun side(v: FloatArray, mine: FloatArray, who: String?, me: String): Ivi.Side? = when { who == me -> Ivi.Side.DRIVER; who != null || VoiceId.alike(v, mine) < VoiceId.STRANGER -> Ivi.Side.PASSENGER; else -> null }
    private fun justHeard() = heard?.takeIf { android.os.SystemClock.elapsedRealtime() - heardAt < 8000 }

    /** "Hi", "who am I", "I'm Asha", "switch to Asha's profile", "save my voice". */
    private val SWITCH_TO = Regex("^(?:please )?(?:switch|change|go)(?: over| back)? to ([\\p{L}\\p{M}]{2,20})$", RegexOption.IGNORE_CASE)
    /** "Asha is driving now", "Asha pe switch karo". */
    private val DRIVES = Regex(com.gemai.gemvoice.nlu.Text.pattern("\\b(?:profile|driving|settings?|switch|chalayeg[ai]|chalaeg[ai]|chala rah[ai])\\b|प्रोफ़ाइल|सेटिंग|स्विच|चलाएग|चला रह"), RegexOption.IGNORE_CASE)
    fun answer(text: String): Reply? {
        val t = Talk.plain(text); val me = justHeard()
        fun r(en: String, hi: String, ask: Boolean = false, kind: Kind = Kind.ACTION) = Reply(en, hi, lang = Talk.lang(text), kind = if (ask) Kind.ASK else kind, intent = "people", expectReply = ask)
        fun hello(p: Person): Reply { val same = current == p.name; use(p.name, play = true); val (e, h) = Welcome.time(java.time.LocalTime.now())
            return if (same) r("$e, ${p.name}. What can I do for you?", "$h ${p.name}। बताइए, क्या करूँ?", kind = Kind.CHAT) else r("$e, ${p.name}. Your seat, temperature, lights and music are set.", "$h ${p.name}। आपकी सीट, तापमान, लाइट और गाने सेट कर दिए।") }
        if (Talk.SAVE_VOICE.containsMatchIn(t)) { ivi.front(Tab.SETTINGS); val p = find(current.orEmpty()); ivi.page = if (p == null) "people" else "voice:${p.name}"; return if (p == null) r("First tap your name on the screen, or add yourself.", "पहले स्क्रीन पर अपना नाम चुनिए या जोड़िए।") else r("Read the lines on the screen aloud, ${p.name}.", "${p.name}, स्क्रीन पर लिखी लाइनें पढ़िए।") }
        // "Switch to Asha": somebody Gem knows, so no "profile" is needed.
        (Talk.name(t) ?: SWITCH_TO.find(t)?.groupValues?.get(1)?.let { find(it)?.name } ?: if (DRIVES.containsMatchIn(t) && t.split(' ').size <= 6) t.split(' ').map { it.removeSuffix("'s") }.firstNotNullOfOrNull { w -> if (w.length > 2) find(w)?.name else null } else null)?.let { n ->
            val p = find(n) ?: return if (all.isEmpty() || !Talk.isIntroduction(t)) null else r("I don't know $n yet. You can add yourself under Apps, Profiles.", "मैं $n को अभी नहीं जानती। ऐप्स में प्रोफ़ाइल में खुद को जोड़िए।")
            if (valet && ivi.text("valetPin").isNotBlank()) { ivi.type("pin"); return r("Please enter the valet PIN on the screen.", "स्क्रीन पर वैले पिन डालिए।") }
            return hello(p)
        }
        if (Talk.WHO_AM_I.containsMatchIn(t)) return when { me != null -> hello(me).let { if (current == me.name) r("You're ${me.name}.", "आप ${me.name} हैं।", kind = Kind.ANSWER) else it }
            all.isEmpty() -> r("I don't know you yet. Add yourself under Apps, Profiles, and I'll know your voice.", "मैं आपको अभी नहीं जानती। ऐप्स में प्रोफ़ाइल में खुद को जोड़िए।", kind = Kind.ANSWER)
            else -> r("I'm not sure. Tell me your name.", "मुझे पक्का नहीं पता। अपना नाम बताइए।", ask = true) }
        if (Talk.HELLO.matches(t) && voices) return when { me != null && me.name != current -> if (valet && ivi.text("valetPin").isNotBlank()) null else hello(me)
            me != null -> hello(me); current == null -> r("Hello! I'm not sure who this is. Tell me your name.", "नमस्ते! मैं पहचान नहीं पाई। अपना नाम बताइए।", ask = true); else -> null }
        if (Talk.VALET_OFF.containsMatchIn(t) && valet) { if (back()) return r("Valet mode off. Welcome back${current?.let { ", $it" } ?: ""}.", "वैले मोड बंद। वापसी पर स्वागत है।"); ivi.type("pin"); return r("Please enter the valet PIN on the screen.", "स्क्रीन पर वैले पिन डालिए।") }
        if (valet && Talk.PRIVATE.containsMatchIn(t)) return r("That's private while valet mode is on.", "वैले मोड में यह निजी है।", kind = Kind.REFUSED)
        return null
    }

    // ------------------------------------------------------------------ getting to know a voice

    /** Which of [LINES] is being read, from 0; null: not learning. */
    var line by mutableStateOf<Int?>(null); private set
    var lineNote by mutableStateOf(""); private set
    private var learning: Job? = null
    fun learn(name: String) {
        learning?.cancel(); line = 0; lineNote = ""
        learning = ivi.run {
            val got = ArrayList<FloatArray>(); var misses = 0
            while (got.size < LINES.size) {
                line = got.size
                val pcm = ivi.m.voice.sample()
                val v = if (pcm == null || pcm.size < 16000) null else ivi.work { numbers(pcm) }
                if (v == null) { if (++misses > 3) { stop("I couldn't hear you well. Try again in a quieter moment."); return@run }; lineNote = "I didn't hear that well. Once more, please."; continue }
                lineNote = ""; got += v
            }
            val voice = VoiceId.learn(got); val twin = voice?.let { v -> all.firstOrNull { it.name != name && it.voice != null && VoiceId.alike(it.voice, v) > .6f } }
            when { voice == null -> stop("That didn't sound like one person. Please read all five lines yourself."); twin != null -> stop("This voice sounds just like ${twin.name}'s. I couldn't tell you apart.")
                else -> { find(name)?.let { put(it.copy(voice = voice)) }; current = name; settled(); stop("Saved. From now on just say \"Hey Gem, hi\".") } }
        }
    }
    private fun stop(note: String) { line = null; lineNote = note; ivi.m.voice.sampled() }
    fun cancelLearning() { if (line != null) { learning?.cancel(); stop("") } else lineNote = "" }
}

/** Keeps a file so that only this app on this unit can read it (a key in Android's own store). */
private object Vault {
    private fun key(): SecretKey { val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry("gem_people", null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder("gem_people", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()) }.generateKey() }
    fun open(f: File): String? = if (!f.exists()) null else runCatching { val b = f.readBytes(); Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)); String(doFinal(b, 12, b.size - 12)) } }.onFailure { Log.w("GemPeople", "not readable", it) }.getOrNull()
    /** Without Android's key store nothing is written: better forgotten at the next start than left open. */
    fun write(f: File, t: String) { runCatching { val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key()); f.writeBytes(c.iv + c.doFinal(t.toByteArray())) }.onFailure { Log.w("GemPeople", "not saved", it) } }
}
