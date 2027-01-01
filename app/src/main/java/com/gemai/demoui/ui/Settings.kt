package com.gemai.demoui.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.FieldKind
import com.gemai.demoui.model.SettingField
import com.gemai.demoui.model.pageDescriptions
import com.gemai.demoui.model.pageNames
import com.gemai.demoui.model.settingsSections
import kotlin.math.roundToInt

private val Fg = css("#e7e9ed")
private val navIcons = listOf(
    R.drawable.ic_quick_controls, R.drawable.ic_steering_wheel_small, R.drawable.ic_lights, R.drawable.ic_lock,
    R.drawable.ic_display, R.drawable.ic_car_icon_small, R.drawable.ic_safety_and_security, R.drawable.ic_service,
    R.drawable.ic_seat1, R.drawable.ic_defrost, R.drawable.ic_power, R.drawable.ic_adjustments,
)

/**
 * Exact CSS layout for the settings page. Chrome stacks blocks at fractional offsets (43.2, 28.5,
 * 27.6 … px) and snaps each box once; Compose rounds every child, so a page drifts by a pixel or two.
 * [VFlow] and [HRow] carry the exact heights and hand each child the sub-pixel part of its position.
 */
private class Exact { var h = Float.NaN; var fy by androidx.compose.runtime.mutableFloatStateOf(0f) }

private class ExactParent(val e: Exact) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = e
}

private fun exactHeight(m: Measurable, p: Placeable) = (m.parentData as? Exact)?.h?.takeIf { !it.isNaN() } ?: p.height.toFloat()

/** Blink stores lengths in 1/64 px LayoutUnits. */
private fun layoutUnit(v: Float) = kotlin.math.floor(v * 64f) / 64f

private fun snapY(y: Float) = kotlin.math.floor(y + .5f)

/** A block-flow column: children stack at exact offsets after [top] padding. */
@Composable
private fun VFlow(modifier: Modifier = Modifier, top: Float = 0f, bottom: Float = 0f, fill: Boolean = true, content: @Composable () -> Unit) {
    val exact = remember { Exact() }
    Layout(content, modifier.then(ExactParent(exact))) { ms, c ->
        val cc = c.copy(minWidth = if (fill && c.hasBoundedWidth) c.maxWidth else 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val ps = ms.map { it.measure(cc) }
        val hs = ms.mapIndexed { i, m -> exactHeight(m, ps[i]) }
        val total = top + hs.sum() + bottom
        exact.h = total
        val w = if (fill && c.hasBoundedWidth) c.maxWidth else ps.maxOfOrNull { it.width } ?: 0
        layout(maxOf(w, c.minWidth), maxOf(c.minHeight, total.roundToInt())) {
            var y = exact.fy + top
            ps.forEachIndexed { i, p ->
                val ry = snapY(y)
                (ms[i].parentData as? Exact)?.fy = y - ry
                p.place(0, ry.toInt())
                y += hs[i]
            }
        }
    }
}

/** A flex row: the first child takes the remaining width; [center] aligns children vertically. */
@Composable
private fun HRow(modifier: Modifier = Modifier, gap: Float = 0f, center: Boolean = true, top: Float = 0f, bottom: Float = 0f, flex: Boolean = true, equal: Boolean = false, height: Float = Float.NaN, minHeight: Float = 0f, flexIndex: Int = 0, content: @Composable () -> Unit) {
    val exact = remember { Exact() }
    Layout(content, modifier.then(ExactParent(exact))) { ms, c ->
        val g = gap.roundToInt()
        // equal: flex:1 columns at fractional offsets, edges snapped like Chrome.
        val cw = (c.maxWidth - gap * (ms.size - 1)) / ms.size.coerceAtLeast(1)
        val xs = ms.indices.map { snapY(it * (cw + gap)).toInt() }
        val ps = if (equal) ms.indices.map { ms[it].measure(Constraints.fixedWidth(snapY(it * (cw + gap) + cw).toInt() - xs[it])) } else {
            val fi = flexIndex.coerceIn(0, maxOf(0, ms.lastIndex))
            val rest = ms.mapIndexed { i, mm -> if (i == fi) null else mm.measure(Constraints(maxWidth = c.maxWidth)) }
            val flexW = maxOf(0, c.maxWidth - rest.sumOf { it?.width ?: 0 } - g * (ms.size - 1))
            rest.mapIndexed { i, p -> p ?: ms[i].measure(if (flex) Constraints.fixedWidth(flexW) else Constraints(maxWidth = flexW)) }
        }
        val w = if (flex || equal) c.maxWidth else ps.sumOf { it.width } + g * (ms.size - 1)
        val hs = ms.mapIndexed { i, m -> exactHeight(m, ps[i]) }
        val inner = if (height.isNaN()) maxOf(hs.maxOrNull() ?: 0f, minHeight - top - bottom) else height - top - bottom
        exact.h = top + inner + bottom
        layout(maxOf(w, c.minWidth), exact.h.roundToInt()) {
            var x = 0
            ps.forEachIndexed { i, p ->
                val y = exact.fy + top + if (center) (inner - hs[i]) / 2f else 0f
                val ry = snapY(y)
                (ms[i].parentData as? Exact)?.fy = y - ry
                p.place(if (equal) xs[i] else x, ry.toInt()); x += p.width + g
            }
        }
    }
}

/** Text in normal flow (CSS line box = [style] line height). */
@Composable
private fun T(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val e = remember { Exact() }
    CssText(AnnotatedString(text), Modifier.then(ExactParent(e)).then(modifier).cssLines(style, e), style, maxLines, dyAt = { e.fy })
}

/** Report the CSS line-box height (exactly to a flow, rounded to Compose). */
private fun Modifier.cssLines(style: TextStyle, e: Exact? = null): Modifier = this.layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val lh = style.lineHeight.value
    val lines = maxOf(1, (p.height / lh).roundToInt())
    e?.h = layoutUnit(lines * lh)
    layout(p.width, (lines * lh).roundToInt()) { p.place(0, 0) }
}

private fun st(size: Float, color: Color = Fg, weight: Int = 400, lineHeight: Float = size * 1.2f, spacing: Float = 0f, align: TextAlign = TextAlign.Start) =
    ts(size, color, weight, lineHeight, spacing, align, tabular = true)

private fun Modifier.cssPadding(top: Float, right: Float, bottom: Float, left: Float) =
    this.padding(start = left.dp, top = top.dp, end = right.dp, bottom = bottom.dp)

