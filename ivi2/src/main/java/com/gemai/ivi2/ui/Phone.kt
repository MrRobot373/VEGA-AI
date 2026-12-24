package com.gemai.ivi2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.LiveCall
import com.gemai.ivi2.core.PastCall
import com.gemai.ivi2.core.Setup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun initials(name: String): String = name.split(' ').filter { it.isNotBlank() && it[0].isLetter() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "#" }
@Composable fun Face(name: String, size: Int = 42) = Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF33383D)), Alignment.Center) { T(initials(name), size * .36f, weight = 500) }

fun timer(since: Long, now: Long): String { val s = ((now - since) / 1000).coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
/** "6:10 pm", "Yesterday", "12 Dec". */
fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
    val a = Calendar.getInstance().apply { timeInMillis = t }; val b = Calendar.getInstance().apply { timeInMillis = now }
    fun day(c: Calendar) = c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR)
    return when { day(a) == day(b) -> SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t)).lowercase(); day(b) - day(a) == 1 -> "Yesterday"; else -> SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(t)) }
}

/** The phone rings: this takes the panel's place, whatever was open. */
@Composable
fun ColumnScope.RingingPanel(ivi: Ivi, c: LiveCall) {
    var texts by remember(c.id) { mutableStateOf(false) }
    Head(if (c.via != null) "${c.via} call" else "Incoming call")
    if (texts) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            T("Decline and send", 16f, C.t2)
            for (t in listOf("I'm driving, I'll call you back.", "I'll be there soon.", "Can't talk now. What's up?")) Item(t, height = 58.dp) { Calls.decline(c.id, t) }
            Item("Back", icon = "arrow-left", height = 52.dp) { texts = false }
        }
        return
    }
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        Face(c.name, 104)
        Spacer(Modifier.height(20.dp))
        T(c.name, 32f, weight = 400, lines = 2, align = TextAlign.Center, line = 1.15f)
        if (c.number.isNotBlank() && c.number != c.name) { Spacer(Modifier.height(6.dp)); T(c.number, 17f, C.t2) }
        if (Calls.live.any { it.id != c.id && it.phase != CallPhase.ENDED }) { Spacer(Modifier.height(10.dp)); T("The other call will wait", 16f, C.t2) }
    }
    if (c.via == null) Word("Decline with a message", modifier = Modifier.fillMaxWidth(), height = 46.dp) { texts = true }
    Two({ Key({ Calls.end(c.id) }, modifier = it, height = 72.dp, radius = 22.dp, fill = C.end, label = "Decline") { _, _ -> Spacer(Modifier.weight(1f)); Icon("phone-off", Color.White, 26.dp); Spacer(Modifier.weight(1f)) } },
        { Key({ Calls.answer(c.id) }, modifier = it, height = 72.dp, radius = 22.dp, fill = C.answer, label = "Answer") { _, _ -> Spacer(Modifier.weight(1f)); Icon("phone", Color.White, 26.dp); Spacer(Modifier.weight(1f)) } })
}

/** Dialling, talking, on hold, and the moment after. */
@Composable
fun ColumnScope.CallPanel(ivi: Ivi, c: LiveCall) {
    var keys by remember(c.id) { mutableStateOf(false) }
    var typed by remember(c.id) { mutableStateOf("") }
    val others = Calls.live.filter { it.id != c.id && it.phase != CallPhase.ENDED }
    val state = when (c.phase) {
        CallPhase.DIALLING -> "Calling"; CallPhase.HELD -> "On hold"; CallPhase.CHOOSE_LINE -> "Call with"; CallPhase.ENDED -> c.ended.ifEmpty { "Call ended" }
        CallPhase.TALKING -> if (c.since > 0) timer(c.since, maxOf(ivi.clock, c.since)) else "Connected"; CallPhase.RINGING -> ""
    }
    Head(if (c.phase == CallPhase.DIALLING) "Calling" else c.via ?: "Call") { if (keys) Pill("Hide keys") { keys = false } }
    if (keys) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { T(typed.ifEmpty { c.name }, 24f, if (typed.isEmpty()) C.t2 else C.t, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()); Spacer(Modifier.weight(1f)); Keys(54) { k -> typed += k; Calls.key(c.id, k) } }
    } else {
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
            if (c.phase != CallPhase.CHOOSE_LINE) { Face(c.name, 84); Spacer(Modifier.height(16.dp)) }
            T(c.name, 30f, weight = 400, lines = 2, align = TextAlign.Center, line = 1.15f)
            Spacer(Modifier.height(6.dp)); T(state, 18f, C.t2, even = true)
        }
        if (c.phase == CallPhase.CHOOSE_LINE) Column(Modifier, Arrangement.spacedBy(8.dp)) { c.lines.forEachIndexed { i, l -> Item(l, icon = "phone") { Calls.chooseLine(c.id, i) } } }
        for (o in others) Item(o.name, if (o.phase == CallPhase.HELD) "On hold, tap to switch" else "Also on the line", "phone", height = 54.dp) { Calls.swap() }
        if (c.phase in setOf(CallPhase.TALKING, CallPhase.HELD, CallPhase.DIALLING)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            if (c.canMute) Big("mic-off", "Mute", Calls.muted, Modifier.weight(1f)) { Calls.mute(!Calls.muted) }
            if (c.via != "Phone") Big(if (Calls.routeName == "Bluetooth") "bluetooth" else "volume-2", Calls.routeName, false, Modifier.weight(1f)) { Calls.nextRoute() }
            if (c.canMerge) Big("merge", "Join", false, Modifier.weight(1f)) { Calls.merge(c.id) }
            else if (c.canHold) Big("pause", "Hold", c.phase == CallPhase.HELD, Modifier.weight(1f)) { Calls.hold(c.id) }
            if (c.canKeypad) Big("grid-3x3", "Keys", false, Modifier.weight(1f)) { keys = true }
        }
    }
    if (c.phase != CallPhase.ENDED) Key({ Calls.end(c.id) }, modifier = Modifier.fillMaxWidth(), height = 62.dp, radius = 20.dp, fill = C.end, label = "End call") { _, _ ->
        Spacer(Modifier.weight(1f)); Icon("phone-off", Color.White, 24.dp); Spacer(Modifier.size(12.dp)); T("End call", 18f, Color.White, 500); Spacer(Modifier.weight(1f)) }
}

