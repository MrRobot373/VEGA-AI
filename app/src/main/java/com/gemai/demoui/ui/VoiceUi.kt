package com.gemai.demoui.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import kotlin.math.exp
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.voice.VoicePhase
import com.gemai.gemvoice.nlu.Lang
import kotlin.math.PI
import kotlin.math.sin

private val GemCyan = Color(0xFF5AC8FA)
private val GemViolet = Color(0xFFA78BFA)
private val GemPink = Color(0xFFFF7AA8)

/** The "Hey Gem" button in the status bar: tap to talk. Glows while Gem listens or speaks. */
@Composable
fun VoiceButton(m: Cockpit) {
    val st = LocalStage.current
    val v = m.voice
    val active = v.phase == VoicePhase.LISTENING || v.phase == VoicePhase.SPEAKING || v.phase == VoicePhase.THINKING
    val fade by animateFloatAsState(if (m.expanded) 0f else 1f, tween(500, easing = EaseOut), label = "vbf")
    val glow by animateFloatAsState(if (active) 1f else 0f, tween(300), label = "vbg")
    val w = 168f
    val x = VIZ_NORMAL + (st.mapW - w) / 2f
    Abs(x, 11, w, 48, Modifier.graphicsLayer { alpha = fade }.clip(RoundedCornerShape(24f.dpx))
        .background(Brush.horizontalGradient(listOf(GemCyan.copy(alpha = .10f + .22f * glow), GemViolet.copy(alpha = .10f + .22f * glow))))
        .border(1.dp, Color.White.copy(alpha = .10f + .2f * glow), RoundedCornerShape(24f.dpx))
        .press(pressed = .94f) { v.tap() }) {
        Canvas(Modifier.at(16, 12, 24, 24)) { orb(this, v.phase, v.level, 0f, small = true) }
        Txt(if (v.handsFree) "Hey Gem" else "Ask Gem", 50, 12, ts(19f, Color.White, 500, lineHeight = 24f), w = 110, maxLines = 1)
    }
}

/**
 * The voice panel: drops from the top of the map. A black body for what Gem heard and said, and a living glow
 * along its lower edge: colour blobs that drift like water when calm, swell and deepen with a loud voice,
 * and pulse word by word while Gem speaks.
 */
