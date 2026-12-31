package com.gemai.demoui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import com.gemai.demoui.apps.ManualStore
import com.gemai.demoui.apps.ManualTopic
import com.gemai.demoui.apps.Note
import com.gemai.demoui.apps.Reminder
import com.gemai.demoui.apps.ReminderScheduler
import com.gemai.demoui.platform.AppEntry
import com.gemai.demoui.platform.AppRegistry
import com.gemai.demoui.platform.DeviceCaps
import com.gemai.demoui.platform.SystemMonitor
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import org.json.JSONArray
import org.json.JSONObject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Outcome
import com.gemai.gemcar.WiperMode
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.VehicleSim
import com.gemai.gemcar.Zone
import kotlin.math.max
import kotlin.math.min

data class Song(val title: String, val artist: String, val duration: Int, val color: Long, val local: com.gemai.demoui.platform.LocalTrack? = null)

/** What the player shows: Gem's demo songs, a song file on the tablet, or another app's media session. */
data class Track(
    val title: String, val artist: String, val duration: Float, val elapsed: Float, val playing: Boolean, val color: Long,
    val art: androidx.compose.ui.graphics.ImageBitmap?, val cover: Int?, val source: String, val external: Boolean,
)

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

fun boundedCamera(c: Camera, viewW: Float = MAP_WIDTH, viewH: Float = MAP_HEIGHT): Camera {
    val zoom = c.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    return Camera(
        x = c.x.coerceIn(viewW / zoom / 2, 3000 - viewW / zoom / 2),
        y = c.y.coerceIn(viewH / zoom / 2, 3000 - viewH / zoom / 2),
        zoom = zoom,
    )
}

fun fitRoute(route: MapRoute, viewW: Float = MAP_WIDTH, viewH: Float = MAP_HEIGHT): Camera {
    val xs = route.points.map { it.x }; val ys = route.points.map { it.y }
    val left = xs.min(); val right = xs.max(); val top = ys.min(); val bottom = ys.max()
    val zoom = min(640 / (right - left + 160), 650 / (bottom - top + 160)).coerceIn(MIN_ZOOM, 1.5f)
    return boundedCamera(Camera((left + right) / 2 - 185 / zoom, (top + bottom) / 2 - 65 / zoom, zoom), viewW, viewH)
}

fun arrivalTime(minutes: Int): String {
    // Real time on a car; the prototype's fixed 22:21 in screenshot tests so the pictures stay comparable.
    val start = if (android.os.Build.FINGERPRINT.contains("robolectric")) 22 * 60 + 21 else java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    val t = start + minutes
    return "${((t / 60) % 24).toString().padStart(2, '0')}:${(t % 60).toString().padStart(2, '0')}"
}

/** All of the prototype's UI state (App.tsx plus each component's local state). */
@OptIn(FlowPreview::class)
class Cockpit(app: Application) : AndroidViewModel(app) {
    // App.tsx
    var expanded by mutableStateOf(false)
    var appToastOpen by mutableStateOf(false)
    var profileName by mutableStateOf("Driver 1")
    var climateOpen by mutableStateOf(false)

    // ---- The car. Screens read [car] state through these properties and change it only through VehicleSim's
    // actions, so taps (and later Gem's voice commands) follow the same rules.
    val vehicle = VehicleSim()

    /** Set by a front end other than the primary look; null here (see [com.gemai.demoui.platform.Shell]). */
    var shell: com.gemai.demoui.platform.Shell? = null

    /** The car on the CAN bus; started by the front end that shows it. */
    val link = com.gemai.demoui.platform.CarLink(this, tell = { if (shell?.line(it) != true) flash(it) }, moved = { shell?.carMoved(it) })

    // ---- Which GMS car this is. Switching changes the simulated car's features, the pictures, the manual and Gem.
    val vehicleIds: List<String> = VehicleProfile.ids(app).ifEmpty { listOf(VehicleProfile.start) }
    var profile by mutableStateOf(VehicleProfile.load(app, VehicleProfile.start)); private set
    val vehicleId: String get() = profile.id
    /** The active car's spec: what it is and which features its screens may offer. */
    val spec get() = profile.spec
    fun has(feature: String) = profile.has(feature) || feature in vehicle.extras
    var manual: List<ManualTopic> by mutableStateOf(ManualStore.load(app, VehicleProfile.start)); private set

    /** Becomes another GMS car: as delivered (parked, locked, full), with its own manual and features. */
    fun switchVehicle(id: String, fresh: Boolean = true) {
        if (id !in vehicleIds) return
        profile = VehicleProfile.load(getApplication(), id)
        manual = ManualStore.load(getApplication(), id)
        manualTopic = 0; manualQuery = ""
        vehicle.configure(profile.spec, fresh)
        car = vehicle.state.value
        if (fresh) { cardIndex = 0; if (voiceMade) voice.forget() }
    }

    /** Compose-visible copy of the car's state, refreshed after every action. */
    var car by mutableStateOf(vehicle.state.value)
        private set
    fun act2(o: Outcome) { act(o) }
    /** The car's state without changes too small to see. */
    private fun steady(c: com.gemai.gemcar.CarState) = c.copy(energy = c.energy.copy(batteryPct = Math.round(c.energy.batteryPct * 10) / 10f), cabinTemp = Math.round(c.cabinTemp * 10) / 10f,
        // Glass clears in steps of two percent, a trip counts in tenths of a kilometre and whole minutes.
        weather = c.weather.copy(fogFront = Math.round(c.weather.fogFront * 50) / 50f, fogRear = Math.round(c.weather.fogRear * 50) / 50f),
        trip = c.trip.copy(metres = Math.floor(c.trip.metres / 100.0).toFloat() * 100, seconds = Math.floor(c.trip.seconds / 60.0).toFloat() * 60, sinceBreak = Math.floor(c.trip.sinceBreak / 60.0).toFloat() * 60))
    /** Refreshes the screens after Gem's voice changed the car directly. */
    fun syncCar() { car = vehicle.state.value }

