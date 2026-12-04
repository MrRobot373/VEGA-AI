package com.vega.drive.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.vega.drive.state.NavState
import com.vega.drive.ui.Inter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Map camera: [zoom] in design units per metre, [rotation] in radians (map rotated so the car heads up when following). */
@Stable
class MapCamera {
    var center by mutableStateOf(P(0f, 0f))
    var zoom by mutableFloatStateOf(0.55f)
    var rotation by mutableFloatStateOf(0f)
    var follow by mutableStateOf(true)
    /** Where the followed car sits vertically (0.5 = middle, 0.7 = lower third). */
    var anchorY by mutableFloatStateOf(0.5f)
    /** Size of the map view in design units (for fitting a route next to the cards). */
    var viewW = 1280f
    var viewH = 624f
}

private class MapColors(
    val land: Color, val building: Color, val building2: Color, val park: Color, val water: Color,
    val minor: Color, val major: Color, val casing: Color, val route: Color, val routeCasing: Color, val label: Color, val halo: Color,
)

private val dark = MapColors(
    Color(0xFF15181C), Color(0xFF20242A), Color(0xFF262B32), Color(0xFF17271D), Color(0xFF0E2131),
    Color(0xFF2B3037), Color(0xFF3B424B), Color(0xFF0C0E10), Color(0xFF3E8BFF), Color(0xFF123A73), Color(0xFFA9B0BA), Color(0xFF0D0E11),
)
private val light = MapColors(
    Color(0xFFECEEF1), Color(0xFFDFE2E7), Color(0xFFD6DAE0), Color(0xFFCFE8D4), Color(0xFFAFD3F2),
    Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFC9CED6), Color(0xFF1F6FEB), Color(0xFF0F4CB0), Color(0xFF4C535C), Color(0xFFFFFFFF),
)

