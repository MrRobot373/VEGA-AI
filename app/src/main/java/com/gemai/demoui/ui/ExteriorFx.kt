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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import com.gemai.demoui.model.Cockpit
import com.gemai.gemcar.HeadlightMode
import kotlin.math.PI
import kotlin.math.sin

private val Amber = Color(0xFFFFB02E)
private val Green = Color(0xFF25CB55)

@Composable
private fun clock(m: Cockpit, ms: Int): Float {
    if (m.system.fixed) return .35f
    val t = rememberInfiniteTransition(label = "fx")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label = "c")
    return v
}

/**
 * Light and charging effects on the sidebar's top view of the car: beams (the render already shows
 * the normal ones, so "off" covers them and high beam adds longer ones), parking, fog and hazard
 * lights, the charging cable and glow, and a ring that shows the battery and range.
 */
@Composable
fun ExteriorFx(m: Cockpit, viz: Float, progress: Float) {
    if (progress >= 1f) return
    val c = m.car
    // The clocks run only while something blinks or breathes; an idle car view costs no frames.
    val ph = if (c.lights.hazard) clock(m, 1000) else 0f
    val slow = if (c.energy.charging) clock(m, 2400) else 0f
    val hazardOn = c.lights.hazard && ph < .5f || (m.system.fixed && c.lights.hazard)
    val frontFog = m.flag("frontFog"); val rearFog = m.flag("rearFog")
    val ring by animateFloatAsState(c.energy.batteryPct / 100f, tween(800, easing = EaseOut), label = "ring")
    val lift = LocalStage.current.dy / 2f
    Abs((viz - 580) / 2, lift, 580, 1080, Modifier.then(Modifier)) {
        Canvas(Modifier.at(0, 0, 580, 1080)) {
            val a = 1f - progress
            // Range ring around the car.
            val centre = Offset(290f, 560f)
            drawArc(Color(0x14FFFFFF), -90f, 360f, false, centre - Offset(262f, 262f), Size(524f, 524f), style = Stroke(2f))
            drawArc((if (c.energy.charging) Green else Color(0xFF8FD6A8)).copy(alpha = .55f * a), -90f, 360f * ring, false, centre - Offset(262f, 262f), Size(524f, 524f), style = Stroke(3f, cap = StrokeCap.Round))

            // Normal beams are part of the car image. With the lights off or parking, hide them.
            if (c.lights.headlights == HeadlightMode.OFF || c.lights.headlights == HeadlightMode.PARKING) {
                drawRect(Brush.verticalGradient(0f to Color.Transparent, .12f to Color(0xFF020202), .8f to Color(0xFF020202), 1f to Color.Transparent, startY = 228f, endY = 392f), Offset(120f, 228f), Size(340f, 164f))
            }
            if (c.lights.highBeam) {
                for (x in listOf(232f, 348f)) {
                    val cone = Path().apply { moveTo(x - 10f, 392f); lineTo(x + 10f, 392f); lineTo(x + (x - 290f) * 1.1f + 60f, 120f); lineTo(x + (x - 290f) * 1.1f - 60f, 120f); close() }
                    drawPath(cone, Brush.verticalGradient(listOf(Color(0x00BFD8FF), Color(0x66DCEBFF)), startY = 120f, endY = 392f), blendMode = BlendMode.Plus)
                }
            }
            // Parking lights: small glows at all four corners.
            if (c.lights.headlights != HeadlightMode.OFF) {
                for (p in listOf(Offset(230f, 404f), Offset(350f, 404f))) glow(p, 15f, Color(0xFFFFF1D0), .55f)
                for (p in listOf(Offset(228f, 706f), Offset(352f, 706f))) glow(p, 15f, Color(0xFFFF4B3E), .45f)
            }
            // Fog lights.
            if (frontFog) for (p in listOf(Offset(206f, 398f), Offset(374f, 398f))) glow(p, 34f, Color(0xFFFFE9A0), .5f)
            if (rearFog) for (p in listOf(Offset(240f, 722f), Offset(340f, 722f))) glow(p, 28f, Color(0xFFFF3B30), .6f)
            // Hazards: all four corners blink together.
            if (hazardOn) {
                for (p in listOf(Offset(218f, 424f), Offset(362f, 424f), Offset(218f, 690f), Offset(362f, 690f))) glow(p, 30f, Amber, .9f)
            }
            // Charging: a cable from the left tail light and a glow that breathes while charging.
            if (c.energy.plugged) {
                // The port's place on this car's top view (the charge callout's anchor).
                val row = (VehicleArtSet.of(m.vehicleId)?.callouts ?: calloutTable)[0]
                val port = Offset(110f + 66f + row[14], row[13] - 31f)
                val cable = Path().apply { moveTo(port.x, port.y); cubicTo(180f, 700f, 140f, 740f, 70f, 800f) }
                drawPath(cable, Color(0xFF111214), style = Stroke(11f, cap = StrokeCap.Round))
                drawPath(cable, Color(0xFF3A3E44), style = Stroke(6f, cap = StrokeCap.Round))
                val glowC = if (c.energy.charging) Green else Amber
                glow(port, 30f + (if (c.energy.charging) 8f * sin(slow * 2 * PI.toFloat()) else 0f), glowC, .75f)
                if (c.energy.charging) { val t = 1f - slow; glow(Offset(70f + 154f * t, 800f - 106f * t), 8f, Green, 1f) }
            }
        }
        // Range text under the car.
        Txt("${c.energy.rangeKm} km", 0, 770, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f, align = TextAlign.Center), w = 580)
    }
}

