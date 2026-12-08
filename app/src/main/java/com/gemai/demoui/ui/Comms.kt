package com.gemai.demoui.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.platform.Contact
import com.gemai.demoui.platform.Note
import com.gemai.demoui.platform.Notifications
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val row = css("#ffffff0f")
private val green = css("#34c759")
private val red = css("#ff3b30")
private val dim = Color(0x8CFFFFFF)
private val faint = Color(0x66FFFFFF)
private val hm = SimpleDateFormat("h:mm a", Locale.getDefault())
private val dayHm = SimpleDateFormat("EEE h:mm a", Locale.getDefault())

private fun whenText(t: Long) = if (System.currentTimeMillis() - t < 20 * 3600_000L) hm.format(Date(t)) else dayHm.format(Date(t))
private fun initials(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "#" }
private val tints = listOf("#5e8bff", "#ff8a5e", "#3cc4a0", "#c77dff", "#ffb84d", "#4dc3ff", "#ff6b9a")
private fun tint(name: String) = css(tints[(name.hashCode() and 0x7fffffff) % tints.size])

@Composable
private fun Avatar(name: String, size: Int, text: Float = size * .38f) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(tint(name).copy(alpha = .85f)), contentAlignment = Alignment.Center) {
        BasicText(initials(name), style = ts(text, weight = 600, lineHeight = text * 1.2f, align = TextAlign.Center))
    }
}

@Composable
private fun Pill(label: String, bg: Color = css("#ffffff1c"), fg: Color = Color.White, h: Int = 52, onClick: () -> Unit) {
    Box(Modifier.height(h.dp).clip(RoundedCornerShape((h / 2f).dpx)).background(bg).press { onClick() }.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        BasicText(label, style = ts(19f, fg, weight = 500, lineHeight = 24f), softWrap = false)
    }
}

@Composable
private fun Tabs(labels: List<String>, sel: Int, x: Number, y: Number, onSel: (Int) -> Unit) {
    labels.forEachIndexed { i, label ->
        val on = sel == i
        Box(Modifier.at(x.toFloat() + i * 180, y, 164, 52).clip(RoundedCornerShape(26f.dpx)).background(if (on) css("#ffffff30") else row).press { onSel(i) }, contentAlignment = Alignment.Center) {
            BasicText(label, style = ts(19f, if (on) Color.White else Color(0xB3FFFFFF), weight = if (on) 500 else 400, lineHeight = 24f), softWrap = false)
        }
    }
}

/** A banner when the tablet can't really call or text, so nobody mistakes the demo for a real call. */
@Composable
private fun DemoNote(m: Cockpit, x: Number, y: Number) {
    if (m.caps.canCall) return
    Txt("Demo mode · this tablet has no SIM, so calls and SMS are simulated", x, y, ts(17f, css("#ffcc66"), lineHeight = 22f))
}

// ====================================================================== Phone

@Composable
internal fun PhoneApp(m: Cockpit) {
    Txt("Phone", 78, 50, ts(36f, weight = 500, lineHeight = 43f))
    DemoNote(m, 220, 64)
    Tabs(listOf("Favourites", "Contacts", "Keypad", "Recents"), m.phoneTab, 78, 120) { m.phoneTab = it }
    // SOS is always one tap away.
    Box(Modifier.at(1080, 120, 180, 52).clip(RoundedCornerShape(26f.dpx)).background(red).press { m.startSos() }, contentAlignment = Alignment.Center) {
        BasicText("SOS", style = ts(20f, weight = 700, lineHeight = 24f), softWrap = false)
    }
    when (m.phoneTab) {
        0 -> Favourites(m)
        1 -> ContactList(m)
        2 -> Keypad(m)
        else -> Recents(m)
    }
}

@Composable
private fun Favourites(m: Cockpit) {
    val favs = m.contacts.filter { it.starred }.ifEmpty { m.contacts.take(8) }
    Box(Modifier.at(78, 210, 1184, 760)) {
        favs.take(12).forEachIndexed { i, c ->
            val x = (i % 4) * 296; val y = (i / 4) * 250
            Box(Modifier.at(x, y, 280, 234).clip(RoundedCornerShape(20f.dpx)).background(row).press { m.startCall(c.name, c.number) }) {
                Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(c.name, 96)
                    Spacer(Modifier.height(16.dp))
                    BasicText(c.name, style = ts(21f, weight = 500, lineHeight = 26f, align = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp))
                    Spacer(Modifier.height(4.dp))
                    BasicText("Tap to call", style = ts(16f, faint, lineHeight = 20f))
                }
            }
        }
    }
}