@Composable
fun VoiceOverlay(m: Cockpit) {
    val st = LocalStage.current
    val v = m.voice
    val show by animateFloatAsState(if (v.visible) 1f else 0f, tween(if (v.visible) 320 else 420, easing = EaseOutCubic), label = "vo")
    if (show < 0.01f) return
    val r = v.reply
    val hi = r?.lang == Lang.HI
    val listening = v.phase == VoicePhase.LISTENING
    val thinking = v.phase == VoicePhase.THINKING
    val speaking = v.phase == VoicePhase.SPEAKING

    // Motion: a clock that runs faster with energy, an energy that follows the voice, and a pulse per spoken word.
    var clock by remember { mutableFloatStateOf(0f) }
    var energy by remember { mutableFloatStateOf(.2f) }
    var pulse by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(v.wordTick) { if (v.wordTick > 0) pulse = (.55f + v.wordSize * .06f).coerceAtMost(1f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { n ->
            val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f)
            last = n
            val target = when {
                listening -> .22f + .95f * v.level
                speaking -> .3f + .65f * pulse
                thinking -> .5f
                else -> .16f
            }
            energy += (target - energy) * (dt * 7f).coerceAtMost(1f)
            pulse *= exp(-dt * 4.5f)
            clock += dt * (.22f + 1.5f * energy)
        }
    }

    val w = minOf(820f, st.mapW - 120f)
    val x = VIZ_NORMAL + (st.mapW - w) / 2f
    val len = r?.text?.length ?: 0
    val lines = when { len > 190 -> 4; len > 70 || v.lastError != null -> 3; else -> 2 }
    // "Did you mean…": each option is also a button, for when saying it again won't help.
    val options = if (thinking || v.lastError != null) emptyList() else r?.choices.orEmpty()
    val h by animateFloatAsState(146f + (lines - 2) * 26f + if (options.isEmpty()) 0f else 60f, tween(260, easing = EaseOutCubic), label = "vh")
    val status = when (v.phase) {
        VoicePhase.LISTENING -> if (hi) "सुन रही हूँ…" else "Listening…"
        VoicePhase.THINKING -> if (hi) "सोच रही हूँ…" else "Thinking…"
        VoicePhase.WAKE -> "Say \"Hey Gem\""
        else -> null
    }
    val shape = RoundedCornerShape(24f.dpx)
    Abs(x, 12, w, h, Modifier
        .graphicsLayer { alpha = show; translationY = -(1f - show) * 50f }
        .boxShadow(shape, Color(0xB3000000), dy = 14f, blur = 44f)
        .clip(shape)
        .background(Color(0xFF050507))
        .border(1.dp, Color.White.copy(alpha = .07f), shape)
        .press(pressed = .995f) { }) {
        Canvas(Modifier.at(0, 0, w, h)) { glow(this, clock, energy) }
        Row(Modifier.at(w - 104, 16, 84, 24), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            Canvas(Modifier.size(15.dp)) { gemMark(this) }
            Spacer(Modifier.width(6.dp))
            BasicText("Gem", style = ts(17f, Color.White.copy(alpha = .9f), 600, lineHeight = 20f, tabular = false))
        }
        Column(Modifier.at(26, 16, w - 150, h - 50)) {
            val heard = v.heard
            if (heard.isNotBlank()) {
                BasicText("“$heard”", style = ts(15f, Color(0x8CFFFFFF), lineHeight = 20f, tabular = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
            }
            when {
                v.lastError != null -> BasicText(v.lastError!!, style = ts(19f, Color(0xFFFFB4A0), lineHeight = 25f, tabular = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
                status != null && (r == null || listening && options.isEmpty() || thinking) -> BasicText(status, style = ts(20f, Color.White, 500, lineHeight = 26f, tabular = false))
                r != null -> BasicText(r.text, style = ts(19f, Color.White, lineHeight = 25f, tabular = false), maxLines = lines, overflow = TextOverflow.Ellipsis)
            }
        }
        if (options.isNotEmpty()) Row(Modifier.at(18, h - 116f, w - 36, 48), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { i, o ->
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24f.dpx)).background(Color(0x2EFFFFFF)).border(1.dp, Color.White.copy(alpha = .22f), RoundedCornerShape(24f.dpx))
                    .press(pressed = .96f) { v.choose(i) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    BasicText((if (hi) o.hi else o.en).replaceFirstChar { it.uppercase() }, style = ts(16f, Color.White, 500, lineHeight = 20f, tabular = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Controls on the glow: talk (when the wake word isn't used), mic on/off, speaker on/off.
        val by = h - 54f
        Row(Modifier.at(18, by, 150, 42).clip(RoundedCornerShape(21f.dpx))
            .background(if (listening) Color.White.copy(alpha = .9f) else Color(0x66000000))
            .press(pressed = .94f) { v.tap() }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(16.dp)) { gemMark(this) }
            Spacer(Modifier.width(9.dp))
            BasicText(when { listening || speaking || thinking -> if (hi) "रोकें" else "Stop"; else -> if (hi) "बोलिए" else "Tap to talk" },
                style = ts(16f, if (listening) Color(0xFF2A1A55) else Color.White, 500, lineHeight = 20f, tabular = false), maxLines = 1, softWrap = false)
        }
        toggle(w - 112f, by, v.micOn, "mic") { v.toggleMic() }
        toggle(w - 60f, by, v.speakerOn, "speaker") { v.toggleSpeaker() }
    }
}

@Composable
private fun toggle(x: Float, y: Float, on: Boolean, icon: String, onTap: () -> Unit) {
    Box(Modifier.at(x, y, 42, 42).clip(RoundedCornerShape(21f.dpx))
        .background(if (on) Color(0x66000000) else Color(0xCC000000))
        .border(1.dp, Color.White.copy(alpha = if (on) .0f else .25f), RoundedCornerShape(21f.dpx))
        .press(pressed = .9f) { onTap() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            val c = if (on) Color.White else Color.White.copy(alpha = .55f)
            if (icon == "mic") mic(this, c) else speaker(this, c, on)
            if (!on) drawLine(Color.White.copy(alpha = .9f), Offset(size.width * .1f, size.height * .1f), Offset(size.width * .9f, size.height * .9f), size.width * .09f, StrokeCap.Round)
        }
    }
}

private val GLOW_CALM = listOf(Color(0xFF8B5CF6), Color(0xFFE48BC6), Color(0xFFB7A6F5), Color(0xFF8EC8FF), Color(0xFF6FA6F7), Color(0xFFC98BE6))
private val GLOW_TENSE = listOf(Color(0xFF4C1DB0), Color(0xFFC2307E), Color(0xFF6A3FD0), Color(0xFF2E6BE0), Color(0xFF1E4FC4), Color(0xFF9A2FB8))

/** The fluid glow: soft colour blobs on slow, unrelated waves, so the motion never visibly repeats. */
internal fun glow(d: DrawScope, t: Float, e: Float) = with(d) {
    val band = 96f
    val top = size.height - band
    clipRect(top = top) {
        // an even wash underneath so the band never shows gaps between blobs
        drawRect(Brush.horizontalGradient(listOf(lerp(GLOW_CALM[0], GLOW_TENSE[0], e), lerp(GLOW_CALM[1], GLOW_TENSE[1], e),
            lerp(GLOW_CALM[3], GLOW_TENSE[3], e), lerp(GLOW_CALM[4], GLOW_TENSE[4], e))), Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, band), alpha = .35f + .25f * e)
        for (i in GLOW_CALM.indices) {
            val k = i * 1.7f
            val cx = size.width * ((i + .5f) / GLOW_CALM.size + .13f * sin(t * (.9f + .23f * i) + k) + .06f * sin(t * (2.1f - .17f * i) + k * 2.3f))
            val cy = size.height - band * (.22f + .18f * sin(t * (1.3f + .11f * i) + k * .7f) + .35f * e)
            val rad = band * (1.05f + .55f * e + .18f * sin(t * (1.7f + .19f * i) + k * 1.3f))
            val col = lerp(GLOW_CALM[i], GLOW_TENSE[i], (e * 1.1f).coerceAtMost(1f))
            // wide, bell-shaped blobs: no visible edge where one colour gives way to the next
            val stretch = 2.1f + .4f * sin(t * (.6f + .07f * i) + k)
            scale(stretch, 1f, Offset(cx, cy)) {
                drawCircle(Brush.radialGradient(
                    0f to col.copy(alpha = .8f), .3f to col.copy(alpha = .62f), .55f to col.copy(alpha = .3f), .78f to col.copy(alpha = .09f), 1f to Color.Transparent,
                    center = Offset(cx, cy), radius = rad), rad, Offset(cx, cy))
            }
        }
    }
    // fade the glow up into the black body; a louder voice lets it climb higher
    val fadeEnd = top + band * (.75f - .3f * e)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF050507), Color(0xC0050507), Color(0x00050507)), top, fadeEnd),
        Offset(0f, top - 2f), androidx.compose.ui.geometry.Size(size.width, fadeEnd - top + 2f))
}

/** A small speaker glyph, with sound waves when on. */
private fun speaker(d: DrawScope, c: Color, waves: Boolean) = with(d) {
    val s = size.minDimension
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(s * .1f, s * .38f); lineTo(s * .3f, s * .38f); lineTo(s * .55f, s * .15f); lineTo(s * .55f, s * .85f); lineTo(s * .3f, s * .62f); lineTo(s * .1f, s * .62f); close()
    }
    drawPath(p, c)
    if (waves) {
        drawArc(c, -45f, 90f, false, Offset(s * .45f, s * .3f), androidx.compose.ui.geometry.Size(s * .3f, s * .4f), style = Stroke(s * .07f, cap = StrokeCap.Round))
        drawArc(c, -50f, 100f, false, Offset(s * .42f, s * .14f), androidx.compose.ui.geometry.Size(s * .52f, s * .72f), style = Stroke(s * .07f, cap = StrokeCap.Round))
    }
}

/** Gem's mark: a cut gem, cyan to violet. */
private fun gemMark(d: DrawScope) = with(d) {
    val s = size.minDimension
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(s * .25f, s * .12f); lineTo(s * .75f, s * .12f); lineTo(s, s * .4f); lineTo(s * .5f, s * .95f); lineTo(0f, s * .4f); close()
    }
    drawPath(p, Brush.linearGradient(listOf(GemCyan, GemViolet, GemPink), Offset(0f, 0f), Offset(s, s)))
    drawLine(Color.White.copy(alpha = .55f), Offset(0f, s * .4f), Offset(s, s * .4f), 1.2f)
}

