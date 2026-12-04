package com.vega.drive.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vega.drive.map.City
import com.vega.drive.map.P
import com.vega.drive.map.Poi
import com.vega.drive.map.Route
import kotlin.math.roundToInt

/** Navigation: where the car is, the previewed or active route, and the simulated drive along it. */
class NavState(val city: City = City()) {
    var position by mutableStateOf(city.nodes[city.home.node])
    var heading by mutableFloatStateOf(Math.PI.toFloat() / 2)   // radians, 0 = east
    var route by mutableStateOf<Route?>(null)
    var navigating by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)                       // metres along the route
    var arrivedAt by mutableStateOf<Poi?>(null)
    val recents = mutableStateListOf<Poi>()
    /** Simulated time runs this many times faster than real time while driving, so a demo drive takes a minute or two. */
    var demoSpeedup by mutableFloatStateOf(6f)

    val remaining: Float get() = route?.let { it.length - progress } ?: 0f

    fun preview(poi: Poi): Boolean {
        val r = city.route(city.nearestNode(position), poi) ?: return false
        route = r; navigating = false; progress = 0f; arrivedAt = null
        recents.remove(poi); recents.add(0, poi); while (recents.size > 6) recents.removeAt(recents.size - 1)
        return true
    }

    fun start() { if (route != null) { navigating = true; arrivedAt = null } }

    fun cancel() { route = null; navigating = false; progress = 0f }

    /** Minutes to drive [metres] at the city's mean speed (about 28 km/h). */
    fun minutes(metres: Float): Int = (metres / (28f / 3.6f) / 60f).roundToInt().coerceAtLeast(1)

    /** Advances the simulated car by [dtSeconds] of real time at [speedKmh]. Returns true on arrival. */
    fun advance(dtSeconds: Float, speedKmh: Float): Boolean {
        val r = route ?: return false
        if (!navigating) return false
        progress = (progress + speedKmh / 3.6f * dtSeconds * demoSpeedup).coerceAtMost(r.length)
        val (p, h) = r.at(progress)
        position = p; heading = h
        if (progress >= r.length) {
            arrivedAt = r.destination; navigating = false; route = null; progress = 0f
            return true
        }
        return false
    }

    /** Target speed for the current stretch: slower near turns, faster on avenues. */
    fun targetSpeed(): Float {
        val r = route ?: return 0f
        val toTurn = r.nextManeuver(progress).at - progress
        return when {
            toTurn < 25f -> 18f
            toTurn < 80f -> 32f
            else -> 48f
        }
    }

    fun place(p: P) { position = p }
}