@Composable
private fun ContactRow(m: Cockpit, c: Contact) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14f.dpx)).background(row).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(c.name, 56)
        Column(Modifier.padding(start = 18.dp).weight(1f)) {
            BasicText(c.name + if (c.starred) "  ★" else "", style = ts(21f, lineHeight = 27f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(c.number, style = ts(17f, dim, lineHeight = 22f))
        }
        Pill("Message", h = 48) { m.messageThread = c.name; m.builtInApp = "messages" }
        Spacer(Modifier.width(12.dp))
        Pill("Call", green, h = 48) { m.startCall(c.name, c.number) }
    }
}

@Composable
private fun ContactList(m: Cockpit) {
    var q by remember { mutableStateOf("") }
    SearchField(q, { q = it }, "Search contacts", 78, 200, 800)
    if (!m.contactsReal) Txt("Showing sample contacts. Allow Contacts in the setup to use the tablet's own.", 900, 216, ts(16f, faint, lineHeight = 20f), w = 360)
    val shown = m.contacts.filter { q.isBlank() || it.name.contains(q, true) || it.number.replace(" ", "").contains(q.replace(" ", "")) }
    Column(Modifier.at(78, 280, 1184, 700).verticalScroll(rememberScrollState())) {
        if (shown.isEmpty()) BasicText("No contacts match.", style = ts(20f, faint, lineHeight = 26f))
        shown.forEach { ContactRow(m, it) }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, hint: String, x: Number, y: Number, w: Number, h: Number = 56) {
    Box(Modifier.at(x, y, w, h).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff14")).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) BasicText(hint, style = ts(20f, faint, lineHeight = 26f))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), textStyle = ts(20f, lineHeight = 26f), cursorBrush = SolidColor(Color.White), singleLine = true)
    }
}

@Composable
private fun Keypad(m: Cockpit) {
    var number by remember { mutableStateOf("") }
    val match = remember(number) { m.contacts.firstOrNull { number.length >= 4 && it.number.replace(Regex("[^0-9+]"), "").endsWith(number) } }
    Txt(number.ifEmpty { " " }, 340, 210, ts(52f, weight = 300, lineHeight = 64f, align = TextAlign.Center), w = 660, maxLines = 1)
    Txt(match?.name ?: "", 340, 280, ts(19f, dim, lineHeight = 24f, align = TextAlign.Center), w = 660)
    val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")
    keys.forEachIndexed { i, (k, sub) ->
        val x = 430 + (i % 3) * 170; val y = 330 + (i / 3) * 140
        Box(Modifier.at(x, y, 126, 126).clip(CircleShape).background(css("#ffffff17")).press { if (number.length < 16) number += k }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(k, style = ts(40f, weight = 400, lineHeight = 46f))
                if (sub.isNotEmpty()) BasicText(sub, style = ts(13f, dim, lineHeight = 16f, spacing = 2f))
            }
        }
    }
    Box(Modifier.at(600, 900, 126, 90).clip(RoundedCornerShape(45f.dpx)).background(if (number.isEmpty()) css("#34c75955") else green)
        .press(enabled = number.isNotEmpty()) { m.startCall(match?.name ?: number, number) }, contentAlignment = Alignment.Center) {
        PhoneGlyph(38, Color.White)
    }
    if (number.isNotEmpty()) Box(Modifier.at(790, 912, 90, 66).press { number = number.dropLast(1) }, contentAlignment = Alignment.Center) {
        BasicText("⌫", style = ts(34f, dim, lineHeight = 40f))
    }
}

