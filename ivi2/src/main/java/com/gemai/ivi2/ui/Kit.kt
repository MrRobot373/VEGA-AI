package com.gemai.ivi2.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gemai.ivi2.core.UnitPhone
import com.gemai.ivi2.R
import kotlin.math.ceil
import kotlin.math.min

object C {
    val ink = Color(0xFF0B0C0D); val t = Color(0xFFF3F5F6); val t2 = Color(0xFFA2A9B0); val t3 = Color(0xFF7D858D)
    val panel = Color(0xFF16181A); val key = Color(0xFF212427); val key2 = Color(0xFF3A3F44); val on = Color.White; val onInk = Color(0xFF0D0E0F); val onSoft = Color(0xFF4A5157)
    val cool = Color(0xFF62B4FF); val warm = Color(0xFFFF8F52); val end = Color(0xFFFF4D42); val answer = Color(0xFF2FBF71)
}

private val geist = FontFamily(Font(R.font.geist_light, FontWeight.Light), Font(R.font.geist_regular, FontWeight.Normal), Font(R.font.geist_medium, FontWeight.Medium))
private val anek = FontFamily(Font(R.font.anek_regular, FontWeight.Normal), Font(R.font.anek_medium, FontWeight.Medium))

/** Hindi words in the matching Devanagari face, the rest in the Latin one, also inside one sentence. */
fun styled(text: String): AnnotatedString {
    if (text.none { it in '\u0900'..'\u097F' }) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var i = 0
        while (i < text.length) {
            if (text[i] in '\u0900'..'\u097F') { var j = i; while (j < text.length && (text[j] in '\u0900'..'\u097F' || text[j] == '\u200d' || text[j] == '\u200c')) j++; addStyle(SpanStyle(fontFamily = anek), i, j); i = j } else i++
        }
    }
}

/** Sizes are in the design's own pixels (a 1280 x 720 screen); [Stage] scales them to the unit. */
@Composable
fun T(text: String, size: Float = 17f, color: Color = C.t, weight: Int = 400, modifier: Modifier = Modifier, lines: Int = 1, align: TextAlign = TextAlign.Start, line: Float = 1.25f, tight: Boolean = false, even: Boolean = false) =
    BasicText(styled(text), modifier, style = TextStyle(color = color, fontSize = size.sp, fontFamily = geist, fontWeight = FontWeight(weight), textAlign = align, lineHeight = (size * line).sp,
        letterSpacing = if (tight) (-.03).em else 0.em, fontFeatureSettings = if (even) "tnum" else null), maxLines = lines, overflow = TextOverflow.Ellipsis)

fun fieldStyle(size: Float = 18f) = TextStyle(color = C.t, fontSize = size.sp, fontFamily = geist)

/**
 * With any accessibility service on, Compose describes the whole screen for screen readers after every change, on the
 * thread that draws. While that service is only Gem's own (it reads the unit's phone app, never this one) and nobody has
 * a screen reader on, there is nothing to describe.
 */
@Composable
fun Modifier.quiet(): Modifier {
    if (!UnitPhone.allowed) return this
    val c = LocalContext.current
    val readers = remember(UnitPhone.allowed) { runCatching { c.getSystemService(AccessibilityManager::class.java).getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.resolveInfo?.serviceInfo?.packageName != c.packageName } }.getOrDefault(true) }
    return if (readers) this else clearAndSetSemantics { }
}

/** The design's pixels: 720 of them fill the height of the screen, whatever the unit's own density is. */
@Composable
fun Stage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = BoxWithConstraints(modifier.quiet().fillMaxSize()) {
    val k = min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
    CompositionLocalProvider(LocalDensity provides Density(k, 1f)) { Box(Modifier.fillMaxSize(), content = content) }
}