@Composable
private fun Modifier.button(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return this.clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

// ---------------------------------------------------------------- Settings.tsx

/** C zone, top 70: the 1340-wide settings sheet slides up from the bottom of a [width]-wide window. */
@Composable
fun SettingsPanel(m: Cockpit, viz: Float, width: Float) {
    if (width <= .5f) return
    val t = drawerProgress(m.settingsOpen)
    if (t <= 0f) return
    val st = LocalStage.current
    Abs(viz, 70, width, st.stageH - 70, Modifier.clip(RoundedCornerShape(0))) {
        // On a wider or taller screen the 1340 × 1010 sheet stays centred in the map zone and on the bottom edge.
        Box(Modifier.at((st.mapW - 1340f) / 2f, st.dy, 1340, 1010).graphicsLayer { translationY = 1010f * (1f - t) }) {
            NavTree(m)
            Box(Modifier.at(460, 0, 880, 1010).background(Tok.SettingsPanel)) { Workspace(m) }
            // .vehicle-settings-close
            Abs(1276, 16, 48, 48, Modifier.press(pressed = .92f) { m.settingsOpen = false }.clip(CircleShape).background(css("#ffffff0c"))) {
                Canvas(Modifier.at(12, 12, 24, 24)) {
                    scale(1f, 1f, Offset.Zero) { drawPath(svg("m6 6 12 12M18 6 6 18"), css("#aeb4bc"), style = Stroke(1.8f, cap = StrokeCap.Round)) }
                }
            }
            Box(Modifier.at(0, 0, 1340, 1010)) {
                if (m.settingsMessage.isNotEmpty() && m.settingsOpen) {
                    Box(Modifier.align(Alignment.BottomEnd).padding(end = 90.dp, bottom = 28.dp).widthIn(max = 700.dp)
                        .boxShadow(RoundedCornerShape(14f.dpx), css("#0005"), dy = 8f, blur = 25f)
                        .clip(RoundedCornerShape(14f.dpx)).background(css("#292f37")).border(1.dp, css("#ffffff1a"), RoundedCornerShape(14f.dpx))
                        .padding(horizontal = 29.dp, vertical = 20.dp)) {
                        T(m.settingsMessage, st(21f))
                    }
                }
                val dialog = m.settingsDialog
                if (dialog != null && m.settingsOpen) key(dialog.id, dialog.key?.id) { SettingsDialog(m) }
            }
        }
    }
}

@Composable
private fun NavTree(m: Cockpit) {
    Box(Modifier.at(0, 0, 460, 1010).background(Tok.NavTree).verticalScroll(rememberScrollState())) {
      Box(Modifier.requiredSize(460.dp, (60 + pageNames.size * 88 + 20).dp)) {
        pageNames.forEachIndexed { i, label ->
            val selected = i == m.settingsPage
            val a by animateFloatAsState(if (selected) 1f else .4f, tween(150), label = "tab")
            Abs(50, 60 + i * 88, 360, 68, Modifier.alpha(a).clip(RoundedCornerShape(10f.dpx))
                .then(if (selected) Modifier.background(Tok.NavItemSelected) else Modifier)
                .button { m.settingsPage = i }) {
                if (i < 9) Img(navIcons[i], 30, 9, 50, 50)
                else androidx.compose.foundation.Canvas(Modifier.at(30, 9, 50, 50)) { navGlyph(label, androidx.compose.ui.graphics.Color.White) }
                Txt(label, 100, 20.5, ts(18f, lineHeight = 27f, tabular = false))
            }
        }
      }
    }
}

// ---------------------------------------------------------------- SettingsWorkspace.tsx

@Composable
private fun Workspace(m: Cockpit) {
    val page = pageNames[m.settingsPage]
    Box(Modifier.fillMaxSize().background(css("#08090b"))) {
        key(page) {
            VFlow(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 78.dp), top = 54f, bottom = 42f) {
                // header.vehicle-settings-heading
                HRow(center = false) {
                    VFlow {
                        T(page, st(36f, weight = 500, lineHeight = 43.2f, spacing = 1f))
                        Spacer(Modifier.height(12.dp))
                        T(if (page == "Energy" && !m.spec.electric) "Fuel level and range" else pageDescriptions[page] ?: "", st(19f, css("#7c838d"), lineHeight = 28.5f))
                    }
                    Box(Modifier.border(1.dp, css("#383c43"), RoundedCornerShape(9f.dpx)).padding(horizontal = 13.dp, vertical = 8.dp)) {
                        T("P", st(20f, css("#a8afb9"), lineHeight = 24f))
                    }
                }
                val preview = hasPreview(page)
                Spacer(Modifier.height(if (preview) 34.dp else 0.dp))
                if (preview) Preview(m, page)
                if (page == "Locks") Keys(m)
                com.gemai.demoui.model.sectionsFor(page, m.spec.electric).forEach { section ->
                    Spacer(Modifier.height(36.dp))
                    T(section.title, st(23f, css("#a3abb5"), 500, 27.6f))
                    Spacer(Modifier.height(12.dp))
                    section.fields.forEachIndexed { i, f -> Field(m, f, last = i == section.fields.lastIndex) }
                }
                if (page == "Service") Credits(m)
                if (page == "CAN bus") CanBus(m)
                // footer.settings-page-footer
                Spacer(Modifier.height(35.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(css("#ffffff0a")))
                Spacer(Modifier.height(25.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T(m.profile.name, st(14f, css("#4e5966"), lineHeight = 16.8f, spacing = 2f))
                    T("Settings saved automatically", st(14f, css("#4e5966"), lineHeight = 16.8f))
                }
            }
        }
    }
}

private fun hasPreview(page: String) = page in listOf("Autopilot", "Display", "Dynamics", "Safety", "Lights", "Service")

@Composable
private fun Field(m: Cockpit, field: SettingField, last: Boolean) {
    val id = field.id
    val wash = m.flag("washMode")
    val value: Any? = if (wash && id == "wipers") "Off" else if (wash && id == "walkAway") false else m.pref(id)
    val disabled = (id == "acceleration" && m.flag("speedLimit")) ||
        (id in listOf("wipers", "walkAway") && wash) ||
        (field.requires != null && !m.flag(field.requires)) ||
        (id in listOf("frontFog", "rearFog") && m.pref("headlights") in listOf("Off", "Parking")) ||
        (id == "securityAlarm" && m.flag("sentry"))
    val extra = if (id == "securityAlarm" && m.flag("sentry")) "Sentry Mode is managing the parking alarm." else field.description
    val bottom = if (last) Modifier else Modifier.drawBehind { drawRect(css("#ffffff0b"), Offset(0f, size.height - 1f), Size(size.width, 1f)) }

    if (field.kind == FieldKind.Action) {
        val status = m.actionStatus(id) ?: when (id) {
            "glovebox" -> if (m.flag("glovebox")) "Open" else "Closed"
            "drivePin", "glovePin" -> if (m.flag(id)) "Set" else "Not set"
            "wheels" -> (m.pref("wheels") as? String) ?: "18-inch Aero"
            "washMode", "towing" -> if (m.flag(id)) "On" else "Off"
            "cameraCalibration" -> if (m.flag("cameraCalibration")) "Waiting for a drive" else "Calibrated"
            else -> ""
        }
        HRow(Modifier.fillMaxWidth().then(bottom).button { m.settingAction(id, field.label) }, gap = 22f, top = 25f, bottom = if (last) 25f else 26f) {
            Labels(field.label, extra)
            HRow(gap = 22f, flex = false) {
                if (status.isNotEmpty()) T(status, st(18f, css("#8d98a5"), lineHeight = 21.6f, align = TextAlign.End))
                T("›", st(32f, css("#6d7782"), 300, 38.4f))
            }
        }
        return
    }
    if (field.kind == FieldKind.Info) {
        HRow(Modifier.fillMaxWidth().then(bottom), gap = 22f, top = 25f, bottom = if (last) 25f else 26f) {
            Labels(field.label, extra)
            T(m.info(id), st(21f, css("#d9e0e7"), lineHeight = 26f, align = TextAlign.End))
        }
        return
    }
    VFlow(Modifier.fillMaxWidth().then(bottom), top = 22f, bottom = if (last) 22f else 23f) {
        HRow(Modifier.fillMaxWidth(), gap = 24f) {
            Labels(field.label, extra, if (disabled) Modifier.alpha(.45f) else Modifier)
            when (field.kind) {
                FieldKind.Toggle -> Toggle(value == true, !disabled) { m.changeSetting(id, value != true) }
                // <output>: a baseline-aligned flex row. The number's baseline is 25 px into its 32.4 px
                // line and the unit's 19 px into its 27.2 px line, so the unit box starts 6 px lower.
                FieldKind.Range -> Row(verticalAlignment = Alignment.Top) {
                    val v = (value as? Number)?.toFloat() ?: field.min
                    T(v.roundToInt().toString(), ts(27f, css("#dde3e9"), lineHeight = 32.4f, tabular = true))
                    Spacer(Modifier.width(8.dp))
                    T(field.unit, st(17f, css("#7d8590"), lineHeight = 27.2f), Modifier.padding(top = 6.dp))
                }
                else -> {}
            }
        }
        when (field.kind) {
            FieldKind.Select -> {
                Spacer(Modifier.height(18.dp))
                Segments(field.options, value as? String, !disabled) { m.changeSetting(id, it) }
            }
            FieldKind.Range -> {
                Spacer(Modifier.height(28.dp))
                RangeInput(((value as? Number)?.toFloat() ?: field.min), field.min, field.max, !disabled) { m.changeSetting(id, it) }
                Spacer(Modifier.height(12.dp))
            }
            else -> {}
        }
    }
}

@Composable
private fun Labels(label: String, extra: String?, modifier: Modifier = Modifier) {
    VFlow(modifier) {
        T(label, st(25f, lineHeight = 35f))
        if (!extra.isNullOrEmpty()) {
            Spacer(Modifier.height(7.dp))
            T(extra, st(18f, css("#7d8590"), lineHeight = 28.8f))
        }
    }
}

@Composable
private fun Toggle(on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val x by animateFloatAsState(if (on) 44f else 0f, tween(150), label = "knob")
    Box(Modifier.requiredSize(88.dp, 44.dp).alpha(if (enabled) 1f else .3f).clip(RoundedCornerShape(24f.dpx))
        .background(if (on) css("#aebbc8") else css("#30343b")).button(enabled, onClick)) {
        Canvas(Modifier.size(88.dp, 44.dp)) {
            val c = Offset(22f + x, 22f)
            if (on) shadowCircle(c, 17f, css("#0004"), dy = 1f, blur = 4f)
            drawCircle(if (on) css("#f4f6f8") else css("#8c929a"), 17f, c)
        }
    }
}

@Composable
private fun Segments(options: List<String>, value: String?, enabled: Boolean, onSelect: (String) -> Unit) {
    HRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(14f.dpx)).background(css("#1b1d22")).padding(horizontal = 5.dp), gap = 5f, top = 5f, bottom = 5f, equal = true) {
        options.forEach { option ->
            val on = value == option
            HRow(Modifier.alpha(if (enabled) 1f else .3f)
                .then(if (on) Modifier.boxShadow(RoundedCornerShape(10f.dpx), css("#0003"), dy = 1f, blur = 4f) else Modifier)
                .clip(RoundedCornerShape(10f.dpx))
                .then(if (on) Modifier.background(css("#62676f")) else Modifier)
                .button(enabled) { onSelect(option) }
                .padding(horizontal = 6.dp), top = 10f, bottom = 10f, minHeight = 56f) {
                T(option, st(21f, if (on) Color.White else css("#9098a3"), lineHeight = 27.3f, align = TextAlign.Center))
            }
        }
    }
}