@Composable
private fun Recents(m: Cockpit) {
    Column(Modifier.at(78, 210, 1184, 760).verticalScroll(rememberScrollState())) {
        if (m.recentCalls.isEmpty()) BasicText("No calls yet. Say \"call Mom\" or pick a favourite.", style = ts(20f, faint, lineHeight = 26f))
        m.recentCalls.take(40).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14f.dpx)).background(row).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.name, 52)
                Column(Modifier.padding(start = 18.dp).weight(1f)) {
                    BasicText(r.name, style = ts(21f, lineHeight = 27f))
                    BasicText((if (r.incoming) "Incoming · " else "Outgoing · ") + whenText(r.time), style = ts(16f, dim, lineHeight = 21f))
                }
                Pill("Call", green, h = 48) { m.startCall(r.name, r.number) }
            }
        }
    }
}

@Composable
private fun PhoneGlyph(size: Int, color: Color, down: Boolean = false) {
    Canvas(Modifier.size(size.dp).graphicsLayer { rotationZ = if (down) 135f else 0f }) {
        val s = this.size.width / 24f
        val p = Path().apply {
            moveTo(6.6f * s, 10.8f * s)
            cubicTo(8f * s, 13.6f * s, 10.4f * s, 16f * s, 13.2f * s, 17.4f * s)
            lineTo(15.4f * s, 15.2f * s)
            cubicTo(15.7f * s, 14.9f * s, 16.1f * s, 14.8f * s, 16.4f * s, 15f * s)
            cubicTo(17.5f * s, 15.4f * s, 18.7f * s, 15.6f * s, 20f * s, 15.6f * s)
            cubicTo(20.6f * s, 15.6f * s, 21f * s, 16f * s, 21f * s, 16.6f * s)
            lineTo(21f * s, 20f * s)
            cubicTo(21f * s, 20.6f * s, 20.6f * s, 21f * s, 20f * s, 21f * s)
            cubicTo(10.6f * s, 21f * s, 3f * s, 13.4f * s, 3f * s, 4f * s)
            cubicTo(3f * s, 3.4f * s, 3.4f * s, 3f * s, 4f * s, 3f * s)
            lineTo(7.5f * s, 3f * s)
            cubicTo(8.1f * s, 3f * s, 8.5f * s, 3.4f * s, 8.5f * s, 4f * s)
            cubicTo(8.5f * s, 5.3f * s, 8.7f * s, 6.5f * s, 9.1f * s, 7.6f * s)
            cubicTo(9.2f * s, 7.9f * s, 9.1f * s, 8.3f * s, 8.9f * s, 8.6f * s)
            close()
        }
        drawPath(p, color)
    }
}

// ====================================================================== Messages

private data class Msg(val who: String, val text: String, val time: Long, val mine: Boolean, val via: String)

/** Conversations from other apps' notifications and from what Gem sent, grouped by person. */
private fun threads(m: Cockpit): Map<String, List<Msg>> {
    val all = Notifications.messagesFrom().map { Msg(it.title, it.text, it.time, false, it.app) } + m.sent.map { Msg(it.to, it.text, it.time, true, it.via) }
    val names = LinkedHashMap<String, MutableList<Msg>>()
    for (msg in all.sortedByDescending { it.time }) {
        val key = names.keys.firstOrNull { com.gemai.demoui.platform.Contacts.similar(it, msg.who) } ?: msg.who
        names.getOrPut(key) { mutableListOf() }.add(msg)
    }
    return names
}

private val quick = listOf("On my way", "Driving, I'll call you back", "Reaching in 10 minutes", "Can't talk now", "Okay 👍")

