package com.vega.drive.state

import com.vega.drive.media.MediaState
import kotlin.math.abs

/**
 * The pretend car behind the UI: cabin temperature follows the climate settings, the battery charges and drains,
 * the car drives along the active route. Slow parts step once a second; driving steps every frame while navigating.
 */
class Simulator(private val car: CarState, private val nav: NavState, private val media: MediaState) {

    /** Once a second. */
    fun second() {
        media.tick()
        // cabin temperature: towards the set point with climate on, towards outside air with it off
        val target = if (car.climateOn) (car.driverTemp + car.passengerTemp) / 2 else car.outsideTemp
        val rate = if (car.climateOn) 0.03f + car.fan * 0.012f else 0.01f
        val diff = target - car.cabinTemp
        if (abs(diff) > 0.05f) car.cabinTemp += diff * rate else car.cabinTemp = target
        // charging: demo-fast (about 1 % every 3 s)
        if (car.charging) {
            if (car.speedKmh > 0f || !car.portOpen) car.charging = false
            else {
                car.battery = (car.battery + 0.33f).coerceAtMost(car.chargeLimit.toFloat())
                if (car.battery >= car.chargeLimit) { car.charging = false; car.say("Charging complete: ${car.chargeLimit} %") }
            }
        }
    }

    /** Every frame while navigating; returns true if the car arrived. */
    fun frame(dt: Float): Boolean {
        if (!nav.navigating) {
            if (car.speedKmh > 0f) car.speedKmh = (car.speedKmh - 40f * dt).coerceAtLeast(0f)
            return false
        }
        if (car.gear != Gear.D) { car.gear = Gear.D; car.frunkOpen = false; car.trunkOpen = false; car.portOpen = false; car.charging = false; car.locked = true }
        val target = nav.targetSpeed()
        val dv = target - car.speedKmh
        car.speedKmh += dv.coerceIn(-25f * dt, 12f * dt)   // km/h per second: gentle pull-away, firmer braking
        val metres = car.speedKmh / 3.6f * dt * nav.demoSpeedup
        car.odometerKm += metres / 1000f
        car.tripKm += metres / 1000f
        val kwh = metres / 1000f * 0.15f
        car.tripKwh += kwh
        car.battery = (car.battery - kwh / 75f * 100f).coerceAtLeast(0f)
        val arrived = nav.advance(dt, car.speedKmh)
        if (arrived) { car.speedKmh = 0f; car.gear = Gear.P; car.say("You have arrived") }
        return arrived
    }
}
