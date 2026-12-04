package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gemai.demoui.CabinViewModel
import com.gemai.demoui.model.playlist

@Composable
fun VehiclePane(model: CabinViewModel, vizWidth: Float) {
    val state = model.state
    val progress = ((vizWidth - VIZ_NORMAL) / (VIZ_FULL - VIZ_NORMAL)).coerceIn(0f, 1f)
    val moveLeft = if (vizWidth > VIZ_NORMAL) (vizWidth - VIZ_NORMAL) / 2f else 0f
    val bottomCenter = progress * ((1920f - 940f) / 2f)

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.at(0f, 0f, 580f, 60f)) {
            Canvas(Modifier.at(512f, 12f, 36f, 36f)) {
                drawCircle(Color(0x66FFFFFF), size.minDimension * 0.48f, style = Stroke(2.5f))
                drawCircle(Color.White, size.minDimension * 0.16f)
            }
        }
        SpeedCard(
            speed = state.speed,
            gear = state.gear,
            battery = state.battery,
            onGear = model::setGear,
            modifier = Modifier.at(moveLeft, 60f, 580f, 149f),
        )
        CarArt(Modifier.at(moveLeft, 235f, 580f, 630f))
        Box(Modifier.at(bottomCenter, 880f, 580f, 160f)) {
            if (state.cardPage == 0) {
                MusicCard(model, Modifier.at(20f, 0f, 540f, 160f))
            } else {
                TireCard(state.tires, Modifier.at(20f, 0f, 540f, 160f))
            }
        }
        Box(
            Modifier
                .at(bottomCenter, 1080f - 28f, 580f, 20f),
            contentAlignment = Alignment.Center,
        ) {
            Row {
                PageDot(state.cardPage == 0) { model.setCard(0) }
                Spacer(Modifier.width(12.dp))
                PageDot(state.cardPage == 1) { model.setCard(1) }
            }
        }
        if (progress > 0.02f) {
            NavigateCard(
                model,
                Modifier
                    .at(600f + bottomCenter, 880f, 340f, 160f)
                    .alpha(progress),
            )
        }
    }
}

@Composable
private fun SpeedCard(speed: Int, gear: Char, battery: Int, onGear: (Char) -> Unit, modifier: Modifier) {
    val parked = gear == 'P'
    Box(modifier) {
        Text(
            if (parked) "P" else "$speed",
            color = Color.White,
            fontSize = 110.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            lineHeight = 120.sp,
            modifier = Modifier.at(0f, -10f, 580f, 120f),
        )
        if (!parked) {
            Text(
                "km/h",
                color = Color(0x66FFFFFF),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.at(250f, 99f, 80f, 20f),
            )
        }
        Row(Modifier.at(20f, 108f, 140f, 24f), verticalAlignment = Alignment.CenterVertically) {
            listOf('P', 'R', 'N', 'D').forEach { letter ->
                Text(
                    "$letter",
                    color = if (letter == gear) Color.White else Color(0x66FFFFFF),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(27.dp).clickable { onGear(letter) },
                )
            }
        }
        Row(Modifier.at(580f - 24f - 130f, 108f, 130f, 24f), verticalAlignment = Alignment.CenterVertically) {
            Text("$battery%", color = Color(0x66FFFFFF), fontSize = 16.sp)
            Spacer(Modifier.width(14.dp))
            Canvas(Modifier.width(60.dp).then(Modifier.size(60.dp, 20.dp))) {
                drawRoundRect(Color(0x66FFFFFF), style = Stroke(2f), cornerRadius = CornerRadius(1f, 1f))
                drawRect(Color(GemColors.Green), Offset(2f, 2f), Size((size.width - 4f) * battery / 100f, size.height - 4f))
                drawRect(Color(0x66FFFFFF), Offset(size.width, size.height * 0.28f), Size(3f, size.height * 0.44f))
            }
        }
        Box(Modifier.at(20f, 145f, 540f, 6f)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0x66FFFFFF), Offset(0f, 2f), Size(size.width, 2f))
                drawRoundRect(Color(GemColors.Green), Offset(size.width / 2f - 20.5f, 0f), Size(41f, 6f), CornerRadius(3f, 3f))
            }
        }
    }
}