@Composable
internal fun MessagesApp(m: Cockpit) {
    val ctx = LocalContext.current
    Txt("Messages", 78, 50, ts(36f, weight = 500, lineHeight = 43f))
    DemoNote(m, 300, 64)
    val th = threads(m)
    val sel = m.messageThread ?: th.keys.firstOrNull()
    // Thread list
    Column(Modifier.at(78, 120, 420, 860).verticalScroll(rememberScrollState())) {
        if (!Notifications.connected) Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(css("#5e8bff22")).padding(18.dp)) {
            Column {
                BasicText("Allow notification access to see and reply to WhatsApp, Telegram and SMS here.", style = ts(17f, lineHeight = 23f))
                Spacer(Modifier.height(12.dp))
                Pill("Allow", css("#5e8bff"), h = 44) { runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
        }
        val names = (th.keys + listOfNotNull(sel)).distinct()
        if (names.isEmpty()) BasicText("No messages yet. Pick a contact or say \"send a message to Priya\".", style = ts(19f, faint, lineHeight = 25f))
        names.forEach { name ->
            val last = th[name]?.firstOrNull()
            val on = name == sel
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14f.dpx)).background(if (on) css("#ffffff2a") else row).press { m.messageThread = name }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(name, 52)
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    BasicText(name, style = ts(20f, weight = 500, lineHeight = 25f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(last?.let { (if (it.mine) "You: " else "") + it.text } ?: "New conversation", style = ts(16f, dim, lineHeight = 21f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                last?.let { BasicText(hm.format(Date(it.time)), style = ts(14f, faint, lineHeight = 18f)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        BasicText("New message to", style = ts(16f, faint, lineHeight = 22f))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            m.contacts.take(10).forEach { c -> Pill(c.name.substringBefore(' '), h = 44) { m.messageThread = c.name } }
        }
    }
    // Conversation
    Box(Modifier.at(520, 120, 742, 860).clip(RoundedCornerShape(18f.dpx)).background(css("#ffffff08"))) {
        if (sel == null) return@Box
        Txt(sel, 28, 22, ts(24f, weight = 500, lineHeight = 30f))
        val msgs = (th[sel] ?: emptyList()).sortedBy { it.time }
        Column(Modifier.at(20, 74, 702, 560).verticalScroll(rememberScrollState(), reverseScrolling = true), verticalArrangement = Arrangement.Bottom) {
            if (msgs.isEmpty()) BasicText("No messages with $sel yet.", style = ts(18f, faint, lineHeight = 24f))
            msgs.forEach { msg ->
                Box(Modifier.fillMaxWidth().padding(vertical = 5.dp), contentAlignment = if (msg.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(18f.dpx)).background(if (msg.mine) css("#2f6fe0") else css("#ffffff1c")).padding(horizontal = 18.dp, vertical = 12.dp)) {
                        BasicText(msg.text, style = ts(19f, lineHeight = 25f))
                        BasicText(hm.format(Date(msg.time)) + " · " + msg.via, style = ts(13f, Color(0x99FFFFFF), lineHeight = 17f))
                    }
                }
            }
        }
        var draft by remember(sel) { mutableStateOf("") }
        val number = m.findContact(sel)?.number
        fun send(text: String) { if (text.isNotBlank()) { m.sendMessage(sel, number, text.trim()); draft = "" } }
        Row(Modifier.at(20, 650, 702, 52).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { qText -> Pill(qText, h = 48) { send(qText) } }
        }
        SearchField(draft, { draft = it }, "Type a message", 20, 724, 440)
        Box(Modifier.at(474, 724, 110, 56).clip(RoundedCornerShape(14f.dpx)).background(Tok.SwitchOn).press { send(draft) }, contentAlignment = Alignment.Center) {
            BasicText("Send", style = ts(19f, weight = 500, lineHeight = 24f))
        }
        Box(Modifier.at(596, 724, 126, 56).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff1c")).press { m.voice.dictate(sel) }, contentAlignment = Alignment.Center) {
            BasicText("🎤 Say it", style = ts(18f, lineHeight = 24f), softWrap = false)
        }
        Txt("Replies go through the person's own app when their message offers a reply button; otherwise by SMS.", 20, 800, ts(15f, faint, lineHeight = 20f), w = 702)
    }
}

// ====================================================================== Call screen

@Composable
fun CallScreen(m: Cockpit) {
    val c = m.call
    val t by animateFloatAsState(if (c != null) 1f else 0f, tween(250), label = "call")
    if (t <= 0f) return
    val call = c ?: return
    val st = LocalStage.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.connectedAt) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    Abs(0, 0, st.w, st.h, Modifier.graphicsLayer { alpha = t }.background(Color(0xE6060708)).tap { }) {
        Column(Modifier.at((st.w - 640) / 2f, st.dy + 170, 640, 820), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(call.name, 180)
            Spacer(Modifier.height(28.dp))
            BasicText(call.name, style = ts(44f, weight = 500, lineHeight = 52f, align = TextAlign.Center))
            Spacer(Modifier.height(6.dp))
            BasicText(call.number, style = ts(21f, dim, lineHeight = 26f))
            Spacer(Modifier.height(18.dp))
            val status = when {
                call.incoming && call.connectedAt == null -> "Incoming call…"
                call.connectedAt == null -> "Calling…"
                else -> ((now - call.connectedAt) / 1000).let { "%d:%02d".format(it / 60, it % 60) }
            }
            BasicText(status, style = ts(24f, if (call.connectedAt != null) green else Color.White, lineHeight = 30f))
            if (call.demo) {
                Spacer(Modifier.height(10.dp))
                BasicText("Demo call · no SIM in this tablet", style = ts(17f, css("#ffcc66"), lineHeight = 22f))
            } else {
                Spacer(Modifier.height(10.dp))
                BasicText("The call runs in the tablet's Phone app", style = ts(17f, dim, lineHeight = 22f))
            }
            Spacer(Modifier.height(80.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (call.incoming && call.connectedAt == null) {
                    RoundAction("Decline", red, down = true) { m.hangUp() }
                    RoundAction("Answer", green) { m.answerCall() }
                } else {
                    Toggle("Mute", if (call.muted) "🔇" else "🎙", call.muted) { m.toggleCallMute() }
                    RoundAction("End", red, down = true) { m.hangUp() }
                    Toggle("Speaker", "🔊", call.speaker) { m.toggleCallSpeaker() }
                }
            }
        }
    }
}

@Composable
private fun RoundAction(label: String, color: Color, down: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).clip(CircleShape).background(color).press { onClick() }, contentAlignment = Alignment.Center) { PhoneGlyph(46, Color.White, down) }
        Spacer(Modifier.height(12.dp))
        BasicText(label, style = ts(19f, dim, lineHeight = 24f))
    }
}

@Composable
private fun Toggle(label: String, glyph: String, on: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(92.dp).clip(CircleShape).background(if (on) Color.White else css("#ffffff22")).press { onClick() }, contentAlignment = Alignment.Center) {
            BasicText(glyph, style = ts(34f, if (on) Color.Black else Color.White, lineHeight = 40f))
        }
        Spacer(Modifier.height(12.dp))
        BasicText(label, style = ts(19f, dim, lineHeight = 24f))
    }
}

