package com.gemai.demoui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gemai.demoui.model.CabinState
import com.gemai.demoui.model.NavMode
import com.gemai.demoui.model.Overlay
import com.gemai.demoui.model.cabinFromJson
import com.gemai.demoui.model.defaultPrefs
import com.gemai.demoui.model.places
import com.gemai.demoui.model.playlist
import com.gemai.demoui.model.routesFor
import com.gemai.demoui.model.toJson
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CabinViewModel(app: Application) : AndroidViewModel(app) {
    private val store = app.getSharedPreferences("gem_ivi", Application.MODE_PRIVATE)
    var state by mutableStateOf(cabinFromJson(store.getString("cabin", null)))
        private set

    private var messageJob: Job? = null
    private var playbackJob: Job? = null

    init {
        if (state.playing) startPlayback()
    }

    private fun update(block: CabinState.() -> CabinState) {
        state = state.block()
        store.edit().putString("cabin", state.toJson()).apply()
    }

    private fun flash(text: String) {
        state = state.copy(message = text)
        messageJob?.cancel()
        messageJob = viewModelScope.launch {
            delay(1800)
            if (state.message == text) state = state.copy(message = null)
        }
    }

    fun toggleExpanded() {
        update { copy(expanded = !expanded, overlay = if (!expanded) Overlay.None else overlay) }
    }

    fun open(overlay: Overlay) {
        update {
            val next = if (this.overlay == overlay) Overlay.None else overlay
            copy(
                overlay = next,
                expanded = if (next == Overlay.Settings || next == Overlay.Music) false else expanded,
            )
        }
    }

    fun closeOverlay() = update { copy(overlay = Overlay.None) }

    fun setDriverTemp(value: Float) = update { copy(driverTemp = value.coerceIn(15f, 28f), climateOn = true) }
    fun setPassengerTemp(value: Float) = update { copy(passengerTemp = value.coerceIn(15f, 28f), climateOn = true) }
    fun setFan(level: Int) = update { copy(fanLevel = level.coerceIn(1, 3), climateOn = true) }
    fun toggleClimate() = update { copy(climateOn = !climateOn) }
    fun toggleAc() = update { copy(acOn = !acOn) }
    fun toggleRecirculate() = update { copy(recirculate = !recirculate) }
    fun toggleFrontDefrost() {
        update { copy(frontDefrost = !frontDefrost) }
        flash("Front defrost ${if (state.frontDefrost) "on" else "off"}")
    }
    fun toggleRearDefrost() {
        update { copy(rearDefrost = !rearDefrost) }
        flash("Rear defrost ${if (state.rearDefrost) "on" else "off"}")
    }
    fun setVolume(value: Int) = update { copy(volume = value.coerceIn(0, 100)) }
    fun setCard(page: Int) = update { copy(cardPage = page) }
    fun setGear(gear: Char) = update { copy(gear = gear, speed = if (gear == 'P') 0 else speed) }
    fun toggleLock() = update { copy(locked = !locked) }

    fun togglePlay() {
        update { copy(playing = !playing) }
        if (state.playing) startPlayback() else playbackJob?.cancel()
    }

    fun skip(delta: Int) {
        val next = (state.trackIndex + delta).floorMod(playlist.size)
        update { copy(trackIndex = next, progress = 0f, playing = true) }
        startPlayback()
    }

    fun seek(value: Float) = update { copy(progress = value.coerceIn(0f, 1f)) }
    fun toggleFavorite() = update {
        val next = favorites.toMutableSet()
        if (!next.add(trackIndex)) next.remove(trackIndex)
        copy(favorites = next)
    }
    fun setMusicQuery(value: String) = update { copy(musicQuery = value, musicSearch = true, overlay = Overlay.Music) }
    fun toggleMusicSearch() = update { copy(musicSearch = !musicSearch, overlay = Overlay.Music, expanded = false, musicQuery = if (musicSearch) "" else musicQuery) }
    fun openMusicSearch() = update { copy(overlay = Overlay.Music, musicSearch = true, expanded = false) }
    fun playTrack(index: Int) {
        update { copy(trackIndex = index, progress = 0f, playing = true, overlay = Overlay.Music) }
        startPlayback()
    }
    fun matchingTracks() = playlist.withIndex().filter { (_, track) ->
        val query = state.musicQuery.trim()
        query.isEmpty() || "${track.title} ${track.artist}".contains(query, ignoreCase = true)
    }

    private fun startPlayback() {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (true) {
                delay(400)
                if (!state.playing) break
                val length = playlist[state.trackIndex].seconds.coerceAtLeast(1)
                val next = state.progress + 0.4f / length
                if (next >= 1f) {
                    val index = (state.trackIndex + 1) % playlist.size
                    state = state.copy(trackIndex = index, progress = 0f)
                } else {
                    state = state.copy(progress = next)
                }
            }
        }
    }

    fun setSeat(driver: Boolean, position: Float? = null, recline: Float? = null) {
        update {
            if (driver) copy(
                driverSeatPos = position?.coerceIn(-1f, 1f) ?: driverSeatPos,
                driverRecline = recline?.coerceIn(-0.16f, 0.48f) ?: driverRecline,
            ) else copy(
                passengerSeatPos = position?.coerceIn(-1f, 1f) ?: passengerSeatPos,
                passengerRecline = recline?.coerceIn(-0.16f, 0.48f) ?: passengerRecline,
            )
        }
    }
    fun resetSeats() = update { copy(driverSeatPos = 0f, driverRecline = 0f, passengerSeatPos = 0f, passengerRecline = 0f) }
    fun setVent(driver: Boolean, x: Float, y: Float) = update {
        val cx = x.coerceIn(-1f, 1f)
        val cy = y.coerceIn(-1f, 1f)
        if (driver) copy(driverVentX = cx, driverVentY = cy) else copy(passengerVentX = cx, passengerVentY = cy)
    }

    fun selectSettings(page: Int) = update { copy(settingsPage = page) }

    fun setPref(id: String, value: String) {
        if (id == "resetSettings") {
            update { copy(prefs = defaultPrefs(), message = "Vehicle settings reset") }
            return
        }
        val prefs = state.prefs.toMutableMap()
        prefs[id] = value
        update { copy(prefs = prefs) }
    }

    fun cycleChoice(id: String, options: List<String>) {
        val current = state.prefs[id] ?: options.first()
        val next = options[(options.indexOf(current) + 1).floorMod(options.size)]
        setPref(id, next)
    }

    fun action(id: String, label: String) {
        when (id) {
            "resetSettings" -> update { copy(prefs = defaultPrefs(), dialogId = null, message = "Vehicle settings reset") }
            "manual", "maintenance" -> update { copy(dialogId = id, message = null) }
            else -> update { copy(dialogId = id) }
        }
        if (id == "saveClip") flash("Dashcam clip saved · Demo")
    }
    fun closeDialog() = update { copy(dialogId = null, poweredOff = false) }
    fun confirmDialog(message: String) {
        val id = state.dialogId
        update {
            val prefs = prefs.toMutableMap()
            when (id) {
                "washMode", "towing" -> prefs[id] = if (prefs[id] == "true") "false" else "true"
                "drivePin", "glovePin" -> prefs[id] = if (prefs[id] == "true") "false" else "true"
                "cameraCalibration" -> prefs["cameraCalibration"] = "true"
            }
            copy(
                prefs = prefs,
                dialogId = null,
                poweredOff = false,
                climateOn = if (id == "powerOff") false else climateOn,
                playing = if (id == "powerOff") false else playing,
                message = message,
            )
        }
    }
    fun setPoweredOff() = update { copy(poweredOff = true) }

    fun setQuery(value: String) = update { copy(navQuery = value, navMode = NavMode.Search) }

    fun openNav(mode: NavMode, name: String? = null) {
        update {
            copy(
                navMode = mode,
                destination = name ?: destination,
                overlay = Overlay.None,
                expanded = false,
            )
        }
    }

    fun goHome() = selectPlace("home")
    fun goWork() = selectPlace("work")
    fun searchNav() = update { copy(navMode = NavMode.Search, navQuery = "", overlay = Overlay.None, expanded = false, mapSettingsOpen = false) }

    fun selectPlace(id: String) = update {
        copy(destination = id, routeIndex = 0, navMode = NavMode.Preview, mapPanX = 0f, mapPanY = 0f, mapZoom = 1f)
    }
    fun selectRoute(index: Int) = update { copy(routeIndex = index) }
    fun startNav() = update { copy(navMode = NavMode.Navigating) }
    fun endNav() = update { copy(navMode = NavMode.Idle, destination = null, navQuery = "", routeIndex = 0) }
    fun closeSearch() = update { copy(navMode = if (destination != null) NavMode.Preview else NavMode.Idle) }

    fun currentRoutes() = places.find { it.id == state.destination }?.let { routesFor(it) }.orEmpty()

    fun zoom(delta: Float) = update { copy(mapZoom = (mapZoom + delta).coerceIn(0.6f, 2.25f)) }
    fun pan(dx: Float, dy: Float) = update { copy(mapPanX = mapPanX + dx, mapPanY = mapPanY + dy) }
    fun recenter() = update { copy(mapPanX = 0f, mapPanY = 0f, mapZoom = 1f) }
    fun toggleChargers() = update { copy(showChargers = !showChargers, mapSettingsOpen = false) }
    fun toggleMapSettings() = update { copy(mapSettingsOpen = !mapSettingsOpen) }
    fun toggleMapLabels() = update { copy(mapLabels = !mapLabels) }
    fun toggleVolumePanel() = update { copy(volumeOpen = !volumeOpen) }

    fun filteredPlaces() = places.filter { place ->
        val query = state.navQuery.trim()
        if (query.isEmpty()) place.kind !in setOf("home", "work", "charging")
        else "${place.name} ${place.detail} ${if (place.kind == "charging") "charging supercharger" else ""}".contains(query, ignoreCase = true)
    }

    private fun Int.floorMod(size: Int): Int {
        val m = this % size
        return if (m < 0) m + size else m
    }
}
