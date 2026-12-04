package com.gemai.demoui.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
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

/**
 * The prototype has no web font: Chrome draws it with the static Inter 4.0 faces installed on
 * the system, so the app bundles those same files. CSS weight 450 resolves to Medium there.
 */
/**
 * The prototype has no web font: Chrome draws it with the static Inter 4.0 faces installed on the
 * system, so the app bundles those faces (subset to the characters it uses). It only uses weights
 * 300, 400, 450 and 500; CSS font matching resolves 450 to Medium when only static faces exist.
 */
val Inter = FontFamily(
    Font(R.font.inter_light, FontWeight(300)),
    Font(R.font.inter_regular, FontWeight(400)),
    Font(R.font.inter_medium, FontWeight(450)),
    Font(R.font.inter_medium, FontWeight(500)),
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
    textMotion = androidx.compose.ui.text.style.TextMotion.Animated,
)

const val INTER_CONTENT = 1.2109375f

/** Places content at (x, y) design px with an exact size, like `position:absolute`. */
fun Modifier.at(x: Number, y: Number, w: Number, h: Number): Modifier =
    this.offset(x.toFloat().dp, y.toFloat().dp)
        .wrapContentSize(Alignment.TopStart, unbounded = true)
        .requiredSize(w.toFloat().dp, h.toFloat().dp)

fun Modifier.pos(x: Number, y: Number): Modifier = this.offset(x.toFloat().dp, y.toFloat().dp)

/**
 * The fractional part of the exact (unsnapped) position of the enclosing [Abs] box. Compose rounds
 * every nested offset on its own; Chrome lays out in fractions and snaps the absolute position once.
 * Carrying the remainder down lets boxes snap to the same pixels and text round its baseline the
 * way the browser does.
 */
val LocalFrac = staticCompositionLocalOf { Offset.Zero }

private fun snapPx(v: Float) = kotlin.math.floor(v + .5f)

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
    val pf = LocalFrac.current
    val ax = pf.x + x.toFloat(); val ay = pf.y + y.toFloat()
    val rx = snapPx(ax); val ry = snapPx(ay)
    val m = Modifier.offset(rx.dp, ry.dp)
        .let { if (w != null) it.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(w.toFloat().dp) else it.wrapContentSize(Alignment.TopStart, unbounded = true) }
    CssText(AnnotatedString(text), m.then(modifier), style, maxLines, if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip, maxLines != 1 || w == null, ax - rx, ay - ry)
}

/** Inter's hhea ascender and descender (1984 and 494 of 2048 units). */
private const val INTER_ASCENT = 1984f / 2048f
private const val INTER_DESCENT = 494f / 2048f

/**
 * Where Blink puts the first baseline inside a line box: the font's ascent and descent are rounded
 * to whole pixels and the half-leading is floored.
 */
fun cssBaseline(style: TextStyle): Float {
    val s = style.fontSize.value
    val a = kotlin.math.round(s * INTER_ASCENT); val d = kotlin.math.round(s * INTER_DESCENT)
    return a + kotlin.math.floor((style.lineHeight.value - a - d) / 2f)
}

/**
 * BasicText drawn where the browser draws it: moved to Blink's baseline (Android rounds the font
 * metrics differently), with the letter-spacing half-advance and any sub-pixel offset applied.
 */