// ====================================================================== SOS

private const val SOS_SECONDS = 5

@Composable
fun SosOverlay(m: Cockpit) {
    val at = m.sosAt
    val result = m.sosSent
    if (at == null && result == null) return
    val st = LocalStage.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(at) {
        if (at == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now - at >= SOS_SECONDS * 1000L) { m.fireSos(); break }
            delay(100)
        }
    }
    Abs(0, 0, st.w, st.h, Modifier.background(Color(0xF2200406)).tap { }) {
        Column(Modifier.at((st.w - 900) / 2f, st.dy + 150, 900, 860), horizontalAlignment = Alignment.CenterHorizontally) {
            if (at != null) {
                val left = (SOS_SECONDS - ((now - at) / 1000L).toInt()).coerceIn(0, SOS_SECONDS)
                val frac = ((now - at) / (SOS_SECONDS * 1000f)).coerceIn(0f, 1f)
                BasicText("Emergency SOS", style = ts(44f, weight = 600, lineHeight = 52f))
                Spacer(Modifier.height(40.dp))
                Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(260.dp)) {
                        drawCircle(Color(0x33FF3B30), radius = size.minDimension / 2f)
                        drawArc(red, -90f, 360f * (1f - frac), false, style = Stroke(14f), topLeft = Offset(7f, 7f), size = androidx.compose.ui.geometry.Size(size.width - 14f, size.height - 14f))
                    }
                    BasicText("$left", style = ts(110f, weight = 300, lineHeight = 120f))
                }
                Spacer(Modifier.height(36.dp))
                val who = m.emergencyContact.takeIf { it.isNotBlank() }
                BasicText("Calling ${m.emergencyNumber}" + (who?.let { " and texting $it your location" } ?: "") + " when the count reaches zero.",
                    style = ts(23f, lineHeight = 31f, align = TextAlign.Center))
                if (who == null) { Spacer(Modifier.height(8.dp)); BasicText("No emergency contact set (Presenter panel → Car).", style = ts(17f, dim, lineHeight = 22f)) }
                Spacer(Modifier.height(48.dp))
                Box(Modifier.size(360.dp, 92.dp).clip(RoundedCornerShape(46f.dpx)).background(Color.White).press { m.cancelSos() }, contentAlignment = Alignment.Center) {
                    BasicText("Cancel", style = ts(28f, Color.Black, weight = 600, lineHeight = 34f))
                }
            } else {
                BasicText("SOS sent", style = ts(44f, weight = 600, lineHeight = 52f))
                Spacer(Modifier.height(30.dp))
                BasicText(result ?: "", style = ts(23f, lineHeight = 32f, align = TextAlign.Center))
                Spacer(Modifier.height(48.dp))
                Box(Modifier.size(300.dp, 84.dp).clip(RoundedCornerShape(42f.dpx)).background(css("#ffffff26")).press { m.cancelSos() }, contentAlignment = Alignment.Center) {
                    BasicText("Done", style = ts(26f, weight = 500, lineHeight = 32f))
                }
            }
        }
    }
}