@Composable
fun Modifier.tap(label: String? = null, onClick: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }
    return clickable(s, indication = null, onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** A button of the panel. White when [on]. */
@Composable
fun Key(onClick: () -> Unit, on: Boolean = false, modifier: Modifier = Modifier, height: Dp = 56.dp, radius: Dp = 16.dp, fill: Color = C.key, pad: Dp = 14.dp, label: String? = null, content: @Composable RowScope.(Color, Color) -> Unit) {
    val s = remember { MutableInteractionSource() }
    val down by s.collectIsPressedAsState()
    Row(modifier.heightIn(min = height).clip(RoundedCornerShape(radius)).background(if (on) C.on else if (down) C.key2 else fill)
        .clickable(s, indication = null, role = Role.Button, onClick = onClick).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier).padding(horizontal = pad),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { content(if (on) C.onInk else C.t, if (on) C.onSoft else C.t2) }
}

/** A button with its name in the middle. */
@Composable
fun Word(text: String, on: Boolean = false, modifier: Modifier = Modifier, height: Dp = 56.dp, fill: Color = C.key, color: Color? = null, size: Float = 16f, weight: Int = 400, onClick: () -> Unit) =
    Key(onClick, on, modifier, height, fill = fill, pad = 6.dp) { a, _ -> T(text, size, color ?: a, weight, Modifier.weight(1f), align = TextAlign.Center) }

/** A button with its name on the left and its state on the right. */
@Composable
fun State(text: String, state: String, on: Boolean, modifier: Modifier = Modifier, height: Dp = 46.dp, onClick: () -> Unit) =
    Key(onClick, on, modifier, height) { a, b -> T(text, 17f, a); T(state, 15f, b) }

@Composable
fun Pill(text: String, on: Boolean = false, fill: Color = C.key, onClick: () -> Unit) = Key(onClick, on, height = 38.dp, radius = 19.dp, pad = 15.dp, fill = fill) { a, _ -> T(text, 16f, a, 500) }

@Composable
fun Round(icon: String, label: String, size: Dp = 58.dp, fill: Color = C.key, color: Color = C.t, glyph: Dp = 24.dp, onClick: () -> Unit) {
    val s = remember { MutableInteractionSource() }
    val down by s.collectIsPressedAsState()
    Box(Modifier.size(size).clip(CircleShape).background(if (down && fill != C.on) C.key2 else fill).clickable(s, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(icon, color, glyph) }
}

@Composable
fun Head(text: String, modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) = Row(modifier.fillMaxWidth().heightIn(min = 38.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    T(text, 22f, weight = 500, modifier = Modifier.weight(1f)); extra()
}

@Composable
fun Line(left: String, right: String = "") = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(left, 16f, C.t2); T(right, 16f, C.t2, even = true) }

/** A row of a list: icon or picture, name, a line under it. */
@Composable
fun Item(title: String, sub: String = "", icon: String? = null, on: Boolean = false, height: Dp = 62.dp, subLines: Int = 1, lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val s = remember { MutableInteractionSource() }
    val down by s.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(16.dp)).background(if (on) C.on else if (down && onClick != null) C.key2 else C.key)
        .then(if (onClick != null) Modifier.clickable(s, null, role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        lead?.invoke()
        if (icon != null) Icon(icon, if (on) C.onSoft else C.t2, 22.dp)
        Column(Modifier.weight(1f)) { T(title, 17f, if (on) C.onInk else C.t); if (sub.isNotEmpty()) T(sub, 15f, if (on) C.onSoft else C.t2, lines = subLines) }
        trail?.invoke()
    }
}

/** Steps (seat heat, fan) or one filled bar ([steps] false). Slide or tap; tapping the only lit step turns it off. */
@Composable
fun Bar(value: Int, max: Int, color: Color = C.on, steps: Boolean = true, height: Dp = 44.dp, label: String = "", min: Int = 0, onChange: (Int) -> Unit) {
    val set by rememberUpdatedState(onChange); val now by rememberUpdatedState(value)
    val touch = Modifier.pointerInput(max, min) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            fun at(x: Float) = ceil(x / size.width * max).toInt().coerceIn(min, max)
            var last = at(d.position.x).let { if (it == now && it == 1 && min == 0) 0 else it }
            set(last)
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                val v = at(c.position.x); if (kotlin.math.abs(c.position.x - d.position.x) > 12 && v != last) { last = v; set(v) }; c.consume()
            }
        }
    }
    val say = Modifier.semantics { contentDescription = "$label $value of $max" }
    if (steps) Row(Modifier.fillMaxWidth().height(height).then(touch).then(say), Arrangement.spacedBy(5.dp)) {
        repeat(max) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(if (it < value) color else C.key)) }
    } else Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(15.dp)).background(C.key).then(touch).then(say)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(value / max.toFloat()).background(Color(0xFFE6EAED)))
    }
}

/** The dark fades that keep words readable over the picture. */
@Composable
fun BoxScope.Shade() {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(.60f to Color(0x000B0C0D), .84f to Color(0xCC0B0C0D), .97f to C.ink))
        .background(Brush.verticalGradient(0f to Color(0xD90B0C0D), .19f to Color(0x000B0C0D)))
        .background(Brush.verticalGradient(.73f to Color(0x000B0C0D), .88f to Color(0xC80B0C0D), .97f to Color(0xF50B0C0D))))
}
