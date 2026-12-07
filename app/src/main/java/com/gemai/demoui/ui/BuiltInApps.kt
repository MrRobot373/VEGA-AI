package com.gemai.demoui.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.apps.ManualStore
import com.gemai.demoui.model.Cockpit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val rowBg = css("#ffffff0f")
private val accent = Tok.SwitchOn

/** Gem's own apps (Notes and Reminders, Car manual) as a sheet over the map area. */
@Composable
fun BuiltInApps(m: Cockpit) {
    val id = m.builtInApp
    val st = LocalStage.current
    val t by animateFloatAsState(if (id != null) 1f else 0f, tween(300, easing = EaseOut), label = "app")
    if (t <= 0f) return
    val shown = id ?: return
    Abs(st.w - st.mapW, 70, st.mapW, st.stageH - 70, Modifier.clip(RoundedCornerShape(0))) {
        Box(Modifier.at((st.mapW - 1340f) / 2f, st.dy, 1340, 1010).graphicsLayer { translationY = 1010f * (1f - t) }.background(css("#0b0c0e"))) {
            when (shown) {
                "notes" -> NotesApp(m)
                "manual" -> ManualApp(m)
                "phone" -> PhoneApp(m)
                "messages" -> MessagesApp(m)
            }
            Abs(1276, 16, 48, 48, Modifier.press(pressed = .92f) { m.builtInApp = null }.clip(androidx.compose.foundation.shape.CircleShape).background(css("#ffffff0c"))) {
                Txt("✕", 0, 10, ts(24f, css("#aeb4bc"), lineHeight = 28f, align = TextAlign.Center), w = 48)
            }
        }
    }
}

@Composable
private fun Button(label: String, x: Number, y: Number, w: Number, h: Number = 56, primary: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.at(x, y, w, h).clip(RoundedCornerShape(14f.dpx)).background(if (primary) accent else css("#ffffff1c")).press { onClick() }, contentAlignment = Alignment.Center) {
        BasicText(label, style = ts(19f, lineHeight = 24f), softWrap = false)
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, x: Number, y: Number, w: Number, h: Number = 56) {
    Box(Modifier.at(x, y, w, h).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff14")).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) BasicText(hint, style = ts(20f, Color(0x66FFFFFF), lineHeight = 26f))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), textStyle = ts(20f, lineHeight = 26f), cursorBrush = SolidColor(Color.White), singleLine = true)
    }
}

private val timeFmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())

@Composable
private fun NotesApp(m: Cockpit) {
    Txt("Notes & reminders", 78, 50, ts(36f, weight = 500, lineHeight = 43f))
    listOf("Notes", "Reminders").forEachIndexed { i, label ->
        val sel = m.notesTab == i
        Box(Modifier.at(78 + i * 180, 120, 160, 52).clip(RoundedCornerShape(26f.dpx)).background(if (sel) css("#ffffff30") else rowBg).press { m.notesTab = i }, contentAlignment = Alignment.Center) {
            BasicText(label, style = ts(19f, if (sel) Color.White else Color(0xB3FFFFFF), weight = if (sel) 500 else 400, lineHeight = 24f), softWrap = false)
        }
    }
    var text by remember { mutableStateOf("") }
    Field(text, { text = it }, if (m.notesTab == 0) "Write a note" else "Remind me to…", 78, 200, 800)
    if (m.notesTab == 0) {
        Button("Add note", 898, 200, 200, primary = true) { m.addNote(text); text = "" }
        Column(Modifier.at(78, 290, 1184, 680).verticalScroll(rememberScrollState())) {
            if (m.notes.isEmpty()) BasicText("No notes yet.", style = ts(20f, Color(0x66FFFFFF), lineHeight = 26f))
            m.notes.forEach { n ->
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(rowBg).padding(24.dp)) {
                    Column {
                        BasicText(n.text, style = ts(22f, lineHeight = 30f))
                        Spacer(Modifier.height(6.dp))
                        BasicText(timeFmt.format(Date(n.time)), style = ts(16f, Color(0x73FFFFFF), lineHeight = 22f))
                    }
                    Box(Modifier.align(Alignment.TopEnd).press { m.deleteNote(n.id) }.padding(8.dp)) { BasicText("Delete", style = ts(17f, css("#ff7a7a"), lineHeight = 22f)) }
                }
            }
        }
    } else {
        fun at(minutes: Int) = System.currentTimeMillis() + minutes * 60_000L
        fun tomorrow9() = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
        Button("In 5 min", 898, 200, 150) { m.addReminder(text, at(5)); text = "" }
        Button("In 1 hour", 1058, 200, 150) { m.addReminder(text, at(60)); text = "" }
        Button("Tomorrow 9 AM", 898, 270, 310) { m.addReminder(text, tomorrow9()); text = "" }
        Column(Modifier.at(78, 350, 1184, 620).verticalScroll(rememberScrollState())) {
            if (m.reminders.isEmpty()) BasicText("No reminders. Type one above, then choose when.", style = ts(20f, Color(0x66FFFFFF), lineHeight = 26f))
            m.reminders.forEach { r ->
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(rowBg).padding(24.dp)) {
                    Column {
                        BasicText(r.text, style = ts(22f, if (r.done) Color(0x80FFFFFF) else Color.White, lineHeight = 30f))
                        Spacer(Modifier.height(6.dp))
                        BasicText((if (r.done) "Done · " else "") + timeFmt.format(Date(r.due)), style = ts(16f, Color(0x73FFFFFF), lineHeight = 22f))
                    }
                    Box(Modifier.align(Alignment.TopEnd).press { m.deleteReminder(r.id) }.padding(8.dp)) { BasicText("Delete", style = ts(17f, css("#ff7a7a"), lineHeight = 22f)) }
                }
            }
        }
    }
}

