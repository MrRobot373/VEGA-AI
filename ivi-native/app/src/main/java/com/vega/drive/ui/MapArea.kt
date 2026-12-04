package com.vega.drive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.drive.map.CityMap
import com.vega.drive.map.MapCamera
import com.vega.drive.map.P
import com.vega.drive.map.Poi
import com.vega.drive.map.PoiKind
import com.vega.drive.map.Turn
import com.vega.drive.map.poiColor
import com.vega.drive.state.CarState
import com.vega.drive.state.NavState
import com.vega.drive.state.Panel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

fun distanceText(m: Float): String = if (m >= 1000) String.format(java.util.Locale.US, "%.1f km", m / 1000) else "${(m / 10).roundToInt() * 10} m"

fun kindIcon(k: PoiKind): ImageVector = when (k) {
    PoiKind.HOME -> Icons.Rounded.Home
    PoiKind.WORK -> Icons.Rounded.Work
    PoiKind.CHARGER -> Icons.Rounded.EvStation
    PoiKind.FOOD -> Icons.Rounded.LocalCafe
    PoiKind.SHOP -> Icons.Rounded.ShoppingBag
    PoiKind.TRANSIT -> Icons.Rounded.Train
    PoiKind.PARK -> Icons.Rounded.Park
    PoiKind.HEALTH -> Icons.Rounded.LocalHospital
    PoiKind.AIRPORT -> Icons.Rounded.Flight
    PoiKind.FUEL -> Icons.Rounded.LocalGasStation
}

/** The map with everything that floats on it: status, search, guidance, route preview, zoom. */
@Composable
fun MapArea(car: CarState, nav: NavState, camera: MapCamera, now: LocalTime, modifier: Modifier = Modifier) {
    Box(modifier) {
        CityMap(nav, camera, T.c.dark, Modifier.fillMaxSize()) { poi -> if (!nav.navigating) previewTo(nav, camera, poi) }
        // top scrim so the status text reads on any part of the map
        Box(Modifier.fillMaxWidth().height(90.dp).background(Brush.verticalGradient(listOf(T.c.bg.copy(alpha = 0.75f), Color.Transparent))))
        StatusBar(car, now, Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 26.dp))

        val route = nav.route
        when {
            nav.navigating && route != null -> {
                TurnBanner(nav, Modifier.align(Alignment.TopStart).padding(20.dp))
                TripCard(nav, now, Modifier.align(Alignment.BottomStart).padding(20.dp)) { nav.cancel(); car.say("Navigation ended") }
            }
            route != null -> RoutePreview(car, nav, now, Modifier.align(Alignment.BottomStart).padding(20.dp))
            else -> SearchPill(Modifier.align(Alignment.TopStart).padding(20.dp)) { car.open(Panel.NAV) }
        }
        nav.arrivedAt?.let { poi ->
            Card(Modifier.align(Alignment.TopStart).padding(top = 92.dp, start = 20.dp).width(420.dp)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Flag, null, tint = T.c.green, modifier = Modifier.size(30.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Label("You have arrived", 18, FontWeight.SemiBold); Label(poi.name, 15, color = T.c.dim)
                    }
                    Icon(Icons.Rounded.Close, "Dismiss", tint = T.c.dim, modifier = Modifier.size(28.dp).press { nav.arrivedAt = null })
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MapButton(Icons.Rounded.Add, "Zoom in") { camera.zoom = (camera.zoom * 1.4f).coerceAtMost(3f) }
            MapButton(Icons.Rounded.Remove, "Zoom out") { camera.zoom = (camera.zoom / 1.4f).coerceAtLeast(0.12f) }
            MapButton(Icons.Rounded.MyLocation, "Re-centre", active = !camera.follow) { camera.follow = true; camera.zoom = if (nav.navigating) 0.9f else 0.55f }
        }
    }
}

