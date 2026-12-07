package com.gemai.demoui.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.MAP_HEIGHT
import com.gemai.demoui.model.MAP_WIDTH
import com.gemai.demoui.model.MAX_ZOOM
import com.gemai.demoui.model.MIN_ZOOM
import com.gemai.demoui.model.MapPoint
import com.gemai.demoui.model.NavigationMode
import com.gemai.demoui.model.ORIGIN
import com.gemai.demoui.model.PlaceKind
import com.gemai.demoui.model.arrivalTime
import com.gemai.demoui.model.guidance
import com.gemai.demoui.model.mapPlaces
import com.gemai.demoui.model.routesTo
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val CameraEase = CubicBezierEasing(.2f, .72f, .25f, 1f)
private val PanelEase = CubicBezierEasing(.2f, .75f, .25f, 1f)

private val districts = listOf(
    Triple(1170f, 1080f, "NORTHSIDE PARK"), Triple(1470f, 1230f, "BROOKWOOD"), Triple(1890f, 1265f, "MAYFAIR"),
    Triple(1200f, 1960f, "VINE CITY"), Triple(1730f, 2050f, "SWEET AUBURN"), Triple(2250f, 2010f, "INMAN PARK"),
    Triple(2030f, 1720f, "LINWOOD"), Triple(760f, 1820f, "GROVE PARK"), Triple(2300f, 1460f, "DRUID HILLS"),
    Triple(960f, 1350f, "WOODWARD"), Triple(2470f, 1110f, "EMORY ESTATES"), Triple(1110f, 2370f, "WEST END"),
)
private data class Street(val x: Float, val y: Float, val text: String, val angle: Float)
private val streets = listOf(
    Street(1340f, 1600f, "14th St NW", 0f), Street(1562f, 1760f, "Spring St NW", -90f), Street(1835f, 1550f, "Monroe Dr NE", -96f),
    Street(1560f, 2210f, "Atlanta", 0f), Street(1290f, 1514f, "Atlantic Station", 0f), Street(1300f, 1810f, "Georgia Tech", 0f),
    Street(1360f, 843f, "W Wesley Rd", 0f), Street(1800f, 947f, "Piedmont Rd NE", -87f), Street(2300f, 763f, "Buford Hwy NE", -39f),
)

private fun kindName(k: PlaceKind) = k.name.lowercase()
private fun poiColor(k: PlaceKind) = when (k) {
    PlaceKind.Park -> css("#9cb6a0"); PlaceKind.Coffee -> css("#c2ada0"); PlaceKind.Charging -> css("#f29893"); else -> css("#a5b1c1")
}
private fun placeIconColors(k: PlaceKind) = when (k) {
    PlaceKind.Park -> css("#2c3b35") to css("#a6bfaa")
    PlaceKind.Coffee -> css("#3b3534") to css("#c7b1a2")
    PlaceKind.Charging -> css("#4a3239") to css("#ecaaa2")
    else -> css("#2e3844") to css("#a6bdd6")
}

/** roundedPath() from mapData.ts. */
private fun roundedPath(points: List<MapPoint>): Path {
    val p = Path()
    p.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size - 1) {
        val prev = points[i - 1]; val cur = points[i]; val next = points[i + 1]
        val l1 = hypot(cur.x - prev.x, cur.y - prev.y); val l2 = hypot(next.x - cur.x, next.y - cur.y)
        val a = min(8f, l1 * .46f); val b = min(8f, l2 * .46f)
        val first = a / l1; val last = b / l2
        p.lineTo(cur.x + (prev.x - cur.x) * first, cur.y + (prev.y - cur.y) * first)
        p.quadraticTo(cur.x, cur.y, cur.x + (next.x - cur.x) * last, cur.y + (next.y - cur.y) * last)
    }
    p.lineTo(points.last().x, points.last().y)
    return p
}