private fun Modifier.fillMaxHeightCompat() = this.then(Modifier.fillMaxHeight())

/** input[type=range]: 12 px track, 26 px thumb travelling 13…w−13. */
@Composable
private fun RangeInput(value: Float, min: Float, max: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp).alpha(if (enabled) 1f else .3f)) {
        val w = constraints.maxWidth.toFloat()
        Canvas(Modifier.fillMaxSize().pointerInput(enabled, min, max) {
            if (!enabled) return@pointerInput
            fun set(x: Float) {
                val f = ((x - 13f) / (w - 26f)).coerceIn(0f, 1f)
                onChange((min + f * (max - min)).roundToInt().toFloat())
            }
            awaitEachGesture {
                val d = awaitFirstDown(); set(d.position.x); d.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    if (!c.pressed) break
                    set(c.position.x); c.consume()
                }
            }
        }) {
            drawRoundRect(css("#2a2e35"), cornerRadius = CornerRadius(7f))
            drawRoundRect(css("#adb9c7"), size = Size(w * frac, 12f), cornerRadius = CornerRadius(7f))
            // The track's gradient is hard-edged at the fill; square off the fill end.
            if (frac in .01f..0.99f) drawRect(css("#adb9c7"), Offset(w * frac - 7f, 0f), Size(7f, 12f))
            val c = Offset(13f + frac * (w - 26f), 6f)
            drawCircle(css("#ffffff08"), 18f, c)
            drawCircle(css("#d3dce5"), 13f, c)
            drawCircle(css("#e4e9ef"), 10f, c)
        }
    }
}

// ---------------------------------------------------------------- SettingsPreview

