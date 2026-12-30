package com.gemai.voicetest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    companion object { private var kept: Session? = null }
    private var mic by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION") window.decorView.systemUiVisibility = 0x1706   // the whole screen, bars come back with a swipe
        mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val s = kept ?: Session(applicationContext).also { kept = it }
        setContent { App(s, mic) { ask.launch(Manifest.permission.RECORD_AUDIO) } }
        if (!mic) ask.launch(Manifest.permission.RECORD_AUDIO)
    }
    override fun onStop() { super.onStop(); kept?.stop() }
}

private val Back = Color(0xFF0B0C0E); private val Card = Color(0xFF17191C); private val Raised = Color(0xFF24282C); private val On = Color(0xFFF4F5F6)
private val T1 = Color(0xFFF4F5F6); private val T2 = Color(0xFFA6ABB1); private val Good = Color(0xFF5FD08A); private val Bad = Color(0xFFFF7A66); private val Ask = Color(0xFFFFC15C)
private val Latin = FontFamily(Font(R.font.geist_light, FontWeight.Light), Font(R.font.geist_regular), Font(R.font.geist_medium, FontWeight.Medium))
private val Hindi = FontFamily(Font(R.font.anek_regular), Font(R.font.anek_medium, FontWeight.Medium))

@Composable private fun T(t: String, size: Float, color: Color = T1, m: Modifier = Modifier, w: FontWeight = FontWeight.Normal, lines: Int = 3, align: TextAlign = TextAlign.Start) =
    BasicText(t, m, TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.28f).sp, fontWeight = w, textAlign = align, fontFamily = if (t.any { it in 'ऀ'..'ॿ' }) Hindi else Latin), overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable private fun Press(on: Boolean, m: Modifier = Modifier, enabled: Boolean = true, click: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val i = remember { MutableInteractionSource() }; val down by i.collectIsPressedAsState()
    Column(m.clip(RoundedCornerShape(18.dp)).background(if (on) On else if (down) Color(0xFF33383D) else Raised).clickable(i, null, enabled, role = Role.Button, onClick = click).padding(horizontal = 22.dp, vertical = 14.dp), Arrangement.Center, content = content)
}
@Composable private fun Word(t: String, m: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true, click: () -> Unit) =
    Press(on, m.heightIn(min = 64.dp), enabled, click) { T(t, 20f, if (on) Back else if (enabled) T1 else T2, Modifier.align(Alignment.CenterHorizontally), FontWeight.Medium, 1) }

@Composable fun App(s: Session, mic: Boolean, askMic: () -> Unit) {
    var results by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Back)) {
        // Laid out for 1280 x 720 and scaled to whatever the screen is.
        val k = minOf(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        CompositionLocalProvider(LocalDensity provides Density(k, 1f)) {
            Box(Modifier.size((constraints.maxWidth / k).dp, (constraints.maxHeight / k).dp).padding(horizontal = 40.dp, vertical = 28.dp)) {
                when {
                    s.current != null -> { BackHandler { s.stop() }; Reading(s) }
                    results -> { BackHandler { results = false }; Results(s) { results = false } }
                    else -> Home(s, mic, askMic) { results = true }
                }
            }
        }
    }
}

