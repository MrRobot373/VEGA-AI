package com.vega.ivi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.ui.theme.V

/** True in JVM screenshot tests: native map / WebView are replaced by static stand-ins. */
val LocalStaticRender = staticCompositionLocalOf { false }

/** Press feedback shared by all tappable surfaces: a quick, small scale-down instead of ripples. */
@Composable
fun Modifier.press(onClick: () -> Unit, enabled: Boolean = true, role: Role = Role.Button): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.95f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, enabled = enabled, role = role, onClick = onClick)
}

@Composable
fun Section(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = V.c.text2, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(V.c.surface).padding(padding), content = content)
}

/** Round icon toggle with a label underneath: the main control in vehicle screens. */
@Composable
fun IconToggle(icon: ImageVector, label: String, active: Boolean, modifier: Modifier = Modifier, sub: String? = null,
               enabled: Boolean = true, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) V.c.accentSoft else V.c.raised, tween(220), label = "bg")
    val fg by animateColorAsState(if (!enabled) V.c.text3 else if (active) V.c.accent else V.c.text, tween(220), label = "fg")
    Column(modifier.width(108.dp).press(onClick, enabled), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(68.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = fg, modifier = Modifier.size(28.dp))
        }
        Text(label, color = if (enabled) V.c.text else V.c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(sub ?: " ", color = V.c.text3, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun ListRow(title: String, modifier: Modifier = Modifier, sub: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = V.c.text, fontSize = 16.sp)
            if (sub != null) Text(sub, color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        trailing()
    }
}

@Composable
fun VSwitch(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium), label = "knob")
    val track by animateColorAsState(if (checked) V.c.accent else V.c.raised, tween(200), label = "track")
    Box(Modifier.width(50.dp).height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (enabled) track else V.c.line)
        .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }) {
        Box(Modifier.offset(x = x, y = 2.dp).size(26.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, sub: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListRow(title, sub = sub, onClick = if (enabled) ({ onChange(!checked) }) else null) { VSwitch(checked, enabled, onChange) }
}

/** Slim slider: 6dp track, white knob. Drag or tap anywhere on the track. */
@Composable
fun VSlider(value: Float, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    val c = V.c
    var widthPx by remember { mutableFloatStateOf(1f) }
    fun valueAt(x: Float) = (range.start + (x / widthPx).coerceIn(0f, 1f) * (range.endInclusive - range.start))
    val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val animFrac by animateFloatAsState(frac, spring(stiffness = Spring.StiffnessHigh), label = "slider")
    Canvas(modifier.fillMaxWidth().height(36.dp)
        .pointerInput(range) { detectTapGestures { onChange(valueAt(it.x)) } }
        .pointerInput(range) { detectDragGestures { ch, _ -> onChange(valueAt(ch.position.x)) } }) {
        widthPx = size.width
        val y = size.height / 2; val h = 6.dp.toPx(); val r = 12.dp.toPx()
        val kx = (size.width * animFrac).coerceIn(r, size.width - r)
        drawRoundRect(c.raised, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(c.accent, Offset(0f, y - h / 2), Size(kx, h), CornerRadius(h / 2))
        drawCircle(Color.Black.copy(alpha = 0.18f), r + 1.5f, Offset(kx, y + 1.5f))
        drawCircle(Color.White, r, Offset(kx, y))
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row { Text(title, color = V.c.text, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(valueText, color = V.c.text2, fontSize = 15.sp) }
        VSlider(value, range, onChange = onChange)
    }
}

/** Segmented control with an animated selection thumb. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val idx = options.indexOfFirst { it.first == selected }
    BoxWithConstraints(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(V.c.raised).padding(4.dp)) {
        val segW = maxWidth / options.size
        val x by animateDpAsState(segW * idx.coerceAtLeast(0), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "seg")
        if (idx >= 0) Box(Modifier.offset(x = x).width(segW).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(V.c.surface))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, (v, label) ->
                Box(Modifier.weight(1f).fillMaxHeight().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSelect(v) },
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (i == idx) V.c.text else V.c.text2, fontSize = 14.sp, fontWeight = if (i == idx) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, big: Boolean = false, sub: String? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Default.KeyboardArrowLeft, "Decrease", onMinus, size = 52.dp, bg = Color.Transparent, tint = V.c.text2)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (big) 128.dp else 76.dp)) {
            Text(value, color = V.c.text, fontSize = if (big) 42.sp else 22.sp, fontWeight = FontWeight.Light, maxLines = 1)
            if (sub != null) Text(sub, color = V.c.text3, fontSize = 12.sp)
        }
        RoundIcon(Icons.Default.KeyboardArrowRight, "Increase", onPlus, size = 52.dp, bg = Color.Transparent, tint = V.c.text2)
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit, size: Dp = 48.dp, tint: Color? = null, bg: Color? = null, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(bg ?: V.c.raised).press(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint ?: V.c.text, modifier = Modifier.size(size * 0.48f))
    }
}

/** Primary is filled accent; secondary is a quiet tonal button. */
@Composable
fun Button(text: String, modifier: Modifier = Modifier, primary: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (primary) V.c.accent else V.c.raised).press(onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Icon(icon, null, tint = if (primary) V.c.onAccent else V.c.text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (primary) V.c.onAccent else V.c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Selectable option for long lists where a segmented control would not fit. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) V.c.accentSoft else V.c.raised, tween(200), label = "chip")
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(bg).press(onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) V.c.accent else V.c.text, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
fun Tag(text: String, color: Color? = null, modifier: Modifier = Modifier) {
    val col = color ?: V.c.text2
    Text(text, color = col, fontSize = 12.sp, modifier = modifier.clip(RoundedCornerShape(6.dp)).background(col.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun RowScope.Fill() = Spacer(Modifier.weight(1f))

@Composable
fun KeyValue(k: String, v: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(k, color = V.c.text2, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(v, color = V.c.text, fontSize = 15.sp)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(V.c.line))

@Composable
fun ColorDot(c: Color, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) V.c.text else Color.Transparent, tween(200), label = "ring")
    Box(Modifier.size(48.dp).border(2.dp, ring, CircleShape).padding(5.dp).clip(CircleShape).background(c).press(onClick))
}

@Composable
fun Empty(title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = V.c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(sub, color = V.c.text2, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun ScreenTitle(title: String, sub: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(bottom = 4.dp)) {
        Text(title, color = V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
        if (sub != null) Text(sub, color = V.c.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
