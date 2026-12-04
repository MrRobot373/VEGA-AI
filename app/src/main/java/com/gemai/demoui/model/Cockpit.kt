package com.gemai.demoui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

data class Song(val title: String, val artist: String, val duration: Int, val color: Long)

val songs = listOf(
    Song("Under Mount Fuji", "Eason Chan", 259, 0xFF856747),
    Song("Sunny Day", "Jay Chou", 269, 0xFF557B89),
    Song("The Meaning of Travel", "Cheer Chen", 257, 0xFF7D8870),
    Song("Brightest Star in the Night Sky", "Escape Plan", 252, 0xFF575777),
    Song("Sunset Boulevard", "Liang Bo", 284, 0xFFA66951),
)

fun clock(seconds: Float): String = "${(seconds / 60).toInt()}:${(seconds % 60).toInt().toString().padStart(2, '0')}"

enum class NavigationMode { Idle, Search, Preview, Navigating }

data class Camera(val x: Float, val y: Float, val zoom: Float)

val initialCamera = Camera(ORIGIN.x - 50, ORIGIN.y - 80, 1f)

fun boundedCamera(c: Camera): Camera {
    val zoom = c.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    return Camera(
        x = c.x.coerceIn(MAP_WIDTH / zoom / 2, 3000 - MAP_WIDTH / zoom / 2),
        y = c.y.coerceIn(MAP_HEIGHT / zoom / 2, 3000 - MAP_HEIGHT / zoom / 2),
        zoom = zoom,
    )
}

fun fitRoute(route: MapRoute): Camera {
    val xs = route.points.map { it.x }; val ys = route.points.map { it.y }
    val left = xs.min(); val right = xs.max(); val top = ys.min(); val bottom = ys.max()
    val zoom = min(640 / (right - left + 160), 650 / (bottom - top + 160)).coerceIn(MIN_ZOOM, 1.5f)
    return boundedCamera(Camera((left + right) / 2 - 185 / zoom, (top + bottom) / 2 - 65 / zoom, zoom))
}

fun arrivalTime(minutes: Int): String {
    val t = 22 * 60 + 21 + minutes
    return "${((t / 60) % 24).toString().padStart(2, '0')}:${(t % 60).toString().padStart(2, '0')}"
}

/** All of the prototype's UI state (App.tsx plus each component's local state). */
class Cockpit : ViewModel() {
    // App.tsx
    var expanded by mutableStateOf(false)
    var appToastOpen by mutableStateOf(false)
    var climateOpen by mutableStateOf(false)
    var driverTemp by mutableFloatStateOf(20f)
    var passengerTemp by mutableFloatStateOf(20f)
    var fanLevel by mutableIntStateOf(2)
    var climatePowered by mutableStateOf(true)
    var seatOpen by mutableStateOf(false)
    var selectedSeat by mutableIntStateOf(0)
    var settingsOpen by mutableStateOf(false)
    var musicOpen by mutableStateOf(false)

    // ControlBar
    var volume by mutableIntStateOf(65)
    var previousVolume = 65
    var volumeOpen by mutableStateOf(false)
    var frontDefrost by mutableStateOf(false)
    var rearDefrost by mutableStateOf(false)
    var feedback by mutableStateOf<String?>(null)
    var feedbackKey by mutableIntStateOf(0)
    private var feedbackJob: Job? = null

    // Sidebar
    var cardIndex by mutableIntStateOf(0)

    // MusicPlayer
    var songIndex by mutableIntStateOf(0)
    var elapsed by mutableFloatStateOf(82f)
    var playing by mutableStateOf(true)
    var musicPanel by mutableStateOf<String?>(null) // "player" | "search"
    var musicQuery by mutableStateOf("")
    val favorites = mutableStateListOf<Int>()

    // VehicleModel cargo
    var frunkOpen by mutableStateOf(false)
    var trunkOpen by mutableStateOf(false)
    var chargeOpen by mutableStateOf(false)
    var doorsOpen by mutableStateOf(false)
    var sunroofOpen by mutableStateOf(false)
    /** Bumped on every lock/unlock so the car can flash its lights. */
    var lockPulse by mutableIntStateOf(0)
    /** The car starts locked (the status bar's padlock) although the "Lock doors" setting reads off until it is first touched. */
    var lockTouched by mutableStateOf(false)
    val locked: Boolean get() = if (lockTouched) flag("doorsLocked") else true