private fun DrawScope.labelText(tm: TextMeasurer, text: String, style: TextStyle, x: Float, y: Float, stroke: Color?, strokeWidth: Float, center: Boolean, baseline: Boolean = false, alpha: Float = 1f) {
    val r = tm.measure(text, style, softWrap = false)
    val left = (if (center) x - r.size.width / 2f else x) - cssSpacingShift(style)
    val top = if (baseline) y - r.firstBaseline else y - r.size.height / 2f
    // The layout is cached without its colour, so give colour and style on every draw.
    if (stroke != null) drawText(r, color = stroke, topLeft = Offset(left, top), alpha = alpha, drawStyle = Stroke(strokeWidth, join = StrokeJoin.Round))
    drawText(r, color = style.color, topLeft = Offset(left, top), alpha = alpha, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
}

/** Navigate.tsx — the C zone map scene (1340×1080). */
@Composable
fun Navigate(m: Cockpit) {
    val st = LocalStage.current
    val mapW = st.mapW; val mapH = st.stageH
    val base = ImageBitmap.imageResource(R.drawable.map_base)
    val flat = ImageBitmap.imageResource(R.drawable.map_base_flat)
    val tm = rememberTextMeasurer(64)
    val spec = if (m.animateCamera) tween<Float>(480, easing = CameraEase) else snap()
    val cx by animateFloatAsState(m.camera.x, spec, label = "cx")
    val cy by animateFloatAsState(m.camera.y, spec, label = "cy")
    val z by animateFloatAsState(m.camera.zoom, spec, label = "cz")
    val routeReveal = remember { Animatable(0f) }
    val route = m.route
    LaunchedEffect(route?.id, m.routeVisible) { routeReveal.snapTo(0f); routeReveal.animateTo(1f, tween(550, easing = EaseOut)) }
    val routePaths = remember(m.destination?.id) { m.routes.map { roundedPath(it.points) } }
    val labelsOn = m.mapLabels

    fun screen(x: Float, y: Float) = Offset(mapW / 2 + (x - cx) * z, mapH / 2 + (y - cy) * z)
    val visiblePlaces = mapPlaces.filter { if (it.kind == PlaceKind.Charging) m.showCharging else it.kind != PlaceKind.Home && it.kind != PlaceKind.Work }

    Abs(0, 0, mapW, mapH, Modifier.clip(RoundedCornerShape(0)).background(css("#11151e"))) {
        Canvas(Modifier.at(0, 0, mapW, mapH).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = m.camera
                var moved = false
                // markers take the tap
                val hit = visiblePlacesFor(m).firstOrNull { p ->
                    if (m.routeVisible && m.destination?.id == p.id) false
                    else { val s = Offset(mapW / 2 + (p.node.x - m.camera.x) * m.camera.zoom, mapH / 2 + (p.node.y - m.camera.y) * m.camera.zoom); (down.position - s).getDistance() <= 38f }
                }
                if (hit == null) { m.mapSettingsOpen = false; if (m.navMode == NavigationMode.Search) m.closeSearch() }
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) { if (!moved && hit != null) m.choosePlace(hit); break }
                    if (hit != null) continue
                    val d = c.position - down.position
                    if (!moved && hypot(d.x, d.y) < 7f) continue
                    moved = true
                    m.dragTo(start.copy(x = start.x - d.x / start.zoom, y = start.y - d.y / start.zoom))
                    c.consume()
                }
            }
        }) {
            withTransform({
                translate(mapW / 2 - cx * z, mapH / 2 - cy * z)
                scale(z, z, Offset.Zero)
            }) {
                drawImage(if (m.mapBuildings) base else flat, dstSize = IntSize(3000, 3000))
                if (labelsOn) {
                    val district = ts(17f, css("#a0a4ab"), spacing = 1.5f, tabular = true)
                    for ((x, y, t) in districts) labelText(tm, t, district, x, y, css("#171c26"), 4f, true, alpha = .65f)
                    val street = ts(15f, css("#a0a7b0"), spacing = .3f, tabular = true)
                    val center = ts(30f, css("#c2c8d1"), weight = 450, tabular = true)
                    for (s in streets) rotate(s.angle, Offset(s.x, s.y)) {
                        if (s.text == "Atlanta") labelText(tm, s.text, center, s.x, s.y, null, 0f, true)
                        else labelText(tm, s.text, street, s.x, s.y, css("#1c2430"), 4f, true)
                    }
                }
                if (m.routeVisible && route != null) {
                    val idx = m.routes.indexOf(route)
                    if (m.navMode == NavigationMode.Preview) m.routes.forEachIndexed { i, r ->
                        if (r.id != route.id) drawPath(routePaths[i], css("#708499"), .8f, Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    val path = routePaths[idx]
                    drawPath(path, css("#13253b"), style = Stroke(13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    val pm = PathMeasure().apply { setPath(path, false) }
                    val len = pm.length
                    drawPath(path, css("#69a8ea"), style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(len, len), len * (1 - routeReveal.value))))
                }
            }
            // Markers keep their screen size (scale 1/zoom).
            for (p in visiblePlaces) {
                if (m.routeVisible && m.destination?.id == p.id) continue
                val s = screen(p.node.x, p.node.y)
                val charging = p.kind == PlaceKind.Charging
                drawCircle(if (charging) css("#502f36") else css("#202a33"), 21f, s)
                drawCircle(if (charging) css("#b0676a") else css("#74839580"), 21f, s, style = Stroke(1.5f))
                navGlyph(kindName(p.kind), 24f, poiColor(p.kind), Offset(s.x - 12, s.y - 12))
                if (labelsOn) labelText(tm, if (charging) "Fast charger" else p.name, ts(19f, poiColor(p.kind), spacing = 1f, tabular = true), s.x + 31, s.y + 7, css("#1c2329"), 5f, false, baseline = true)
            }
            val dest = m.destination
            if (m.routeVisible && dest != null) {
                val s = screen(dest.node.x, dest.node.y)
                drawCircle(css("#69b4ff"), 27f, s, alpha = .14f)
                drawCircle(Color.White, 9f, s); drawCircle(css("#448dde"), 9f, s, style = Stroke(5f))
                drawLine(css("#d6e8fb"), Offset(s.x, s.y - 9), Offset(s.x, s.y - 68), 3f)
                drawRoundRect(css("#f1f5f9"), Offset(s.x - 21, s.y - 79), Size(46f, 40f), androidx.compose.ui.geometry.CornerRadius(9f))
                navGlyph("arrival", 27f, css("#24435f"), Offset(s.x - 11, s.y - 72))
            }
            val v = screen(ORIGIN.x, ORIGIN.y)
            drawCircle(css("#88b9e90b"), 69f, v); drawCircle(css("#8cbee52b"), 69f, v, style = Stroke(1f))
            drawCircle(css("#d85251"), 36f, v, alpha = .08f)
            translate(v.x, v.y) {
                rotate(-8f, Offset.Zero) {
                    translate(0f, 6f) { drawPath(Path().apply { moveTo(0f, -29f); lineTo(21f, 22f); lineTo(0f, 13f); lineTo(-21f, 22f); close() }, Color.Black, .35f) }
                    val arrow = Path().apply { moveTo(0f, -30f); lineTo(21f, 23f); lineTo(0f, 14f); lineTo(-21f, 23f); close() }
                    drawPath(arrow, css("#f16b68"))
                    drawPath(arrow, css("#ffd5d1"), style = Stroke(2.5f, join = StrokeJoin.Round))
                    drawPath(Path().apply { moveTo(0f, -20f); lineTo(0f, 9f); lineTo(14f, 16f); close() }, css("#b82f3c"), .68f)
                }
            }
            // .navigation-vignette
            drawRect(Brush.verticalGradient(0f to css("#0a0e122b"), .24f to Color.Transparent, .78f to Color.Transparent, 1f to css("#080d1645")))
            drawRect(Brush.horizontalGradient(0f to css("#0c111226"), .13f to Color.Transparent, endX = mapW))
        }

        when (m.navMode) {
            NavigationMode.Idle -> NavigationEntry { m.openSearch() }
            NavigationMode.Search -> Entering { SearchPanel(m) }
            NavigationMode.Preview -> if (m.destination != null && route != null) Entering { RoutePanel(m) }
            NavigationMode.Navigating -> if (m.destination != null && route != null) Entering { NavigatingCards(m) }
        }
        MapToolbar(m, z, mapW, mapH)
        if (m.mapSettingsOpen) Entering { MapSettings(m) }
        if (m.offCenter) Box(Modifier.at(0, 0, mapW - 133, mapH - 50), contentAlignment = Alignment.BottomEnd) {
            Row(Modifier.boxShadow(RoundedCornerShape(29f.dpx), css("#0004"), dy = 8f, blur = 22f)
                .background(css("#19212af5"), RoundedCornerShape(29f.dpx)).border(1f.dpx, css("#ffffff0c"), RoundedCornerShape(29f.dpx))
                .press { m.recenter() }.padding(horizontal = 25f.dpx, vertical = 17f.dpx),
                horizontalArrangement = Arrangement.spacedBy(12f.dpx), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.requiredWidth(24f.dpx).requiredHeight(24f.dpx)) { navGlyph("locate", 24f, css("#dae5f1")) }
                BasicText("Back to vehicle", style = ts(18f, css("#dae5f1")), softWrap = false)
            }
        }
        // caption
        val shadowed = { c: Color, size: Float, sp: Float -> ts(size, c, spacing = sp).copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f), 6f)) }
        Txt("Atlanta", 30, mapH - 52.2, shadowed(css("#bdc6cf"), 19f, 3f))
        Abs(126.4, mapH - 46.8, 1, 12, Modifier.background(css("#ffffff27")))
        Txt("Demo map", 140.4, mapH - 49.8, shadowed(css("#9ba7b3"), 15f, 0f))
        Txt("${(600 / z / 50).roundToInt() * 50} m", 249.9, mapH - 53.6, shadowed(css("#9ba7b3"), 13f, 0f).copy(textAlign = TextAlign.Center), w = 100)
        Canvas(Modifier.at(249.9, mapH - 33, 100, 5)) {
            val c = css("#a0acb5")
            drawLine(c, Offset(.5f, 0f), Offset(.5f, 5f), 1f); drawLine(c, Offset(99.5f, 0f), Offset(99.5f, 5f), 1f); drawLine(c, Offset(0f, 4.5f), Offset(100f, 4.5f), 1f)
        }
    }
}

