package com.vega.ivi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vega.ivi.apps.Providers
import com.vega.ivi.core.NavApp
import com.vega.ivi.core.Place
import com.vega.ivi.core.Route
import com.vega.ivi.core.VegaController
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.Powertrain
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.roundToInt

@Composable
private fun StaticMap(modifier: Modifier) {
    val c = V.c
    androidx.compose.foundation.Canvas(modifier.background(if (c.dark) androidx.compose.ui.graphics.Color(0xFF1B1F24) else androidx.compose.ui.graphics.Color(0xFFE9ECEF))) {
        val road = if (c.dark) androidx.compose.ui.graphics.Color(0xFF2E343C) else androidx.compose.ui.graphics.Color.White
        for (i in 0..14) drawLine(road, androidx.compose.ui.geometry.Offset(i * size.width / 12f, 0f), androidx.compose.ui.geometry.Offset(i * size.width / 12f - 180f, size.height), if (i % 4 == 0) 14f else 5f)
        for (j in 0..8) drawLine(road, androidx.compose.ui.geometry.Offset(0f, j * size.height / 7f), androidx.compose.ui.geometry.Offset(size.width, j * size.height / 7f + 60f), if (j % 3 == 0) 12f else 4f)
        drawCircle(c.accent.copy(alpha = 0.2f), 30f, center); drawCircle(c.accent, 12f, center)
    }
}