@Composable private fun Home(s: Session, mic: Boolean, askMic: () -> Unit, results: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(verticalAlignment = Alignment.CenterVertically) { T("Gem voice test", 34f, w = FontWeight.Medium, m = Modifier.weight(1f)); T(when { s.problem != null -> s.problem!!; s.loading -> "Loading both setups, about a minute the first time"; s.waiting > 0 -> if (s.waiting == 1) "Checking 1 recording" else "Checking ${s.waiting} recordings"; else -> "Ready" }, 18f, if (s.problem != null) Bad else T2) }
    Spacer(Modifier.height(24.dp)); T("Who is reading?", 20f, T2); Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for (r in 1..3) { val on = s.reader == r; Press(on, Modifier.weight(1f).height(104.dp), click = { s.reader = r }) { T("Reader $r", 26f, if (on) Back else T1, w = FontWeight.Medium); T("${(0..3).sumOf { s.done(r, it) }} of ${s.lists[r]!!.sumOf { it.size }} read", 17f, if (on) Color(0xFF50555A) else T2) } } }
    Spacer(Modifier.height(24.dp)); T("Where is the microphone, and how loud is it?", 20f, T2); Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Session.PLACES.forEachIndexed { p, n -> val on = s.place == p; Press(on, Modifier.weight(1f).height(104.dp), click = { s.place = p }) { T(n, 23f, if (on) Back else T1, w = FontWeight.Medium); T(if (s.reader == 0) "140 sentences" else "${s.done(s.reader, p)} of ${s.lists[s.reader]!![p].size} read", 17f, if (on) Color(0xFF50555A) else T2) } } }
    Spacer(Modifier.height(18.dp))
    T(if (s.place >= 2) "Noise: engine running with the fan high, music, or both. Keep it the same for all 140." else "Quiet: engine, fan and music off. Keep the distance the same for all 140.", 18f, T2)
    T("Before you start: close the other Gem apps, so that only this one listens.", 18f, T2)
    Spacer(Modifier.weight(1f)); s.saved?.let { T(it, 18f, if (it.startsWith("Saved")) Good else Bad, Modifier.padding(bottom = 12.dp)) }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val left = if (s.reader == 0) 1 else s.lists[s.reader]!![s.place].size - s.done(s.reader, s.place)
        var sure by remember(s.reader, s.place) { mutableStateOf(false) }
        val can = mic && !s.loading && s.problem == null && s.reader > 0
        when {
            !mic -> Word("Allow the microphone", Modifier.weight(2f), true) { askMic() }
            left == 0 -> Word(if (sure) "Tap again to delete and read them again" else "This part is done. Read it again?", Modifier.weight(2f)) { if (sure) { s.clear(s.reader, s.place); sure = false } else sure = true }
            else -> Word(if (s.reader == 0) "Choose who is reading" else if (s.done(s.reader, s.place) == 0) "Start reading" else "Continue reading", Modifier.weight(2f), can, can) { s.start() }
        }
        Word("Results", Modifier.weight(1f), enabled = s.rows.isNotEmpty(), click = results)
        Word(if (s.saving) "Saving" else "Save files", Modifier.weight(1f), enabled = s.recorded.isNotEmpty() && !s.saving) { s.export() }
    }
}

