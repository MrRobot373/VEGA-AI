package com.gemai.demoui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import com.gemai.gemvoice.CloudAi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.gemai.demoui.model.Cockpit
import com.gemai.gemcar.Gear
import com.gemai.gemcar.Tyres

/** Height of one row of the car tab. */
private const val ROW = 66

/**
 * Hidden demo controls (long-press the gear letter). They set what a real car would measure:
 * gear and speed, battery, charger, tyres, seat belt, outside temperature, washer fluid.
 */
@Composable
fun PresenterPanel(m: Cockpit) {
    if (!m.presenterOpen) return
    val st = LocalStage.current
    val v = m.vehicle
    val c = m.car
    Abs(0, 0, st.w, st.h, Modifier.background(css("#000000aa")).tap { m.presenterOpen = false })
    // Eleven rows on the car tab need the taller panel.
    val panelH = if (m.presenterTab == 0) 870 else 800
    Abs((st.w - 1000) / 2, (st.stageH - panelH) / 2, 1000, panelH, Modifier.background(css("#1b1d20"), RoundedCornerShape(24f.dpx)).tap { }) {
        Txt(if (m.presenterTab == 0 || m.presenterTab == 2) "Presenter controls" else "Management", 40, 28, ts(30f, weight = 500, lineHeight = 36f))
        Txt("Hidden from clients. Long-press the gear letter to open.", 40, 70, ts(17f, Color(0x80FFFFFF), lineHeight = 22f))
        for ((k, label) in listOf("Car", "Vehicles", "Phone", "Gem AI").withIndex()) {
            Box(Modifier.at(370f + k * 152f, 28, 142, 48).clip(RoundedCornerShape(24f.dpx)).background(css(if (m.presenterTab == k) "#ffffff30" else "#ffffff10")).press { m.presenterTab = k },
                contentAlignment = Alignment.Center) { BasicText(label, style = ts(18f, lineHeight = 24f), softWrap = false) }
        }
        if (m.presenterTab == 1) { Vehicles(m); return@Abs }
        if (m.presenterTab == 2) { PhoneDemo(m); return@Abs }
        if (m.presenterTab == 3) { Management(m); return@Abs }
        var row = 0
        @Composable fun line(label: String, vararg items: Pair<String, () -> Unit>) {
            val y = 120 + row * ROW; row++
            Txt(label, 40, y + 14, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
            var x = 250f
            for ((t, f) in items) {
                Box(Modifier.at(x, y, 120, 54).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff1c")).press { f() }, contentAlignment = Alignment.Center) {
                    BasicText(t, style = ts(18f, lineHeight = 24f), softWrap = false)
                }
                x += 132f
            }
        }
        fun drive(g: Gear, s: Int) { v.drive(g, s).also { m.act2(it) } }
        line("Gear", "P" to { drive(Gear.P, 0) }, "R" to { drive(Gear.R, 5) }, "N" to { drive(Gear.N, 0) }, "D" to { drive(Gear.D, c.speedKmh.coerceAtLeast(30)) })
        line("Speed", "−10" to { if (!c.parked) drive(c.gear, (c.speedKmh - 10).coerceAtLeast(0)) }, "+10" to { if (!c.parked) drive(c.gear, c.speedKmh + 10) }, "Stop" to { drive(Gear.P, 0) })
        line(if (m.spec.electric) "Battery" else "Fuel", "100%" to { v.setBattery(100f) }, "50%" to { v.setBattery(50f) }, "19%" to { v.setBattery(19f) }, "8%" to { v.setBattery(8f) })
        if (m.has("charge_port")) line("Charger", "Plug in" to { m.act2(v.plug(true)) }, "Unplug" to { m.act2(v.plug(false)) })
        line("Tyres", "Normal" to { v.setTyres(Tyres()) }, "Rear low" to { v.setTyres(Tyres(2.97f, 3.03f, 2.1f, 3.03f)) })
        line("Seat belt", "Fasten" to { v.setBelt(true, true) }, "Unfasten" to { v.setBelt(false, true) })
        line("Outside", "10 °C" to { v.setOutsideTemp(10f) }, "17 °C" to { v.setOutsideTemp(17f) }, "38 °C" to { v.setOutsideTemp(38f) })
        line("Washer", "Refill" to { v.setWasherFluid(100) }, "Empty" to { v.setWasherFluid(0) })
        line("Hey Gem", "Off" to { m.voice.switchHandsFree(false) }, "On" to { m.voice.switchHandsFree(true) })
        Txt(if (m.voice.handsFree) "Hands-free on: Gem listens for \"Hey Gem\" (Google may beep)." else "Hands-free off: tap Ask Gem to talk.",
            530, 120 + (row - 1) * ROW + 14, ts(17f, Color(0x80FFFFFF), lineHeight = 22f), w = 440)
        line("Speech", "Auto" to { m.voice.setEar(com.gemai.demoui.voice.EarMode.AUTO) }, "Google" to { m.voice.setEar(com.gemai.demoui.voice.EarMode.GOOGLE) },
            "Offline" to { m.voice.setEar(com.gemai.demoui.voice.EarMode.OFFLINE) })
        Txt(m.voice.earStatus, 660, 120 + (row - 1) * ROW + 4, ts(17f, Color(0x80FFFFFF), lineHeight = 22f), w = 340)
        var logging by remember { mutableStateOf(m.voice.voiceLog.on) }
        val kept = remember(logging, m.presenterOpen) { m.voice.voiceLog.summary() }
        line("Voice log", "Off" to { m.voice.voiceLog.on = false; logging = false }, "On" to { m.voice.voiceLog.on = true; logging = true }, "Clear" to { m.voice.voiceLog.clear() })
        Txt(if (logging) "Keeping what is said to Gem. Tell everyone in the car. $kept." else "Off: nothing said to Gem is kept. $kept.",
            660, 120 + (row - 1) * ROW + 4, ts(17f, Color(0x80FFFFFF), lineHeight = 22f), w = 340)
    }
}

/** Presenter › Phone: show the call, message and SOS screens without a real phone, and set who SOS reaches. */
@Composable
private fun PhoneDemo(m: Cockpit) {
    @Composable fun pill(x: Number, y: Number, w: Number, label: String, on: Boolean = false, f: () -> Unit) {
        Box(Modifier.at(x, y, w, 54).clip(RoundedCornerShape(14f.dpx)).background(css(if (on) "#3e6ae1" else "#ffffff1c")).press { f() }, contentAlignment = Alignment.Center) {
            BasicText(label, style = ts(18f, lineHeight = 24f), softWrap = false, maxLines = 1)
        }
    }
    Txt("PHONE DEMO", 40, 124, ts(16f, Color(0xFF7FA8FF), 600, lineHeight = 20f, spacing = 1.2f))
    Txt(if (m.caps.canCall) "This tablet has a SIM: calls and SMS are real." else "No SIM in this tablet: calls and SMS are simulated and marked as a demo.",
        40, 150, ts(17f, Color(0x99FFFFFF), lineHeight = 23f), w = 920)
    Txt("Show", 40, 222, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    pill(250, 208, 220, "Incoming call") { m.presenterOpen = false; m.demoIncomingCall() }
    pill(482, 208, 220, "New message") { m.presenterOpen = false; m.demoMessage() }
    pill(714, 208, 220, "Test SOS") { m.presenterOpen = false; m.startSos() }
    var num by remember { mutableStateOf(m.emergencyNumber) }
    Txt("SOS number", 40, 302, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    Box(Modifier.at(250, 288, 220, 54).clip(RoundedCornerShape(14f.dpx)).background(css("#0e0f11")).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        BasicTextField(num, { v -> num = v.filter { it.isDigit() || it == '+' }.take(15); if (num.isNotBlank()) m.emergencyNumber = num }, Modifier.fillMaxWidth(),
            textStyle = ts(20f, lineHeight = 26f), cursorBrush = SolidColor(Color.White), singleLine = true)
    }
    for ((k, n) in listOf("112", "108", "100").withIndex()) pill(482 + k * 120, 288, 108, n, m.emergencyNumber == n) { num = n; m.emergencyNumber = n }
    Txt("SOS contact", 40, 382, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    Txt(m.emergencyContact.ifBlank { "None: pick who gets the SOS text with the car's location" }, 250, 384, ts(17f, Color(0x99FFFFFF), lineHeight = 22f), w = 700)
    m.contacts.take(10).forEachIndexed { k, c ->
        pill(250 + (k % 4) * 180, 420 + (k / 4) * 66, 168, c.name.substringBefore(' '), m.emergencyContact == c.name) { m.emergencyContact = if (m.emergencyContact == c.name) "" else c.name }
    }
    Txt("Gem says \"SOS\", \"emergency\" or \"help me\" to start the 5-second countdown; \"cancel\" stops it.", 40, 640, ts(17f, Color(0x80FFFFFF), lineHeight = 22f), w = 920)
}

/**
 * Management › Vehicles: the six GMS cars. Switching gives the tablet that car's pictures, manual, features and Gem's
 * knowledge, as delivered (parked, locked, full).
 */
@Composable
private fun Vehicles(m: Cockpit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val all = remember { m.vehicleIds.map { com.gemai.demoui.model.VehicleProfile.load(ctx, it) } }
    Txt("VEHICLES", 40, 124, ts(16f, Color(0xFF7FA8FF), 600, lineHeight = 20f, spacing = 1.2f))
    Txt("Each car brings its own pictures, owner's manual, features and powertrain. Switching starts it parked, locked and full.",
        40, 150, ts(17f, Color(0x99FFFFFF), lineHeight = 23f), w = 920, maxLines = 2)
    for ((k, p) in all.withIndex()) {
        val y = 200 + k * 92
        val active = p.id == m.vehicleId
        Abs(40, y, 920, 80, Modifier.clip(RoundedCornerShape(16f.dpx)).background(css(if (active) "#3e6ae126" else "#ffffff0d"))) {
            Txt(p.name, 24, 12, ts(22f, weight = 500, lineHeight = 28f))
            val range = p.energy.optInt("range_km")
            Txt("${p.tagline.ifBlank { p.body }} · ${p.powertrainText} · $range km", 24, 44, ts(16f, Color(0x99FFFFFF), lineHeight = 22f), w = 640, maxLines = 1)
            Box(Modifier.at(756, 13, 140, 54).clip(RoundedCornerShape(14f.dpx)).background(css(if (active) "#ffffff14" else "#3e6ae1"))
                .press { if (!active) { m.switchVehicle(p.id); m.presenterOpen = false } }, contentAlignment = Alignment.Center) {
                BasicText(if (active) "Active" else "Switch", style = ts(18f, if (active) Color(0x99FFFFFF) else Color.White, lineHeight = 24f), softWrap = false)
            }
        }
    }
}

/**
 * Management › Gem AI: Gem's cloud AI. The API key is typed here on the tablet, encrypted by the Android Keystore and never
 * shown again (only its last four characters).
 */
@Composable
private fun Management(m: Cockpit) {
    val ai = m.voice.aiSettings
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var test by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }
    @Composable fun pill(x: Float, y: Int, w: Int, label: String, on: Boolean = false, f: () -> Unit) {
        Box(Modifier.at(x, y, w, 54).clip(RoundedCornerShape(14f.dpx)).background(css(if (on) "#3e6ae1" else "#ffffff1c")).press { f() }, contentAlignment = Alignment.Center) {
            BasicText(label, style = ts(18f, lineHeight = 24f), softWrap = false, maxLines = 1)
        }
    }
    Txt("GEM AI", 40, 124, ts(16f, Color(0xFF7FA8FF), 600, lineHeight = 20f, spacing = 1.2f))
    Txt("How Gem understands the driver. The AI model acts only through Gem's own tools, so every car action passes the same safety rules as offline.",
        40, 150, ts(17f, Color(0x99FFFFFF), lineHeight = 23f), w = 920, maxLines = 2)

    Txt("Mode", 40, 222, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    for ((k, md) in com.gemai.gemvoice.GemMode.entries.withIndex()) pill(250f + k * 168f, 208, 156, md.label, ai.mode == md) { ai.chooseMode(md) }
    Txt(ai.mode.detail + if (ai.mode != com.gemai.gemvoice.GemMode.OFFLINE && !ai.hasKey) " Needs an API key (below); until then Gem runs offline." else "",
        250, 270, ts(15f, Color(0x80FFFFFF), lineHeight = 20f), w = 710, maxLines = 2)

    Txt("Model", 40, 346, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    for ((k, md) in CloudAi.NVIDIA_MODELS.withIndex()) pill(250f + k * 248f, 332, 236, md.label.substringBefore(" ·").removePrefix("Nemotron ").let { "Nemotron $it" }, ai.model == md.id) { ai.chooseModel(md.id) }
    Txt(CloudAi.NVIDIA_MODELS.first { it.id == ai.model }.label.substringAfter("· ", "").replaceFirstChar { it.uppercase() },
        250, 394, ts(15f, Color(0x80FFFFFF), lineHeight = 20f), w = 700)

    Txt("API key", 40, 466, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    Txt(if (ai.hasKey) "Saved on this tablet, ends in ••••${ai.keyHint}" else "No key saved", 250, 432, ts(15f, if (ai.hasKey) Color(0xFF7FD8A6) else Color(0xFFFFB347), lineHeight = 20f), w = 700)
    Box(Modifier.at(250, 454, 480, 54).clip(RoundedCornerShape(14f.dpx)).background(css("#0e0f11")).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (draft.isEmpty()) BasicText(if (ai.hasKey) "Paste a new key to replace it" else "Paste the NVIDIA API key", style = ts(18f, Color(0x59FFFFFF), lineHeight = 24f))
        BasicTextField(draft, { draft = it.trim() }, Modifier.fillMaxWidth(), textStyle = ts(18f, lineHeight = 24f), cursorBrush = SolidColor(Color.White),
            singleLine = true, visualTransformation = PasswordVisualTransformation())
    }
    pill(742f, 454, 110, "Save") { if (draft.isNotBlank()) { ai.saveKey(draft); draft = ""; test = null } }
    pill(864f, 454, 96, "Clear") { ai.clearKey(); draft = ""; test = null }

    Txt("Check", 40, 560, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
    pill(250f, 546, 200, if (testing) "Testing…" else "Test connection") {
        if (!testing && ai.hasKey) { testing = true; test = null; scope.launch { test = m.voice.testAi(); testing = false } }
        else if (!ai.hasKey) test = false to "Save a key first."
    }
    test?.let { (ok, msg) -> Txt(msg, 470, 550, ts(17f, if (ok) Color(0xFF7FD8A6) else Color(0xFFFFB4A0), lineHeight = 23f), w = 490, maxLines = 3) }

    Txt("The key is encrypted with the tablet's Android Keystore. It is not part of the app, the APK or the code repository, and is sent only to NVIDIA's API.",
        40, 700, ts(15f, Color(0x80FFFFFF), lineHeight = 21f), w = 920, maxLines = 2)
}