private fun visiblePlacesFor(m: Cockpit) = mapPlaces.filter { if (it.kind == PlaceKind.Charging) m.showCharging else it.kind != PlaceKind.Home && it.kind != PlaceKind.Work }

/** `navigation-panel-enter`: 230 ms fade/slide/scale in. */
@Composable
private fun Entering(content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(230, easing = PanelEase)) }
    Box(Modifier.graphicsLayer {
        alpha = a.value; translationY = -9f * (1 - a.value)
        val s = .985f + .015f * a.value; scaleX = s; scaleY = s
    }) { content() }
}

private val panelShape = RoundedCornerShape(24f.dpx)

@Composable
private fun Panel(x: Number, y: Number, w: Number, h: Number, shape: RoundedCornerShape, bg: Color, border: Color, shadowDy: Float, shadow: Float, shadowColor: Color, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Abs(x, y, w, h, Modifier.boxShadow(shape, shadowColor, dy = shadowDy, blur = shadow).clip(shape).background(bg).border(1f.dpx, border, shape).tap { }, content)
}

@Composable
private fun NavigationEntry(onClick: () -> Unit) {
    Abs(28, 88, 380, 80, Modifier.boxShadow(RoundedCornerShape(40f.dpx), css("#0004"), dy = 10f, blur = 32f)
        .background(css("#15191eef"), RoundedCornerShape(40f.dpx)).border(1f.dpx, css("#ffffff0d"), RoundedCornerShape(40f.dpx)).press(onClick = onClick)) {
        Img(R.drawable.ctl_navigation, 27, 28, 24, 24, alpha = .8f)
        Txt("Navigate", 81, 28, ts(20f, css("#d5d9df"), lineHeight = 24f))
        Img(R.drawable.ctl_chevron_right, 329, 28, 24, 24)
    }
}