@Composable
private fun Preview(m: Cockpit, page: String) {
    when (page) {
        "Autopilot" -> Hero("AUTOPILOT", m.pref("autopilot").toString(), "Following distance: ${num(m.pref("followDistance"))}", 330f, 200f) {
            drawPath(svg("m120 0-110 200h310L210 0"), Brush.verticalGradient(listOf(css("#24364700"), css("#354d62a6")), 0f, 200f))
            drawPath(svg("m120 0-80 200M210 0l80 200"), if (m.pref("autopilot") == "Autosteer") css("#a3d5ff") else css("#768594"), style = Stroke(3f))
            drawLine(css("#8b9ca9"), Offset(165f, 0f), Offset(165f, 200f), 1f, alpha = .35f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 18f)))
            drawRoundRect(css("#c0c5cd"), Offset(143f, 106f), Size(44f, 76f), CornerRadius(15f))
            drawPath(svg("m150 123 30 0 3 24h-36z"), css("#27323b"))
            drawRoundRect(css("#555f69"), Offset(153f, 40f), Size(24f, 38f), CornerRadius(8f))
        }
        "Dynamics" -> Hero("DRIVING", "${m.pref("acceleration")} acceleration", "${m.pref("steeringWeight")} steering · ${m.pref("stoppingMode")} stopping", 320f, 170f) {
            drawPath(svg("M10 140h300M10 140V15"), css("#48515b"), style = Stroke(1f))
            drawPath(svg(if (m.pref("acceleration") == "Chill") "M10 138C120 138 140 65 305 20" else "M10 138C65 125 100 32 305 20"), css("#bccddb"), style = Stroke(3f))
            drawPath(svg("M10 85h300M10 35h300"), css("#ffffff09"), style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f))))
        }
        "Lights" -> Hero("LIGHTING", "${m.pref("headlights")} lighting", "Exterior lighting settings", 320f, 160f) {
            val p = svg("M230 30c-35 0-55 25-55 50s20 50 55 50V30Z")
            drawPath(p, css("#ffffff08")); drawPath(p, css("#c0c6cd"), style = Stroke(3f))
            val hl = m.pref("headlights")
            for (y in listOf(40f, 60f, 80f, 100f, 120f)) drawLine(if (hl == "Off") css("#303740") else css("#d1e8f7"), Offset(155f, y), Offset(30f, y + 15f), 3f, alpha = if (hl == "Parking") .3f else 1f)
        }
        "Display" -> DisplayPreview(m)
        "Safety" -> HRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(18f.dpx)).background(css("#14181e")).padding(horizontal = 28.dp), top = 28f, bottom = 28f, equal = true) {
            StatusItem("Sentry Mode", if (m.flag("sentry")) "On" else "Off", m.flag("sentry"))
            StatusItem("Dashcam", m.pref("dashcam").toString(), m.pref("dashcam") != "Off")
        }
        "Service" -> Tires(m)
    }
}

private fun num(v: Any?) = when (v) { is Float -> if (v % 1f == 0f) v.toInt().toString() else v.toString(); null -> ""; else -> v.toString() }

@Composable
private fun Hero(eyebrow: String, title: String, text: String, vw: Float, vh: Float, art: DrawScope.() -> Unit) {
    val shape = RoundedCornerShape(20f.dpx)
    HRow(Modifier.fillMaxWidth().clip(shape)
        .background(cssLinear(110f, 0f to css("#181d24"), 1f to css("#0d1015"), inset = 1f))
        .border(1.dp, css("#ffffff09"), shape).padding(horizontal = 31.dp), top = 29f, bottom = 29f, height = 208f) {
        VFlow {
            // Inline in a 24 px line box: the block's 20 px / 1.2 strut puts the baseline 19 px down.
            VFlow(top = 7f, bottom = 1.4f) { T(eyebrow, st(13f, css("#667684"), spacing = 3f, lineHeight = 15.6f)) }
            Spacer(Modifier.height(16.dp))
            T(title, st(28f, lineHeight = 33.6f), maxLines = 2)
            Spacer(Modifier.height(10.dp))
            T(text, st(17f, css("#929daa"), lineHeight = 23.8f))
        }
        Canvas(Modifier.requiredSize(300.dp, 190.dp)) {
            val k = minOf(300f / vw, 190f / vh)
            translate((300f - vw * k) / 2f, (190f - vh * k) / 2f) { scale(k, k, Offset.Zero) { art() } }
        }
    }
}

@Composable
private fun StatusItem(label: String, value: String, active: Boolean) {
    HRow(gap = 15f, flex = false) {
        Canvas(Modifier.size(8.dp)) {
            if (active) drawCircle(css("#9ebed322"), 9f)
            drawCircle(if (active) css("#96b6ca") else css("#46505a"), 4f)
        }
        VFlow {
            T(label, st(18f, css("#828d99"), lineHeight = 21.6f))
            Spacer(Modifier.height(8.dp))
            T(value, st(23f, css("#d9e0e7"), lineHeight = 27.6f))
        }
    }
}

@Composable
private fun DisplayPreview(m: Cockpit) {
    val light = m.pref("appearance") == "Light"
    val warm = m.flag("reduceBlue")
    val bright = .5f + ((m.pref("brightness") as? Number)?.toFloat() ?: 80f) / 200f
    val shape = RoundedCornerShape(20f.dpx)
    val bg: Brush = when {
        warm -> cssLinear(125f, 0f to css("#28231e"), 1f to css("#46372c"), inset = 1f)
        light -> cssLinear(125f, 0f to css("#e8edf2"), 1f to css("#a9b9c9"), inset = 1f)
        else -> cssRadial(.8f, 1f, 0f to css("#273f56"), .8f to css("#0d141e"), inset = 1f)
    }
    val fg = when { warm -> css("#e2cdb6"); light -> css("#28313b"); else -> css("#cad3de") }
    VFlow(Modifier.fillMaxWidth().clip(shape).background(bg).border(1.dp, css("#ffffff12"), shape)
        .drawWithContent { drawContent(); if (bright < 1f) drawRect(Color.Black.copy(alpha = 1f - bright)) }
        .padding(horizontal = 35.dp), top = 25f, bottom = 25f) {
        // The span sits in a 24 px anonymous line box (body font 20 px / 1.2), 4 px below its top.
        VFlow(top = 5f, bottom = 1f) { T("Display preview", st(15f, css("#8295a8"), lineHeight = 18f)) }
        Spacer(Modifier.height(16.dp))
        val large = m.pref("textSize") == "Large"
        val clockSize = if (large) 63f else 52f
        val h24 = m.pref("timeFormat") == "24-hour"
        val clock = if (h24) "22:21" else "10:21"
        val clockStyle = st(clockSize, fg, 300, clockSize * 1.2f, -1f)
        val pmStyle = st(17f, fg, 300, 20.4f, -1f)
        // The row advances by the clock's whole-pixel width; CSS places <small> at its exact width.
        val tm = rememberTextMeasurer()
        val exact = remember(clock, clockSize) { tm.measure(clock, clockStyle).let { it.getLineRight(0) - it.getLineLeft(0) } }
        val gap = 15f + exact - kotlin.math.ceil(exact)
        HRow(center = false, flex = false) {
            T(clock, clockStyle)
            // Baseline-aligned: the <small> line box starts at the difference of the two baselines.
            if (!h24) VFlow(top = cssBaseline(clockStyle) - cssBaseline(pmStyle), fill = false) {
                T("PM", pmStyle, Modifier.padding(start = 15.dp).drawWithContent { translate(gap - 15f, 0f) { this@drawWithContent.drawContent() } })
            }
        }
        Spacer(Modifier.height(16.dp))
        HRow(gap = 22f, flex = false) {
            T(if (m.pref("temperatureUnit") == "°F") "63 °F" else "17 °C", st(17f, fg, lineHeight = 20.4f))
            Box(Modifier.size(1.dp, 16.dp).background(fg.copy(alpha = .3f)))
            T(if (m.pref("energyDisplay") == "Percentage") "100%" else if (m.pref("distanceUnit") == "Miles") "272 mi" else "438 km", st(17f, fg, lineHeight = 20.4f))
        }
    }
}

