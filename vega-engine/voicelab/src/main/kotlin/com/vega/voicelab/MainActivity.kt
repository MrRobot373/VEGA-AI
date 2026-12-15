package com.vega.voicelab

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Debug
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.vega.engine.voice.VoiceContext
import com.vega.engine.voice.VoiceDecoder
import com.vega.engine.voice.tierOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var engine by mutableStateOf<Engine?>(null)
    private var status by mutableStateOf("Loading models…")
    private var busy by mutableStateOf(false)
    private var listening by mutableStateOf(false)
    private var level by mutableFloatStateOf(0f)
    private var threads by mutableIntStateOf(2)
    private var first by mutableStateOf(Engine.Ear.INDIC)
    private var second by mutableStateOf(Engine.Ear.WHISPER_TINY)
    private var screen by mutableStateOf(VoiceContext.Screen.NONE)
    private var last by mutableStateOf<Engine.Result?>(null)
    private var lastFile by mutableStateOf("")
    private var feedback by mutableStateOf("")
    private val history = mutableStateListOf<String>()
    private var bench by mutableStateOf("")
    private var streamedCompute = 0L
    private var whisperWhen by mutableStateOf("English-sounding")
    private val recorder = Recorder()
    private val speaker by lazy { Speaker(this) }
    private var talkBack by mutableStateOf(true)
    private var reply by mutableStateOf("")
    private fun hindiReply(r: Engine.Result) = (engine?.englishShare(r.indic.text) ?: 0.0) < 0.5
    private val logFile by lazy { File(getExternalFilesDir(null), "voicelab_log.csv") }
    private val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) status = "Microphone permission is needed to test speech. The benchmark still works."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) askMic.launch(Manifest.permission.RECORD_AUDIO)
        load()
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1116)) { Screen() } } }
    }

    private fun load() {
        busy = true; engine = null; status = "Loading models with $threads threads…"
        lifecycleScope.launch {
            try {
                val e = withContext(Dispatchers.Default) { Engine(this@MainActivity, threads).also {
                    // Load at most one Whisper: the light one if present, else small. Two big models at once is what made it slow.
                    if (it.hasFiles(it.tinySize)) it.loadWhisper(it.tinySize) else if (it.hasFiles(it.smallSize)) it.loadWhisper(it.smallSize)
                } }
                if (!e.available(second)) second = if (e.available(Engine.Ear.WHISPER)) Engine.Ear.WHISPER else Engine.Ear.NONE
                engine = e
                status = "Ready. Loaded in " + e.loadMs.entries.joinToString { "${it.key} ${it.value} ms" } + " | memory ${memMb()} MB"
            } catch (t: Throwable) {
                status = "Model load failed: $t" + (t.cause?.let { " | cause: $it" } ?: "") + " (details in error.txt)"
                File(getExternalFilesDir(null), "error.txt").writeText(t.stackTraceToString())
            }
            busy = false
        }
    }

    private fun memMb(): Int { val mi = Debug.MemoryInfo(); Debug.getMemoryInfo(mi); return mi.totalPss / 1024 }
    private fun deviceFreeMb(): Long { val m = ActivityManager.MemoryInfo(); (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(m); return m.availMem / 1_048_576 }

    private fun speak() {
        val e = engine ?: return
        if (listening) { recorder.stop(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { askMic.launch(Manifest.permission.RECORD_AUDIO); return }
        listening = true; feedback = ""
        lifecycleScope.launch {
            val meter = launch { while (true) { level = recorder.level; delay(60) } }
            val wantNemotron = (first == Engine.Ear.NEMOTRON || second == Engine.Ear.NEMOTRON) && e.nemotron != null
            val session = if (wantNemotron) e.nemotron!!.Session() else null
            val pcm = withContext(Dispatchers.IO) { recorder.record(onChunk = session?.let { s -> { c: FloatArray -> s.feed(c) } }) }
            meter.cancel(); listening = false
            val streamed = session?.let { s -> withContext(Dispatchers.Default) { s.finish() } }
            streamedCompute = session?.computeMs ?: 0
            if (pcm.size < 4000) { status = "Too short — tap and speak a command."; return@launch }
            if (first != Engine.Ear.INDIC && !e.available(first)) first = Engine.Ear.INDIC
            busy = true
            val ctx = if (screen == VoiceContext.Screen.NONE) null else VoiceContext(screen = screen)
            val r = withContext(Dispatchers.Default) { e.run(pcm, first, second, ctx, streamed) }
            val name = "rec_${stamp.format(Date())}.wav"
            withContext(Dispatchers.IO) { Wav.write(File(getExternalFilesDir(null), "recordings/$name"), pcm) }
            last = r; lastFile = name; busy = false
            reply = Replies.forDecision(r.decision, hindiReply(r)); if (talkBack) speaker.say(reply, hindiReply(r))
            log(r, name, "")
            history.add(0, "${r.decision.kind} ${r.decision.actions.first()} | ${r.first.label}: ${r.indic.text} | wait ${r.totalMs} ms")
        }
    }

    private fun log(r: Engine.Result, file: String, fb: String) {
        val newFile = !logFile.exists()
        logFile.appendText(buildString {
            if (newFile) append("time,file,audio_s,threads,first_ear,first_text,first_ms,second_ear,second_text,second_ms,decision,top1,top2,top3,score1,nlu_only,decide_ms,total_ms,app_mem_mb,device_free_mb,screen,feedback\n")
            val d = r.decision
            fun q(s: String) = "\"" + s.replace("\"", "'") + "\""
            append(listOf(stamp.format(Date()), file, "%.2f".format(r.audioSec), threads, r.first.label, q(r.indic.text), r.indic.ms, if (r.whisper != null) r.second.label else "", q(r.whisper?.text ?: ""), r.whisper?.ms ?: "",
                d.kind, d.actions.getOrElse(0) { "" }, d.actions.getOrElse(1) { "" }, d.actions.getOrElse(2) { "" }, "%.3f".format(d.scores[0]),
                r.nluOnlyTop.first, r.decideMs, r.totalMs, memMb(), deviceFreeMb(), screen, q(fb)).joinToString(","))
            append('\n')
        })
    }

    private fun answer(action: String?) {
        val r = last ?: return
        if (action == null) { feedback = "wrong / none of these"; log(r, lastFile, "wrong"); return }
        engine?.confirm(r.indic.text, action)
        reply = Replies.forConfirmed(action, hindiReply(r)); if (talkBack) speaker.say(reply, hindiReply(r))
        feedback = "confirmed: $action (remembered for next time)"; log(r, lastFile, "confirmed:$action")
    }

    private fun runBench() {
        val e = engine ?: return
        busy = true; bench = "Running…"
        lifecycleScope.launch {
            bench = withContext(Dispatchers.Default) {
                val items = assets.open("bench/bench.tsv").bufferedReader().readLines().drop(1).map { it.split('\t') }
                var ok = 0; var audio = 0f; var asr = 0L; var tot = 0L; var wh = 0L; var whN = 0; var direct = 0
                for ((f, intent, _) in items) {
                    val pcm = Wav.read(assets.open("bench/$f").readBytes())
                    val r = e.run(pcm, if (e.available(first)) first else Engine.Ear.INDIC, second, null)
                    audio += r.audioSec; asr += r.indic.ms; tot += r.totalMs
                    r.whisper?.let { wh += it.ms; whN++ }
                    if (r.decision.actions.first() == intent) ok++
                    if (r.decision.kind == VoiceDecoder.Decision.Kind.ACT) direct++
                }
                val n = items.size
                buildString {
                    append("${n} synthetic commands, ${"%.1f".format(audio)} s of audio, $threads threads\n")
                    append("${first.label} (first ear): avg ${asr / n} ms per command, ${"%.2f".format(asr / 1000f / audio)}× real time\n")
                    if (whN > 0) append("${second.label} (second ear, used on $whN of $n): avg ${wh / whN} ms per command\n")
                    append("End to end: avg ${tot / n} ms | right first try $ok/$n | done directly $direct/$n\n")
                    append("App memory ${memMb()} MB, device free ${deviceFreeMb()} MB")
                }
            }
            logFile.appendText("# bench ${stamp.format(Date())}: ${bench.replace("\n", " | ")}\n")
            busy = false
        }
    }

    private fun downloadWhisper(small: Boolean) {
        val e = engine ?: return
        val w = if (small) e.smallSize else e.tinySize
        download(w.label, w.repo, w.files, { it.whisperDir }) { en ->
            // keep only one Whisper in memory
            en.unloadWhisper(if (small) en.tinySize else en.smallSize); en.loadWhisper(w)
            second = if (small) Engine.Ear.WHISPER else Engine.Ear.WHISPER_TINY
        }
    }

    private fun switchWhisper(small: Boolean) {
        val e = engine ?: return
        busy = true
        lifecycleScope.launch {
            withContext(Dispatchers.Default) {
                e.unloadWhisper(if (small) e.tinySize else e.smallSize); e.loadWhisper(if (small) e.smallSize else e.tinySize)
            }
            second = if (small) Engine.Ear.WHISPER else Engine.Ear.WHISPER_TINY
            status = "Using ${second.label} | memory ${memMb()} MB, device free ${deviceFreeMb()} MB"; busy = false
        }
    }

    private fun downloadNemotron() = download("Nemotron 3.5", Nemotron.URL, Nemotron.FILES, { it.nemotronDir }) { it.loadNemotron() }

    private fun download(what: String, base: String, files: List<String>, dirOf: (Engine) -> File, load: (Engine) -> Unit) {
        val e = engine ?: return
        busy = true
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val dir = dirOf(e); dir.mkdirs()
                    for (name in files) {
                        val out = File(dir, name); if (out.exists() && out.length() > 0) continue
                        val tmp = File(dir, "$name.part")
                        val c = URL(base + name).openConnection() as HttpURLConnection
                        c.instanceFollowRedirects = true
                        val total = c.contentLengthLong
                        c.inputStream.use { inp -> tmp.outputStream().use { o ->
                            val buf = ByteArray(1 shl 16); var done = 0L; var n: Int
                            while (inp.read(buf).also { n = it } > 0) { o.write(buf, 0, n); done += n; status = "Downloading $name: ${done / 1_048_576} / ${total / 1_048_576} MB" }
                        } }
                        tmp.renameTo(out)
                    }
                }
                status = "Loading $what…"
                withContext(Dispatchers.Default) { load(e) }
                status = "$what loaded in ${e.loadMs[what]} ms | memory ${memMb()} MB, device free ${deviceFreeMb()} MB"
            } catch (t: Throwable) { status = "$what download failed: $t (or copy the files to ${dirOf(e)})" }
            busy = false
        }
    }

    private fun shareLog() {
        if (!logFile.exists()) { status = "No log yet."; return }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Vega Voice Lab log"); putExtra(Intent.EXTRA_TEXT, logFile.readText())
        }, "Send the log"))
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Screen() {
        BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
            if (maxWidth >= 800.dp) {
                // Head unit (landscape): controls left, results right
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.38f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { Controls() }
                    Column(Modifier.weight(0.62f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        last?.let { Result(it) }
                        Text("History", color = Color.White, fontWeight = FontWeight.Bold)
                        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(history) { Text(it, fontSize = 13.sp, color = Color(0xFF9AA4B2), modifier = Modifier.padding(vertical = 2.dp)) }
                        }
                    }
                }
            } else {
                // Phone (portrait): one scrolling column
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Controls()
                    last?.let { Result(it) }
                    Text("History", color = Color.White, fontWeight = FontWeight.Bold)
                    history.take(30).forEach { Text(it, fontSize = 13.sp, color = Color(0xFF9AA4B2)) }
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Controls() {
                Text("Vega Voice Lab", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(status, fontSize = 13.sp, color = Color(0xFF9AA4B2))
                val e = engine
                Button(onClick = ::speak, enabled = e != null && !busy, modifier = Modifier.fillMaxWidth().height(110.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (listening) Color(0xFFD64545) else Color(0xFF2F6FED))) {
                    Text(if (listening) "Listening… tap to stop" else if (busy) "Working…" else "Tap and speak", fontSize = 22.sp)
                }
                LinearProgressIndicator(progress = { (level * 8).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = talkBack, onCheckedChange = { talkBack = it }); Spacer(Modifier.width(8.dp))
                    Text("Talk back (spoken reply)" + if (speaker.hindiVoice) "" else " — no Hindi voice installed, using English", color = Color.White)
                }
                Text("Screen shown (context)", color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoiceContext.Screen.entries.forEach { s -> FilterChip(selected = screen == s, onClick = { screen = s }, label = { Text(s.name.lowercase()) }) }
                }
                Text("First ear", color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Engine.Ear.INDIC, Engine.Ear.NEMOTRON).forEach { ear ->
                        FilterChip(selected = first == ear, enabled = e?.available(ear) == true, onClick = { first = ear; if (second == ear) second = Engine.Ear.NONE }, label = { Text(ear.label) })
                    }
                }
                Text("Second ear (only when the first is unsure)", color = Color.White)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Engine.Ear.NONE, Engine.Ear.WHISPER_TINY, Engine.Ear.WHISPER, Engine.Ear.INDIC, Engine.Ear.NEMOTRON).filter { it != first }.forEach { ear ->
                        val canSwitch = e != null && ((ear == Engine.Ear.WHISPER && e.hasFiles(e.smallSize)) || (ear == Engine.Ear.WHISPER_TINY && e.hasFiles(e.tinySize)))
                        FilterChip(selected = second == ear, enabled = e?.available(ear) == true || canSwitch,
                            onClick = { if (e != null && !e.available(ear) && canSwitch) switchWhisper(ear == Engine.Ear.WHISPER) else second = ear }, label = { Text(ear.label) })
                    }
                }
                if (second == Engine.Ear.WHISPER || second == Engine.Ear.WHISPER_TINY) {
                    Text("Use Whisper (when unsure)", color = Color.White)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("always" to 0.0, "English-sounding" to 0.3).forEach { (name, g) ->
                            FilterChip(selected = whisperWhen == name, onClick = { whisperWhen = name; e?.englishGate = g }, label = { Text(name) })
                        }
                    }
                }
                if (e != null && !e.hasFiles(e.tinySize)) OutlinedButton(onClick = { downloadWhisper(false) }, enabled = !busy) { Text("Download Whisper tiny.en (103 MB, light, recommended)") }
                if (e != null && !e.hasFiles(e.smallSize)) OutlinedButton(onClick = { downloadWhisper(true) }, enabled = !busy) { Text("Download Whisper small (375 MB, slower)") }
                if (e != null && e.nemotron == null) OutlinedButton(onClick = ::downloadNemotron, enabled = !busy) { Text("Download Nemotron 3.5 (680 MB, Wi-Fi)") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Threads", color = Color.White)
                    listOf(1, 2, 4).forEach { n -> FilterChip(selected = threads == n, onClick = { if (threads != n) { threads = n; load() } }, label = { Text("$n") }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = ::runBench, enabled = e != null && !busy) { Text("Speed test") }
                    OutlinedButton(onClick = ::shareLog) { Text("Send log") }
                }
                if (bench.isNotEmpty()) Text(bench, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color(0xFFCFE3FF))
                Text("Recordings and log are saved in ${getExternalFilesDir(null)}", fontSize = 11.sp, color = Color(0xFF6B7380))
                }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Result(r: Engine.Result) {
        val d = r.decision
        val color = when (d.kind) { VoiceDecoder.Decision.Kind.ACT -> Color(0xFF2E9D5B); VoiceDecoder.Decision.Kind.SHOW_TOP3 -> Color(0xFFC88A12); else -> Color(0xFF8A3B3B) }
        Column(Modifier.fillMaxWidth().background(Color(0xFF161B22), RoundedCornerShape(12.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(when (d.kind) {
                VoiceDecoder.Decision.Kind.ACT -> "Would do: ${d.actions[0]}"
                VoiceDecoder.Decision.Kind.SHOW_TOP3 -> "Not sure — would show 3 options"
                VoiceDecoder.Decision.Kind.ASK_AGAIN -> "Would ask: please say that again"
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
            if (reply.isNotEmpty()) Text("Says: “$reply”", fontSize = 17.sp, color = Color(0xFFE6EDF3))
            fun msNote(ear: Engine.Ear, ms: Long) = if (ear == Engine.Ear.NEMOTRON) "wait after speech $ms ms, decoding while you spoke ${streamedCompute} ms" else "$ms ms"
            Text("Heard (${r.first.label}, ${msNote(r.first, r.indic.ms)}): ${r.indic.text.ifEmpty { "—" }}", color = Color.White, fontSize = 16.sp)
            r.whisper?.let { Text("Heard (${r.second.label}, ${msNote(r.second, it.ms)}): ${it.text.ifEmpty { "—" }}", color = Color.White, fontSize = 16.sp) }
            if (r.whisper == null && r.second != Engine.Ear.NONE) Text("${r.second.label} not needed (first ear was sure)", color = Color(0xFF9AA4B2), fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                d.actions.forEachIndexed { i, a ->
                    Button(onClick = { answer(a) }, colors = ButtonDefaults.buttonColors(containerColor = if (i == 0) Color(0xFF2F6FED) else Color(0xFF30363D))) {
                        Text("${i + 1}. $a  ${"%.0f".format(d.scores[i] * 100)}%  [${tierOf(a).name.lowercase()}]", fontSize = 13.sp)
                    }
                }
            }
            OutlinedButton(onClick = { answer(null) }) { Text("Wrong / none of these") }
            if (feedback.isNotEmpty()) Text(feedback, color = Color(0xFF9AA4B2), fontSize = 13.sp)
            Text("Audio ${"%.1f".format(r.audioSec)} s | ${r.first.label} ${r.indic.ms} ms${r.whisper?.let { " + ${r.second.label} ${it.ms} ms" } ?: ""} | NLU ${r.nluMs} ms | match+decide ${r.decideMs} ms | total ${r.totalMs} ms | NLU alone: ${r.nluOnlyTop.first}",
                fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFCFE3FF))
        }
    }
}