@Composable
private fun MapToolbar(m: Cockpit, zoom: Float, mapW: Float, mapH: Float) {
    val tx = mapW - 97f
    val by = mapH - 1080f
    val round = RoundedCornerShape(50)
    @Composable fun RoundButton(y: Int, bg: Color, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
        Abs(tx, y, 80, 80, Modifier.boxShadow(round, css("#0004"), dy = 5f, blur = 22f).background(bg, round)
            .border(1f.dpx, css("#ffffff09"), round).press(onClick = onClick), content)
    }
    RoundButton(88, css("#15191eef"), { m.recenter() }) {
        Txt("N", 15, 36, ts(20f, css("#d7dde5"), lineHeight = 24f, align = TextAlign.Center), w = 50)
        Canvas(Modifier.at(34.5, 15, 11, 12)) { drawPath(Path().apply { moveTo(5.5f, 0f); lineTo(11f, 12f); lineTo(0f, 12f); close() }, css("#e17c79")) }
    }
    Abs(tx, 190, 80, 164, Modifier.boxShadow(RoundedCornerShape(42f.dpx), css("#0004"), dy = 5f, blur = 22f)
        .background(css("#15191eef"), RoundedCornerShape(42f.dpx)).border(1f.dpx, css("#ffffff09"), RoundedCornerShape(42f.dpx))) {
        Box(Modifier.at(1, 1, 80, 80).press(zoom < MAX_ZOOM - 1e-3f) { m.changeZoom(min(MAX_ZOOM, m.camera.zoom + .25f)) }) {
            Abs(30, 38.5, 20, 3, Modifier.background(Tok.Toolbar, RoundedCornerShape(1f.dpx)))
            Abs(38.5, 30, 3, 20, Modifier.background(Tok.Toolbar, RoundedCornerShape(1f.dpx)))
        }
        Abs(23, 81, 34, 1, Modifier.background(css("#ffffff14")))
        Box(Modifier.at(1, 83, 80, 80).press(zoom > MIN_ZOOM + 1e-3f) { m.changeZoom(maxOf(MIN_ZOOM, m.camera.zoom - .25f)) }) {
            Abs(30, 38.5, 20, 3, Modifier.background(Tok.Toolbar, RoundedCornerShape(1f.dpx)))
        }
    }
    RoundButton((859 + by).toInt(), if (m.showCharging) css("#68363a") else css("#15191eef"), { m.showCharging = !m.showCharging; m.mapSettingsOpen = false }) {
        Img(R.drawable.ctl_charging, 20, 20, 40, 40)
    }
    RoundButton((959 + by).toInt(), if (m.mapSettingsOpen) css("#34485e") else css("#15191eef"), { m.mapSettingsOpen = !m.mapSettingsOpen }) {
        Img(R.drawable.ctl_map_settings, 16, 16, 48, 48)
    }
}