private fun DrawScope.glow(p: Offset, r: Float, color: Color, alpha: Float) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), p, r), r, p, blendMode = BlendMode.Plus)
}

/** Third card in the sidebar carousel: battery, charging power, time left, charge limit and range. */
@Composable
fun ChargingCard(m: Cockpit) {
    val c = m.car.energy
    val ph = if (c.charging) clock(m, 1600) else 0f
    val fill by animateFloatAsState(c.batteryPct / 100f, tween(900, easing = EaseOut), label = "fill")
    LaunchedEffect(c.charging) { if (c.charging && !m.system.fixed) m.cardIndex = 2 }
    Box(Modifier.at(0, 0, 540, 160).clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree)) {
        Txt("Charging", 14, 11, ts(16f, lineHeight = 22f))
        // Battery: the fill rises with the charge, a lighter band travels up it while charging.
        Canvas(Modifier.at(30, 38, 80, 110)) {
            val w = 80f; val h = 110f
            drawRoundRect(Color(0xFF2A2D31), Offset(0f, 8f), Size(w, h - 8f), CornerRadius(12f))
            drawRoundRect(Color(0xFF2A2D31), Offset(26f, 0f), Size(28f, 10f), CornerRadius(4f))
            val top = 8f + (h - 8f) * (1f - fill)
            val col = when { c.batteryPct <= 15f -> Color(0xFFFF5A4D); c.charging -> Green; else -> Color(0xFF8FD6A8) }
            drawRoundRect(col, Offset(4f, top + 2f), Size(w - 8f, (h - 8f) * fill - 4f).let { Size(it.width, it.height.coerceAtLeast(0f)) }, CornerRadius(9f))
            if (c.charging) {
                val bandY = h - ((ph * (h - 8f)) % (h - 8f))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x55FFFFFF), Color.Transparent), startY = bandY - 18f, endY = bandY + 18f), Offset(4f, (bandY - 18f).coerceAtLeast(top + 2f)), Size(w - 8f, 36f), alpha = 1f)
            }
            // Charge limit tick.
            val ly = 8f + (h - 8f) * (1f - c.chargeLimit / 100f)
            drawLine(Color(0xCCFFFFFF), Offset(-6f, ly), Offset(w + 6f, ly), 2f)
        }
        Txt("${c.batteryPct.toInt()}%", 140, 38, ts(44f, weight = 300, lineHeight = 52f))
        Txt("${c.rangeKm} km", 140, 94, ts(18f, Tok.Muted, lineHeight = 24f))
        val status = when { c.charging -> "Charging · ${c.chargeKw.toInt()} kW"; c.plugged -> "Plugged in"; else -> "Not connected" }
        Txt(status, 290, 40, ts(18f, if (c.charging) Green else Color.White, lineHeight = 24f), w = 240)
        val left = if (c.charging) (((c.chargeLimit - c.batteryPct) * 4.09f).toInt().coerceAtLeast(1)).let { if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min" } else null
        Txt(if (left != null) "$left to ${c.chargeLimit}%" else "Limit ${c.chargeLimit}%", 290, 68, ts(16f, Tok.Muted, lineHeight = 22f), w = 240)
        Txt(if (m.car.body.chargePortOpen) "Charge port open" else "Charge port closed", 290, 94, ts(16f, Tok.Muted, lineHeight = 22f), w = 240)
    }
}
