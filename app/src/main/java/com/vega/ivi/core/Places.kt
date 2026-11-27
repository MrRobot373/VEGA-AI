package com.vega.ivi.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class Place(val name: String, val detail: String, val lat: Double, val lon: Double)
data class Route(val points: List<Pair<Double, Double>>, val distanceKm: Double, val durationMin: Double, val to: Place, val source: String)

/** Free, keyless map services: Photon geocoding (OSM data) and the public OSRM router. Network required. */
class PlaceService(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    @SuppressLint("MissingPermission")
    fun lastLocation(): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "VEGA-IVI-demo/0.5")
        c.connectTimeout = 8000; c.readTimeout = 10000
        return c.inputStream.use { it.readBytes().decodeToString() }
    }

    suspend fun search(query: String, lat: Double, lon: Double): Result<List<Place>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("https://photon.komoot.io/api/?limit=8&q=${Uri.encode(query)}&lat=$lat&lon=$lon")
            val features = json.parseToJsonElement(body).jsonObject["features"]?.jsonArray ?: JsonArray(emptyList())
            features.map { f ->
                val p = f.jsonObject["properties"]!!.jsonObject
                val c = f.jsonObject["geometry"]!!.jsonObject["coordinates"]!!.jsonArray
                fun s(k: String) = p[k]?.jsonPrimitive?.content
                Place(s("name") ?: s("street") ?: query, listOfNotNull(s("street"), s("district"), s("city"), s("state")).distinct().joinToString(", "),
                    c[1].jsonPrimitive.double, c[0].jsonPrimitive.double)
            }
        }
    }

    suspend fun route(fromLat: Double, fromLon: Double, to: Place): Result<Route> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;${to.lon},${to.lat}?overview=full&geometries=geojson")
            val r = json.parseToJsonElement(body).jsonObject["routes"]!!.jsonArray.first().jsonObject
            val coords = r["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.map { it.jsonArray[1].jsonPrimitive.double to it.jsonArray[0].jsonPrimitive.double }
            Route(coords, r["distance"]!!.jsonPrimitive.double / 1000, r["duration"]!!.jsonPrimitive.double / 60, to, "OSRM / OpenStreetMap")
        }
    }
}

@Serializable
data class CalEvent(val id: Long, val title: String, val start: String, val durationMin: Int = 60, val location: String = "", val demo: Boolean = false) {
    val startTime: LocalDateTime get() = LocalDateTime.parse(start)
}

/** Local, offline calendar (no account sync). Demo events are flagged. */
class CalendarStore(context: Context) {
    private val file = File(context.filesDir, "calendar.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _events = MutableStateFlow(load())
    val events: StateFlow<List<CalEvent>> = _events.asStateFlow()

    private fun load(): List<CalEvent> = runCatching { json.decodeFromString<List<CalEvent>>(file.readText()) }.getOrElse {
        val today = LocalDateTime.now().withSecond(0).withNano(0)
        listOf(
            CalEvent(1, "Client demo: VEGA cockpit", today.withHour(11).withMinute(0).toString(), 60, "Design studio", demo = true),
            CalEvent(2, "Lunch with Yash", today.withHour(13).withMinute(30).toString(), 60, "Connaught Place", demo = true),
            CalEvent(3, "Vehicle service appointment", today.plusDays(1).withHour(10).withMinute(0).toString(), 90, "Service centre", demo = true),
        )
    }

    private fun save() = runCatching { file.writeText(json.encodeToString(kotlinx.serialization.builtins.ListSerializer(CalEvent.serializer()), _events.value)) }
    fun add(e: CalEvent) { _events.update { (it + e).sortedBy { x -> x.start } }; save() }
    fun remove(id: Long) { _events.update { it.filter { e -> e.id != id } }; save() }
    fun today(): List<CalEvent> { val d = LocalDateTime.now().toLocalDate(); return _events.value.filter { it.startTime.toLocalDate() == d } }
    fun upcoming(): List<CalEvent> = _events.value.filter { it.startTime.isAfter(LocalDateTime.now().minusHours(1)) }.sortedBy { it.start }

    companion object { val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a") }
}