    /** Gem's voice assistant (microphone → brain → speech). */
    val voice by lazy { voiceMade = true; com.gemai.demoui.voice.GemVoice(this) }
    private var voiceMade = false
    /** Set by the activity: asks Android for a permission ("mic"). */
    var onGrant: (String) -> Unit = {}
    fun requestMic() = onGrant("mic")
    private fun act(o: Outcome): Outcome {
        car = vehicle.state.value
        if (o is Outcome.Refused) flash(o.reason)
        return o
    }

    var driverTemp: Float get() = car.climate.driverTemp; set(v) { act(vehicle.setTemperature(Zone.DRIVER, v)) }
    var passengerTemp: Float get() = car.climate.passengerTemp; set(v) { act(vehicle.setTemperature(Zone.PASSENGER, v)) }
    var fanLevel: Int get() = car.climate.fan; set(v) { act(vehicle.setFan(v)) }
    var climatePowered: Boolean get() = car.climate.on; set(v) { act(vehicle.setClimateOn(v)) }
    var acOn: Boolean get() = car.climate.ac; set(v) { act(vehicle.setAc(v)) }
    var recirculate: Boolean get() = car.climate.recirculate; set(v) { act(vehicle.setRecirculate(v)) }
    var frontDefrost: Boolean get() = car.climate.frontDefrost; set(v) { act(vehicle.setFrontDefrost(v)) }
    var rearDefrost: Boolean get() = car.climate.rearDefrost; set(v) { act(vehicle.setRearDefrost(v)) }

    var frunkOpen: Boolean get() = car.body.frunkOpen; set(v) { act(vehicle.setFrunkOpen(v)) }
    var trunkOpen: Boolean get() = car.body.trunkOpen; set(v) { act(vehicle.setTrunkOpen(v)) }
    var chargeOpen: Boolean get() = car.body.chargePortOpen; set(v) { act(vehicle.setChargePortOpen(v)) }
    var doorsOpen: Boolean get() = car.body.doorsOpen; set(v) { act(vehicle.setDoorsOpen(v)) }
    var sunroofOpen: Boolean get() = car.body.sunroofOpen; set(v) { act(vehicle.setSunroofOpen(v)) }
    /** Bumped on every lock/unlock so the car can flash its lights. */
    val lockPulse: Int get() = car.body.lockEvents
    val locked: Boolean get() = car.body.locked

    // Lights, windows, wipers, energy, comfort (see GemCar). Reads come from [car]; changes go through the simulator.
    val hazard get() = car.lights.hazard
    fun toggleHazard() { act(vehicle.setHazard(!car.lights.hazard)) }
    fun setHeadlights(m: HeadlightMode) { act(vehicle.setHeadlights(m)) }
    fun setWindow(p: WindowPos?, open: Float) { act(vehicle.setWindow(p, open)) }
    fun setWipers(m: WiperMode) { act(vehicle.setWipers(m)) }
    fun wash() { act(vehicle.washWindshield()) }
    fun setChildLock(on: Boolean) { act(vehicle.setChildLock(on)) }
    fun setChargeLimit(p: Int) { act(vehicle.setChargeLimit(p)) }
    fun setCharging(on: Boolean) { act(vehicle.setCharging(on)) }
    fun setSeatHeat(z: Zone, l: Int) { act(vehicle.setSeatHeat(z, l)) }
    fun setSeatVent(z: Zone, l: Int) { act(vehicle.setSeatVentilation(z, l)) }
    var seatView by mutableStateOf("seats")
    fun setRearHeat(i: Int, l: Int) { act(vehicle.setRearSeatHeat(i, l)) }
    fun setSeatHeat0(side: Int, l: Int) { setSeatHeat(if (side == 0) Zone.DRIVER else Zone.PASSENGER, l) }
    fun setSeatVent0(side: Int, l: Int) { setSeatVent(if (side == 0) Zone.DRIVER else Zone.PASSENGER, l) }
    fun toggleBelt(i: Int) { vehicle.setSeatBelt(i, !car.comfort.belted[i]); car = vehicle.state.value }
    fun setSteeringHeat(on: Boolean) { act(vehicle.setSteeringHeat(on)) }
    fun saveMemory(i: Int) { act(vehicle.saveSeatMemory(i)); flash("Seat saved to memory ${i + 1}") }
    fun recallMemory(i: Int) { act(vehicle.recallSeatMemory(i)) }
    fun setEasyEntry(on: Boolean) { act(vehicle.setEasyEntry(on)) }
    fun setClimateAuto(on: Boolean) { act(vehicle.setClimateAuto(on)) }
    fun setMaxAc(on: Boolean) { act(vehicle.setMaxAc(on)) }
    fun setAirflow(face: Boolean, feet: Boolean, ws: Boolean) { act(vehicle.setAirflow(face, feet, ws)) }
    fun setTempSync(on: Boolean) { act(vehicle.setTempSync(on)) }
    /** Hidden presenter panel (long-press the gear letter). */
    var presenterOpen by mutableStateOf(false)
    /** 0: presenter car controls, 1: Management (Gem AI). */
    var presenterTab by mutableStateOf(0)
    /** A page of the car-status screen: "controls", "energy", "monitor". null = closed. */
    var carScreen by mutableStateOf<String?>(null)

    /** The mood light's colour wheel is showing in the climate drawer. */
    var moodPickerOpen by mutableStateOf(false)
    var moodOn: Boolean get() = car.mood.on; set(v) { act(vehicle.setMoodLight(v)) }
    /** The mood light's colour as 0xRRGGBB. */
    var moodRgb: Int get() = car.mood.rgb; set(v) { act(vehicle.setMoodLight(car.mood.on, v)) }

    /** Front seats: index 0 driver, 1 passenger. */
    val seatPosition: List<Float> get() = listOf(car.seats.driverPosition, car.seats.passengerPosition)
    val seatRecline: List<Float> get() = listOf(car.seats.driverRecline, car.seats.passengerRecline)
    var seatOpen by mutableStateOf(false)
    var selectedSeat by mutableIntStateOf(0)
    var settingsOpen by mutableStateOf(false)
    var musicOpen by mutableStateOf(false)