@Composable
private fun CarArt(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawOval(Color(0xFF121212), Offset(w * 0.18f, h * 0.62f), Size(w * 0.64f, h * 0.12f))
        val body = Path().apply {
            moveTo(w * 0.16f, h * 0.58f)
            cubicTo(w * 0.22f, h * 0.36f, w * 0.34f, h * 0.30f, w * 0.44f, h * 0.33f)
            lineTo(w * 0.60f, h * 0.33f)
            cubicTo(w * 0.72f, h * 0.26f, w * 0.84f, h * 0.36f, w * 0.88f, h * 0.50f)
            lineTo(w * 0.88f, h * 0.60f)
            cubicTo(w * 0.70f, h * 0.68f, w * 0.32f, h * 0.68f, w * 0.14f, h * 0.60f)
            close()
        }
        drawPath(body, Color(0xFFE6EBF0))
        val glass = Path().apply {
            moveTo(w * 0.42f, h * 0.36f)
            lineTo(w * 0.58f, h * 0.36f)
            lineTo(w * 0.64f, h * 0.48f)
            lineTo(w * 0.38f, h * 0.48f)
            close()
        }
        drawPath(glass, Color(0xFF8EA4B8))
        drawCircle(Color(0xFF1A1A1A), w * 0.055f, Offset(w * 0.32f, h * 0.60f))
        drawCircle(Color(0xFFC5CCD3), w * 0.028f, Offset(w * 0.32f, h * 0.60f))
        drawCircle(Color(0xFF1A1A1A), w * 0.055f, Offset(w * 0.72f, h * 0.60f))
        drawCircle(Color(0xFFC5CCD3), w * 0.028f, Offset(w * 0.72f, h * 0.60f))
    }
}

@Composable
private fun MusicCard(model: CabinViewModel, modifier: Modifier) {
    val state = model.state
    val track = playlist[state.trackIndex]
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(GemColors.Card))
            .clickable { model.open(com.gemai.demoui.model.Overlay.Music) },
    ) {
        Box(Modifier.at(0f, 0f, 84f, 79f).offset(14.dp, 0.dp).clip(RoundedCornerShape(2.dp)).background(Color(track.color)))
        Text(track.title, color = Color.White, fontSize = 20.sp, lineHeight = 28.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.at(112f, 14f, 400f, 28f))
        Text(track.artist, color = Color(0x66FFFFFF), fontSize = 16.sp, lineHeight = 24.sp, maxLines = 1, modifier = Modifier.at(112f, 42f, 400f, 24f))
        Box(Modifier.at(0f, 79f, 540f, 3f).background(Color(0x33797979))) {
            Box(Modifier.fillMaxSize().then(Modifier.at(0f, 0f, 540f * state.progress.coerceIn(0f, 1f), 3f)).background(Color.White))
        }
        Row(Modifier.at(20f, 82f, 500f, 78f), verticalAlignment = Alignment.CenterVertically) {
            Transport("⏮") { model.skip(-1) }
            Spacer(Modifier.weight(1f))
            Transport(if (state.playing) "⏸" else "▶") { model.togglePlay() }
            Spacer(Modifier.weight(1f))
            Transport("⏭") { model.skip(1) }
        }
    }
}

@Composable
private fun Transport(label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp, 64.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 22.sp)
    }
}

@Composable
private fun TireCard(tires: List<Float>, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(GemColors.Card))) {
        Text("Tire pressure", color = Color.White, fontSize = 16.sp, modifier = Modifier.at(14f, 11f, 200f, 22f))
        Text("Recommended 2.4 bar", color = Color(GemColors.Muted), fontSize = 13.sp, modifier = Modifier.at(14f, 89f, 220f, 19f))
        Canvas(Modifier.at(305f, 18f, 58f, 124f)) {
            drawRoundRect(Color(0xFFD0D5DB), style = Stroke(3f), cornerRadius = CornerRadius(16f, 16f))
        }
        Text("${tires[0]}", color = Color.White, fontSize = 16.sp, modifier = Modifier.at(250f, 36f, 50f, 22f))
        Text("${tires[1]}", color = Color.White, fontSize = 16.sp, modifier = Modifier.at(372f, 36f, 50f, 22f))
        Text("${tires[2]}", color = Color.White, fontSize = 16.sp, modifier = Modifier.at(250f, 105f, 50f, 22f))
        Text("${tires[3]}", color = Color.White, fontSize = 16.sp, modifier = Modifier.at(372f, 105f, 50f, 22f))
    }
}

@Composable
private fun NavigateCard(model: CabinViewModel, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(GemColors.Card))) {
        Box(Modifier.at(0f, 0f, 340f, 82f).clickable { model.searchNav() }, contentAlignment = Alignment.CenterStart) {
            Text("    Navigate", color = Color.White, fontSize = 20.sp, modifier = Modifier.padding(start = 26.dp))
        }
        Box(Modifier.at(18f, 82f, 304f, 1f).background(Color(0x1FFFFFFF)))
        Row(Modifier.at(0f, 83f, 340f, 77f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxSize().clickable { model.goHome() }, contentAlignment = Alignment.Center) {
                Text("Home", color = Color.White, fontSize = 22.sp)
            }
            Box(Modifier.width(1.dp).then(Modifier.size(1.dp, 26.dp)).background(Color(0x1FFFFFFF)))
            Box(Modifier.weight(1f).fillMaxSize().clickable { model.goWork() }, contentAlignment = Alignment.Center) {
                Text("Work", color = Color.White, fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun PageDot(selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(8.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color(0x4DFFFFFF))
            .clickable(onClick = onClick),
    )
}

private fun Modifier.size(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) =
    this.then(androidx.compose.foundation.layout.size(w, h))