@Composable
private fun Tires(m: Cockpit) {
    val psi = m.pref("pressureUnit") == "PSI"
    VFlow(Modifier.fillMaxWidth().clip(RoundedCornerShape(20f.dpx)).background(css("#12161c")).padding(horizontal = 30.dp), top = 26f, bottom = 26f) {
        HRow(center = false) {
            T("Tire pressure", st(22f, lineHeight = 26.4f))
            T("Demo readings · ${if (psi) "PSI" else "BAR"}", st(15f, css("#74818f"), lineHeight = 18f))
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().height(190.dp)) {
            Image(painterResource(R.drawable.veh_tire_car), null, Modifier.align(Alignment.Center).size((190f * 58f / 124f).dp, 190.dp), contentScale = ContentScale.FillBounds)
            listOf(43, 44, 44, 44).forEachIndexed { i, p ->
                val align = listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)[i]
                Column(Modifier.align(align).padding(start = if (i % 2 == 0) 65.dp else 0.dp, end = if (i % 2 == 1) 65.dp else 0.dp, top = if (i < 2) 12.dp else 0.dp, bottom = if (i >= 2) 12.dp else 0.dp).width(110.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    T(listOf("Front left", "Front right", "Rear left", "Rear right")[i], st(16f, css("#758391"), lineHeight = 19.2f, align = TextAlign.Center))
                    Spacer(Modifier.height(6.dp))
                    T(if (psi) "$p" else String.format(java.util.Locale.US, "%.1f", p / 14.5038f), st(30f, lineHeight = 36f, align = TextAlign.Center))
                }
            }
        }
    }
}

@Composable
private fun Keys(m: Cockpit) = VFlow(Modifier.fillMaxWidth(), top = 36f) {
    HRow {
        VFlow(bottom = 12f) { T("Keys", st(23f, css("#a3abb5"), 500, 27.6f)) }
        VFlow(Modifier.button { m.settingAction("addKey", "Add key") }, top = 10f, bottom = 16f, fill = false) { T("＋ Add", st(19f, css("#b5c5d4"), lineHeight = 22.8f)) }
    }
    VFlow(Modifier.fillMaxWidth().border(1.dp, css("#ffffff0d"), RoundedCornerShape(18f.dpx)).padding(horizontal = 23.dp), top = 1f, bottom = 1f) {
        m.keys.forEachIndexed { i, k ->
            val divider = i < m.keys.lastIndex
            HRow(Modifier.fillMaxWidth().then(if (divider) Modifier.drawBehind { drawRect(css("#ffffff0b"), Offset(0f, size.height - 1f), Size(size.width, 1f)) } else Modifier)
                .button { m.settingsDialog = com.gemai.demoui.model.SettingsDialogState("editKey", "Manage key", k) },
                gap = 22f, top = 22f, bottom = if (divider) 23f else 22f, flexIndex = 1) {
                Canvas(Modifier.size(36.dp)) {
                    val s = Stroke(1.7f)
                    val c = css("#82909f")
                    if (k.type == "Phone Key") { drawRoundRect(c, Offset(9f, 3f), Size(18f, 30f), CornerRadius(4f), style = s); drawPath(svg("M15 28h6"), c, style = s) }
                    else { drawRoundRect(c, Offset(3f, 7f), Size(30f, 22f), CornerRadius(3f), style = s); drawPath(svg("M23 12h5m-5 4h5"), c, style = s) }
                }
                VFlow {
                    T(k.name, st(23f, lineHeight = 27.6f))
                    Spacer(Modifier.height(6.dp))
                    T(k.type, st(16f, css("#707d8c"), lineHeight = 19.2f))
                }
                T("›", st(30f, css("#777f89"), 300, 36f))
            }
        }
    }
}

/** The USB-CAN adapter and the messages between this screen and the car, newest first. */
@Composable
private fun CanBus(m: Cockpit) = VFlow(Modifier.fillMaxWidth(), top = 36f) {
    val l = m.link
    val card = Modifier.fillMaxWidth().border(1.dp, css("#ffffff0d"), RoundedCornerShape(18f.dpx)).padding(horizontal = 23.dp)
    VFlow(bottom = 12f) { T("Adapter", st(23f, css("#a3abb5"), 500, 27.6f)) }
    VFlow(card, top = 1f, bottom = 1f) {
        HRow(Modifier.fillMaxWidth().button { l.look(ask = true) }, gap = 22f, top = 22f, bottom = 22f, flexIndex = 1) {
            Canvas(Modifier.size(12.dp)) { drawCircle(css(when (l.state) { com.gemai.demoui.platform.CarLink.State.LINKED -> "#4fc08d"; com.gemai.demoui.platform.CarLink.State.OFF -> "#5f6b78"; else -> "#e0b04a" })) }
            VFlow {
                T(l.words, st(23f, lineHeight = 27.6f))
                Spacer(Modifier.height(6.dp))
                T(l.hint, st(17f, css("#8a96a4"), lineHeight = 21f))
            }
        }
    }
    if (l.hasBus) { Spacer(Modifier.height(14.dp)); VFlow(card, top = 1f, bottom = 1f) { HRow(Modifier.fillMaxWidth().button { l.network = !l.network }, gap = 22f, top = 22f, bottom = 22f, flexIndex = 0) { VFlow { T("Car over the network", st(23f, lineHeight = 27.6f)); Spacer(Modifier.height(6.dp)); T("Wi-Fi or cable, instead of a USB adapter", st(17f, css("#8a96a4"), lineHeight = 21f)) }; T(if (l.network) "On" else "Off", st(21f, css(if (l.network) "#4fc08d" else "#74818f"), lineHeight = 27.6f)) } } }
    Spacer(Modifier.height(36.dp))
    VFlow(bottom = 12f) { T("Messages", st(23f, css("#a3abb5"), 500, 27.6f)) }
    if (l.lines.isEmpty()) T("Change something in the car and its message appears here, also without an adapter.", st(19f, css("#8a96a4"), lineHeight = 27f))
    else VFlow(card, top = 1f, bottom = 1f) {
        val shown = l.lines.take(24)
        shown.forEachIndexed { i, x ->
            val divider = i < shown.lastIndex
            HRow(Modifier.fillMaxWidth().then(if (divider) Modifier.drawBehind { drawRect(css("#ffffff0b"), Offset(0f, size.height - 1f), Size(size.width, 1f)) } else Modifier), gap = 22f, top = 16f, bottom = 16f) {
                VFlow {
                    T("${x.id}   ${x.data}", st(21f, lineHeight = 25f))
                    Spacer(Modifier.height(5.dp))
                    T(x.words, st(17f, css("#8a96a4"), lineHeight = 21f))
                }
                T(if (x.out) "Sent" else "From the car", st(17f, css(if (x.out) "#74818f" else "#4fc08d"), lineHeight = 21f))
            }
        }
    }
}