    // Navigate
    var camera by mutableStateOf(initialCamera)
    var animateCamera by mutableStateOf(true)
    var offCenter by mutableStateOf(false)
    var navMode by mutableStateOf(NavigationMode.Idle)
    var navQuery by mutableStateOf("")
    var destination by mutableStateOf<MapPlace?>(null)
    var routeIndex by mutableIntStateOf(0)
    var showCharging by mutableStateOf(false)
    var mapSettingsOpen by mutableStateOf(false)
    var mapLabels by mutableStateOf(true)
    var mapBuildings by mutableStateOf(true)
    private var searchReturnMode = NavigationMode.Idle


    // Settings.tsx / SettingsWorkspace.tsx
    var settingsPage by mutableIntStateOf(0)
    val prefs = mutableStateMapOf<String, Any>().apply { putAll(defaultPreferences) }
    val keys = mutableStateListOf(KeyEntry(1, "My Phone", "Phone Key"), KeyEntry(2, "Key Card", "Key Card"))
    var settingsDialog by mutableStateOf<SettingsDialogState?>(null)
    var settingsMessage by mutableStateOf("")
    var cleaning by mutableStateOf(false)
    private var noticeJob: Job? = null

    fun toggleLock() = changeSetting("doorsLocked", !locked)
    /** Tapping Open on locked doors unlocks them first, like the car does. */
    fun toggleDoors() { if (!doorsOpen && locked) changeSetting("doorsLocked", false); doorsOpen = !doorsOpen }
    fun toggleMood() { moodOn = !moodOn; if (moodOn) prefs["ambientLights"] = true }
    fun pref(id: String): Any? = prefs[id]
    fun flag(id: String): Boolean = prefs[id] == true

    fun notify(text: String) {
        settingsMessage = text
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch { delay(2600); settingsMessage = "" }
    }
    fun changeSetting(id: String, value: Any) {
        prefs[id] = value
        if (id == "doorsLocked") { lockTouched = true; if (value == true) doorsOpen = false; lockPulse++ }
        if (id == "ambientLights" && value == false) moodOn = false
        if (id == "headlights" && value in listOf("Off", "Parking")) { prefs["frontFog"] = false; prefs["rearFog"] = false }
        if (id == "speedLimit" && value == true) prefs["acceleration"] = "Chill"
    }
    fun settingAction(id: String, title: String) {
        when (id) {
            "glovebox" -> { val open = flag("glovebox"); changeSetting("glovebox", !open); notify(if (open) "Glovebox closed · Demo" else "Glovebox open · Demo") }
            "saveClip" -> notify(if (pref("dashcam") == "Off") "Turn on Dashcam first" else "Clip-saving flow complete")
            else -> settingsDialog = SettingsDialogState(id, title)
        }
    }
    fun saveSettings(updates: Map<String, Any>, message: String?) {
        prefs.putAll(updates); settingsDialog = null
        if (!message.isNullOrEmpty()) notify(message)
    }
    fun saveKey(name: String, type: String) {
        val editing = settingsDialog?.key
        if (editing != null) { val i = keys.indexOfFirst { it.id == editing.id }; if (i >= 0) keys[i] = editing.copy(name = name, type = type) }
        else keys.add(KeyEntry(System.currentTimeMillis(), name, type))
        settingsDialog = null; notify("Key list updated")
    }
    fun removeKey() { val k = settingsDialog?.key; keys.removeAll { it.id == k?.id }; settingsDialog = null; notify("Key removed") }
    fun resetSettings() { prefs.clear(); prefs.putAll(defaultPreferences); settingsDialog = null; notify("Vehicle settings reset") }

    // ClimatePanel
    var ventX = mutableStateListOf(0f, 0f)
    var ventY = mutableStateListOf(0f, 0f)
    var acOn by mutableStateOf(true)
    var recirculate by mutableStateOf(false)

    // SeatPanel
    val seatPosition = mutableStateListOf(0f, 0f)
    val seatRecline = mutableStateListOf(0f, 0f)
    val seatHeight = mutableStateListOf(0f, 0f)

    // Mood light (ambient trim glow in the climate cabin)
    var moodOn by mutableStateOf(false)
    var moodColor by mutableIntStateOf(0)

    init {
        viewModelScope.launch {
            var last = System.nanoTime()
            while (isActive) {
                delay(250)
                val now = System.nanoTime()
                val delta = (now - last) / 1e9f
                last = now
                if (playing) {
                    val e = elapsed + delta
                    if (e >= songs[songIndex].duration) { songIndex = (songIndex + 1) % songs.size; elapsed = 0f } else elapsed = e
                }
            }
        }
    }

