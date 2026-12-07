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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.voice.VoicePhase
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.Tier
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
 * The voice panel: drops from the top of the map. A black glass body for what Gem heard and said, and a soft
 * violet-to-blue glow along its lower edge that drifts while Gem listens and sweeps while it thinks.
 */
@Composable
fun VoiceOverlay(m: Cockpit) {
    val st = LocalStage.current
    val v = m.voice
    val show by animateFloatAsState(if (v.visible) 1f else 0f, tween(if (v.visible) 320 else 420, easing = EaseOutCubic), label = "vo")
    if (show < 0.01f) return
    val t = rememberInfiniteTransition(label = "glow")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val sweep by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "sweep")
    val lvl by animateFloatAsState(v.level, tween(120), label = "lvl")
    val w = minOf(1040f, st.mapW - 80f)
    val x = VIZ_NORMAL + (st.mapW - w) / 2f
    val r = v.reply
    val long = (r?.text?.length ?: 0) > 75 || v.lastError != null
    val h by animateFloatAsState(if (long) 240f else 204f, tween(260, easing = EaseOutCubic), label = "vh")
    val hi = r?.lang == Lang.HI
    val listening = v.phase == VoicePhase.LISTENING
    val thinking = v.phase == VoicePhase.THINKING
    val status = when (v.phase) {
        VoicePhase.LISTENING -> if (hi) "सुन रही हूँ…" else "Listening…"
        VoicePhase.THINKING -> if (hi) "सोच रही हूँ…" else "Thinking…"
        VoicePhase.WAKE -> "Say \"Hey Gem\""
        else -> null
    }
    val shape = RoundedCornerShape(28f.dpx)
    Abs(x, 12, w, h, Modifier
        .graphicsLayer { alpha = show; translationY = -(1f - show) * 60f }
        .boxShadow(shape, Color(0xB3000000), dy = 16f, blur = 50f)
        .clip(shape)
        .background(Color(0xFF050507))
        .border(1.dp, Color.White.copy(alpha = .07f), shape)
        .press(pressed = .995f) { }) {
        // The glow: a horizontal colour band, brighter and moving while listening, fading up into the black body.
        Canvas(Modifier.at(0, 0, w, h)) {
            val band = 132f
            val top = size.height - band
            val energy = when { listening -> .75f + .25f * lvl; thinking -> .85f; else -> .8f }
            val shift = size.width * (drift - .5f) * .35f
            drawRect(Brush.horizontalGradient(
                listOf(Color(0xFF7B4FD6), Color(0xFFB07AE0), Color(0xFFE39BCB), Color(0xFFB9B8F2), Color(0xFF8EC5FF), Color(0xFF6FA8F5)),
                startX = -size.width * .2f + shift, endX = size.width * 1.2f + shift),
                Offset(0f, top + 3f), androidx.compose.ui.geometry.Size(size.width, band), alpha = energy)
            clipRect(top = top + 3f) {
                // soft blooms so the band looks lit rather than painted
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9AD5).copy(alpha = .55f * energy), Color.Transparent),
                    Offset(size.width * (.22f + .1f * drift), size.height), band * 1.1f), band * 1.1f, Offset(size.width * (.22f + .1f * drift), size.height))
                drawCircle(Brush.radialGradient(listOf(Color(0xFF9FD8FF).copy(alpha = .5f * energy), Color.Transparent),
                    Offset(size.width * (.8f - .1f * drift), size.height), band), band, Offset(size.width * (.8f - .1f * drift), size.height))
                if (thinking) {
                    val sx = size.width * (sweep * 1.4f - .2f)
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), sx - 160f, sx + 160f),
                        Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, band))
                }
            }
            // fade the band up into the black body
            drawRect(Brush.verticalGradient(listOf(Color(0xFF050507), Color(0xD9050507), Color(0x00050507)), top, top + band * .72f),
                Offset(0f, top - 2f), androidx.compose.ui.geometry.Size(size.width, band + 2f))
        }
        // Wordmark, top right
        Row(Modifier.at(w - 150, 22, 124, 30), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            Canvas(Modifier.size(20.dp)) { gemMark(this) }
            Spacer(Modifier.width(8.dp))
            BasicText("Gem", style = ts(22f, Color.White, 600, lineHeight = 26f, tabular = false))
            Spacer(Modifier.width(6.dp))
            BasicText("AI", style = ts(11f, Color(0x99FFFFFF), 600, lineHeight = 14f, spacing = 1f, tabular = false), modifier = Modifier.padding(top = 6.dp))
        }
        // What Gem heard and said
        Column(Modifier.at(34, 22, w - 210, 124)) {
            val heard = v.heard
            if (heard.isNotBlank()) {
                BasicText("“$heard”", style = ts(18f, Color(0x8CFFFFFF), lineHeight = 24f, tabular = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
            }
            when {
                v.lastError != null -> BasicText(v.lastError!!, style = ts(23f, Color(0xFFFFB4A0), lineHeight = 30f, tabular = false), maxLines = 3, overflow = TextOverflow.Ellipsis)
                status != null && (r == null || listening || thinking) ->
                    BasicText(status, style = ts(25f, Color.White, 500, lineHeight = 32f, tabular = false))
                r != null -> BasicText(r.text, style = ts(23f, Color.White, lineHeight = 30f, tabular = false), maxLines = if (heard.isBlank()) 4 else 3, overflow = TextOverflow.Ellipsis)
            }
        }
        // Controls on the glow: mic, language, where the answer came from
        val cy = h - 66f
        Box(Modifier.at(26, cy, 52, 52).clip(RoundedCornerShape(26f.dpx))
            .background(if (listening) Color.White.copy(alpha = .92f) else Color(0x66000000))
            .press(pressed = .9f) { v.tap() }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) { mic(this, if (listening) Color(0xFF3A2470) else Color.White) }
        }
        Row(Modifier.at(90, cy + 4, w - 120, 44), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            chip(if (hi) "हिंदी" else "English")
            r?.takeIf { !listening && !thinking }?.let { source(it.tier, it.kind, it.screen) }?.let { chip(it.first, it.second) }
        }
        // handle
        Box(Modifier.at(w / 2 - 28, h - 12, 56, 4).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .35f)))
    }
}

@Composable
private fun chip(text: String, dot: Color? = null) {
    Row(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Color(0x59000000)).padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(dot)); Spacer(Modifier.width(9.dp)) }
        BasicText(text, style = ts(16f, Color.White, 500, lineHeight = 20f, tabular = false), maxLines = 1, softWrap = false)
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

/** A small label saying where the answer came from, which an automotive audience will want to know. */
private fun source(tier: Tier, kind: Kind, screen: String?): Pair<String, Color>? = when (tier) {
    Tier.MANUAL -> ("Owner's manual" + (screen?.removePrefix("manual:")?.takeIf { it.isNotBlank() && it != screen }?.let { " · $it" } ?: "")) to Color(0xFF7FD8A6)
    Tier.STATE -> "Live vehicle data" to GemCyan
    Tier.CLOUD_AI -> "Gem AI" to GemViolet
    Tier.LOCAL_AI -> "Gem AI · on device" to GemViolet
    Tier.RULES -> when (kind) { Kind.ACTION -> "Done" to Color(0xFF7FD8A6); Kind.REFUSED -> "Safety check" to Color(0xFFFFB347); Kind.UNSUPPORTED -> "Not available" to Color(0x80FFFFFF); else -> null }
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