@Composable
private fun IconBtn(name: String, x: Number, y: Number, size: Float, onClick: () -> Unit) {
    Abs(x, y, 46, 46, Modifier.clip(CircleShape).press(pressed = .88f, onClick = onClick)) {
        NavIcon(name, (46 - size) / 2, (46 - size) / 2, size, css("#b5becb"))
    }
}

@Composable
private fun SearchPanel(m: Cockpit) {
    val query = m.navQuery
    val places = m.filteredPlaces()
    val savedH = if (query.isEmpty()) 141.8f else 0f // saved grid incl. margins
    val headingTop = if (query.isEmpty()) 228.8f else 87f
    val headingPad = if (query.isEmpty()) 4f else 25f
    val listTop = headingTop + headingPad + 19.2f + 14f
    val listH = if (places.isEmpty()) 256f else min(468f, places.size * 91f + 10f)
    val footTop = listTop + listH
    val h = footTop + 57f + 1f
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Panel(28, 88, 440, h, panelShape, css("#181c22f7"), css("#ffffff0d"), 18f, 70f, css("#0006")) {
        Abs(1, 1, 438, 86, Modifier.background(css("#ffffff03")))
        Abs(1, 86, 438, 1, Modifier.background(css("#ffffff0c")))
        NavIcon("search", 27, 33.1, 20.8f, css("#b5c0ce"))
        BasicTextField(query, { m.navQuery = it }, Modifier.at(64.8, 28.5, 292.2, 30).focusRequester(focus),
            textStyle = ts(25f, css("#f1f4f8"), lineHeight = 30f), singleLine = true, cursorBrush = SolidColor(css("#f1f4f8")),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { places.firstOrNull()?.let { m.choosePlace(it) } }),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            decorationBox = { inner -> Box { if (query.isEmpty()) BasicText("Where to?", style = ts(25f, css("#a8b0bd"), lineHeight = 30f)); inner() } })
        IconBtn("close", 374, 20.5, 25f) { if (query.isNotEmpty()) m.navQuery = "" else m.closeSearch() }
        if (query.isEmpty()) {
            mapPlaces.take(2).forEachIndexed { i, p ->
                Abs(23 + i * 203, 111, 191, 93.8, Modifier.clip(RoundedCornerShape(15f.dpx)).background(css("#262c34")).border(1f.dpx, css("#ffffff08"), RoundedCornerShape(15f.dpx)).press(.97f) { m.choosePlace(p) }) {
                    NavIcon(kindName(p.kind), 22, 32.9, 28, css("#a9bdd1"))
                    Txt(p.name, 67, 20, ts(23f, css("#e9edf3"), lineHeight = 27.6f))
                    Txt("${routesTo(p)[0].minutes} min", 67, 54.6, ts(16f, css("#939dab"), lineHeight = 19.2f))
                }
            }
        }
        Txt(if (query.isNotEmpty()) "Search results" else "Explore nearby", 28, headingTop + headingPad, ts(16f, css("#8994a2"), lineHeight = 19.2f, spacing = 1f))
        Txt(if (query.isNotEmpty()) "${places.size} places" else "Midtown", 28, headingTop + headingPad, ts(16f, css("#8994a2"), lineHeight = 19.2f, spacing = 1f, align = TextAlign.End), w = 384)
        Abs(0, listTop, 440, listH, Modifier.clip(RoundedCornerShape(0)).verticalScroll(rememberScrollState())) {
            Box(Modifier.requiredHeight((if (places.isEmpty()) 256f else places.size * 91f + 10f).dpx).requiredWidth(440f.dpx)) {
                places.forEachIndexed { i, p ->
                    Abs(13, i * 91, 414, 91, Modifier.clip(RoundedCornerShape(13f.dpx)).press(.98f) { m.choosePlace(p) }) {
                        val (bg, fg) = placeIconColors(p.kind)
                        Abs(14, 23, 45, 45, Modifier.background(bg, CircleShape)) { NavIcon(kindName(p.kind), 9, 9, 27, fg) }
                        Txt(p.name, 75, 16.5, ts(23f, css("#e3e8f0"), weight = 450, lineHeight = 27.6f), w = 260.1)
                        Txt(p.detail, 75, 52.1, ts(16f, css("#8d98a7"), lineHeight = 22.4f), w = 260.1)
                        Txt("${routesTo(p)[0].distance} km", 0, 22, ts(15f, css("#8f9aa8"), lineHeight = 18f, align = TextAlign.End), w = 400)
                    }
                }
                if (places.isEmpty()) {
                    NavIcon("search", 202, 64.2, 36, css("#8796a7"))
                    Txt("No places found", 13, 118.2, ts(21f, css("#b8c2cf"), lineHeight = 25.2f, align = TextAlign.Center), w = 414)
                    Txt("Try “park”, “coffee” or “charging”", 13, 161.4, ts(17f, css("#8796a7"), lineHeight = 20.4f, align = TextAlign.Center), w = 414)
                }
            }
        }
        Abs(1, footTop, 438, 1, Modifier.background(css("#ffffff07")))
        Abs(24, footTop + 20.5f, 17, 17, Modifier.background(css("#da6f6f14"), CircleShape))
        Abs(29, footTop + 25.5f, 7, 7, Modifier.background(css("#dd7d7c"), CircleShape))
        Txt("Current location · Brookwood", 51, footTop + 19.5f, ts(15f, css("#8c97a4"), lineHeight = 18f))
    }
}