// ====================================================================== Notifications

/** The bell in the status bar, with the number of notifications. Shown once notification access is on. */
@Composable
fun NotificationBell(m: Cockpit) {
    val n = Notifications.list.size
    if (!Notifications.connected && n == 0) return
    val st = LocalStage.current
    // Left of the temperature and clock on the status bar.
    Abs(st.w - 380, 11, 56, 48, Modifier.press { m.notificationsOpen = !m.notificationsOpen }) {
        Canvas(Modifier.at(10, 8, 32, 32)) {
            val s = size.width / 24f
            val p = Path().apply {
                moveTo(12f * s, 3f * s)
                cubicTo(8.7f * s, 3f * s, 6.5f * s, 5.6f * s, 6.5f * s, 9f * s)
                lineTo(6.5f * s, 14f * s); lineTo(4.5f * s, 17f * s); lineTo(19.5f * s, 17f * s); lineTo(17.5f * s, 14f * s); lineTo(17.5f * s, 9f * s)
                cubicTo(17.5f * s, 5.6f * s, 15.3f * s, 3f * s, 12f * s, 3f * s); close()
            }
            drawPath(p, Color.White, style = Stroke(1.8f * s))
            drawCircle(Color.White, 1.8f * s, Offset(12f * s, 19.6f * s))
        }
        if (n > 0) Box(Modifier.at(30, 2, 24, 24).clip(CircleShape).background(red), contentAlignment = Alignment.Center) {
            BasicText(if (n > 9) "9+" else "$n", style = ts(13f, weight = 600, lineHeight = 16f))
        }
    }
}

@Composable
fun NotificationCentre(m: Cockpit) {
    val ctx = LocalContext.current
    val t by animateFloatAsState(if (m.notificationsOpen) 1f else 0f, tween(250), label = "nc")
    if (t <= 0f) return
    val st = LocalStage.current
    Abs(0, 0, st.w, st.h, Modifier.graphicsLayer { alpha = t }.background(Color(0x66000000)).tap { m.notificationsOpen = false })
    Box(Modifier.at(st.w - 700, 76, 680, (st.stageH - 100).coerceAtMost(900f)).graphicsLayer { alpha = t; translationY = -30f * (1f - t) }
        .clip(RoundedCornerShape(24f.dpx)).background(css("#16181c")).border(1.dp, css("#ffffff14"), RoundedCornerShape(24f.dpx)).tap { }) {
        Txt("Notifications", 28, 24, ts(28f, weight = 500, lineHeight = 34f))
        if (Notifications.list.isNotEmpty()) Box(Modifier.at(530, 20, 130, 44).press { Notifications.clearAll() }, contentAlignment = Alignment.Center) {
            BasicText("Clear all", style = ts(18f, css("#7fb0ff"), lineHeight = 22f))
        }
        Column(Modifier.at(20, 80, 640, 800).verticalScroll(rememberScrollState())) {
            if (!Notifications.connected) Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(css("#5e8bff22")).padding(18.dp)) {
                Column {
                    BasicText("Gem needs notification access to show messages from WhatsApp, Telegram and SMS, and to control music apps.", style = ts(17f, lineHeight = 23f))
                    Spacer(Modifier.height(12.dp))
                    Pill("Allow", css("#5e8bff"), h = 44) { runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }
            }
            if (!com.gemai.demoui.platform.GemAccess.running) Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff0d")).padding(18.dp)) {
                Column {
                    BasicText("Send WhatsApp and Telegram messages hands-free: turn on \"Gem: send messages for me\" in Accessibility. Without it, Gem opens the chat with your message typed and you tap Send.", style = ts(17f, lineHeight = 23f))
                    Spacer(Modifier.height(12.dp))
                    Pill("Turn on", css("#5e8bff"), h = 44) { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }
            }
            if (Notifications.list.isEmpty() && Notifications.connected) BasicText("You're all caught up.", style = ts(19f, faint, lineHeight = 25f), modifier = Modifier.padding(8.dp))
            Notifications.list.forEach { n -> NoteCard(m, n) }
        }
    }
}