@Composable
fun CityMap(nav: NavState, camera: MapCamera, darkMode: Boolean, modifier: Modifier = Modifier, onTapPoi: (Poi) -> Unit = {}) {
    val city = nav.city
    val col = if (darkMode) dark else light
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.density
    val labelStyle = remember(col) { TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = col.label) }
    val river = remember { (-4300..4300 step 50).map { P(it.toFloat(), city.riverY(it.toFloat())) } }
    val lake = remember { (0 until 48).map { val a = it / 48f * 2 * PI; P(city.lake.first.x + city.lake.second.x * cos(a).toFloat(), city.lake.first.y + city.lake.second.y * sin(a).toFloat()) } }

    Canvas(
        modifier
            .onSizeChanged { camera.viewW = it.width / density; camera.viewH = it.height / density }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    camera.follow = false
                    val z = camera.zoom * density
                    val r = camera.rotation
                    // pan is in screen pixels; undo the map rotation and the y flip to get metres
                    val dx = pan.x / z; val dy = -pan.y / z
                    camera.center = P(camera.center.x - (dx * cos(-r) - dy * sin(-r)), camera.center.y - (dx * sin(-r) + dy * cos(-r)))
                    camera.zoom = (camera.zoom * zoom).coerceIn(0.12f, 3f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { camera.zoom = (camera.zoom * 1.6f).coerceAtMost(3f) },
                    onTap = { tap ->
                        val z = camera.zoom * density
                        val hit = city.pois.minByOrNull { poi ->
                            val s = project(city.nodes[poi.node], camera, size.width.toFloat(), size.height.toFloat(), z)
                            hypot(s.x - tap.x, s.y - tap.y)
                        }
                        if (hit != null) {
                            val s = project(city.nodes[hit.node], camera, size.width.toFloat(), size.height.toFloat(), z)
                            if (hypot(s.x - tap.x, s.y - tap.y) < 40 * density) onTapPoi(hit)
                        }
                    },
                )
            },
    ) {
        val z = camera.zoom * density
        val w = size.width; val h = size.height
        val pivot = Offset(w / 2, h * camera.anchorY)
        val c = camera.center
        fun sx(x: Float) = pivot.x + (x - c.x) * z
        fun sy(y: Float) = pivot.y - (y - c.y) * z
        val reach = hypot(w, h) / z
        fun visible(x: Float, y: Float, pad: Float) = kotlin.math.abs(x - c.x) < reach + pad && kotlin.math.abs(y - c.y) < reach + pad

        drawRect(col.land)
        withTransform({ rotate(-Math.toDegrees(camera.rotation.toDouble()).toFloat(), pivot) }) {
            // water
            polyline(river.map { Offset(sx(it.x), sy(it.y)) }, col.water, 78f * z, StrokeCap.Butt)
            drawPath(Path().apply { lake.forEachIndexed { i, p -> if (i == 0) moveTo(sx(p.x), sy(p.y)) else lineTo(sx(p.x), sy(p.y)) }; close() }, col.water)
            // parks and buildings
            for (b in city.blocks) if (b.park && visible(b.x0, b.y0, 300f)) drawRect(col.park, Offset(sx(b.x0), sy(b.y1)), Size((b.x1 - b.x0) * z, (b.y1 - b.y0) * z))
            if (camera.zoom > 0.2f) for (b in city.buildings) {
                if (!visible(b.x0, b.y0, 120f)) continue
                drawRect(if (b.shade > 0.5f) col.building else col.building2, Offset(sx(b.x0), sy(b.y1)), Size((b.x1 - b.x0) * z, (b.y1 - b.y0) * z))
            }
            // roads: casing, then fill; minor first so avenues sit on top
            for (pass in 0..3) {
                val major = pass >= 2; val casing = pass % 2 == 0
                val width = (if (major) 20f else 11f) * z + (if (casing) 2.5f * density else 0f)
                val color = if (casing) col.casing else if (major) col.major else col.minor
                for (r in city.roads) {
                    if (r.major != major) continue
                    val a = city.nodes[r.a]; val b = city.nodes[r.b]
                    if (!visible(a.x, a.y, 250f)) continue
                    drawLine(color, Offset(sx(a.x), sy(a.y)), Offset(sx(b.x), sy(b.y)), max(width, 1.2f * density), StrokeCap.Round)
                }
            }
            // route still ahead
            nav.route?.let { route ->
                val pts = ArrayList<Offset>()
                val (start, _) = route.at(nav.progress)
                pts += Offset(sx(start.x), sy(start.y))
                for (i in route.points.indices) if (route.cumulative[i] > nav.progress) pts += Offset(sx(route.points[i].x), sy(route.points[i].y))
                polyline(pts, col.routeCasing, max(16f * z, 9f * density), StrokeCap.Round)
                polyline(pts, col.route, max(11f * z, 6f * density), StrokeCap.Round)
                val end = route.points.last()
                drawCircle(Color.White, 9f * density, Offset(sx(end.x), sy(end.y)))
                drawCircle(col.route, 6f * density, Offset(sx(end.x), sy(end.y)))
            }
        }
        // places (kept upright)
        for (poi in city.pois) {
            val p = city.nodes[poi.node]
            if (!visible(p.x, p.y, 0f)) continue
            val s = project(p, camera, w, h, z)
            if (s.x < -50 || s.y < -50 || s.x > w + 50 || s.y > h + 50) continue
            val pc = poiColor(poi.kind)
            drawCircle(col.halo, 11f * density, s)
            drawCircle(pc, 8f * density, s)
            if (camera.zoom > 0.32f) {
                val t = measurer.measure(poi.name, labelStyle)
                drawText(t, topLeft = Offset(s.x + 14 * density, s.y - t.size.height / 2f))
            }
        }
        // the car
        val cs = project(nav.position, camera, w, h, z)
        val screenAngle = -(nav.heading + camera.rotation)   // y-down screen angle
        drawCircle(col.route.copy(alpha = 0.18f), 30f * density, cs)
        rotate(Math.toDegrees(screenAngle.toDouble()).toFloat() + 90f, cs) {
            val s = density
            val arrow = Path().apply {
                moveTo(cs.x, cs.y - 15 * s); lineTo(cs.x + 11 * s, cs.y + 12 * s); lineTo(cs.x, cs.y + 6 * s); lineTo(cs.x - 11 * s, cs.y + 12 * s); close()
            }
            drawPath(arrow, Color.White)
            drawPath(arrow, col.route, style = Stroke(2.5f * s, join = StrokeJoin.Round))
        }
    }
}

/** World point to view pixels, with the camera's rotation. */
fun project(p: P, cam: MapCamera, w: Float, h: Float, zPx: Float): Offset {
    val dx = (p.x - cam.center.x) * zPx; val dy = (p.y - cam.center.y) * zPx
    val r = cam.rotation
    val rx = dx * cos(r) - dy * sin(r); val ry = dx * sin(r) + dy * cos(r)
    return Offset(w / 2 + rx, h * cam.anchorY - ry)
}

fun poiColor(k: PoiKind): Color = when (k) {
    PoiKind.HOME, PoiKind.WORK -> Color(0xFF3E8BFF)
    PoiKind.CHARGER, PoiKind.FUEL -> Color(0xFF35C77C)
    PoiKind.FOOD -> Color(0xFFFF9F43)
    PoiKind.SHOP -> Color(0xFFB388FF)
    PoiKind.PARK -> Color(0xFF4CAF50)
    PoiKind.HEALTH -> Color(0xFFFF4D4F)
    PoiKind.TRANSIT, PoiKind.AIRPORT -> Color(0xFF26C6DA)
}

private fun DrawScope.polyline(pts: List<Offset>, color: Color, width: Float, cap: StrokeCap) {
    if (pts.size < 2) return
    val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y) }
    drawPath(path, color, style = Stroke(width, cap = cap, join = StrokeJoin.Round))
}