@Composable
private fun RoutePanel(m: Cockpit) {
    val dest = m.destination!!; val route = m.route!!
    Panel(28, 88, 440, 594.8, panelShape, css("#181c22f7"), css("#ffffff0d"), 18f, 70f, css("#0006")) {
        IconBtn("back", 18, 16, 28f) { m.openSearch() }
        Txt("Routes", 0, 28.2, ts(18f, css("#aab5c3"), align = TextAlign.Center), w = 440)
        IconBtn("close", 376, 16, 28f) { m.resetNavigation() }
        Canvas(Modifier.at(36, 106, 1, 50)) {
            drawLine(css("#6b778577"), Offset(.5f, 0f), Offset(.5f, 50f), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)))
        }
        Abs(28, 93, 17, 17, Modifier.background(css("#a9b5c416"), CircleShape))
        Abs(32, 97, 9, 9, Modifier.background(css("#c8d0db"), CircleShape))
        Txt("Current location", 67, 91, ts(18f, css("#96a3b1")))
        Abs(32, 154.8, 10, 10, Modifier.background(css("#68b0f4"), RoundedCornerShape(3f.dpx)))
        Txt(dest.name, 67, 139.6, ts(31f, css("#eef1f5"), weight = 500, lineHeight = 37.2f), w = 341)
        Txt(dest.detail, 67, 189.8, ts(16f, css("#8e9aa9"), lineHeight = 24f), w = 345)
        m.routes.forEachIndexed { i, r ->
            val sel = m.routeIndex == i
            val fg = if (sel) css("#e8f1fc") else css("#8e99a8")
            Abs(25 + i * 201, 241.8, 189, 160.4, Modifier.clip(RoundedCornerShape(16f.dpx)).background(if (sel) css("#2c415b") else css("#242a33"))
                .border(1.5f.dpx, if (sel) css("#75a8de") else css("#ffffff0c"), RoundedCornerShape(16f.dpx)).press(.97f) { m.selectRoute(i) }) {
                Row(Modifier.pos(16, 21)) {
                    BasicText("${r.minutes}", Modifier.alignByBaseline(), style = ts(39f, css("#edf2fa"), weight = 450, lineHeight = 46.8f), softWrap = false)
                    Spacer(Modifier.requiredWidth(7f.dpx))
                    BasicText("min", Modifier.alignByBaseline(), style = ts(17f, css("#edf2fa")), softWrap = false)
                }
                Txt("${r.distance} km", 16, 75.8, ts(18f, fg))
                Txt(r.label, 16, 123.4, ts(15f, fg, lineHeight = 18f))
                if (sel) NavIcon("check", 151, 121.4, 22, fg)
            }
        }
        Txt("${arrivalTime(route.minutes)} Arrival", 28, 428.2, ts(15f, css("#93a0af"), lineHeight = 18f))
        Box(Modifier.at(0, 427.2, 412, 19), contentAlignment = Alignment.CenterEnd) {
            BasicText(androidx.compose.ui.text.buildAnnotatedString {
                append(if (m.spec.electric) "Battery at arrival " else "Fuel at arrival ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = css("#c4d5c8"), fontWeight = androidx.compose.ui.text.font.FontWeight(450)))
                append("${(m.car.energy.batteryPct - route.distance / m.car.energy.kmPerPct).toInt().coerceAtLeast(0)}%")
                pop()
            }, style = ts(15f, css("#93a0af"), lineHeight = 18f), softWrap = false)
        }
        Abs(25, 472.2, 390, 70, Modifier.clip(RoundedCornerShape(13f.dpx)).background(css("#e8eef5")).press(.97f) { m.startNavigation() }) {
            Row(Modifier.at(0, 0, 390, 70), horizontalArrangement = Arrangement.spacedBy(16f.dpx, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.requiredWidth(26f.dpx).requiredHeight(26f.dpx)) { navGlyph("arrow", 26f, css("#172333")) }
                BasicText("Start navigation", style = ts(23f, css("#172333"), weight = 500), softWrap = false)
            }
        }
        // The route here is a demo; real turn-by-turn goes to Google Maps (or any maps app).
        Abs(60, 548, 320, 40, Modifier.press(.96f) { m.openInMaps(dest.name + if (dest.detail.isNotBlank()) ", " + dest.detail else "") }) {
            Txt("Demo route · Open in Maps ›", 0, 11, ts(13f, css("#8fb4dd"), spacing = 1.5f, align = TextAlign.Center), w = 320)
        }
    }
}