fun previewTo(nav: NavState, camera: MapCamera, poi: Poi) {
    if (!nav.preview(poi)) return
    val r = nav.route ?: return
    val minX = r.points.minOf { it.x }; val maxX = r.points.maxOf { it.x }; val minY = r.points.minOf { it.y }; val maxY = r.points.maxOf { it.y }
    camera.follow = false; camera.rotation = 0f; camera.anchorY = 0.5f
    // fit the route into the part of the map right of the preview card (which sits bottom-left, 560 wide)
    val regionW = (camera.viewW - 620f).coerceAtLeast(300f); val regionH = camera.viewH - 140f
    val zoom = minOf(regionW / (maxX - minX + 300f), regionH / (maxY - minY + 300f)).coerceIn(0.12f, 1.2f)
    val regionCx = 580f + regionW / 2; val regionCy = 90f + regionH / 2
    camera.zoom = zoom
    camera.center = P((minX + maxX) / 2 - (regionCx - camera.viewW / 2) / zoom, (minY + maxY) / 2 + (regionCy - camera.viewH / 2) / zoom)
}

@Composable
private fun MapButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(T.c.card.copy(alpha = 0.95f)).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (active) T.c.accent else T.c.text, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun StatusBar(car: CarState, now: LocalTime, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Label(now.format(DateTimeFormatter.ofPattern(if (car.clock24h) "HH:mm" else "h:mm a")), 20, FontWeight.SemiBold)
        Label("${car.outsideTemp.roundToInt()}°C", 18, color = T.c.dim)
        Icon(Icons.Rounded.SignalCellularAlt, "Signal", tint = T.c.dim, modifier = Modifier.size(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.press { car.open(Panel.CONTROLS) }) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(T.c.cardHi), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, null, tint = T.c.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp)); Label(car.profile, 17, FontWeight.Medium)
        }
    }
}

@Composable
private fun SearchPill(modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.width(380.dp).height(60.dp).clip(RoundedCornerShape(16.dp)).background(T.c.card.copy(alpha = 0.96f)).press(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = T.c.dim, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp)); Label("Where to?", 19, color = T.c.dim)
    }
}

fun turnIcon(t: Turn): ImageVector = when (t) {
    Turn.LEFT -> Icons.Rounded.TurnLeft
    Turn.RIGHT -> Icons.Rounded.TurnRight
    Turn.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    Turn.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    Turn.ARRIVE -> Icons.Rounded.Flag
    else -> Icons.Rounded.Straight
}

private fun turnText(t: Turn, street: String) = when (t) {
    Turn.LEFT -> "Turn left onto $street"
    Turn.RIGHT -> "Turn right onto $street"
    Turn.SLIGHT_LEFT -> "Bear left onto $street"
    Turn.SLIGHT_RIGHT -> "Bear right onto $street"
    Turn.ARRIVE -> "Arrive at $street"
    Turn.STRAIGHT -> "Continue onto $street"
    Turn.START -> "Head along $street"
}

@Composable
private fun TurnBanner(nav: NavState, modifier: Modifier) {
    val r = nav.route ?: return
    val m = r.nextManeuver(nav.progress)
    Row(modifier.width(460.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B5FCC)).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(turnIcon(m.turn), null, tint = Color.White, modifier = Modifier.size(58.dp))
        Column(Modifier.padding(start = 16.dp)) {
            Label(distanceText(m.at - nav.progress), 30, FontWeight.SemiBold, Color.White)
            Label(turnText(m.turn, m.street), 17, FontWeight.Medium, Color.White.copy(alpha = 0.9f), maxLines = 2)
        }
    }
}

@Composable
private fun TripCard(nav: NavState, now: LocalTime, modifier: Modifier, onEnd: () -> Unit) {
    val left = nav.remaining
    val min = nav.minutes(left)
    Card(modifier.width(460.dp)) {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(now.plusMinutes(min.toLong()).format(DateTimeFormatter.ofPattern("h:mm a")), 26, FontWeight.SemiBold)
                Label("$min min · ${distanceText(left)}", 16, color = T.c.dim)
            }
            Pill("End", modifier = Modifier.widthIn(min = 100.dp), onClick = onEnd)
        }
    }
}