@Composable
private fun NoteCard(m: Cockpit, n: Note) {
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16f.dpx)).background(row).padding(18.dp)) {
        Column {
            BasicText(n.app + " · " + hm.format(Date(n.time)), style = ts(14f, faint, lineHeight = 18f))
            Spacer(Modifier.height(4.dp))
            BasicText(n.title, style = ts(20f, weight = 500, lineHeight = 25f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (n.text.isNotBlank()) BasicText(n.text, style = ts(17f, dim, lineHeight = 23f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (n.kind == Note.Kind.MESSAGE) {
                    Pill("Read aloud", h = 42) { m.voice.announce("${n.title} says: ${n.text}", "${n.title}: ${n.text}") }
                    Pill("Reply", h = 42) { m.notificationsOpen = false; m.messageThread = n.title; m.builtInApp = "messages" }
                }
                if (n.kind == Note.Kind.CALL) {
                    Pill("Answer", green, h = 42) { Notifications.callAction(true) }
                    Pill("Decline", red, h = 42) { Notifications.callAction(false) }
                }
                if (n.open != null) Pill("Open", h = 42) { m.notificationsOpen = false; Notifications.open(n) }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).size(40.dp).press { Notifications.dismiss(n) }, contentAlignment = Alignment.Center) {
            BasicText("✕", style = ts(18f, faint, lineHeight = 22f))
        }
    }
}

/** The newest message or call, as a banner at the top for a few seconds; Gem also says who it is from. */
@Composable
fun IncomingBanner(m: Cockpit) {
    val n = Notifications.incoming
    LaunchedEffect(n?.key) {
        if (n == null) return@LaunchedEffect
        if (n.kind == Note.Kind.MESSAGE) m.voice.announce("New ${n.app} message from ${n.title}.", "${n.title} का ${n.app} मैसेज आया है।")
        delay(if (n.kind == Note.Kind.CALL) 30_000 else 7_000)
        if (Notifications.incoming?.key == n.key) Notifications.incoming = null
    }
    val t by animateFloatAsState(if (n != null && !m.notificationsOpen && m.call == null) 1f else 0f, tween(300), label = "banner")
    if (t <= 0f || n == null) return
    val st = LocalStage.current
    Box(Modifier.at((st.w - 760) / 2f, 176, 760, 112).graphicsLayer { alpha = t; translationY = -60f * (1f - t) }
        .clip(RoundedCornerShape(24f.dpx)).background(css("#202328")).border(1.dp, css("#ffffff1a"), RoundedCornerShape(24f.dpx))
        .press(pressed = .98f) { Notifications.incoming = null; if (n.kind == Note.Kind.MESSAGE) { m.messageThread = n.title; m.builtInApp = "messages" } else m.notificationsOpen = true }) {
        Row(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(112.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(n.title, 64)
            Column(Modifier.padding(start = 18.dp).weight(1f)) {
                BasicText(n.app + if (n.kind == Note.Kind.CALL) " · incoming call" else "", style = ts(15f, faint, lineHeight = 19f))
                BasicText(n.title, style = ts(21f, weight = 500, lineHeight = 26f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (n.kind != Note.Kind.CALL) BasicText(n.text, style = ts(17f, dim, lineHeight = 22f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (n.kind == Note.Kind.CALL) {
                Pill("Decline", red, h = 50) { Notifications.callAction(false); Notifications.incoming = null }
                Spacer(Modifier.width(10.dp))
                Pill("Answer", green, h = 50) { Notifications.callAction(true); Notifications.incoming = null }
            } else Pill("Read", h = 50) { Notifications.incoming = null; m.voice.announce("${n.title} says: ${n.text}", "${n.title}: ${n.text}") }
        }
    }
}