/** A simple microphone glyph. */
private fun mic(d: DrawScope, c: Color) = with(d) {
    val s = size.minDimension
    drawRoundRect(c, Offset(s * .36f, s * .06f), androidx.compose.ui.geometry.Size(s * .28f, s * .52f), androidx.compose.ui.geometry.CornerRadius(s * .14f))
    drawArc(c, 0f, 180f, false, Offset(s * .22f, s * .22f), androidx.compose.ui.geometry.Size(s * .56f, s * .5f), style = Stroke(s * .08f, cap = StrokeCap.Round))
    drawLine(c, Offset(s * .5f, s * .72f), Offset(s * .5f, s * .9f), s * .08f, StrokeCap.Round)
}


/**
 * Gem's orb. Listening: rings that swell with the voice level. Thinking: a turning arc. Speaking: a breathing glow.
 * Idle: a calm gradient pearl.
 */
private fun orb(d: DrawScope, phase: VoicePhase, level: Float, spin: Float, small: Boolean) = with(d) {
    val c = Offset(size.width / 2, size.height / 2)
    val r = size.minDimension / 2
    val core = r * if (small) .62f else .46f
    val now = System.nanoTime() / 1e9
    val breathe = (sin(now * 2.4) * .5 + .5).toFloat()
    if (!small) when (phase) {
        VoicePhase.LISTENING -> for (i in 0..2) {
            val k = core + (r - core) * (.35f + .65f * level) * (1f - i * .28f)
            drawCircle(GemCyan.copy(alpha = (.32f - i * .09f) * (.4f + .6f * level)), k, c)
        }
        VoicePhase.SPEAKING -> drawCircle(Brush.radialGradient(listOf(GemViolet.copy(alpha = .38f * (.6f + .4f * breathe)), Color.Transparent), c, r), r, c)
        VoicePhase.THINKING -> rotate(spin * 360f, c) {
            drawArc(Brush.sweepGradient(listOf(Color.Transparent, GemCyan, GemViolet, Color.Transparent), c), 0f, 300f, false,
                topLeft = Offset(c.x - core - 12f, c.y - core - 12f), size = androidx.compose.ui.geometry.Size((core + 12f) * 2, (core + 12f) * 2), style = Stroke(4f, cap = StrokeCap.Round))
        }
        else -> drawCircle(GemViolet.copy(alpha = .10f + .06f * breathe), r * .82f, c)
    }
    val grow = if (phase == VoicePhase.LISTENING) 1f + .12f * level else if (phase == VoicePhase.SPEAKING) 1f + .05f * breathe else 1f
    drawCircle(Brush.linearGradient(listOf(GemCyan, GemViolet, GemPink), Offset(c.x - core, c.y - core), Offset(c.x + core, c.y + core)), core * grow, c)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), Offset(c.x - core * .35f, c.y - core * .4f), core * .7f), core * grow, c)
}

@Suppress("unused") private val TWO_PI = (2 * PI).toFloat()