@Composable
private fun NavigatingCards(m: Cockpit) {
    val dest = m.destination!!; val route = m.route!!
    val g = guidance(route)
    Panel(28, 88, 416, 195.4, RoundedCornerShape(23f.dpx), css("#19242ff5"), css("#ffffff0e"), 12f, 45f, css("#0004")) {
        NavIcon(g.turn, 41.5, 43.5, 58, css("#deedff"))
        Txt(if (g.meters >= 1000) String.format(java.util.Locale.US, "%.1f km", g.meters / 1000f) else "${g.meters} m", 127, 29, ts(43f, css("#eef1f5"), weight = 450, spacing = -1f))
        Txt(g.instruction, 127, 89.6, ts(22f, css("#d3dfe9")))
        Abs(29, 128, 358, 1, Modifier.background(css("#ffffff0c")))
        Txt(g.street, 29, 145, ts(17f, css("#98aabc")))
    }
    Panel(28, LocalStage.current.stageH - 335.6, 440, 249.6, RoundedCornerShape(22f.dpx), css("#191f27f5"), css("#ffffff0d"), 14f, 55f, css("#0005")) {
        Txt(dest.name, 28, 27, ts(23f, css("#eef1f5")))
        Txt("Ready to depart", 0, 32.4, ts(14f, css("#92a1b3"), align = TextAlign.End), w = 412)
        Row(Modifier.pos(28, 79.6)) {
            BasicText("${route.minutes}", Modifier.alignByBaseline(), style = ts(43f, css("#abd8b3"), weight = 450), softWrap = false)
            Spacer(Modifier.requiredWidth(7f.dpx))
            BasicText("min", Modifier.alignByBaseline(), style = ts(16f, css("#97a5b3"), weight = 450), softWrap = false)
        }
        Row(Modifier.pos(178.9, 95.6)) {
            BasicText(String.format(java.util.Locale.US, "%.1f", route.distance), Modifier.alignByBaseline(), style = ts(26f, css("#eef1f5")), softWrap = false)
            Spacer(Modifier.requiredWidth(7f.dpx))
            BasicText("km", Modifier.alignByBaseline(), style = ts(16f, css("#97a5b3")), softWrap = false)
        }
        Txt(arrivalTime(route.minutes), 0, 95.6, ts(26f, css("#eef1f5"), align = TextAlign.End), w = 412)
        Txt("Arrival", 0, 132.8, ts(14f, css("#97a5b3"), align = TextAlign.End), w = 412)
        Abs(28, 172.6, 384, 1, Modifier.background(css("#ffffff0c")))
        Abs(28, 184.6, 141.1, 54, Modifier.clip(RoundedCornerShape(9f.dpx)).press(.97f) { m.resetNavigation() }) {
            Txt("End navigation", 8, 16.2, ts(18f, css("#d49b97")))
        }
        Abs(199.4, 184.6, 212.6, 54, Modifier.clip(RoundedCornerShape(9f.dpx)).press(.97f) { m.openSearch() }) {
            NavIcon("search", 8, 15.5, 23, css("#c7d1de"))
            Txt("Change destination", 40, 16.2, ts(18f, css("#c7d1de")))
        }
    }
}

