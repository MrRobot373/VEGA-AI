package com.gemai.demoui.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gemai.demoui.R

/** Colours and sizes from the prototype's tokens.css (design px = dp on the stage). */
object Tok {
    val AppBg = Color(0xFF1A1A1A)
    val Sidebar = Color(0xFF0E0E0E)
    val NavTree = Color(0xFF161616)
    val SettingsPanel = Color(0xFF090909)
    val ControlBar = Color(0xFF000000)
    val NavItemSelected = Color(0xFF6E6E6E)
    val ButtonOpen = Color(0x33FFFFFF)
    val ToastBg = Color(0xE6000000)
    val White = Color(0xFFFFFFFF)
    val HandleIdle = Color(0xFF5A5A5E)
    val DotInactive = Color(0x4DFFFFFF)
    val SwitchOn = Color(0xFF007BE4)
    val Green = Color(0xFF25CB55)
    val Muted = Color(0x66FFFFFF)
    val Secondary = Color(0xFF7F7F7F)
    val Divider = Color(0x33797979)
    val Toolbar = Color(0x99FFFFFF)
}

/** CSS #rrggbbaa → Color. */
fun css(hex: String): Color {
    val h = hex.removePrefix("#")
    val full = when (h.length) {
        3 -> h.map { "$it$it" }.joinToString("") + "ff"
        4 -> h.map { "$it$it" }.joinToString("")
        6 -> h + "ff"
        else -> h
    }
    val v = full.toLong(16)
    return Color(
        red = ((v shr 24) and 0xff).toInt(),
        green = ((v shr 16) and 0xff).toInt(),
        blue = ((v shr 8) and 0xff).toInt(),
        alpha = (v and 0xff).toInt(),
    )
}

@OptIn(ExperimentalTextApi::class)
val Inter = FontFamily(
    listOf(300, 400, 450, 500, 600, 700).map { w ->
        Font(R.font.inter_var, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/**
 * A CSS-like text style: font-size, weight, line-height (px) and letter-spacing (px).
 * Text is centred in its line box exactly like CSS half-leading.
 */
fun ts(
    size: Float,
    color: Color = Tok.White,
    weight: Int = 400,
    lineHeight: Float = size * 1.2f,
    spacing: Float = 0f,
    align: TextAlign = TextAlign.Start,
    tabular: Boolean = true,
) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    color = color,
    lineHeight = lineHeight.sp,
    letterSpacing = spacing.sp,
    textAlign = align,
    fontFeatureSettings = if (tabular) "tnum" else null,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

const val INTER_CONTENT = 1.2109375f

/** Places content at (x, y) design px with an exact size, like `position:absolute`. */
fun Modifier.at(x: Number, y: Number, w: Number, h: Number): Modifier =
    this.offset(x.toFloat().dp, y.toFloat().dp)
        .wrapContentSize(Alignment.TopStart, unbounded = true)
        .requiredSize(w.toFloat().dp, h.toFloat().dp)

fun Modifier.pos(x: Number, y: Number): Modifier = this.offset(x.toFloat().dp, y.toFloat().dp)

/** Text at a position. With [w], the text is laid out in that width (for alignment). */
@Composable
fun Txt(
    text: String,
    x: Number,
    y: Number,
    style: TextStyle,
    w: Number? = null,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val m = Modifier.pos(x, y).let { if (w != null) it.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(w.toFloat().dp) else it.wrapContentSize(Alignment.TopStart, unbounded = true) }
    BasicText(text, m.cssShift(style).then(modifier), style = style, maxLines = maxLines, overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip, softWrap = maxLines != 1 || w == null)
}

/** An image drawn into an exact box (the prototype's <img width height>). */
@Composable
fun Img(
    @DrawableRes res: Int,
    x: Number,
    y: Number,
    w: Number,
    h: Number,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    tint: Color? = null,
    rotate: Float = 0f,
    scale: ContentScale = ContentScale.FillBounds,
) {
    Image(
        painterResource(res), null,
        Modifier.at(x, y, w, h).then(modifier).graphicsLayer { if (rotate != 0f) rotationZ = rotate },
        contentScale = scale, alpha = alpha,
        colorFilter = tint?.let { ColorFilter.tint(it) },
    )
}

/**
 * `.dashboard-button`: no ripple, scales to [pressed] while held (150 ms ease-out).
 * Disabled buttons are drawn at 30 % opacity.
 */
@Composable
fun Modifier.press(
    enabled: Boolean = true,
    pressed: Float = 0.9f,
    disabledAlpha: Float = 0.3f,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (isPressed && enabled) pressed else 1f, tween(150), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (enabled) 1f else disabledAlpha }
        .clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

/** Box that eats taps (for backdrops that close an overlay). */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return this.clickable(source, indication = null, onClick = onClick)
}

@Composable
fun Abs(x: Number, y: Number, w: Number, h: Number, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    Box(Modifier.at(x, y, w, h).then(modifier), content = content)
}

val Float.dpx: androidx.compose.ui.unit.Dp get() = this.dp
val Int.dpx: androidx.compose.ui.unit.Dp get() = this.dp

/** CSS `ease-out` and `ease`. */
val EaseOut = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, 0.58f, 1f)
val EaseCss = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
val EaseOutCubic = androidx.compose.animation.core.Easing { t -> 1 - (1 - t) * (1 - t) * (1 - t) }

/** A horizontal range input of [width] px: reports 0…1 on tap and drag. */
fun Modifier.seekBar(width: Float, onChange: (Float) -> Unit): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        onChange((down.position.x / width).coerceIn(0f, 1f))
        down.consume()
        while (true) {
            val event = awaitPointerEvent()
            val c = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            onChange((c.position.x / width).coerceIn(0f, 1f)); c.consume()
        }
    }
}

@Composable
fun Modifier.press(pressed: Float, onClick: () -> Unit): Modifier = press(enabled = true, pressed = pressed, onClick = onClick)


/**
 * CSS centres the font's content box (1.2109 em for Inter) in the line box even when the line
 * is shorter than it; Android keeps the full ascent. Shift such text back up.
 */
fun Modifier.cssShift(style: TextStyle): Modifier {
    val d = style.fontSize.value * INTER_CONTENT - style.lineHeight.value
    return if (d > 0f) this.offset(0.dp, (-d / 2f).dp) else this
}