/** An icon over its name. */
@Composable
fun Big(icon: String, name: String, on: Boolean, modifier: Modifier = Modifier, height: Int = 76, onClick: () -> Unit) = Key(onClick, on, modifier, height.dp, pad = 2.dp, label = name) { a, b ->
    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Icon(icon, a, 24.dp); T(name, 14f, b) }
}

@Composable
fun Keys(height: Int, onKey: (Char) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    for (r in listOf("123", "456", "789", "*0#")) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (k in r) Word("$k", modifier = Modifier.weight(1f), height = height.dp, size = 25f, weight = 300) { onKey(k) } }
}

// ====================================================================== phone: recent, people, keypad

@Composable
fun ColumnScope.PhonePanel(ivi: Ivi) {
    LaunchedEffect(Unit) { Calls.loadRecent() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { listOf("Recent", "People", "Keypad").forEachIndexed { i, n -> Word(n, ivi.phonePage == i, Modifier.weight(1f), 44.dp) { ivi.touched(); ivi.phonePage = i } } }
    fun call(name: String, number: String) { ivi.touched(); ivi.call(name, number) }
    when (ivi.phonePage) {
        0 -> if (Calls.recent.isEmpty()) Empty(if (Calls.recentAllowed) "No calls yet" else "Allow access to calls to see them here", if (Calls.recentAllowed) null else "Allow") { ivi.open(com.gemai.ivi2.core.Tab.SETTINGS) }
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Calls.recent, key = { "${it.time}${it.number}" }) { r -> Item(r.name, (when (r.kind) { PastCall.Kind.MISSED -> "Missed, "; PastCall.Kind.IN -> ""; PastCall.Kind.OUT -> "" }) + ago(r.time),
                when (r.kind) { PastCall.Kind.MISSED -> "phone-missed"; PastCall.Kind.IN -> "phone-incoming"; else -> "phone-outgoing" }, trail = { Icon("phone", C.t2, 20.dp) }) { if (r.number.isNotBlank()) call(r.name, r.number) } }
        }
        1 -> {
            val all = ivi.m.contacts
            if (all.isEmpty()) Empty(if (ivi.m.contactsReal) "No contacts on this unit yet. Sync your Google account or your phone's contacts." else "Allow contacts to call people by name", if (ivi.m.contactsReal) null else "Allow") { ivi.open(com.gemai.ivi2.core.Tab.SETTINGS) }
            else {
                Item("Find a name", icon = "search", height = 50.dp) { ivi.type("contact") }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(all.sortedByDescending { it.starred }, key = { it.name + it.number }) { p -> Item(p.name, p.number, lead = { Face(p.name) }, trail = { Icon(if (p.starred) "star" else "phone", C.t2, 20.dp) }) { call(p.name, p.number) } }
                }
            }
        }
        else -> {
            val match = ivi.dialled.takeIf { it.length >= 3 }?.let { d -> ivi.m.contacts.firstOrNull { d in it.number.filter(Char::isDigit) } }
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T(ivi.dialled.ifEmpty { "Number" }, 28f, if (ivi.dialled.isEmpty()) C.t3 else C.t, 300); if (match != null) T(match.name, 15f, C.t2) }
                if (ivi.dialled.isNotEmpty()) Round("delete", "Delete", 46.dp, Color.Transparent, C.t2) { ivi.dialled = ivi.dialled.dropLast(1) }
            }
            Spacer(Modifier.weight(1f))
            Keys(62) { k -> ivi.touched(); if (ivi.dialled.length < 16) ivi.dialled += k }
            Key({ if (ivi.dialled.isNotEmpty()) { val d = ivi.dialled; ivi.dialled = ""; call(match?.name?.takeIf { d.length >= 7 } ?: d, d) } }, modifier = Modifier.fillMaxWidth(), height = 62.dp, radius = 20.dp, fill = C.answer, label = "Call") { _, _ -> Spacer(Modifier.weight(1f)); Icon("phone", Color.White, 24.dp); Spacer(Modifier.weight(1f)) }
        }
    }
    if (Calls.possible && !Calls.isPhoneApp() && ivi.setup.checked >= 0) Item("Take calls on this screen", "Tap to set up", "phone-incoming", height = 58.dp) { ivi.front(com.gemai.ivi2.core.Tab.SETTINGS); ivi.askFor(Setup.Need.CALLS) }
}

/** Says why there is nothing here, and what to do about it. */
@Composable
fun ColumnScope.Empty(text: String, action: String? = null, onAction: () -> Unit = {}) = Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
    T(text, 18f, C.t2, lines = 4, align = TextAlign.Center, line = 1.4f)
    if (action != null) { Spacer(Modifier.height(18.dp)); Pill(action, onClick = onAction) }
}