    // ControlBar
    var volume by mutableIntStateOf(65)
    var previousVolume = 65
    var volumeOpen by mutableStateOf(false)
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
    /** Songs in the player: the tablet's own music when there is any, otherwise Gem's demo songs. */
    var library by mutableStateOf(songs)
        private set
    val localMusic = com.gemai.demoui.platform.LocalMusic(app).also { it.onDone = { songEnded() } }
    /** Gem's own player: shuffle, repeat-one and the songs the driver liked by voice. */
    var shuffle by mutableStateOf(false)
    var repeatOne by mutableStateOf(false)
    val liked = mutableStateListOf<String>()
    /** Starts again after the last song; off: the music ends there. */
    var repeatAll by mutableStateOf(true)
    /** The songs being played one after another (an album, one artist, …), as places in [library]; empty: all of them. */
    var queue by mutableStateOf<List<Int>>(emptyList())
        private set
    /** The order of the queue: as listed, or shuffled once so that every song has its turn. */
    private var order = emptyList<Int>()
    private fun inOrder(): List<Int> {
        val all = queue.ifEmpty { library.indices.toList() }
        if (order.size != all.size || songIndex !in order || order.toSet() != all.toSet()) order = if (shuffle) listOf(songIndex).filter { it in all } + (all - songIndex).shuffled() else all
        return order
    }
    /** The song [step] places on in the order, or null past its end when nothing is repeated. */
    fun songAt(step: Int): Int? { val o = inOrder(); if (o.isEmpty()) return null; val i = o.indexOf(songIndex) + step; return if (i in o.indices) o[i] else if (repeatAll) o[((i % o.size) + o.size) % o.size] else null }
    /** Plays [i], and after it the rest of [among]. */
    fun playAmong(i: Int, among: List<Int>) { queue = if (among.size == library.size) emptyList() else among; order = emptyList(); selectSong(i) }
    private fun songEnded() {
        if (repeatOne) return selectSong(songIndex)
        val next = songAt(1)
        if (next != null) selectSong(next) else { localMusic.stop(); playing = false; elapsed = 0f; inOrder().firstOrNull()?.let { songIndex = it } }
    }
    fun playMode(action: String, on: Boolean): Boolean {
        when (action) {
            "shuffle" -> { shuffle = on; order = emptyList() }
            "repeat" -> repeatOne = on
            // The heart in the player shows it too.
            "like" -> { val t = library.getOrNull(songIndex)?.title ?: return false
                if (on) { if (t !in liked) liked.add(t); if (songIndex !in favorites) favorites.add(songIndex) } else { liked.remove(t); favorites.remove(songIndex) } }
            else -> return false
        }
        return true
    }
    val hasLocalMusic: Boolean get() = library.firstOrNull()?.local != null
    /** Another app's session is followed while it plays, or after the user controlled it. */
    private var followExt by mutableStateOf(false)
    val ext: com.gemai.demoui.platform.ExtMedia? get() = com.gemai.demoui.platform.MediaHub.ext?.takeIf { it.playing || followExt }

    val track: Track get() {
        ext?.let { e ->
            return Track(e.title, e.artist, (e.durationMs / 1000f).coerceAtLeast(1f), elapsed.coerceAtMost(e.durationMs / 1000f), e.playing, 0xFF5A6E8C,
                e.art, null, "Playing from ${e.app}", true)
        }
        val i = songIndex.coerceIn(0, library.lastIndex)
        val s = library[i]
        return Track(s.title, s.artist, s.duration.toFloat(), elapsed, playing, s.color, null, if (s.local == null) com.gemai.demoui.ui.songCovers.getOrNull(i) else null,
            if (s.local == null) "Demo playback · No audio" else "On this tablet", false)
    }