@Composable
private fun ManualApp(m: Cockpit) {
    Txt("Car manual", 78, 50, ts(36f, weight = 500, lineHeight = 43f))
    Field(m.manualQuery, { m.manualQuery = it; m.manualTopic = 0 }, "Search the manual", 78, 120, 1000)
    val hits = ManualStore.search(m.manual, m.manualQuery)
    val sel = hits.getOrNull(m.manualTopic.coerceIn(0, (hits.size - 1).coerceAtLeast(0)))
    Column(Modifier.at(78, 210, 420, 760).verticalScroll(rememberScrollState())) {
        if (hits.isEmpty()) BasicText("Nothing found.", style = ts(20f, Color(0x66FFFFFF), lineHeight = 26f))
        hits.forEachIndexed { i, h ->
            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12f.dpx)).background(if (h === sel) css("#ffffff30") else rowBg).press { m.manualTopic = i }.padding(horizontal = 20.dp, vertical = 16.dp)) {
                BasicText(h.title, style = ts(19f, lineHeight = 26f))
            }
        }
    }
    if (sel != null) key(sel.title) {
        Column(Modifier.at(540, 210, 720, 760).verticalScroll(rememberScrollState())) {
            BasicText(sel.title, style = ts(30f, weight = 500, lineHeight = 38f))
            Spacer(Modifier.height(18.dp))
            ManualBody(sel.body)
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** Draws a manual topic: "## " sub-headings, "- " bullets, "Label | Value" rows as a table, other lines as paragraphs. */
@Composable
private fun ManualBody(body: String) {
    val text = Color(0xD9FFFFFF)
    val lines = body.lines().filter { it.isNotBlank() }
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        when {
            line.startsWith("## ") -> {
                Spacer(Modifier.height(14.dp))
                BasicText(line.removePrefix("## ").uppercase(), style = ts(16f, accent, weight = 600, lineHeight = 22f, tabular = false))
                Spacer(Modifier.height(10.dp))
                i++
            }
            line.contains(" | ") -> {
                val rows = mutableListOf<Pair<String, String>>()
                while (i < lines.size && lines[i].contains(" | ") && !lines[i].startsWith("- ")) {
                    rows += lines[i].substringBefore(" | ").trim() to lines[i].substringAfter(" | ").trim(); i++
                }
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff0a"))) {
                    rows.forEachIndexed { r, (k, v) ->
                        Row(Modifier.fillMaxWidth().background(if (r % 2 == 1) css("#ffffff08") else Color.Transparent).padding(horizontal = 18.dp, vertical = 11.dp)) {
                            BasicText(k, Modifier.weight(0.42f).padding(end = 14.dp), style = ts(18f, Color(0x99FFFFFF), lineHeight = 25f, tabular = false))
                            BasicText(v, Modifier.weight(0.58f), style = ts(18f, Color.White, lineHeight = 25f, tabular = false))
                        }
                    }
                }
            }
            line.startsWith("- ") -> {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Box(Modifier.padding(top = 12.dp, end = 14.dp).size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(css("#ffffff66")))
                    BasicText(line.removePrefix("- "), style = ts(20f, text, lineHeight = 29f, tabular = false))
                }
                i++
            }
            line.startsWith("WARNING") || line.startsWith("CAUTION") -> {
                val warn = line.startsWith("WARNING")
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(12f.dpx)).background(if (warn) css("#ff5a5a1c") else css("#ffb4401a")).padding(horizontal = 18.dp, vertical = 14.dp)) {
                    BasicText(line, style = ts(19f, if (warn) css("#ffb0b0") else css("#ffd29a"), lineHeight = 27f, tabular = false))
                }
                i++
            }
            else -> {
                BasicText(line, Modifier.padding(bottom = 10.dp), style = ts(20f, text, lineHeight = 30f, tabular = false))
                i++
            }
        }
    }
}