    // ---- App.tsx handlers
    fun toggleExpanded() { musicOpen = false; expanded = !expanded; settingsOpen = false }
    fun toggleAppToast() { musicOpen = false; appToastOpen = !appToastOpen }
    fun toggleSettings() {
        musicOpen = false
        val next = climateOpen || seatOpen || !settingsOpen
        seatOpen = false; climateOpen = false; settingsOpen = next
        if (next && expanded) expanded = false
    }
    fun openSeat(side: Int) {
        musicOpen = false
        seatOpen = !seatOpen || selectedSeat != side; selectedSeat = side
        climateOpen = false; settingsOpen = false; appToastOpen = false
    }
    fun fanClick() { musicOpen = false; seatOpen = false; climateOpen = !climateOpen; appToastOpen = false; settingsOpen = false }
    fun temperatureClick() { musicOpen = false; seatOpen = false; climateOpen = true; appToastOpen = false; settingsOpen = false }
    fun musicClick() { climateOpen = false; seatOpen = false; settingsOpen = false; appToastOpen = false; expanded = false; musicOpen = !musicOpen }
    fun openNavigation(action: String) {
        musicOpen = false; expanded = false
        settingsOpen = false; climateOpen = false; seatOpen = false; appToastOpen = false
        if (action == "search") openSearch() else mapPlaces.find { it.id == action }?.let { choosePlace(it) }
    }

    // ---- ControlBar
    fun toggleFrontDefrost() { flash("Front defrost ${if (frontDefrost) "off" else "on"}"); frontDefrost = !frontDefrost }
    fun toggleRearDefrost() { flash("Rear defrost ${if (rearDefrost) "off" else "on"}"); rearDefrost = !rearDefrost }
    private fun flash(text: String) {
        feedback = text; feedbackKey++
        feedbackJob?.cancel()
        feedbackJob = viewModelScope.launch { delay(1800); feedback = null }
    }
    fun setVol(v: Int) { volume = v.coerceIn(0, 100) }
    fun toggleMute() { if (volume > 0) { previousVolume = volume; volume = 0 } else volume = previousVolume }

    // ---- Music
    fun skip(direction: Int) { songIndex = (songIndex + direction + songs.size) % songs.size; elapsed = 0f }
    fun selectSong(i: Int) { songIndex = i; elapsed = 0f; playing = true }
    fun toggleFavorite() { if (songIndex in favorites) favorites.remove(songIndex) else favorites.add(songIndex) }

    // ---- Navigate
    val routes: List<MapRoute> get() = destination?.let { routesTo(it) }.orEmpty()
    val route: MapRoute? get() = routes.getOrNull(routeIndex) ?: routes.firstOrNull()
    val routeVisible: Boolean get() = route != null && (navMode == NavigationMode.Preview || navMode == NavigationMode.Navigating)
    fun filteredPlaces(): List<MapPlace> {
        val text = navQuery.trim().lowercase()
        return mapPlaces.filter { p ->
            if (text.isNotEmpty()) "${p.name} ${p.detail} ${if (p.kind == PlaceKind.Charging) "charging supercharger" else ""}".lowercase().contains(text)
            else p.kind !in setOf(PlaceKind.Home, PlaceKind.Work, PlaceKind.Charging)
        }
    }
    fun openSearch() {
        searchReturnMode = navMode
        navMode = NavigationMode.Search; navQuery = ""; mapSettingsOpen = false
    }
    fun closeSearch() { navMode = searchReturnMode }
    fun choosePlace(place: MapPlace) {
        val next = routesTo(place)
        destination = place; routeIndex = 0; navMode = NavigationMode.Preview
        mapSettingsOpen = false; offCenter = false; animateCamera = true; camera = fitRoute(next[0])
    }
    fun resetNavigation() {
        destination = null; navMode = NavigationMode.Idle; offCenter = false
        animateCamera = true; camera = initialCamera
    }
    fun recenter() {
        animateCamera = true; offCenter = false
        camera = if (routeVisible) fitRoute(route!!) else initialCamera
    }
    fun changeZoom(zoom: Float) { animateCamera = true; camera = boundedCamera(camera.copy(zoom = zoom)) }
    fun selectRoute(i: Int) { routeIndex = i; animateCamera = true; camera = fitRoute(routes[i]); offCenter = false }
    fun startNavigation() { navMode = NavigationMode.Navigating; camera = fitRoute(route!!); animateCamera = true; offCenter = false }
    fun dragTo(c: Camera) { animateCamera = false; offCenter = true; camera = boundedCamera(c) }

    // ---- Seats
    fun setSeat(side: Int, position: Float? = null, recline: Float? = null) {
        position?.let { seatPosition[side] = it.coerceIn(-1f, 1f) }
        recline?.let { seatRecline[side] = it.coerceIn(-.16f, .48f) }
    }
    fun resetSeats() { seatPosition[0] = 0f; seatPosition[1] = 0f; seatRecline[0] = 0f; seatRecline[1] = 0f }

    fun clampVent(v: Float) = max(-1f, min(1f, v))
}
