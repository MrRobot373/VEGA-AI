package com.vega.ivi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.ui.theme.V

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = V.c.text3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
        modifier = modifier.padding(top = 18.dp, bottom = 8.dp))
}

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(V.c.surface).padding(padding), content = content)
}

/** Large touch target action tile used across vehicle controls (≥64dp). */
@Composable
fun ControlTile(label: String, icon: ImageVector, active: Boolean, modifier: Modifier = Modifier, sub: String? = null,
                enabled: Boolean = true, onClick: () -> Unit) {
    val bg = if (active) V.c.accent.copy(alpha = 0.16f) else V.c.raised
    val fg = if (!enabled) V.c.text3 else if (active) V.c.accent else V.c.text
    Column(
        modifier.heightIn(min = 88.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .border(BorderStroke(1.dp, if (active) V.c.accent.copy(alpha = 0.6f) else Color.Transparent), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(10.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = V.c.text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, sub: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) V.c.text else V.c.text3, fontSize = 16.sp)
            if (sub != null) Text(sub, color = V.c.text2, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = V.c.accent, checkedThumbColor = V.c.onAccent))
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, steps: Int = 0, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row { Text(title, color = V.c.text, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(valueText, color = V.c.text2, fontSize = 15.sp) }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = V.c.accent, activeTrackColor = V.c.accent, inactiveTrackColor = V.c.raised))
    }
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, big: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Default.Remove, "Decrease", onMinus)
        Text(value, color = V.c.text, fontSize = if (big) 34.sp else 22.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(horizontal = 14.dp))
        RoundIcon(Icons.Default.Add, "Increase", onPlus)
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit, size: Dp = 48.dp, tint: Color? = null, bg: Color? = null, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(bg ?: V.c.raised).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint ?: V.c.text, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp))
        .background(if (selected) V.c.accent else V.c.raised).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) V.c.onAccent else V.c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Badge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun RowScope.Fill() = Spacer(Modifier.weight(1f))

@Composable
fun KeyValue(k: String, v: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(k, color = V.c.text2, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(v, color = V.c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(V.c.line))

@Composable
fun ColorDot(c: Color, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(c)
        .border(3.dp, if (selected) V.c.text else Color.Transparent, CircleShape).clickable(onClick = onClick))
}

@Composable
fun Empty(title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = V.c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(sub, color = V.c.text2, fontSize = 14.sp)
    }
}

fun Modifier.w(dp: Int) = this.width(dp.dp)

/** True in JVM screenshot tests: native map / WebView are replaced by static stand-ins. */
val LocalStaticRender = androidx.compose.runtime.staticCompositionLocalOf { false }