@Composable
fun CssText(
    text: AnnotatedString,
    modifier: Modifier,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    dx: Float = 0f,
    dy: Float = 0f,
    dyAt: () -> Float = { 0f },
) {
    var fix by remember { mutableFloatStateOf(0f) }
    val sx = dx - cssSpacingShift(style)
    BasicText(
        text, modifier.drawWithContent { translate(sx, dy + dyAt() + fix) { this@drawWithContent.drawContent() } },
        style = style, maxLines = maxLines, overflow = overflow, softWrap = softWrap,
        onTextLayout = { fix = cssBaseline(style) - it.firstBaseline },
    )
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
    val pf = LocalFrac.current
    val ax = pf.x + x.toFloat(); val ay = pf.y + y.toFloat()
    val rx = snapPx(ax); val ry = snapPx(ay)
    Image(
        painterResource(res), null,
        Modifier.at(rx, ry, snapPx(ax + w.toFloat()) - rx, snapPx(ay + h.toFloat()) - ry).then(modifier).graphicsLayer { if (rotate != 0f) rotationZ = rotate },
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
    val pf = LocalFrac.current
    val ax = pf.x + x.toFloat(); val ay = pf.y + y.toFloat()
    val rx = snapPx(ax); val ry = snapPx(ay)
    CompositionLocalProvider(LocalFrac provides Offset(ax - rx, ay - ry)) {
        Box(Modifier.at(rx, ry, snapPx(ax + w.toFloat()) - rx, snapPx(ay + h.toFloat()) - ry).then(modifier), content = content)
    }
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
    val dx = -cssSpacingShift(style)
    val dy = if (d > 0f) -d / 2f else 0f
    // A draw-time translation keeps the fraction (an offset would round it to whole pixels).
    return if (dx != 0f || dy != 0f) this.drawWithContent { translate(dx, dy) { this@drawWithContent.drawContent() } } else this
}

/**
 * Android splits letter-spacing half before and half after each glyph; CSS adds all of it after.
 * Glyphs therefore sit this far right of where the browser draws them.
 */
fun cssSpacingShift(style: TextStyle): Float {
    val ls = style.letterSpacing
    return when {
        ls.isSp -> ls.value / 2f
        ls.isEm -> ls.value * style.fontSize.value / 2f
        else -> 0f
    }
}

/**
 * CSS `box-shadow: dx dy blur spread color` for [shape]. Drawn only outside the element, like CSS,
 * with a Gaussian of σ = blur / 2. With [inset], draws the inner shadow instead.
 */
fun Modifier.boxShadow(
    shape: androidx.compose.ui.graphics.Shape,
    color: Color,
    dx: Float = 0f,
    dy: Float = 0f,
    blur: Float = 0f,
    spread: Float = 0f,
    inset: Boolean = false,
): Modifier = this.drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val box = outlinePath(outline)
    val sigma = blur / 2f
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgbInt()
        if (sigma > 0.01f) maskFilter = android.graphics.BlurMaskFilter(((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.01f), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas ->
        val c = canvas.nativeCanvas
        c.save()
        if (inset) {
            c.clipPath(box.asAndroidPath())
            // A frame around the box, offset and shrunk by the spread, blurred into the inside.
            val hole = outlinePath(shape.createOutline(androidx.compose.ui.geometry.Size((size.width - 2 * spread).coerceAtLeast(0f), (size.height - 2 * spread).coerceAtLeast(0f)), layoutDirection, this))
            hole.translate(androidx.compose.ui.geometry.Offset(spread + dx, spread + dy))
            val frame = androidx.compose.ui.graphics.Path().apply {
                addRect(androidx.compose.ui.geometry.Rect(-blur * 3 - 100f, -blur * 3 - 100f, size.width + blur * 3 + 100f, size.height + blur * 3 + 100f))
                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                addPath(hole)
            }
            c.drawPath(frame.asAndroidPath(), paint)
        } else {
            c.clipOutPath(box.asAndroidPath())
            val grown = outlinePath(shape.createOutline(androidx.compose.ui.geometry.Size(size.width + 2 * spread, size.height + 2 * spread), layoutDirection, this))
            grown.translate(androidx.compose.ui.geometry.Offset(dx - spread, dy - spread))
            c.drawPath(grown.asAndroidPath(), paint)
        }
        c.restore()
    }
}

private fun outlinePath(o: androidx.compose.ui.graphics.Outline): androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path().apply {
    when (o) {
        is androidx.compose.ui.graphics.Outline.Rectangle -> addRect(o.rect)
        is androidx.compose.ui.graphics.Outline.Rounded -> addRoundRect(o.roundRect)
        is androidx.compose.ui.graphics.Outline.Generic -> addPath(o.path)
    }
}

private fun Color.toArgbInt(): Int = this.toArgb()

/** A blurred disc behind a circle of radius [r] (CSS box-shadow on a round element), clipped to outside it. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.shadowCircle(center: androidx.compose.ui.geometry.Offset, r: Float, color: Color, dy: Float = 0f, blur: Float = 0f, spread: Float = 0f) {
    val sigma = blur / 2f
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        if (sigma > 0.01f) maskFilter = android.graphics.BlurMaskFilter(((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.01f), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas ->
        val c = canvas.nativeCanvas
        c.save()
        c.clipOutPath(android.graphics.Path().apply { addCircle(center.x, center.y, r, android.graphics.Path.Direction.CW) })
        c.drawCircle(center.x, center.y + dy, r + spread, paint)
        c.restore()
    }
}

/**
 * CSS `radial-gradient(ellipse at <px> <py>, ...)` with the default farthest-corner size.
 * [inset] is the element's border width: backgrounds are positioned in the padding box.
 * Colours are interpolated with premultiplied alpha, as CSS does.
 */
fun cssRadial(px: Float, py: Float, vararg stops: Pair<Float, Color>, inset: Float = 0f): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val w = size.width - 2 * inset; val h = size.height - 2 * inset
        val cx = px * w; val cy = py * h
        val k = kotlin.math.sqrt(2f)
        val rx = (k * maxOf(cx, w - cx)).coerceAtLeast(.01f); val ry = (k * maxOf(cy, h - cy)).coerceAtLeast(.01f)
        val (colors, pos) = premultipliedStops(stops)
        return android.graphics.RadialGradient(0f, 0f, 1f, colors, pos, android.graphics.Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply { setScale(rx, ry); postTranslate(inset + cx, inset + cy) })
        }
    }
}

/** CSS `linear-gradient(<deg>deg, ...)`: the gradient line passes through the box centre and its corners. */
fun cssLinear(deg: Float, vararg stops: Pair<Float, Color>, inset: Float = 0f): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val w = size.width - 2 * inset; val h = size.height - 2 * inset
        val r = Math.toRadians(deg.toDouble())
        val dx = kotlin.math.sin(r).toFloat(); val dy = -kotlin.math.cos(r).toFloat()
        val half = (kotlin.math.abs(w * dx) + kotlin.math.abs(h * dy)) / 2f
        val cx = inset + w / 2f; val cy = inset + h / 2f
        val (colors, pos) = premultipliedStops(stops)
        return android.graphics.LinearGradient(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, colors, pos, android.graphics.Shader.TileMode.CLAMP)
    }
}

/** A fully transparent stop takes its neighbour's colour, so the fade does not pass through grey. */
private fun premultipliedStops(stops: Array<out Pair<Float, Color>>): Pair<IntArray, FloatArray> {
    val cs = stops.mapIndexed { i, (_, c) ->
        if (c.alpha > 0f) c else (stops.getOrNull(i - 1)?.second?.takeIf { it.alpha > 0f } ?: stops.getOrNull(i + 1)?.second ?: c).copy(alpha = 0f)
    }
    return cs.map { it.toArgb() }.toIntArray() to stops.map { it.first }.toFloatArray()
}