@Composable
private fun MapSettings(m: Cockpit) {
    Panel(LocalStage.current.mapW - 454, LocalStage.current.stageH - 263, 328, 222, RoundedCornerShape(21f.dpx), css("#1a2027fa"), css("#ffffff0e"), 14f, 55f, css("#0006")) {
        Txt("Map display", 24, 26.8, ts(22f, css("#edf2f8"), weight = 450, lineHeight = 26.4f))
        IconBtn("close", 258, 17, 22f) { m.mapSettingsOpen = false }
        listOf(Triple("Places & street names", m.mapLabels) { m.mapLabels = !m.mapLabels }, Triple("Neighborhood detail", m.mapBuildings) { m.mapBuildings = !m.mapBuildings })
            .forEachIndexed { i, (name, on, toggle) ->
                Abs(24, 70 + i * 67, 280, 67, Modifier.tap(toggle)) {
                    Txt(name, 0, 21.5, ts(20f, css("#bfcad8")))
                    val k by animateFloatAsState(if (on) 1f else 0f, tween(160), label = "sw")
                    Abs(234, 20, 46, 27, Modifier.background(androidx.compose.ui.graphics.lerp(css("#39424e"), css("#427eb5"), k), RoundedCornerShape(15f.dpx))) {
                        Abs(4 + 19 * k, 4, 19, 19, Modifier.background(androidx.compose.ui.graphics.lerp(css("#bcc9d9"), css("#f0f5fb"), k), CircleShape))
                    }
                }
            }
    }
}
