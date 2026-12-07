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

/** The voice card above the dock: orb, what Gem heard, the reply and where the answer came from. */
@Composable
fun VoiceOverlay(m: Cockpit) {
    val st = LocalStage.current
    val v = m.voice
    val show by animateFloatAsState(if (v.visible) 1f else 0f, tween(if (v.visible) 260 else 420, easing = EaseOutCubic), label = "vo")
    if (show < 0.01f) return
    val t = rememberInfiniteTransition(label = "orb")
    val spin by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "spin")
    val w = minOf(1000f, st.mapW - 80f)
    val x = VIZ_NORMAL + (st.mapW - w) / 2f
    val h = 176f
    val y = st.stageH - h - 28f
    val r = v.reply
    val hi = r?.lang == Lang.HI
    val status = when (v.phase) {
        VoicePhase.LISTENING -> if (hi) "सुन रही हूँ…" else "Listening…"
        VoicePhase.THINKING -> if (hi) "सोच रही हूँ…" else "Thinking…"
        VoicePhase.WAKE -> "Say \"Hey Gem\""
        else -> null
    }
    Abs(x, y, w, h, Modifier
        .graphicsLayer { alpha = show; translationY = (1f - show) * 24f; scaleX = .97f + .03f * show; scaleY = .97f + .03f * show }
        .boxShadow(RoundedCornerShape(30f.dpx), Color(0x99000000), dy = 18f, blur = 48f)
        .clip(RoundedCornerShape(30f.dpx))
        .background(Brush.verticalGradient(listOf(Color(0xF2181C24), Color(0xF20E1016))))
        .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(30f.dpx))
        .press(pressed = .99f) { v.tap() }) {
        // soft colour wash behind the orb
        Canvas(Modifier.at(0, 0, 260, h)) {
            drawCircle(Brush.radialGradient(listOf(GemViolet.copy(alpha = .16f), Color.Transparent), center = Offset(92f, h / 2), radius = 170f), 170f, Offset(92f, h / 2))
        }
        Canvas(Modifier.at(40, (h - 104) / 2, 104, 104)) { orb(this, v.phase, v.level, spin, small = false) }
        Column(Modifier.at(176, 26, w - 216, h - 52), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            val heard = v.heard
            if (heard.isNotBlank()) {
                BasicText("“$heard”", style = ts(19f, Color(0x8CFFFFFF), lineHeight = 25f, tabular = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
            }
            when {
                v.lastError != null -> BasicText(v.lastError!!, style = ts(23f, Color(0xFFFFB4A0), lineHeight = 31f, tabular = false), maxLines = 3, overflow = TextOverflow.Ellipsis)
                status != null && (v.phase != VoicePhase.SPEAKING) && (r == null || v.phase == VoicePhase.LISTENING || v.phase == VoicePhase.THINKING) ->
                    BasicText(status, style = ts(25f, Color.White, 500, lineHeight = 32f, tabular = false))
                r != null -> {
                    BasicText(r.text, style = ts(23f, Color.White, lineHeight = 31f, tabular = false), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    source(r.tier, r.kind, r.screen)?.let { s ->
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(s.second))
                            Spacer(Modifier.width(8.dp))
                            BasicText(s.first, style = ts(15f, Color(0x99FFFFFF), 500, lineHeight = 20f, spacing = .4f, tabular = false), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** A small label saying where the answer came from, which an automotive audience will want to know. */
private fun source(tier: Tier, kind: Kind, screen: String?): Pair<String, Color>? = when (tier) {
    Tier.MANUAL -> ("FROM THE OWNER'S MANUAL" + (screen?.removePrefix("manual:")?.takeIf { it.isNotBlank() && it != screen }?.let { " · ${it.uppercase()}" } ?: "")) to Color(0xFF7FD8A6)
    Tier.STATE -> "LIVE VEHICLE DATA" to GemCyan
    Tier.CLOUD_AI -> "GEM AI" to GemViolet
    Tier.LOCAL_AI -> "GEM AI · ON DEVICE" to GemViolet
    Tier.RULES -> when (kind) { Kind.ACTION -> "DONE" to Color(0xFF7FD8A6); Kind.REFUSED -> "SAFETY CHECK" to Color(0xFFFFB347); Kind.UNSUPPORTED -> "NOT AVAILABLE" to Color(0x80FFFFFF); else -> null }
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
