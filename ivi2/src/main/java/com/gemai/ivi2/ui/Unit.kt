package com.gemai.ivi2.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Setup
import com.gemai.ivi2.core.UnitCheck
import com.gemai.ivi2.core.UnitPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable private fun Title(text: String, back: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp) { back() }; T(text, 22f, weight = 500) }

/** The phone paired with the unit's own Bluetooth: which app it is, Android's permission, and the short lesson. */
@Composable
fun ColumnScope.PairedPage(ivi: Ivi) {
    LaunchedEffect(Unit) { if (ivi.m.appList.isEmpty()) ivi.m.refreshApps() }
    var choosing by remember { mutableStateOf(false) }
    val l = UnitPhone.learnt
    val apps = ivi.m.appList.filter { it.installed && it.pkg != null }; val likely = UnitPhone.candidates()
    if (choosing) {
        Title("Which app is it?") { choosing = false }
        T("Choose the app this unit opens for calls of a paired phone.", 16f, C.t2, lines = 3, line = 1.35f)
        Scroll(8) { for ((pkg, name) in likely + apps.map { it.pkg!! to it.label }.filter { a -> likely.none { it.first == a.first } }) Item(name, if (likely.any { it.first == pkg }) "Looks right" else "", if (l?.pkg == pkg) "check" else null, height = 54.dp) { UnitPhone.choose(pkg); choosing = false } }
        return
    }
    Title("Paired phone") { ivi.page = "" }
    T("Most units keep a paired phone in an app of their own. Show it to Gem once, and those calls look and work like the rest of this screen.", 16f, C.t2, lines = 5, line = 1.35f)
    Scroll(8) {
        Item("The unit's phone app", l?.let { x -> apps.firstOrNull { it.pkg == x.pkg }?.label ?: x.pkg } ?: likely.firstOrNull()?.let { "Probably ${it.second}" } ?: "Tap to choose", if (l != null) "check" else "phone", height = 58.dp) { choosing = true }
        // An app known by name needs no choosing.
        LaunchedEffect(likely.firstOrNull()) { if (UnitPhone.learnt == null) likely.firstOrNull()?.first?.takeIf { it in com.gemai.ivi2.core.PhoneScreen.KNOWN }?.let(UnitPhone::choose) }
        Item("Let Gem press its buttons", if (UnitPhone.allowed) "Allowed" else "Turn on Gem IVI under Accessibility", if (UnitPhone.allowed) "check" else "circle-alert", height = 58.dp, subLines = 2) { ivi.askFor(Setup.Need.SEND) }
        if (l != null && UnitPhone.allowed) {
            Word(if (l.takes || l.dials) "Show it again" else "Show Gem how it works", !(l.takes && l.dials), Modifier.fillMaxWidth(), 60.dp, size = 18f, weight = 500) { UnitPhone.teach() }
            T("Pair the phone first, and have a second phone ready to call it. It takes a minute.", 15f, C.t2, lines = 3, line = 1.35f)
            Item("Incoming calls", if (l.takes) "Shown here" else "Not set up yet", if (l.takes) "check" else null, height = 54.dp)
            Item("Calling out", if (l.dials) "Ready" else "Not set up yet", if (l.dials) "check" else null, height = 54.dp)
            if (l.dials && Calls.hasLine()) { val on = ivi.option("callPaired", true); State("Call from", if (on) "Paired phone" else "SIM in this unit", on, Modifier.fillMaxWidth(), 54.dp) { ivi.keep("callPaired", !on) } }
        }
        if (l != null) Item("Forget this app", height = 50.dp) { UnitPhone.choose(null) }
    }
}

/** What works on this unit; each line that needs something leads there. */
@Composable
fun ColumnScope.CheckPage(ivi: Ivi) {
    val check = remember { UnitCheck(ivi) }
    LaunchedEffect(Unit) { if (ivi.m.appList.isEmpty()) ivi.m.refreshApps() }
    val lines by produceState(emptyList<UnitCheck.Line>(), ivi.setup.checked, ivi.m.appList.size, UnitPhone.learnt, UnitPhone.allowed, ivi.link.state) { value = withContext(Dispatchers.Default) { runCatching { check.lines() }.getOrDefault(emptyList()) } }
    fun go(to: String) {
        when {
            to.startsWith("need:") -> ivi.askFor(Setup.Need.valueOf(to.removePrefix("need:")))
            to == "phone" -> ivi.page = "phone"
            to == "bus" -> { ivi.page = ""; ivi.busOpen = true }
            to == "wifi" -> ivi.launch(Intent(Settings.ACTION_WIFI_SETTINGS))
            to == "accounts" -> ivi.launch(Intent(Settings.ACTION_SYNC_SETTINGS))
        }
    }
    Title("Check this unit") { ivi.page = "" }
    if (lines.isEmpty()) T("Looking at this unit", 16f, C.t2)
    Scroll(8) {
        for (x in lines) Item(x.title, x.text, when (x.state) { UnitCheck.Is.GOOD -> "check"; UnitCheck.Is.TODO -> "circle-alert"; UnitCheck.Is.NO -> "x" }, height = 58.dp, subLines = 3, onClick = if (x.go.isEmpty()) null else ({ go(x.go) }))
        Word("Send the report", modifier = Modifier.fillMaxWidth()) { check.send() }
        T("What this unit is and which of its apps handle calls. No names, numbers or messages.", 15f, C.t2, lines = 3, line = 1.35f)
    }
}

/** What the driver should do next in the unit's phone app, on top of it. */
@Composable
fun Lesson(s: UnitPhone.Strip) = Row(Modifier.widthIn(max = 1100.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFA1C1F21)).padding(22.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    T(s.text, 21f, weight = 500, lines = 2, line = 1.25f, modifier = Modifier.weight(1f, fill = false).padding(end = 10.dp))
    s.buttons.forEachIndexed { i, b -> Pill(b, i == 0, fill = Color(0xFF33383D)) { UnitPhone.tapped(i) } }
    Pill("Cancel", fill = Color.Transparent) { UnitPhone.stop() }
}