@Composable
private fun RoutePreview(car: CarState, nav: NavState, now: LocalTime, modifier: Modifier) {
    val r = nav.route ?: return
    val min = nav.minutes(r.length)
    val arrivalBattery = (car.battery - r.length / 1000f * 0.15f / 75f * 100f).roundToInt()
    Card(modifier.width(520.dp)) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(poiColor(r.destination.kind)), contentAlignment = Alignment.Center) {
                    Icon(kindIcon(r.destination.kind), null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Label(r.destination.name, 20, FontWeight.SemiBold); Label(r.destination.address, 14, color = T.c.dim)
                }
                Icon(Icons.Rounded.Close, "Cancel", tint = T.c.dim, modifier = Modifier.size(30.dp).press { nav.cancel() })
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Stat("$min min", "Arrive ${now.plusMinutes(min.toLong()).format(DateTimeFormatter.ofPattern("h:mm a"))}")
                Stat(distanceText(r.length), "via ${r.streets.groupBy { it }.maxBy { it.value.size }.key}")
                Stat("$arrivalBattery %", "Battery on arrival")
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("Start", active = true, modifier = Modifier.weight(1f)) {
                    if (car.frunkOpen || car.trunkOpen) car.say("Closing the trunks before driving")
                    nav.start(); car.panel = Panel.NONE
                }
                Pill("Cancel", modifier = Modifier.width(140.dp)) { nav.cancel() }
            }
        }
    }
}

@Composable
private fun Stat(big: String, small: String) {
    Column { Label(big, 22, FontWeight.SemiBold); Label(small, 13, color = T.c.dim) }
}

/** Search panel: query field, categories, results with distance from the car. */
@Composable
fun NavPanel(car: CarState, nav: NavState, camera: MapCamera, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    Column(modifier.padding(22.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("Navigate", 24, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            CloseButton(Modifier) { car.panel = Panel.NONE }
        }
        Row(
            Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(T.c.cardHi).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = T.c.dim, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Label("Search places", 19, color = T.c.faint)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = style(19.sp, color = T.c.text), cursorBrush = SolidColor(T.c.accent), modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = T.c.dim, modifier = Modifier.size(26.dp).press { query = "" })
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, q) in listOf("Charging" to "charg", "Food" to "food", "Shopping" to "shop", "Parks" to "park")) Chip(label, query == q) { query = if (query == q) "" else q }
        }
        Spacer(Modifier.height(10.dp))
        val results = remember(query, nav.position) {
            nav.city.search(query).sortedBy { (nav.city.nodes[it.node] - nav.position).len() }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (query.isEmpty() && nav.recents.isNotEmpty()) {
                item { Label("Recent", 14, FontWeight.Medium, T.c.faint, Modifier.padding(vertical = 8.dp)) }
                items(nav.recents.toList()) { PlaceRow(it, nav) { previewTo(nav, camera, it); car.panel = Panel.NONE } }
                item { Label("Nearby", 14, FontWeight.Medium, T.c.faint, Modifier.padding(vertical = 8.dp)) }
            }
            items(results) { PlaceRow(it, nav) { previewTo(nav, camera, it); car.panel = Panel.NONE } }
            if (results.isEmpty()) item { Label("No places match “$query”", 16, color = T.c.dim, modifier = Modifier.padding(vertical = 20.dp)) }
        }
    }
}

@Composable
private fun PlaceRow(poi: Poi, nav: NavState, onClick: () -> Unit) {
    val d = (nav.city.nodes[poi.node] - nav.position).len() * 1.25f   // street distance is longer than straight-line
    Row(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)).press(onClick = onClick).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(poiColor(poi.kind)), contentAlignment = Alignment.Center) {
            Icon(kindIcon(poi.kind), null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Label(poi.name, 17, FontWeight.Medium); Label(poi.address, 14, color = T.c.dim)
        }
        Label(distanceText(d), 15, color = T.c.dim)
    }
}