@Composable private fun Reading(s: Session) = Column(Modifier.fillMaxSize()) {
    val c = s.current ?: return@Column
    Row(verticalAlignment = Alignment.CenterVertically) {
        T("Reader ${s.reader}   ${Session.PLACES[s.place]}", 20f, T2, Modifier.weight(1f)); T("${s.done(s.reader, s.place) + 1} of ${s.lists[s.reader]!![s.place].size}", 20f, T2)
    }
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        T(c.text, if (c.text.length < 34) 62f else if (c.text.length < 60) 50f else 42f, m = Modifier.fillMaxWidth(), w = FontWeight.Medium, align = TextAlign.Center)
        Spacer(Modifier.height(30.dp)); T(if (s.missed) "I didn't hear you. Read it once more." else "Read it aloud. The next one comes by itself.", 20f, if (s.missed) Ask else T2)
        Spacer(Modifier.height(16.dp))
        var level by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { while (true) withFrameNanos { level += (s.level - level) * .3f } }
        Box(Modifier.width(420.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Raised)) { Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).background(Good)) }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(22.dp)) {
        val l = s.last
        T(if (l == null) "What was heard appears here" else l.s.text, 17f, T2, lines = 1); Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { Heard("Gem now", l?.now, Modifier.weight(1f)); Heard("TinyASR", l?.tiny, Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Word("Previous one again", Modifier.weight(1f), enabled = s.previous != null) { s.again() }; Word("Skip", Modifier.weight(1f)) { s.skip() }; Word("Pause", Modifier.weight(1f)) { s.stop() }
        T(if (s.waiting > 0) "${s.waiting} to check" else "", 17f, T2, Modifier.width(120.dp))
    }
}
private fun colour(v: Verdict) = when (v) { Verdict.RIGHT -> Good; Verdict.ASKED -> Ask; else -> Bad }
@Composable private fun Heard(name: String, x: Side?, m: Modifier) = Column(m) {
    Row { T(name, 17f, T2, Modifier.width(110.dp)); if (x != null) { T(if (x.woke == false) "did not wake up" else word(x.verdict), 17f, if (x.woke == false) Bad else colour(x.verdict), w = FontWeight.Medium); T("%.1f s".format(x.ms / 1000f), 17f, T2, Modifier.padding(start = 16.dp)) } }
    Spacer(Modifier.height(4.dp)); T(x?.text?.ifBlank { "Nothing" } ?: "", 21f, lines = 2, m = Modifier.height(56.dp))
}

@Composable private fun Results(s: Session, back: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(verticalAlignment = Alignment.CenterVertically) { T("Results", 34f, w = FontWeight.Medium, m = Modifier.weight(1f)); Word("Back", Modifier.width(150.dp), click = back) }
    Spacer(Modifier.height(14.dp))
    val all = s.rows.values.toList(); val plain = all.filter { !it.s.wake }
    @Composable fun line(name: String, n: String, a: String, b: String, c: String, d: String, dim: Boolean = false, better: Int = 0) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        val x = if (dim) T2 else T1; T(name, 19f, x, Modifier.weight(2.2f), lines = 1); T(n, 19f, T2, Modifier.weight(1f)); T(a, 19f, if (better < 0) Good else x, Modifier.weight(1f)); T(b, 19f, if (better > 0) Good else x, Modifier.weight(1f)); T(c, 19f, x, Modifier.weight(1.1f)); T(d, 19f, x, Modifier.weight(1.1f)) }
    line("", "Sentences", "Gem now", "TinyASR", "Wrong: now", "Wrong: Tiny", true)
    @Composable fun group(name: String, l: List<Row>) { if (l.isEmpty()) return
        val pc = { f: (Row) -> Boolean -> l.count(f) * 100f / l.size }; val a = pc { it.now.verdict == Verdict.RIGHT }; val b = pc { it.tiny.verdict == Verdict.RIGHT }
        line(name, "${l.size}", "%.0f%% right".format(a), "%.0f%% right".format(b), "${l.count { it.now.verdict == Verdict.WRONG }}", "${l.count { it.tiny.verdict == Verdict.WRONG }}", better = if (b - a > .5f) 1 else if (a - b > .5f) -1 else 0) }
    group("Everything", plain); Spacer(Modifier.height(8.dp))
    Session.PLACES.forEachIndexed { i, n -> group(n, plain.filter { it.place == i }) }; Spacer(Modifier.height(8.dp))
    for (l in listOf("English", "Hindi", "Hinglish")) group(l, plain.filter { it.s.lang == l }); Spacer(Modifier.height(8.dp))
    val w = all.filter { it.s.wake }; if (w.isNotEmpty()) line("\"Hey Gem\" heard", "${w.size}", "${w.count { it.now.woke == true }}", "${w.count { it.tiny.woke == true }}", "", "")
    if (all.isNotEmpty()) { val mid = { f: (Row) -> Long -> all.map(f).sorted()[all.size / 2] / 1000f }; line("Usual time to understand", "", "%.1f s".format(mid { it.now.ms }), "%.1f s".format(mid { it.tiny.ms }), "", "") }
    Spacer(Modifier.weight(1f)); T("Right: Gem would do the same as when the sentence is typed. \"Hey Gem\" sentences are counted on their own line.", 16f, T2)
}