/** 3D model credits for every GMS car, as their licences ask (author, licence and source). */
@Composable
private fun Credits(m: Cockpit) = VFlow(Modifier.fillMaxWidth(), top = 36f) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val all = androidx.compose.runtime.remember { m.vehicleIds.map { com.gemai.demoui.model.VehicleProfile.load(ctx, it) } }
    VFlow(bottom = 12f) { T("3D model credits", st(23f, css("#a3abb5"), 500, 27.6f)) }
    VFlow(Modifier.fillMaxWidth().border(1.dp, css("#ffffff0d"), RoundedCornerShape(18f.dpx)).padding(horizontal = 23.dp), top = 1f, bottom = 1f) {
        all.forEachIndexed { i, p ->
            val c = p.credit ?: return@forEachIndexed
            val divider = i < all.lastIndex
            VFlow(Modifier.fillMaxWidth().then(if (divider) Modifier.drawBehind { drawRect(css("#ffffff0b"), Offset(0f, size.height - 1f), Size(size.width, 1f)) } else Modifier),
                top = 20f, bottom = 20f) {
                T(p.name + if (p.id == m.vehicleId) "  ·  this car" else "", st(21f, lineHeight = 25f))
                Spacer(Modifier.height(6.dp))
                val licence = c.optString("license").let { if (it.startsWith("CC-")) "CC " + it.removePrefix("CC-").substringBeforeLast('-') + " " + it.substringAfterLast('-') else it }
                T("Model by ${c.optString("author")} · $licence", st(16f, css("#8a96a4"), lineHeight = 20f))
                Spacer(Modifier.height(4.dp))
                T(c.optString("source").removePrefix("https://"), st(14f, css("#5f6b78"), lineHeight = 18f))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    T("Models changed for this demo: recoloured and with makers' badges removed.", st(14f, css("#5f6b78"), lineHeight = 18f))
    Spacer(Modifier.height(28.dp))
    VFlow(bottom = 12f) { T("Offline speech and language credits", st(23f, css("#a3abb5"), 500, 27.6f)) }
    VFlow(Modifier.fillMaxWidth().border(1.dp, css("#ffffff0d"), RoundedCornerShape(18f.dpx)).padding(horizontal = 23.dp), top = 1f, bottom = 1f) {
        val items = listOf(
            Triple("CMU Pronouncing Dictionary", "Carnegie Mellon University · BSD (English spoken in Hindi letters)", "github.com/cmusphinx/cmudict"),
            Triple("Silero VAD", "Silero Team · MIT", "github.com/snakers4/silero-vad"),
            Triple("GTCRN noise remover", "Rong Xiaobin · MIT", "github.com/Xiaobin-Rong/gtcrn"),
            Triple("IndicConformer Hindi", "AI4Bharat · MIT (int8 export by daxpatel235)", "huggingface.co/ai4bharat/indicconformer_stt_hi_hybrid_ctc_rnnt_large"),
            Triple("TinyASR Hindi and English", "dkaraush · Apache 2.0", "github.com/dkaraush/tinyasr"),
            Triple("Multilingual E5 small", "Microsoft · MIT (shortened, and taught Gem's commands)", "huggingface.co/intfloat/multilingual-e5-small"),
            Triple("sherpa-onnx", "k2-fsa · Apache 2.0", "github.com/k2-fsa/sherpa-onnx"),
            Triple("Hindi word list (FLEURS transcripts)", "Google · CC BY 4.0", "huggingface.co/datasets/google/fleurs"),
        )
        items.forEachIndexed { i, (name, by, src) ->
            VFlow(Modifier.fillMaxWidth().then(if (i < items.lastIndex) Modifier.drawBehind { drawRect(css("#ffffff0b"), Offset(0f, size.height - 1f), Size(size.width, 1f)) } else Modifier),
                top = 20f, bottom = 20f) {
                T(name, st(21f, lineHeight = 25f)); Spacer(Modifier.height(6.dp))
                T(by, st(16f, css("#8a96a4"), lineHeight = 20f)); Spacer(Modifier.height(4.dp))
                T(src, st(14f, css("#5f6b78"), lineHeight = 18f))
            }
        }
    }
}

// ---------------------------------------------------------------- SettingsDialog.tsx

private val explanations = mapOf(
    "cameraCalibration" to "Camera calibration is completed while driving. This demo clears the previous calibration and shows the waiting-for-drive state.",
    "washMode" to "Car Wash Mode closes windows, locks the charge port, and pauses automatic wipers and walk-away locking. This is a demonstration of the flow.",
    "towing" to "Tow Mode prepares the vehicle for loading onto a flatbed truck. This prototype only demonstrates the mode; it does not operate a vehicle.",
    "browserData" to "Preview the confirmation for clearing the in-car browser cache. Your current browser data will remain unchanged.",
    "powerOff" to "Power can be turned off while parked. This demo shows the power-off flow; select Wake to return.",
    "resetSettings" to "Restore vehicle settings to their defaults. Added demo keys will be kept.",
    "cleanScreen" to "The display dims and other controls are temporarily disabled. Exit to return to the previous screen.",
)

@Composable
private fun SettingsDialog(m: Cockpit) {
    val action = m.settingsDialog ?: return
    val id = action.id
    val title = action.title
    var name by remember { mutableStateOf(action.key?.name ?: "") }
    var keyType by remember { mutableStateOf(action.key?.type ?: "Key Card") }
    var pin by remember { mutableStateOf("") }
    var remove by remember { mutableStateOf(false) }
    var side by remember { mutableStateOf("Left") }
    val draft = remember { androidx.compose.runtime.mutableStateMapOf<String, Any>().apply { putAll(m.prefs) } }
    var wheel by remember { mutableStateOf((m.pref("wheels") as? String) ?: "18-inch Aero") }
    var tire by remember { mutableStateOf((m.pref("tires") as? String) ?: "All-season") }
    var poweredOff by remember { mutableStateOf(false) }
    // Manual links open Gem's own offline car manual, searched for the topic.
    fun openManual(query: String) { m.settingsDialog = null; m.settingsOpen = false; m.manualQuery = query; m.builtInApp = "manual" }

    val adjustment = id in listOf("mirrors", "steering", "headlightAim")
    val prefix = if (id == "mirrors") "mirror${if (side == "Left") "Left" else "Right"}" else id
    val x = (draft["${prefix}X"] as? Number)?.toInt() ?: 0
    val y = (draft["${prefix}Y"] as? Number)?.toInt() ?: 0
    fun nudge(dx: Int, dy: Int) { draft["${prefix}X"] = (x + dx).coerceIn(-5, 5); draft["${prefix}Y"] = (y + dy).coerceIn(-5, 5) }
    val pinDialog = id == "drivePin" || id == "glovePin"
    val canSave = when { id == "addKey" || id == "editKey" -> name.isNotBlank(); pinDialog -> Regex("^[0-9]{4}$").matches(pin); else -> true }
    val informationOnly = id in listOf("manual", "maintenance")
    fun confirm() {
        when {
            adjustment -> m.saveSettings(draft.filterKeys { it.startsWith(if (id == "mirrors") "mirror" else id) }, "$title position saved")
            id == "addKey" || id == "editKey" -> m.saveKey(name.trim(), keyType)
            pinDialog -> m.saveSettings(mapOf(id to !m.flag(id)), if (m.flag(id)) "PIN protection off · Demo" else "PIN setup complete · Demo")
            id == "wheels" -> m.saveSettings(mapOf("wheels" to wheel, "tires" to tire), "Wheel and tire settings updated")
            id == "resetSettings" -> m.resetSettings()
            id == "cleanScreen" -> { m.settingsDialog = null; m.cleaning = true }
            id == "powerOff" -> poweredOff = true
            id == "cameraCalibration" -> m.saveSettings(mapOf("cameraCalibration" to true), "Calibration: waiting for a drive · Demo")
            id == "washMode" || id == "towing" -> m.saveSettings(mapOf(id to !m.flag(id)), "$title${if (m.flag(id)) " exited" else " on"} · Demo")
            else -> m.saveSettings(emptyMap(), "Data cleared · Demo")
        }
    }
    val close = { m.settingsDialog = null }
    val p = st(21f, css("#98a4b1"), lineHeight = 35.7f)
    @Composable fun Para(text: String, style: TextStyle = p) { T(text, style, Modifier.padding(bottom = 24.dp)) }

    Box(Modifier.fillMaxSize().background(css("#00000099")).button { close() }.padding(40.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(22f.dpx)
        Column(Modifier.width(740.dp).heightIn(max = 930.dp)
            .boxShadow(shape, css("#0008"), dy = 25f, blur = 90f)
            .clip(shape).background(css("#171a20")).border(1.dp, css("#ffffff13"), shape).button { }.padding(1.dp)) {
            Row(Modifier.fillMaxWidth().cssPadding(30f, 36f, 14f, 36f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                T(if (poweredOff) "Power off · Demo" else title, st(30f, weight = 500, lineHeight = 36f))
                Box(Modifier.size(48.dp).clip(CircleShape).button { close() }, contentAlignment = Alignment.Center) { T("×", st(32f, css("#8b96a3"), lineHeight = 38.4f)) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).cssPadding(8f, 36f, 28f, 36f)) {
                if (adjustment) {
                    Para(when (id) { "mirrors" -> "Select a mirror, then use the arrows to adjust it."; "steering" -> "Use up/down to adjust height and left/right to adjust reach."; else -> "Use the arrows to adjust the headlight aim." })
                    if (id == "mirrors") Segments(listOf("Left", "Right"), side, true) { side = it }
                    Spacer(Modifier.height(15.dp))
                    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                        val k = 170f / 160f
                        translate((size.width - 300f * k) / 2f, 0f) { scale(k, k, Offset.Zero) { translate(x * 4f, -y * 4f) { adjustArt(id) } } }
                    }
                    Spacer(Modifier.height(15.dp))
                    Box(Modifier.width(260.dp).align(Alignment.CenterHorizontally)) {
                        val cell = (260f - 16f) / 3f
                        @Composable fun Pad(label: String, col: Int, row: Int, size: Float = 25f, onClick: () -> Unit) {
                            Box(Modifier.at(col * (cell + 8f), row * 66f, cell, 58).clip(RoundedCornerShape(10f.dpx)).background(css("#282f38")).button(onClick = onClick), contentAlignment = Alignment.Center) {
                                T(label, st(size, lineHeight = size * 1.2f))
                            }
                        }
                        Box(Modifier.requiredSize(260.dp, 190.dp)) {
                            Pad("↑", 1, 0) { nudge(0, 1) }
                            Pad("←", 0, 1) { nudge(-1, 0) }
                            Pad("Reset", 1, 1, 17f) { draft["${prefix}X"] = 0; draft["${prefix}Y"] = 0 }
                            Pad("→", 2, 1) { nudge(1, 0) }
                            Pad("↓", 1, 2) { nudge(0, -1) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    T("Horizontal ${if (x > 0) "+" else ""}$x · Vertical ${if (y > 0) "+" else ""}$y", st(16f, css("#788795"), lineHeight = 19.2f, align = TextAlign.Center), Modifier.fillMaxWidth())
                }
                if (id == "addKey" || id == "editKey") {
                    Para("Set a name and type for this demo key.")
                    TextInput("Key name", name, "e.g. Spare card", 24) { name = it }
                    Segments(listOf("Phone Key", "Key Card"), keyType, true) { keyType = it }
                    val k = action.key
                    if (k != null) {
                        Spacer(Modifier.height(26.dp))
                        if (remove) {
                            Para("Remove “${k.name}”?")
                            Box(Modifier.button { m.removeKey() }.padding(vertical = 10.dp)) { T("Confirm removal", st(21f, css("#d39792"))) }
                        } else Box(Modifier.alpha(if (m.keys.size < 2) .3f else 1f).button(m.keys.size >= 2) { remove = true }.padding(vertical = 10.dp)) { T("Remove this key", st(21f, css("#d39792"))) }
                        if (m.keys.size < 2) T("Keep at least one key.", st(16f, css("#778492"), lineHeight = 19.2f))
                    }
                }
                if (pinDialog) {
                    Para("${if (m.flag(id)) "Enter four digits to demonstrate turning off PIN protection." else "Enter four digits to try PIN setup."} Only the enabled state is saved, not the digits you enter.")
                    TextInput("Four-digit demo PIN", pin, "", 4, password = true) { pin = it.filter(Char::isDigit) }
                }
                if (id == "wheels") {
                    Para("Select the wheels and tires currently fitted to the vehicle.")
                    T("Wheels", st(22f, lineHeight = 26.4f), Modifier.padding(top = 6.dp, bottom = 12.dp))
                    Segments(listOf("18-inch Aero", "19-inch Sport", "20-inch"), wheel, true) { wheel = it }
                    T("Tires", st(22f, lineHeight = 26.4f), Modifier.padding(top = 30.dp, bottom = 12.dp))
                    Segments(listOf("Summer", "All-season", "Winter"), tire, true) { tire = it }
                }
                if (id == "maintenance") {
                    Para("From the ${m.profile.name} service schedule. Adjust intervals to suit actual use.")
                    Column(Modifier.padding(bottom = 24.dp)) {
                        listOf("Cabin air filter" to "Replace annually", "Wiper blades" to "Replace annually", "Brake fluid condition" to "Check every 4 years", "Tire rotation" to "Every 10,000 km, or at a 1.5 mm difference in tread depth").forEach { (dt, dd) ->
                            Row(Modifier.fillMaxWidth().drawBehind { drawRect(css("#ffffff0c"), Offset(0f, size.height - 1f), Size(size.width, 1f)) }.padding(top = 22.dp, bottom = 23.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                                T(dt, st(20f, css("#e0e6ec"), lineHeight = 24f))
                                T(dd, st(20f, css("#93a1af"), lineHeight = 24f, align = TextAlign.End), Modifier.weight(1f))
                            }
                        }
                    }
                    T("Open maintenance in the car manual", st(21f, css("#b7cede")), Modifier.button { openManual("maintenance") })
                }
                if (id == "manual") {
                    Para("${m.profile.name} · Owner’s manual")
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("Owner’s Manual" to "", "Lights & lighting" to "lights", "Driver assistance" to "driver assistance", "Maintenance" to "maintenance").forEach { (label, query) ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12f.dpx)).background(css("#232932")).button { openManual(query) }.padding(22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                T(label, st(21f, css("#b7cede"))); T("›", st(21f, css("#b7cede")))
                            }
                        }
                    }
                }
                explanations[id]?.let { Para(it) }
                if (id == "washMode") {
                    val checks = listOf("Windows closed", "Charge port locked", "Wipers off", "Walk-away locking paused")
                    Column(Modifier.padding(top = 15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        checks.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { c -> Box(Modifier.weight(1f).clip(RoundedCornerShape(10f.dpx)).background(css("#232a32")).padding(18.dp)) { T(c, st(18f, css("#9fb1c1"))) } }
                            }
                        }
                    }
                }
                if (id == "towing") Para("Follow the transportation instructions in the Owner’s Manual for actual use.", st(17f, css("#717e8c"), lineHeight = 28.9f))
                if (poweredOff) Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { T("⏻", st(70f, css("#aab6c1"), align = TextAlign.Center)) }
            }
            // footer
            Box(Modifier.fillMaxWidth().height(1.dp).background(css("#ffffff09")))
            Row(Modifier.fillMaxWidth().cssPadding(20f, 36f, 30f, 36f), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
                DialogButton(if (informationOnly || poweredOff) "Done" else "Cancel", primary = false, enabled = true) { close() }
                if (!informationOnly) {
                    val label = when {
                        poweredOff -> "Wake"
                        id == "cleanScreen" -> "Enter cleaning mode"
                        id == "washMode" || id == "towing" -> if (m.flag(id)) "Exit mode" else "Enable mode"
                        pinDialog && m.flag(id) -> "Disable protection"
                        adjustment || id == "wheels" || id == "editKey" -> "Save"
                        id == "addKey" -> "Add key"
                        else -> "Confirm"
                    }
                    DialogButton(label, primary = true, enabled = canSave) { if (poweredOff) close() else confirm() }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.widthIn(min = 170.dp).alpha(if (enabled) 1f else .3f).clip(RoundedCornerShape(12f.dpx))
        .background(if (primary) css("#c0cedc") else css("#30353e")).button(enabled, onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center) {
        T(label, st(22f, if (primary) css("#192029") else Fg, lineHeight = 26.4f, align = TextAlign.Center))
    }
}

@Composable
private fun TextInput(label: String, value: String, placeholder: String, maxLength: Int, password: Boolean = false, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        T(label, st(20f, css("#929eac")))
        val shape = RoundedCornerShape(12f.dpx)
        BasicTextField(
            value, { onChange(it.take(maxLength)) },
            Modifier.fillMaxWidth().clip(shape).background(css("#0c0f14")).border(1.dp, css("#3a434e"), shape).padding(horizontal = 21.dp, vertical = 19.dp),
            textStyle = st(26f, css("#e2e8ee"), lineHeight = 31.2f), singleLine = true,
            cursorBrush = SolidColor(css("#e2e8ee")),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = if (password) KeyboardOptions(keyboardType = KeyboardType.NumberPassword) else KeyboardOptions.Default,
            decorationBox = { inner ->
                Box { if (value.isEmpty() && placeholder.isNotEmpty()) T(placeholder, st(26f, css("#757575"), lineHeight = 31.2f)); inner() }
            },
        )
    }
}

private fun DrawScope.adjustArt(id: String) {
    when (id) {
        "steering" -> {
            drawCircle(css("#171c22"), 62f, Offset(150f, 80f))
            drawCircle(css("#7c8791"), 62f, Offset(150f, 80f), style = Stroke(12f))
            drawPath(svg("m88 70 36 25 16 41h20l16-41 36-25"), css("#434d58"))
            drawOval(css("#555f6b"), Offset(110f, 60f), Size(80f, 44f))
        }
        "mirrors" -> {
            val p = svg("M62 45Q80 21 205 33l39 82q-80 40-159 4Z")
            drawPath(p, css("#202b35")); drawPath(p, css("#8794a1"), style = Stroke(3f))
            drawPath(svg("m90 112 130-50M81 92l109-49"), css("#526371"), style = Stroke(3f))
        }
        else -> {
            drawPath(svg("M235 38q-55 0-55 43t55 43Z"), css("#465463"))
            for (row in listOf(45f, 65f, 85f, 105f)) drawLine(css("#b2d6ed"), Offset(165f, row), Offset(35f, row + 12f), 3f)
        }
    }
}

/** ScreenCleaning: covers the whole canvas, Dock included. */
@Composable
fun ScreenCleaning(m: Cockpit) {
    if (!m.cleaning || !m.settingsOpen) return
    val st = LocalStage.current
    Box(Modifier.at(0, 0, st.w, st.h).background(css("#050505")).button { }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("Screen cleaning mode", st(36f, css("#666666")))
            Spacer(Modifier.height(22.dp))
            T("Select the button below when you have finished cleaning", st(22f, css("#444444")))
            Spacer(Modifier.height(62.dp))
            val shape = RoundedCornerShape(14f.dpx)
            Box(Modifier.clip(shape).background(css("#151515")).border(1.dp, css("#4a4a4a"), shape).button { m.cleaning = false }.padding(horizontal = 60.dp, vertical = 22.dp)) {
                T("Exit cleaning mode", st(24f, css("#a0a0a0")))
            }
        }
    }
}

