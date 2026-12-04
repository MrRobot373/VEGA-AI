package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gemai.demoui.CabinViewModel
import com.gemai.demoui.model.NavMode
import com.gemai.demoui.model.Place
import com.gemai.demoui.model.origin
import com.gemai.demoui.model.places
import com.gemai.demoui.model.routesFor
import java.util.Calendar

@Composable
fun MapPane(model: CabinViewModel, modifier: Modifier = Modifier) {
    val state = model.state
    Box(modifier.background(Color(0xFF101418))) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        model.pan(-drag.x / 900f, -drag.y / 900f)
                    }
                },
        ) {
            val zoom = state.mapZoom
            fun world(x: Float, y: Float): Offset {
                val scale = zoom * size.width / 1340f
                val ox = size.width / 2f - (1500f + state.mapPanX) * scale
                val oy = size.height / 2f - (1500f + state.mapPanY) * scale
                return Offset(x * scale + ox, y * scale + oy)
            }
            drawRect(Color(0xFF142028))
            val dest = places.find { it.id == state.destination }
            val routes = dest?.let { routesFor(it) }.orEmpty()
            if (dest != null && state.navMode == NavMode.Preview) {
                routes.forEachIndexed { index, route ->
                    if (index == state.routeIndex) return@forEachIndexed
                    drawRoute(route.points, ::world, Color(0xFF708499), 7f)
                }
            }
            if (dest != null && (state.navMode == NavMode.Preview || state.navMode == NavMode.Navigating)) {
                routes.getOrNull(state.routeIndex)?.let { drawRoute(it.points, ::world, Color(0xFF4DA3FF), 12f) }
            }
            places.forEach { place ->
                val hiddenHome = place.kind == "home" || place.kind == "work"
                val hiddenCharge = place.kind == "charging" && !state.showChargers && state.destination != place.id
                if (hiddenHome || hiddenCharge) return@forEach
                val p = world(place.x, place.y)
                val color = if (place.kind == "charging") Color(GemColors.Green) else Color(0xFFD7DEE6)
                drawCircle(Color(0xCC000000), 18f, p)
                drawCircle(color, 8f, p)
                if (state.mapLabels) {
                    // labels are drawn as markers only; names appear in the search list
                }
            }
            val car = world(origin.x, origin.y)
            drawCircle(Color(0xFFF16B68), 16f, car)
            drawCircle(Color.White, 5f, car)
        }

        if (state.navMode == NavMode.Search || state.navMode == NavMode.Preview || state.navMode == NavMode.Navigating) {
            SearchSheet(model, Modifier.at(20f, 80f, 420f, 640f))
        } else {
            Row(
                Modifier
                    .at(20f, 80f, 340f, 80f)
                    .clip(RoundedCornerShape(40.dp))
                    .background(Color(0xE6000000))
                    .clickable { model.searchNav() }
                    .padding(start = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", color = Color(0x66FFFFFF), fontSize = 22.sp)
                Spacer(Modifier.width(30.dp))
                Text("Navigate", color = Color(0x66FFFFFF), fontSize = 20.sp, modifier = Modifier.weight(1f))
            }
        }

        RoundMapButton("N", modifier = Modifier.align(Alignment.TopEnd).offset(x = (-17).dp, y = 80.dp)) { model.recenter() }
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-17).dp, y = 180.dp)
                .size(80.dp, 174.dp)
                .clip(RoundedCornerShape(40.dp))
                .background(Color(0xE6000000)),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            MapSymbol("+") { model.zoom(0.25f) }
            MapSymbol("−") { model.zoom(-0.25f) }
        }
        RoundMapButton(
            if (state.showChargers) "⚡" else "⌁",
            state.showChargers,
            Modifier.align(Alignment.TopEnd).offset(x = (-17).dp, y = 859.dp),
        ) { model.toggleChargers() }
        RoundMapButton(
            "⚙",
            state.mapSettingsOpen,
            Modifier.align(Alignment.TopEnd).offset(x = (-17).dp, y = 959.dp),
        ) { model.toggleMapSettings() }
        if (state.mapSettingsOpen) {
            Column(
                Modifier.align(Alignment.TopEnd).offset(x = (-110).dp, y = 780.dp).width(280.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color(0xF01D2128)).padding(16.dp),
            ) {
                Text("Map display", color = Color.White, fontSize = 18.sp)
                Text(
                    if (state.mapLabels) "Places and street names on" else "Places and street names off",
                    color = Color.White,
                    modifier = Modifier.clickable { model.toggleMapLabels() }.padding(vertical = 10.dp),
                )
                Text("Close", color = Color(0xFFB9CBDD), modifier = Modifier.clickable { model.toggleMapSettings() })
            }
        }

        if (state.navMode == NavMode.Navigating) {
            val dest = places.find { it.name == state.destination }
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE6000000))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("↑", color = Color(GemColors.Blue), fontSize = 28.sp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(dest?.name ?: "Destination", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Text("Continue on the highlighted route", color = Color(0x99FFFFFF), fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun StatusStrip(model: CabinViewModel, expanded: Boolean, modifier: Modifier) {
    val state = model.state
    val cal = Calendar.getInstance()
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val use12 = state.prefs["timeFormat"] != "24-hour"
    val label = if (use12) {
        val hour = hour24 % 12
        val h = if (hour == 0) 12 else hour
        val suffix = if (hour24 < 12) "AM" else "PM"
        "%d:%02d %s".format(h, minute, suffix)
    } else {
        "%02d:%02d".format(hour24, minute)
    }
    val unit = state.prefs["temperatureUnit"] ?: "°C"
    val outside = if (unit == "°F") (state.outsideTemp * 9f / 5f + 32).toInt() else state.outsideTemp
    Box(modifier) {
        val iconLeft = if (expanded) 800f else 20f
        Row(Modifier.at(iconLeft, 10f, 200f, 48f), verticalAlignment = Alignment.CenterVertically) {
            LockGlyph(state.locked)
            Spacer(Modifier.width(12.dp))
            BluetoothGlyph()
            Spacer(Modifier.width(12.dp))
            SignalGlyph()
        }
        Row(
            Modifier.at(700f, 22f, 590f, 25f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            Text("$outside $unit", color = Color.White, fontSize = 20.sp)
            Spacer(Modifier.width(50.dp))
            Text(label, color = Color.White, fontSize = 20.sp)
        }
    }
}

@Composable
private fun SearchSheet(model: CabinViewModel, modifier: Modifier) {
    val state = model.state
    val destination = places.find { it.id == state.destination }
    val routes = model.currentRoutes()
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF0111111))
            .padding(14.dp),
    ) {
        when (state.navMode) {
            NavMode.Preview -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("←", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { model.searchNav() }.padding(8.dp))
                    Text("Routes", color = Color.White, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    Text("✕", color = Color.White, fontSize = 20.sp, modifier = Modifier.clickable { model.endNav() }.padding(8.dp))
                }
                Text("Current location", color = Color(0x88FFFFFF), fontSize = 14.sp)
                Text(destination?.name ?: "", color = Color.White, fontSize = 22.sp)
                Text(destination?.detail ?: "", color = Color(0x88FFFFFF), fontSize = 14.sp)
                routes.forEachIndexed { index, route ->
                    val selected = index == state.routeIndex
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0x334DA3FF) else Color(0x11FFFFFF))
                            .clickable { model.selectRoute(index) }
                            .padding(12.dp),
                    ) {
                        Text("${route.minutes} min", color = Color.White, fontSize = 22.sp)
                        Text("${route.distanceKm} km · ${route.label}", color = Color(0xAAFFFFFF), fontSize = 14.sp)
                    }
                }
                val chosen = routes.getOrNull(state.routeIndex)
                if (chosen != null) {
                    Text("Arrival battery ${(100 - kotlin.math.ceil(chosen.distanceKm * 0.7f)).toInt()}%", color = Color(0xAAFFFFFF), fontSize = 14.sp)
                }
                ActionChip("Start navigation") { model.startNav() }
                Text("Demo route", color = Color(0x66FFFFFF), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
            NavMode.Navigating -> {
                val chosen = routes.getOrNull(state.routeIndex)
                Text(chosen?.instruction ?: "Continue", color = Color.White, fontSize = 22.sp)
                Text(chosen?.street ?: "", color = Color(0xAAFFFFFF), fontSize = 16.sp)
                Text(destination?.name ?: "", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
                if (chosen != null) Text("${chosen.minutes} min · ${chosen.distanceKm} km", color = Color(0xAAFFFFFF))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                    ActionChip("End") { model.endNav() }
                    ActionChip("Change") { model.searchNav() }
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = state.navQuery,
                        onValueChange = model::setQuery,
                        textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                        modifier = Modifier.weight(1f).padding(8.dp),
                        decorationBox = { inner ->
                            Box {
                                if (state.navQuery.isEmpty()) Text("Where to?", color = Color(0x66FFFFFF), fontSize = 18.sp)
                                inner()
                            }
                        },
                    )
                    Text("✕", color = Color.White, modifier = Modifier.clickable {
                        if (state.navQuery.isEmpty()) model.endNav() else model.setQuery("")
                    }.padding(8.dp))
                }
                if (state.navQuery.isEmpty()) {
                    places.take(2).forEach { place ->
                        val minutes = routesFor(place).first().minutes
                        Text("${place.name} · $minutes min", color = Color.White, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().clickable { model.selectPlace(place.id) }.padding(vertical = 8.dp))
                    }
                }
                Text(if (state.navQuery.isEmpty()) "Explore nearby · Midtown" else "Search results · ${model.filteredPlaces().size} places", color = Color(0x88FFFFFF), fontSize = 13.sp)
                model.filteredPlaces().forEach { place ->
                    val km = routesFor(place).first().distanceKm
                    Column(Modifier.fillMaxWidth().clickable { model.selectPlace(place.id) }.padding(vertical = 8.dp)) {
                        Text(place.name, color = Color.White, fontSize = 18.sp)
                        Text("${place.detail} · $km km", color = Color(0x88FFFFFF), fontSize = 13.sp)
                    }
                }
                if (model.filteredPlaces().isEmpty()) Text("No places found. Try park, coffee or charging.", color = Color(0xAAFFFFFF))
                Text("Current location · Brookwood", color = Color(0x66FFFFFF), fontSize = 12.sp)
            }
        }
    }
}

private fun DrawScope.drawRoute(
    points: List<Pair<Float, Float>>,
    world: (Float, Float) -> Offset,
    color: Color,
    width: Float,
) {
    if (points.size < 2) return
    val path = Path()
    val start = world(points.first().first, points.first().second)
    path.moveTo(start.x, start.y)
    if (points.size >= 3) {
        val mid = world(points[1].first, points[1].second)
        val end = world(points[2].first, points[2].second)
        path.quadraticBezierTo(mid.x, mid.y, end.x, end.y)
    }
    drawPath(path, color, style = Stroke(width))
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 16.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(GemColors.Blue))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

@Composable
private fun RoundMapButton(label: String, active: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(80.dp)
            .clip(CircleShape)
            .background(if (active) Color(GemColors.Blue) else Color(0xE6000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 18.sp) }
}

@Composable
private fun MapSymbol(label: String, onClick: () -> Unit) {
    Box(Modifier.size(80.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 28.sp)
    }
}
