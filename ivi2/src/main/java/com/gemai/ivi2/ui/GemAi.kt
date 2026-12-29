package com.gemai.ivi2.ui

import android.app.Activity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gemai.gemvoice.CloudAi
import com.gemai.gemvoice.GemMode
import com.gemai.ivi2.core.Ivi
import kotlinx.coroutines.launch

/** What a pasted text or a small file holds as a key: its longest word without spaces, or nothing that looks like one. */
fun keyIn(text: String): String? = Regex("[A-Za-z0-9_\\-.]{20,}").findAll(text).map { it.value }.maxByOrNull { it.length }

/** Settings, Gem AI: how much Gem uses the internet, the key and model for it, and how Gem listens and speaks. */
@Composable
fun ColumnScope.GemAiPage(ivi: Ivi) {
    val v = ivi.m.voice; val ai = v.aiSettings; val scope = rememberCoroutineScope(); val c = LocalContext.current
    var testing by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    fun take(text: String?) { val k = text?.let(::keyIn); if (k == null) ivi.tell("No key found in it") else { runCatching { ai.saveKey(k) }.onSuccess { result = null; ivi.tell("The key is saved") }.onFailure { ivi.tell("This unit could not store the key") } } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp) { ivi.page = "" }; T("Gem AI", 22f, weight = 500) }
    Scroll(8) {
        T("How Gem thinks", 16f, C.t2)
        for (g in GemMode.entries) Item(when (g) { GemMode.OFFLINE -> "Offline"; GemMode.HYBRID -> "Hybrid"; GemMode.AI -> "Full AI" }, when (g) {
            GemMode.OFFLINE -> "Everything on this unit, never the internet"
            GemMode.HYBRID -> "Commands at once on this unit, questions to the AI"
            GemMode.AI -> "The AI understands everything, this unit steps in without internet"
        }, if (ai.mode == g) "check" else null, ai.mode == g, 60.dp, 2) { ivi.touched(); ai.chooseMode(g) }
        if (ai.mode != GemMode.OFFLINE && !ai.hasKey) T("Needs an API key. Until there is one, Gem works offline.", 15f, C.warm, lines = 2, line = 1.3f)

        T("API key", 16f, C.t2, modifier = Modifier.padding(top = 8.dp))
        Item(if (ai.hasKey) "Key saved" else "No key yet", if (ai.hasKey) "Ends in ${ai.keyHint}. Tap to replace it" else "Tap to type or paste the NVIDIA key", "key-round", height = 58.dp, subLines = 2) { ivi.type("aiKey") }
        // Nobody wants to type seventy letters on a dashboard: a text file on a USB stick or in Downloads does it.
        if (c is Activity && LocalActivityResultRegistryOwner.current != null) {
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) ivi.io { val t = runCatching { c.contentResolver.openInputStream(u)!!.use { s -> String(s.readNBytes(4000)) } }.getOrNull(); ivi.ui { take(t) } } }
            Item("Read it from a file", "A text file on a USB stick or in Downloads", "square-arrow", height = 58.dp, subLines = 2) { runCatching { pick.launch(arrayOf("text/plain", "application/octet-stream")) }.onFailure { ivi.tell("This unit has no file picker") } }
        }
        if (ai.hasKey) {
            Word(if (testing) "Testing" else "Test the connection", modifier = Modifier.fillMaxWidth(), height = 50.dp) { if (!testing) { testing = true; result = null; scope.launch { result = v.testAi(); testing = false } } }
            result?.let { (ok, t) -> T(t, 15f, if (ok) C.answer else C.warm, lines = 4, line = 1.35f) }
            Word("Remove the key", modifier = Modifier.fillMaxWidth(), height = 46.dp, size = 15f) { ai.clearKey(); result = null }
        }

        T("Model", 16f, C.t2, modifier = Modifier.padding(top = 8.dp))
        for (x in CloudAi.NVIDIA_MODELS) Item(x.label.substringBefore(" ·"), x.label.substringAfter("· ", "").replaceFirstChar(Char::uppercase), if (ai.model == x.id) "check" else null, ai.model == x.id, 58.dp, 2) { ivi.touched(); ai.chooseModel(x.id); result = null }

        T("Listening and speaking", 16f, C.t2, modifier = Modifier.padding(top = 8.dp))
        Switch(ivi, "heyGem", true, "Listen for \"Hey Gem\"")
        State("Gem's voice", if (v.speakerOn) "On" else "Off", v.speakerOn, Modifier.fillMaxWidth(), 54.dp) { v.toggleSpeaker() }
        State("Microphone", if (v.micOn) "On" else "Off", v.micOn, Modifier.fillMaxWidth(), 54.dp) { v.toggleMic() }
        Switch(ivi, "sayCaller", true, "Say who is calling")
        T("The key is encrypted by this unit and only sent to NVIDIA with your question. The AI can only do what Gem can do, under the same safety rules.", 14.5f, C.t3, lines = 5, line = 1.35f, modifier = Modifier.padding(top = 6.dp))
    }
}