/** Home stage: live OpenStreetMap vector map (OpenFreeMap), place search, route preview and Google Maps handoff. */
@Composable
fun MapStage(vm: VegaController, modifier: Modifier = Modifier) {
    val user by vm.store.user.collectAsState()
    val navQuery by vm.navQuery.collectAsState()
    val scope = rememberCoroutineScope()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var route by remember { mutableStateOf<Route?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var mapError by remember { mutableStateOf(false) }
    val styleUrl = if (V.c.dark) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/positron"
    val here = vm.places.lastLocation()
    val lat = here?.latitude ?: user.demoLat
    val lon = here?.longitude ?: user.demoLon
    val accent = V.c.accent
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun drawRoute(r: Route?) {
        val m = map ?: return
        m.getStyle { st ->
            val line = r?.let { Feature.fromGeometry(LineString.fromLngLats(it.points.map { (a, b) -> Point.fromLngLat(b, a) })) }
            (st.getSource("route") as? GeoJsonSource)?.setGeoJson(line ?: Feature.fromGeometry(LineString.fromLngLats(emptyList())))
            if (r != null && r.points.size > 1) {
                val b = LatLngBounds.Builder().apply { r.points.forEach { include(LatLng(it.first, it.second)) } }.build()
                m.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 120))
            }
        }
    }

    suspend fun search(q: String) {
        status = "Searching…"; route = null; drawRoute(null)
        vm.places.search(q, lat, lon).onSuccess { results = it; status = if (it.isEmpty()) "No places found for \"$q\"." else null }
            .onFailure { results = emptyList(); status = "Search needs an internet connection." }
    }

    suspend fun preview(p: Place) {
        results = emptyList(); status = "Calculating route…"
        vm.places.route(lat, lon, p).onSuccess { route = it; status = null; drawRoute(it) }
            .onFailure { status = "Couldn't get a route (offline?)."; route = null }
    }

    LaunchedEffect(navQuery) { navQuery?.let { query = it; search(it); results.firstOrNull()?.let { p -> preview(p) } } }

    Box(modifier.clipToBounds()) {
        if (LocalStaticRender.current) StaticMap(Modifier.fillMaxSize()) else AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            MapLibre.getInstance(ctx)
            MapView(ctx).apply {
                onCreate(null); onStart(); onResume()
                mapView = this
                getMapAsync { m ->
                    map = m
                    m.uiSettings.isCompassEnabled = false
                    m.uiSettings.isAttributionEnabled = true
                    m.uiSettings.isLogoEnabled = false
                    m.cameraPosition = CameraPosition.Builder().target(LatLng(lat, lon)).zoom(14.5).build()
                    m.setStyle(styleUrl) { st ->
                        st.addSource(GeoJsonSource("route"))
                        st.addLayer(LineLayer("route-line", "route").withProperties(
                            PropertyFactory.lineColor(android.graphics.Color.argb(255, (accent.red * 255).toInt(), (accent.green * 255).toInt(), (accent.blue * 255).toInt())),
                            PropertyFactory.lineWidth(7f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
                        st.addSource(GeoJsonSource("me", Feature.fromGeometry(Point.fromLngLat(lon, lat))))
                        st.addLayer(CircleLayer("me-halo", "me").withProperties(PropertyFactory.circleRadius(18f), PropertyFactory.circleColor("#64B6D9"), PropertyFactory.circleOpacity(0.2f)))
                        st.addLayer(CircleLayer("me-dot", "me").withProperties(PropertyFactory.circleRadius(8f), PropertyFactory.circleColor("#64B6D9"),
                            PropertyFactory.circleStrokeColor("#FFFFFF"), PropertyFactory.circleStrokeWidth(3f)))
                    }
                }
                addOnDidFailLoadingMapListener { mapError = true }
            }
        }, update = { mv ->
            map?.getStyle { st -> if (st.uri != styleUrl) map?.setStyle(styleUrl) }
        })
        DisposableEffect(lifecycle) {
            val obs = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> mapView?.onStart(); Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView?.onPause(); Lifecycle.Event.ON_STOP -> mapView?.onStop()
                    else -> Unit
                }
            }
            lifecycle.addObserver(obs)
            onDispose { lifecycle.removeObserver(obs); mapView?.onPause(); mapView?.onStop(); mapView?.onDestroy() }
        }

        if (mapError) {
            Box(Modifier.fillMaxSize().background(V.c.bg), contentAlignment = Alignment.Center) {
                Empty("Map unavailable offline", "Live map tiles need an internet connection. Navigation can still hand off to Google Maps.")
            }
        }

        // search
        Column(Modifier.padding(start = 20.dp, top = 64.dp).width(440.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = V.c.text2)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Navigate", color = V.c.text3, fontSize = 17.sp)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 17.sp),
                        cursorBrush = SolidColor(V.c.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { scope.launch { search(query) } }), modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty() || route != null) Icon(Icons.Default.Close, "Clear", tint = V.c.text2, modifier = Modifier.size(28.dp).clickable {
                    query = ""; results = emptyList(); route = null; status = null; drawRoute(null); vm.clearNav()
                })
            }
            if (results.isEmpty() && route == null && status == null) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pt = vm.profile.powertrain
                    val poi = when { pt == Powertrain.BEV -> "EV charging" to "EV charging station"; pt == Powertrain.CNG -> "CNG" to "CNG station"; else -> "Fuel" to "petrol pump" }
                    listOf(poi, "Parking" to "parking", "Food" to "restaurant", "Railway station" to "railway station").forEach { (label, q) ->
                        Chip(label, false) { query = q; scope.launch { search(q) } }
                    }
                }
            }
            status?.let { Text(it, color = V.c.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).background(V.c.surface).padding(12.dp)) }
            if (results.isNotEmpty()) {
                LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 380.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface)) {
                    items(results) { p ->
                        Row(Modifier.fillMaxWidth().clickable { scope.launch { preview(p) } }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Place, null, tint = V.c.accent)
                            Spacer(Modifier.width(12.dp))
                            Column { Text(p.name, color = V.c.text, fontSize = 16.sp); if (p.detail.isNotBlank()) Text(p.detail, color = V.c.text2, fontSize = 13.sp, maxLines = 1) }
                        }
                    }
                }
            }
            route?.let { r ->
                Panel(Modifier.padding(top = 10.dp).fillMaxWidth()) {
                    Text(r.to.name, color = V.c.text, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                    Text(r.to.detail, color = V.c.text2, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${r.durationMin.roundToInt()} min", color = V.c.text, fontSize = 28.sp, fontWeight = FontWeight.Light)
                        Spacer(Modifier.width(12.dp))
                        Text("${"%.1f".format(r.distanceKm)} km", color = V.c.text2, fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Text("Route: ${r.source}. Typical drive time, no live traffic.", color = V.c.text3, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    val gm = vm.providers.firstInstalled(Providers.Pkg.MAPS) != null
                    Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(V.c.accent)
                        .clickable { if (gm) vm.providers.navigate(r.to.name, r.to.lat, r.to.lon) else vm.toast("Google Maps isn't installed; showing the route preview only.") },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Navigation, null, tint = V.c.onAccent)
                        Spacer(Modifier.width(8.dp))
                        Text(if (gm) "Start in Google Maps" else "Route preview", color = V.c.onAccent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (user.navApp == NavApp.IN_APP) Text("Turn-by-turn guidance runs in Google Maps; VEGA shows the preview.", color = V.c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        RoundIcon(Icons.Default.MyLocation, "Recenter", {
            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 15.0))
        }, size = 56.dp, bg = V.c.surface, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 120.dp))
        Text("© OpenStreetMap contributors · OpenFreeMap", color = V.c.text3, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 100.dp))
    }
}
