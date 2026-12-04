package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun DockButton(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) Color(GemColors.DockActive) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun CarGlyph(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier.size(36.dp)) {
        val w = this.size.width
        val h = this.size.height
        val body = Path().apply {
            moveTo(w * 0.08f, h * 0.62f)
            cubicTo(w * 0.22f, h * 0.28f, w * 0.38f, h * 0.32f, w * 0.46f, h * 0.38f)
            lineTo(w * 0.62f, h * 0.38f)
            cubicTo(w * 0.74f, h * 0.30f, w * 0.86f, h * 0.40f, w * 0.94f, h * 0.58f)
            lineTo(w * 0.94f, h * 0.70f)
            lineTo(w * 0.08f, h * 0.70f)
            close()
        }
        drawPath(body, tint)
        drawCircle(Color(0xFF111111), w * 0.09f, Offset(w * 0.28f, h * 0.72f))
        drawCircle(Color(0xFF111111), w * 0.09f, Offset(w * 0.74f, h * 0.72f))
    }
}

@Composable
fun DefrostGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val w = size.width
        val h = size.height
        drawArc(Color.White, 200f, 140f, false, Offset(w * 0.12f, h * 0.18f), Size(w * 0.76f, h * 0.7f), style = Stroke(w * 0.07f, cap = StrokeCap.Round))
        drawLine(Color.White, Offset(w * 0.5f, h * 0.42f), Offset(w * 0.5f, h * 0.82f), w * 0.07f, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.32f, h * 0.55f), Offset(w * 0.32f, h * 0.82f), w * 0.07f, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.68f, h * 0.55f), Offset(w * 0.68f, h * 0.82f), w * 0.07f, StrokeCap.Round)
    }
}

@Composable
fun HeatGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val w = size.width
        repeat(3) { i ->
            val x = w * (0.22f + i * 0.28f)
            val path = Path().apply {
                moveTo(x, size.height * 0.82f)
                cubicTo(x - w * 0.12f, size.height * 0.55f, x + w * 0.12f, size.height * 0.45f, x, size.height * 0.18f)
            }
            drawPath(path, Color.White, style = Stroke(w * 0.07f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun SeatGlyph(driver: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.38f, h * 0.18f)
            lineTo(w * 0.62f, h * 0.18f)
            quadraticBezierTo(w * 0.78f, h * 0.18f, w * 0.72f, h * 0.48f)
            lineTo(w * 0.82f, h * 0.82f)
            lineTo(w * 0.22f, h * 0.82f)
            lineTo(w * 0.34f, h * 0.48f)
            quadraticBezierTo(w * 0.28f, h * 0.18f, w * 0.38f, h * 0.18f)
            close()
        }
        drawPath(path, Color.White, style = Stroke(w * 0.07f))
        if (!driver) drawCircle(Color.White, w * 0.06f, Offset(w * 0.78f, h * 0.22f))
    }
}

@Composable
fun MusicGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val w = size.width
        drawCircle(Color.White, w * 0.12f, Offset(w * 0.32f, w * 0.72f))
        drawCircle(Color.White, w * 0.12f, Offset(w * 0.68f, w * 0.62f))
        drawLine(Color.White, Offset(w * 0.44f, w * 0.72f), Offset(w * 0.44f, w * 0.22f), w * 0.06f, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.80f, w * 0.62f), Offset(w * 0.80f, w * 0.16f), w * 0.06f, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.44f, w * 0.22f), Offset(w * 0.80f, w * 0.16f), w * 0.06f, StrokeCap.Round)
    }
}

@Composable
fun AppsGlyph(open: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val w = size.width
        if (open) {
            drawLine(Color.White, Offset(w * 0.25f, w * 0.25f), Offset(w * 0.75f, w * 0.75f), w * 0.08f, StrokeCap.Round)
            drawLine(Color.White, Offset(w * 0.75f, w * 0.25f), Offset(w * 0.25f, w * 0.75f), w * 0.08f, StrokeCap.Round)
        } else {
            repeat(3) { r ->
                repeat(3) { c ->
                    drawCircle(Color.White, w * 0.07f, Offset(w * (0.25f + c * 0.25f), w * (0.25f + r * 0.25f)))
                }
            }
        }
    }
}

@Composable
fun FanGlyph(level: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.size(28.dp)) {
        val w = size.width
        repeat(3) { i ->
            val barH = w * (0.35f + i * 0.22f)
            val x = w * (0.18f + i * 0.28f)
            drawRoundRect(
                color = if (i < level) Color.White else Color(0x55FFFFFF),
                topLeft = Offset(x, w - barH),
                size = Size(w * 0.14f, barH),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}

@Composable
fun LockGlyph(locked: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        drawRoundRect(Color.White, Offset(w * 0.18f, w * 0.42f), Size(w * 0.64f, w * 0.46f), CornerRadius(4f, 4f), style = Stroke(w * 0.08f))
        drawArc(
            Color.White,
            200f,
            140f,
            false,
            Offset(w * (if (locked) 0.22f else 0.30f), w * 0.08f),
            Size(w * 0.56f, w * 0.48f),
            style = Stroke(w * 0.08f, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun BluetoothGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val path = Path().apply {
            moveTo(w * 0.42f, w * 0.12f)
            lineTo(w * 0.68f, w * 0.32f)
            lineTo(w * 0.42f, w * 0.50f)
            lineTo(w * 0.68f, w * 0.68f)
            lineTo(w * 0.42f, w * 0.88f)
            lineTo(w * 0.42f, w * 0.12f)
        }
        drawPath(path, Color.White, style = Stroke(w * 0.07f, cap = StrokeCap.Round))
        drawLine(Color.White, Offset(w * 0.22f, w * 0.34f), Offset(w * 0.42f, w * 0.50f), w * 0.07f, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.22f, w * 0.66f), Offset(w * 0.42f, w * 0.50f), w * 0.07f, StrokeCap.Round)
    }
}

@Composable
fun SignalGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        repeat(4) { i ->
            val bar = w * (0.22f + i * 0.16f)
            drawRoundRect(Color.White, Offset(w * (0.08f + i * 0.22f), w - bar), Size(w * 0.12f, bar), CornerRadius(2f, 2f))
        }
    }
}
