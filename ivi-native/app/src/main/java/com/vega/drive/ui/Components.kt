package com.vega.drive.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Clickable with a subtle press-scale instead of a ripple (reads better on a car screen in sunlight). */
@Composable
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.94f else 1f, tween(90), label = "press")
    return this.scale(k).clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = T.c.card, radius: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(radius)).background(color), content = content)
}

@Composable
fun Label(text: String, size: Int = 16, weight: FontWeight = FontWeight.Normal, color: Color = T.c.text, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(text, style = style(size.sp, weight, color), modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Label(text, 15, FontWeight.Medium, T.c.dim, modifier.padding(bottom = 10.dp))
}

/** Square icon button; [active] fills it with the accent colour. */
@Composable
fun IconTile(
    icon: ImageVector, label: String? = null, active: Boolean = false, size: Dp = 64.dp, activeColor: Color = T.c.accent,
    modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (active) activeColor else T.c.cardHi, label = "tile")
    val fg = if (active) Color.White else if (enabled) T.c.text else T.c.faint
    Column(modifier.press(enabled, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = fg, modifier = Modifier.size(size * 0.42f))
        }
        if (label != null) Label(label, 13, color = T.c.dim, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Wide button with icon and text. */
@Composable
fun Pill(text: String, icon: ImageVector? = null, active: Boolean = false, modifier: Modifier = Modifier, height: Dp = 52.dp, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) T.c.accent else T.c.cardHi, label = "pill")
    Row(
        modifier.height(height).clip(RoundedCornerShape(height / 2)).background(bg).press(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (active) Color.White else T.c.text, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Label(text, 16, FontWeight.Medium, if (active) Color.White else T.c.text)
    }
}

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) T.c.accent else T.c.line, label = "sw")
    val x by animateFloatAsState(if (checked) 1f else 0f, tween(160), label = "swx")
    Box(modifier.size(58.dp, 34.dp).clip(CircleShape).background(track).press { onChange(!checked) }.padding(4.dp)) {
        Box(Modifier.offset(x = 24.dp * x).size(26.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, subtitle: String? = null, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).press { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = T.c.dim, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Label(title, 17)
            if (subtitle != null) Label(subtitle, 14, color = T.c.faint, maxLines = 2)
        }
        Switch(checked, onChange)
    }
}

/** Row of mutually exclusive choices. */
@Composable
fun <V> Segmented(options: List<V>, selected: V, label: (V) -> String, modifier: Modifier = Modifier, height: Dp = 48.dp, onSelect: (V) -> Unit) {
    Row(modifier.height(height).clip(RoundedCornerShape(12.dp)).background(T.c.cardHi).padding(4.dp)) {
        for (o in options) {
            val on = o == selected
            val bg by animateColorAsState(if (on) T.c.card else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(bg).press { onSelect(o) },
                contentAlignment = Alignment.Center,
            ) { Label(label(o), 15, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) T.c.text else T.c.dim) }
        }
    }
}

/** A horizontal slider drawn in the cockpit style: thick track, fill, no thumb. Value 0..1. */
@Composable
fun Bar(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = T.c.accent, height: Dp = 44.dp, content: @Composable RowScope.() -> Unit = {}) {
    val cb by rememberUpdatedState(onChange)
    BoxWithConstraints(
        modifier.height(height).clip(RoundedCornerShape(12.dp)).background(T.c.cardHi)
            .pointerInput(Unit) {
                detectTapGestures { cb((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> change.consume(); cb((change.position.x / size.width).coerceIn(0f, 1f)) }
            },
    ) {
        Box(Modifier.fillMaxHeight().width(maxWidth * value.coerceIn(0f, 1f)).background(color.copy(alpha = 0.85f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun BarRow(title: String, value: Float, valueText: String, color: Color = T.c.accent, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Label(title, 16, modifier = Modifier.weight(1f)); Label(valueText, 16, color = T.c.dim)
        }
        Bar(value, onChange, Modifier.fillMaxWidth(), color, 36.dp)
    }
}

/** Three-step level dots, e.g. seat heating. */
@Composable
fun LevelDots(level: Int, max: Int = 3, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..max) Box(Modifier.size(width = 10.dp, height = 4.dp).clip(CircleShape).background(if (i <= level) color else T.c.line))
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) { Box(modifier.fillMaxWidth().height(1.dp).background(T.c.line)) }

@Composable
fun Chip(text: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(CircleShape).background(if (selected) T.c.accent else T.c.cardHi)
            .border(1.dp, if (selected) Color.Transparent else T.c.line, CircleShape).press(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, 15, FontWeight.Medium, if (selected) Color.White else T.c.text) }
}

/** px -> design units, for values reported by views in pixels. */
@Composable
fun Float.pxToDp(): Dp = with(LocalDensity.current) { this@pxToDp.toDp() }