    /** Reloads the tablet's music (after the permission is granted). */
    fun loadLocalMusic() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val found = localMusic.tracks()
            val palette = listOf(0xFF856747, 0xFF557B89, 0xFF7D8870, 0xFF575777, 0xFFA66951, 0xFF6B5A7D)
            val list = found.mapIndexed { k, t -> Song(t.title, t.artist, (t.durationMs / 1000).toInt(), palette[k % palette.size], t) }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (list.isEmpty() || list.map { it.local?.id } == library.map { it.local?.id }) return@withContext
                localMusic.stop(); library = list; queue = emptyList(); order = emptyList(); songIndex = 0; elapsed = 0f; playing = false
                favorites.clear(); list.forEachIndexed { i, s -> if (s.title in liked) favorites.add(i) }
            }
        }
    }

    fun playPause() {
        ext?.let { e -> followExt = true; if (e.playing) com.gemai.demoui.platform.MediaHub.pause() else com.gemai.demoui.platform.MediaHub.play(); return }
        playMusic(!playing)
    }

    fun playMusic(on: Boolean) {
        val e = ext
        if (e != null) { followExt = true; if (on) com.gemai.demoui.platform.MediaHub.play() else com.gemai.demoui.platform.MediaHub.pause(); return }
        playing = on
        val s = library.getOrNull(songIndex)?.local ?: return
        if (!on) localMusic.pause() else if (localMusic.active) localMusic.resume() else localMusic.play(s, (elapsed * 1000).toInt())
    }

    fun seekTo(seconds: Float) {
        ext?.let { com.gemai.demoui.platform.MediaHub.seek((seconds * 1000).toLong()); elapsed = seconds; return }
        elapsed = seconds
        if (library.getOrNull(songIndex)?.local != null && localMusic.active) localMusic.seek((seconds * 1000).toInt())
    }

    /** Plays Gem's own player (demo or tablet music), pausing another app if it was playing. */
    private fun takeOver() { if (ext?.playing == true) com.gemai.demoui.platform.MediaHub.pause(); followExt = false }

    // Navigate
    /** Size of the map view in design pixels; set by the screen so the camera limits follow the screen shape. */
    var mapViewW = MAP_WIDTH
    var mapViewH = MAP_HEIGHT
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
    fun toggleDoors() { doorsOpen = !doorsOpen }
    fun doorOpen(d: WindowPos) = car.body.doorOpen(d)
    /** One door on its own (the live car's door labels and taps); unlocks first like the car does. */
    fun toggleDoor(d: WindowPos) { act(vehicle.setDoorOpen(d, !doorOpen(d))) }
    fun toggleMood() { moodOn = !moodOn; if (moodOn) prefs["ambientLights"] = true }
    /** "Lock doors" shows the car's real lock state; everything else is a stored preference. */
    fun pref(id: String): Any? = if (id == "doorsLocked") locked else simPref(id) ?: prefs[id]
    fun flag(id: String): Boolean = pref(id) == true

    fun notify(text: String) {
        settingsMessage = text
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch { delay(2600); settingsMessage = "" }
    }
    private val winIds = mapOf("winFL" to WindowPos.FRONT_LEFT, "winFR" to WindowPos.FRONT_RIGHT, "winRL" to WindowPos.REAR_LEFT, "winRR" to WindowPos.REAR_RIGHT)
    private fun level(v: Any?) = if (v == "Off") 0 else (v as? String)?.toIntOrNull() ?: 0
    private fun lvl(i: Int) = if (i == 0) "Off" else "$i"
    private val psiUnit get() = prefs["pressureUnit"] == "PSI"
    private fun tyre(b: Float) = if (psiUnit) "${Math.round(b * 14.5038f)} psi" else String.format(java.util.Locale.US, "%.1f bar", b)

    /** Settings that are really the car's state; null for ordinary stored preferences. */
    private fun simPref(id: String): Any? {
        val c = car
        winIds[id]?.let { return (c.windows.of(it) * 100f) }
        return when (id) {
            "heatD" -> lvl(c.comfort.heatDriver); "heatP" -> lvl(c.comfort.heatPassenger)
            "ventD" -> lvl(c.comfort.ventDriver); "ventP" -> lvl(c.comfort.ventPassenger)
            "steeringHeat" -> c.comfort.steeringHeat; "easyEntry" -> c.comfort.easyEntry
            "climateAuto" -> c.comfort.auto; "maxAc" -> c.comfort.maxAc; "tempSync" -> c.comfort.tempSync
            "airFace" -> c.comfort.airFace; "airFeet" -> c.comfort.airFeet; "airWindshield" -> c.comfort.airWindshield
            "wiperMode" -> c.wipers.mode.name.lowercase().replaceFirstChar { it.uppercase() }
            "hazard" -> c.lights.hazard
            "headlights" -> c.lights.headlights.name.lowercase().replaceFirstChar { it.uppercase() }
            "childLock" -> if (c.childLock) "Both" else "Off"
            "chargeLimit" -> c.energy.chargeLimit.toFloat()
            else -> null
        }
    }

    /** Read-only values for the Energy and Monitor pages. */
    fun info(id: String): String {
        val c = car
        return when (id) {
            "iBattery" -> "${c.energy.batteryPct.toInt()}%"
            "iRange" -> "${c.energy.rangeKm} km"
            "iTank" -> "${profile.energy.optInt("tank_l")} L"
            "iFuel" -> profile.energy.optString("fuel").ifBlank { "Petrol" }
            "iCharge" -> if (c.energy.charging) "Charging · ${c.energy.chargeKw.toInt()} kW" else if (c.energy.plugged) "Plugged in" else "Not connected"
            "iPort" -> if (c.body.chargePortOpen) "Open" else "Closed"
            "iWarn" -> c.warnings.ifEmpty { listOf("None") }.joinToString(" · ")
            "tFL" -> tyre(c.tyres.fl); "tFR" -> tyre(c.tyres.fr); "tRL" -> tyre(c.tyres.rl); "tRR" -> tyre(c.tyres.rr)
            "iOutside" -> "${c.outsideTemp.toInt()} °C"
            "iCabin" -> String.format(java.util.Locale.US, "%.1f °C", c.cabinTemp)
            "iBelt" -> if (c.comfort.driverBelted && c.comfort.passengerBelted) "Fastened" else "Not fastened"
            "iFluid" -> "${c.wipers.fluidPct}%"
            else -> ""
        }
    }

    /** Status text on a Comfort/Windows/Energy action row. */
    fun actionStatus(id: String): String? = when {
        id.startsWith("mem") -> if (car.comfort.memory[id.last() - '0'] != null) "Saved" else "Empty"
        id == "chargeToggle" -> if (car.energy.charging) "Charging" else "Stopped"
        id == "washer" -> "${car.wipers.fluidPct}%"
        else -> null
    }

    /** Handles tap actions on the car pages; false when [id] is not one of them. */
    fun carAction(id: String): Boolean {
        when {
            id.startsWith("mem") -> recallMemory(id.last() - '0')
            id.startsWith("save") -> saveMemory(id.last() - '0')
            id == "manual" -> { settingsOpen = false; builtInApp = "manual" }
            id == "winAll" -> setWindow(null, 0f)
            id == "washer" -> wash()
            id == "chargeToggle" -> setCharging(!car.energy.charging)
            else -> return false
        }
        return true
    }

    private fun simSet(id: String, v: Any): Boolean {
        winIds[id]?.let { setWindow(it, ((v as? Number)?.toFloat() ?: 0f) / 100f); return true }
        when (id) {
            "heatD" -> setSeatHeat(Zone.DRIVER, level(v)); "heatP" -> setSeatHeat(Zone.PASSENGER, level(v))
            "ventD" -> setSeatVent(Zone.DRIVER, level(v)); "ventP" -> setSeatVent(Zone.PASSENGER, level(v))
            "steeringHeat" -> setSteeringHeat(v == true); "easyEntry" -> setEasyEntry(v == true)
            "climateAuto" -> setClimateAuto(v == true); "maxAc" -> setMaxAc(v == true); "tempSync" -> setTempSync(v == true)
            "airFace" -> setAirflow(v == true, car.comfort.airFeet, car.comfort.airWindshield)
            "airFeet" -> setAirflow(car.comfort.airFace, v == true, car.comfort.airWindshield)
            "airWindshield" -> setAirflow(car.comfort.airFace, car.comfort.airFeet, v == true)
            "wiperMode" -> setWipers(WiperMode.valueOf((v as String).uppercase()))
            "hazard" -> act(vehicle.setHazard(v == true))
            "headlights" -> setHeadlights(HeadlightMode.valueOf((v as String).uppercase()))
            "childLock" -> setChildLock(v != "Off")
            "chargeLimit" -> setChargeLimit((v as Number).toInt())
            else -> return false
        }
        return true
    }

    fun changeSetting(id: String, value: Any) {
        if (simSet(id, value)) { if (id == "headlights" && value in listOf("Off", "Parking")) { prefs["frontFog"] = false; prefs["rearFog"] = false }; return }
        if (id == "doorsLocked") { act(vehicle.setLocked(value == true)); return }
        prefs[id] = value
        if (id == "brightness") prefs["autoBrightness"] = false // a level chosen by hand is a level to keep
        if (id == "ambientLights" && value == false) moodOn = false
        if (id == "headlights" && value in listOf("Off", "Parking")) { prefs["frontFog"] = false; prefs["rearFog"] = false }
        if (id == "speedLimit" && value == true) prefs["acceleration"] = "Chill"
    }
    fun settingAction(id: String, title: String) {
        if (carAction(id)) return
        when (id) {
            "glovebox" -> { val open = flag("glovebox"); changeSetting("glovebox", !open); notify(if (open) "Glovebox closed · Demo" else "Glovebox open · Demo") }
            "saveClip" -> notify(if (pref("dashcam") == "Off") "Turn on Dashcam first" else "Last 60 seconds saved to the dashcam")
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


    /** What this device can do (SIM, camera, overlay permission, RAM tier, …). */
    var caps: DeviceCaps by mutableStateOf(DeviceCaps.detect(app))
        private set
    fun refreshCaps() { caps = DeviceCaps.detect(getApplication()) }
    private val store = CockpitStore(app)
    val apps = AppRegistry(app)
    val system = SystemMonitor(app)

    // ---- OS shell
    /** Apps shown in the tray; reloaded each time the tray opens (installs change). */
    var appList by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    /** The last real app opened, shown at the right end of the dock. */
    var recentApp by mutableStateOf<AppEntry?>(null)
    /** A Gem screen that replaces the map area (notes, manual, …); null shows the map. */
    var builtInApp by mutableStateOf<String?>(null)
    var bootDone by mutableStateOf(system.fixed)
    var setupOpen by mutableStateOf(false)
    var setupDone by mutableStateOf(true)
    var quickOpen by mutableStateOf(false)
    private var recentPkg = ""

    // ---- Notes, reminders, manual
    val notes = mutableStateListOf<Note>()
    val reminders = mutableStateListOf<Reminder>()
    var notesTab by mutableIntStateOf(0)
    var manualQuery by mutableStateOf("")
    var manualTopic by mutableIntStateOf(0)

    fun addNote(text: String) { if (text.isNotBlank()) notes.add(0, Note(System.currentTimeMillis(), text.trim(), System.currentTimeMillis())) }
    fun deleteNote(id: Long) { notes.removeAll { it.id == id } }
    fun addReminder(text: String, due: Long) {
        if (text.isBlank()) return
        val r = Reminder(System.currentTimeMillis(), text.trim(), due)
        reminders.add(r); reminders.sortBy { it.due }
        ReminderScheduler.schedule(getApplication(), r)
    }
    fun deleteReminder(id: Long) { reminders.firstOrNull { it.id == id }?.let { ReminderScheduler.cancel(getApplication(), it) }; reminders.removeAll { it.id == id } }
    private fun checkReminders() {
        val now = System.currentTimeMillis()
        reminders.toList().filter { !it.done && it.due <= now }.forEach { r ->
            reminders[reminders.indexOf(r)] = r.copy(done = true)
            if (!system.fixed) { flash("Reminder: ${r.text}"); if (voiceMade) voice.announce("Reminder: ${r.text}.", "रिमाइंडर: ${r.text}।") }
        }
    }

    val profileNames = listOf("Driver 1", "Driver 2", "Guest", "Valet")
    private val profileData = mutableMapOf<String, JSONObject>()

    private fun profileSnapshot() = JSONObject().apply {
        put("dt", driverTemp.toDouble()); put("pt", passengerTemp.toDouble()); put("vol", volume)
        put("sd", car.seats.driverPosition.toDouble()); put("rd", car.seats.driverRecline.toDouble())
        put("sp", car.seats.passengerPosition.toDouble()); put("rp", car.seats.passengerRecline.toDouble())
        put("mood", car.mood.on); put("rgb", car.mood.rgb)
    }

    /** Saves the current driver's seats, temperatures, mood light and volume, then applies the chosen profile's. */
    fun switchProfile(name: String) {
        if (name == profileName) return
        profileData[profileName] = profileSnapshot()
        profileName = name
        profileData[name]?.let { d ->
            vehicle.setTemperature(Zone.DRIVER, d.optDouble("dt", 21.0).toFloat())
            vehicle.setTemperature(Zone.PASSENGER, d.optDouble("pt", 21.0).toFloat())
            vehicle.setSeat(Zone.DRIVER, d.optDouble("sd").toFloat(), d.optDouble("rd").toFloat())
            vehicle.setSeat(Zone.PASSENGER, d.optDouble("sp").toFloat(), d.optDouble("rp").toFloat())
            vehicle.setMoodLight(d.optBoolean("mood"), d.optInt("rgb"))
            volume = d.optInt("vol", volume)
            car = vehicle.state.value
        }
        flash("Profile: $name")
    }

    fun finishSetup() { setupOpen = false; setupDone = true }
    fun refreshApps() { appList = apps.entries() }

    fun openApp(e: AppEntry) {
        appToastOpen = false
        if (e.builtIn && e.pkg == null) {
            if (e.id == "music") { goHome(); musicOpen = true } else { goHome(); builtInApp = e.id }
            return
        }
        // Phone and Messages open Gem's own screens (made for driving); the phone's apps stay one tap away there.
        if (e.id == "phone" || e.id == "messages") { goHome(); builtInApp = e.id; return }
        if (!e.installed) { apps.openStore(e); flash("${e.label} is not installed"); return }
        if (apps.launch(e)) recentApp = e else flash("Could not open ${e.label}")
    }

    fun goHome() {
        appToastOpen = false; quickOpen = false; volumeOpen = false
        musicOpen = false; settingsOpen = false; climateOpen = false; seatOpen = false; builtInApp = null
    }

    private fun restore() {
        val doc = store.read() ?: return
        vehicle.restore(CockpitStore.carFromJson(doc.optJSONObject("car")))
        switchVehicle(doc.optString("vehicle", VehicleProfile.start).takeIf { it in vehicleIds } ?: VehicleProfile.start, fresh = false)
        car = vehicle.state.value
        prefs.putAll(CockpitStore.prefsFromJson(doc.optJSONObject("prefs")))
        doc.optJSONArray("keys")?.let { a ->
            keys.clear()
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { keys.add(KeyEntry(it.optLong("id"), it.optString("name"), it.optString("type"))) }
        }
        volume = doc.optInt("volume", volume).coerceIn(0, 100)
        doc.optJSONArray("favorites")?.let { a -> favorites.clear(); for (i in 0 until a.length()) a.optInt(i, -1).takeIf { it in songs.indices }?.let(favorites::add) }
        mapLabels = doc.optBoolean("mapLabels", mapLabels); mapBuildings = doc.optBoolean("mapBuildings", mapBuildings)
        profileName = doc.optString("profile", profileName).ifBlank { "Driver 1" }
        doc.optJSONObject("profiles")?.let { o -> o.keys().forEach { k -> o.optJSONObject(k)?.let { profileData[k] = it } } }
        setupDone = doc.optBoolean("setupDone", false) || system.fixed
        doc.optJSONArray("notes")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { notes.add(Note(it.optLong("id"), it.optString("t"), it.optLong("time"))) } }
        doc.optJSONArray("reminders")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { reminders.add(Reminder(it.optLong("id"), it.optString("t"), it.optLong("due"), it.optBoolean("done"))) } }
        recentPkg = doc.optString("recent", "")
    }

    private fun snapshot() = JSONObject().apply {
        put("car", CockpitStore.carToJson(car))
        put("prefs", CockpitStore.prefsToJson(prefs.toMap()))
        put("keys", JSONArray(keys.map { JSONObject().put("id", it.id).put("name", it.name).put("type", it.type) }))
        put("volume", volume); put("favorites", JSONArray(favorites.toList()))
        put("mapLabels", mapLabels); put("mapBuildings", mapBuildings); put("profile", profileName)
        put("profiles", JSONObject().also { o -> profileData.forEach { (k, v) -> o.put(k, v) } })
        put("notes", JSONArray(notes.map { JSONObject().put("id", it.id).put("t", it.text).put("time", it.time) }))
        put("reminders", JSONArray(reminders.map { JSONObject().put("id", it.id).put("t", it.text).put("due", it.due).put("done", it.done) }))
        put("setupDone", setupDone); put("recent", recentApp?.id ?: recentPkg); put("vehicle", vehicleId)
    }

    init {
        vehicle.configure(profile.spec)
        restore()
        setupOpen = !setupDone
        if (recentPkg.isNotEmpty()) recentApp = apps.entries().firstOrNull { it.id == recentPkg && it.installed && !it.builtIn }
        Log.i("Cockpit", "Device: ${caps.summary()}")
        // Save half a second after anything a real car would remember changes.
        viewModelScope.launch {
            var last = ""
            snapshotFlow { snapshot() }.drop(1).debounce(500).collect { doc -> doc.toString().let { if (it != last) { last = it; store.write(it) } } }
        }
        // Changes that do not come from these screens (Gem, the presenter panel) still reach them.
        // Charge and cabin temperature creep by thousandths every second: the screens follow the steps one can see,
        // not every tick, or everything that shows the car would be redrawn (and saved) once a second for nothing.
        viewModelScope.launch { vehicle.state.collect { if (steady(it) != steady(car)) car = it } }
        // The simulated car lives on: charging, battery use and the cabin temperature move with time.
        viewModelScope.launch { while (isActive) { delay(1000); vehicle.tick(if (system.fixed) 0f else 1f, measured = link.linked); checkReminders() } }
        viewModelScope.launch {
            vehicle.events.collect { e ->
                when (e) {
                    com.gemai.gemcar.CarEvent.CHARGE_DONE -> flash("Charging complete")
                    com.gemai.gemcar.CarEvent.CHARGE_STARTED -> flash("Charging started")
                    com.gemai.gemcar.CarEvent.PLUGGED -> flash("Charger connected")
                    com.gemai.gemcar.CarEvent.UNPLUGGED -> flash("Charger disconnected")
                    com.gemai.gemcar.CarEvent.WARNING -> car.warnings.firstOrNull()?.let { flash(it) }
                    else -> {}
                }
            }
        }
        viewModelScope.launch {
            var last = System.nanoTime()
            while (isActive) {
                delay(250)
                val now = System.nanoTime()
                val delta = (now - last) / 1e9f
                last = now
                val x = ext
                if (x != null) elapsed = x.positionNow() / 1000f
                else if (playing && hasLocalMusic) { if (localMusic.active) elapsed = localMusic.positionMs / 1000f }
                else if (playing) {
                    val e = elapsed + delta
                    if (e >= library[songIndex].duration) { songIndex = (songIndex + 1) % library.size; elapsed = 0f } else elapsed = e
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
        musicOpen = false; seatView = "seats"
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
    // ---- Device: tablet music, contacts, calendar (reloaded when permissions change)
    var contacts by mutableStateOf(com.gemai.demoui.platform.Contacts.demo)
        private set
    var events by mutableStateOf<List<com.gemai.demoui.platform.Event>>(emptyList())
        internal set
    val calendarAllowed: Boolean get() = androidx.core.content.ContextCompat.checkSelfPermission(getApplication(), android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val contactsReal: Boolean get() = com.gemai.demoui.platform.Contacts.allowed(getApplication())
    fun refreshDevice() {
        loadLocalMusic()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            // The people first: "call Mummy" doesn't wait for a slow calendar.
            val c = com.gemai.demoui.platform.Contacts.load(getApplication())
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { contacts = c }
            val e = com.gemai.demoui.platform.Agenda.upcoming(getApplication())
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { events = e }
        }
    }

    // ---- Phone, messages, SOS
    /** A call in progress. [demo] when the tablet has no SIM (shown as a demo call); [connectedAt] once answered. */
    data class CallState(val name: String, val number: String, val demo: Boolean, val incoming: Boolean = false, val connectedAt: Long? = null, val muted: Boolean = false, val speaker: Boolean = true)
    var call by mutableStateOf<CallState?>(null)
    val phone = com.gemai.demoui.platform.Phone(app)
    /** Messages sent from Gem (shown in Messages; on a tablet without SIM or reply action they stay here as a demo). */
    data class Sent(val to: String, val text: String, val time: Long, val via: String)
    val sent = mutableStateListOf<Sent>()
    var phoneTab by mutableIntStateOf(0)
    var messageThread by mutableStateOf<String?>(null)
    var notificationsOpen by mutableStateOf(false)
    /** SOS countdown start (ms), or null. */
    var sosAt by mutableStateOf<Long?>(null)
    var sosSent by mutableStateOf<String?>(null)
    var emergencyNumber: String get() = prefs["sosNumber"] as? String ?: "112"; set(v) { prefs["sosNumber"] = v }
    var emergencyContact: String get() = prefs["sosContact"] as? String ?: ""; set(v) { prefs["sosContact"] = v }

    fun findContact(spoken: String) = com.gemai.demoui.platform.Contacts.find(contacts, spoken)

    data class Recent(val name: String, val number: String, val time: Long, val incoming: Boolean)
    val recentCalls = mutableStateListOf<Recent>()

    fun startCall(name: String, number: String): Boolean {
        shell?.call(name, number)?.let { return it }
        recentCalls.add(0, Recent(name, number, System.currentTimeMillis(), false))
        val real = phone.call(number, caps)
        call = CallState(name, number, demo = !real)
        if (!real) viewModelScope.launch { delay(2200); call?.takeIf { it.number == number && it.connectedAt == null }?.let { call = it.copy(connectedAt = System.currentTimeMillis()) } }
        return true
    }

    fun hangUp() {
        if (shell?.hangUp() != null) return
        val c = call
        if (c != null && !c.demo || c == null) com.gemai.demoui.platform.Notifications.callAction(answer = false)
        call = null
    }

    fun answerCall(): Boolean {
        shell?.answer()?.let { return it }
        call?.takeIf { it.incoming }?.let { call = it.copy(connectedAt = System.currentTimeMillis()); if (!it.demo) com.gemai.demoui.platform.Notifications.callAction(true); return true }
        return com.gemai.demoui.platform.Notifications.callAction(answer = true)
    }

    /** Presenter: a pretend incoming call so the call screens can be shown without a phone. */
    fun demoIncomingCall() {
        val c = contacts.firstOrNull { it.starred } ?: contacts.first()
        call = CallState(c.name, c.number, demo = true, incoming = true)
        recentCalls.add(0, Recent(c.name, c.number, System.currentTimeMillis(), true))
    }
    /** Presenter: a pretend WhatsApp message, to show the banner, read-aloud and reply. */
    fun demoMessage() {
        val c = contacts.firstOrNull { it.starred } ?: contacts.first()
        val texts = listOf("Are you on your way?", "Call me when you're free", "Dinner at 8 tonight?", "Reached the office. Where are you?")
        com.gemai.demoui.platform.Notifications.demo(c.name, texts[(System.currentTimeMillis() / 1000 % texts.size).toInt()])
    }
    fun toggleCallMute() { call = call?.let { it.copy(muted = !it.muted) } }
    fun toggleCallSpeaker() { call = call?.let { it.copy(speaker = !it.speaker) } }

    /**
     * Sends a message the best way available: the reply button on the person's last message in their chat app, then the
     * app the driver named (WhatsApp, Telegram), then SMS from this tablet's SIM, then WhatsApp if the person has it,
     * then a demo entry. Returns how it went ("WhatsApp", "Telegram", "WhatsApp draft", "SMS", "demo").
     */
    fun sendMessage(name: String, number: String?, text: String, app: String? = null): String {
        val ctx = getApplication<Application>()
        val I = com.gemai.demoui.platform.Integrations
        val note = com.gemai.demoui.platform.Notifications.messagesFrom(name)
            .firstOrNull { it.canReply && (app == null || app == "sms" || it.app.lowercase().replace(" ", "").contains(app)) }
        fun chat(a: String) = I.message(ctx, name, number, text, a)?.let { r -> (if (a == "whatsapp") "WhatsApp" else "Telegram") + if (r == "draft") " draft" else "" }
        val via = when {
            note != null && app != "sms" && com.gemai.demoui.platform.Notifications.reply(ctx, note, text) -> note.app
            app == "whatsapp" || app == "telegram" -> chat(app) ?: number?.takeIf { phone.sms(it, text, caps) }?.let { "SMS" } ?: "demo"
            number != null && phone.sms(number, text, caps) -> "SMS"
            app == null && I.hasChat(ctx, name, "whatsapp") -> chat("whatsapp") ?: "demo"
            else -> "demo"
        }
        if (via != "demo" || shell?.samples != false) sent.add(0, Sent(name, text, System.currentTimeMillis(), via))
        return via
    }

    /** "Connaught Place in about 25 minutes" while a route is running, else null. */
    fun etaText(): String? = if (shell?.samples == false) shell?.eta() else destination?.takeIf { navMode == NavigationMode.Navigating }?.let { d -> route?.let { "${d.name} in about ${it.minutes} minutes" } ?: d.name }

    fun startSos() { sosSent = null; sosAt = System.currentTimeMillis() }
    fun cancelSos() { sosAt = null; sosSent = null }
    /** After the countdown: dial the emergency number and text the emergency contact with the car's position. */
    fun fireSos() {
        sosAt = null
        val where = phone.whereAmI()
        val text = "SOS from ${profile.name}: I need help." + (where?.let { " Location: $it" } ?: "")
        val contact = emergencyContact.takeIf { it.isNotBlank() }?.let { findContact(it) ?: com.gemai.demoui.platform.Contact(it, it) }
        val via = contact?.let { sendMessage(it.name, it.number, text) }
        val dialled = shell?.call("Emergency", emergencyNumber) ?: phone.dialEmergency(emergencyNumber, caps)
        sosSent = buildString {
            append(if (dialled) "Dialling $emergencyNumber" else if (shell?.samples == false) "This screen can't call. Dial $emergencyNumber on your phone now." else "Demo: would call $emergencyNumber")
            if (contact != null) append(if (via == "demo") (if (shell?.samples == false) " · no message sent to ${contact.name}" else " · demo SMS to ${contact.name}") else " · message sent to ${contact.name} via $via")
            if (where == null) append(" · location off")
        }
    }

    /** Hands the route to Google Maps (real turn-by-turn) when it is installed; otherwise any maps app. */
    fun openInMaps(query: String, drive: Boolean = true): Boolean {
        val ctx = getApplication<Application>()
        val q = android.net.Uri.encode(query)
        val tries = listOf(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(if (drive) "google.navigation:q=$q" else "geo:0,0?q=$q")).setPackage("com.google.android.apps.maps"),
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=$q")),
        )
        for (i in tries) if (runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)) return true
        flash("No maps app on this tablet"); return false
    }

    private fun flash(text: String) {
        feedback = text; feedbackKey++
        feedbackJob?.cancel()
        feedbackJob = viewModelScope.launch { delay(1800); feedback = null }
    }
    override fun onCleared() { link.stop() }
    fun setVol(v: Int) { volume = v.coerceIn(0, 100); shell?.volumeChanged(volume) }
    fun toggleMute() { if (volume > 0) { previousVolume = volume; volume = 0 } else volume = previousVolume; shell?.volumeChanged(volume) }

    // ---- Music
    fun skip(direction: Int) {
        ext?.let { followExt = true; if (direction > 0) com.gemai.demoui.platform.MediaHub.next() else com.gemai.demoui.platform.MediaHub.previous(); return }
        val o = inOrder(); if (o.isEmpty()) return
        selectSong(o[(o.indexOf(songIndex) + direction + o.size) % o.size])
    }
    fun selectSong(i: Int) {
        takeOver()
        songIndex = i.coerceIn(0, library.lastIndex); elapsed = 0f; playing = true
        if (queue.isNotEmpty() && songIndex !in queue) queue = emptyList()
        library[songIndex].local?.let { localMusic.play(it) }
    }
    fun toggleFavorite() { if (songIndex in favorites) favorites.remove(songIndex) else favorites.add(songIndex) }

    // ---- Navigate
    val routes: List<MapRoute> get() = destination?.let { routesTo(it) }.orEmpty()
    val route: MapRoute? get() = routes.getOrNull(routeIndex) ?: routes.firstOrNull()
    val routeVisible: Boolean get() = route != null && (navMode == NavigationMode.Preview || navMode == NavigationMode.Navigating)
    fun filteredPlaces(): List<MapPlace> {
        val text = navQuery.trim().lowercase()
        return mapPlaces.filter { p ->
            if (text.isNotEmpty()) "${p.name} ${p.detail} ${if (p.kind == PlaceKind.Charging) "charging fast charger supercharger" else ""}".lowercase().contains(text)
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
        mapSettingsOpen = false; offCenter = false; animateCamera = true; camera = fitRoute(next[0], mapViewW, mapViewH)
    }
    fun resetNavigation() {
        destination = null; navMode = NavigationMode.Idle; offCenter = false
        animateCamera = true; camera = initialCamera
    }
    fun recenter() {
        animateCamera = true; offCenter = false
        camera = if (routeVisible) fitRoute(route!!, mapViewW, mapViewH) else initialCamera
    }
    fun changeZoom(zoom: Float) { animateCamera = true; camera = boundedCamera(camera.copy(zoom = zoom), mapViewW, mapViewH) }
    fun selectRoute(i: Int) { routeIndex = i; animateCamera = true; camera = fitRoute(routes[i], mapViewW, mapViewH); offCenter = false }
    fun startNavigation() { navMode = NavigationMode.Navigating; camera = fitRoute(route!!, mapViewW, mapViewH); animateCamera = true; offCenter = false }
    fun dragTo(c: Camera) { animateCamera = false; offCenter = true; camera = boundedCamera(c, mapViewW, mapViewH) }

    // ---- Seats
    fun setSeat(side: Int, position: Float? = null, recline: Float? = null) {
        act(vehicle.setSeat(if (side == 0) Zone.DRIVER else Zone.PASSENGER, position, recline))
    }
    fun setSeatHeight(side: Int, height: Float) { act(vehicle.setSeatHeight(if (side == 0) Zone.DRIVER else Zone.PASSENGER, height)) }
    fun setMoodColours(rgb: Int, doors: Int?, flow: Boolean) { act(vehicle.setMoodColours(rgb, doors, flow)) }
    fun resetSeats() { act(vehicle.resetSeats()) }

    fun clampVent(v: Float) = max(-1f, min(1f, v))
}
