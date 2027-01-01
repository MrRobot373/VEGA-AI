package com.gemai.demoui.model

import android.content.Context
import com.gemai.gemcar.Body
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Climate
import com.gemai.gemcar.Comfort
import com.gemai.gemcar.Energy
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Lights
import com.gemai.gemcar.Tyres
import com.gemai.gemcar.Wipers
import com.gemai.gemcar.MoodLight
import com.gemai.gemcar.Seats
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saves what a real car remembers between drives: the car's own state (climate, seats,
 * openings, lock, mood light), vehicle settings, phone keys, volume, music favourites
 * and map options. Stored as one JSON document in app-private storage.
 */
class CockpitStore(context: Context) {
    private val sp = context.getSharedPreferences("cockpit", Context.MODE_PRIVATE)

    fun read(): JSONObject? = sp.getString(KEY, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    /** [text] is the whole document. */
    fun write(text: String) { sp.edit().putString(KEY, text).apply() }

    companion object {
        private const val KEY = "state.v1"

        fun carToJson(c: CarState) = JSONObject().apply {
            put("body", JSONObject().apply {
                put("locked", c.body.locked); put("doors", JSONArray(c.body.openDoors.map { it.name })); put("frunkOpen", c.body.frunkOpen)
                put("trunkOpen", c.body.trunkOpen); put("chargePortOpen", c.body.chargePortOpen); put("sunroofOpen", c.body.sunroofOpen)
            })
            put("climate", JSONObject().apply {
                put("on", c.climate.on); put("driverTemp", c.climate.driverTemp.toDouble()); put("passengerTemp", c.climate.passengerTemp.toDouble())
                put("fan", c.climate.fan); put("ac", c.climate.ac); put("recirculate", c.climate.recirculate)
                put("frontDefrost", c.climate.frontDefrost); put("rearDefrost", c.climate.rearDefrost)
            })
            put("seats", JSONArray(listOf(c.seats.driverPosition, c.seats.driverRecline, c.seats.passengerPosition, c.seats.passengerRecline, c.seats.driverHeight, c.seats.passengerHeight).map { it.toDouble() }))
            put("mood", JSONObject().apply { put("on", c.mood.on); put("rgb", c.mood.rgb); c.mood.doors?.let { put("doors", it) }; put("flow", c.mood.flow) })
            put("ext", JSONObject().apply {
                val k = c.comfort
                put("heat", JSONArray(listOf(k.heatDriver, k.heatPassenger))); put("vent", JSONArray(listOf(k.ventDriver, k.ventPassenger)))
                put("rearHeat", JSONArray(k.heatRear)); put("steeringHeat", k.steeringHeat); put("easyEntry", k.easyEntry)
                put("memory", JSONArray(k.memory.map { m -> if (m == null) JSONArray() else JSONArray(listOf(m.first.toDouble(), m.second.toDouble())) }))
                put("auto", k.auto); put("maxAc", k.maxAc); put("sync", k.tempSync)
                put("air", JSONArray(listOf(k.airFace, k.airFeet, k.airWindshield)))
                put("hazard", c.lights.hazard); put("headlights", c.lights.headlights.name); put("highBeam", c.lights.highBeam)
                put("childLock", c.childLock); put("fluid", c.wipers.fluidPct)
                put("battery", c.energy.batteryPct.toDouble()); put("plugged", c.energy.plugged); put("limit", c.energy.chargeLimit)
                put("fast", c.energy.fast); put("amps", c.energy.amps); put("regen", c.energy.regen); c.energy.startAt?.let { put("startAt", it) }; c.energy.readyAt?.let { put("readyAt", it) }
                put("tyres", JSONArray(listOf(c.tyres.fl, c.tyres.fr, c.tyres.rl, c.tyres.rr).map { it.toDouble() }))
            })
        }

        /** Missing or damaged fields fall back to the car's defaults. Gear and speed are not restored: the car wakes in Park. */
        fun carFromJson(o: JSONObject?): CarState {
            val d = CarState()
            if (o == null) return d
            val b = o.optJSONObject("body"); val c = o.optJSONObject("climate"); val s = o.optJSONArray("seats"); val m = o.optJSONObject("mood")
            fun f(a: JSONArray?, i: Int, def: Float) = a?.optDouble(i, def.toDouble())?.toFloat() ?: def
            return d.copy(
                body = if (b == null) d.body else Body(
                    locked = b.optBoolean("locked", true),
                    openDoors = b.optJSONArray("doors")?.let { a -> (0 until a.length()).mapNotNull { i -> com.gemai.gemcar.WindowPos.entries.find { it.name == a.optString(i) } }.toSet() }
                        ?: if (b.optBoolean("doorsOpen")) com.gemai.gemcar.WindowPos.entries.toSet() else emptySet(), frunkOpen = b.optBoolean("frunkOpen"),
                    trunkOpen = b.optBoolean("trunkOpen"), chargePortOpen = b.optBoolean("chargePortOpen"), sunroofOpen = b.optBoolean("sunroofOpen"),
                ),
                climate = if (c == null) d.climate else Climate(
                    on = c.optBoolean("on", true),
                    driverTemp = c.optDouble("driverTemp", 20.0).toFloat().coerceIn(Climate.TEMP_MIN, Climate.TEMP_MAX),
                    passengerTemp = c.optDouble("passengerTemp", 20.0).toFloat().coerceIn(Climate.TEMP_MIN, Climate.TEMP_MAX),
                    fan = c.optInt("fan", 2).coerceIn(1, Climate.FAN_MAX), ac = c.optBoolean("ac", true), recirculate = c.optBoolean("recirculate"),
                    frontDefrost = c.optBoolean("frontDefrost"), rearDefrost = c.optBoolean("rearDefrost"),
                ),
                seats = Seats(
                    f(s, 0, 0f).coerceIn(Seats.POSITION_MIN, Seats.POSITION_MAX), f(s, 1, 0f).coerceIn(Seats.RECLINE_MIN, Seats.RECLINE_MAX),
                    f(s, 2, 0f).coerceIn(Seats.POSITION_MIN, Seats.POSITION_MAX), f(s, 3, 0f).coerceIn(Seats.RECLINE_MIN, Seats.RECLINE_MAX),
                    f(s, 4, Seats.HEIGHT_START).coerceIn(0f, 1f), f(s, 5, Seats.HEIGHT_START).coerceIn(0f, 1f),
                ),
                mood = if (m == null) d.mood else MoodLight(m.optBoolean("on"), m.optInt("rgb", d.mood.rgb) and 0xFFFFFF, if (m.has("doors")) m.optInt("doors") and 0xFFFFFF else null, m.optBoolean("flow")),
            ).let { base -> o.optJSONObject("ext")?.let { applyExt(base, it) } ?: base }
        }

        private fun applyExt(d: CarState, e: JSONObject): CarState {
            fun ints(k: String, n: Int) = e.optJSONArray(k)?.let { a -> List(n) { a.optInt(it, 0).coerceIn(0, 3) } } ?: List(n) { 0 }
            val heat = ints("heat", 2); val vent = ints("vent", 2)
            val air = e.optJSONArray("air")?.let { a -> listOf(a.optBoolean(0, true), a.optBoolean(1), a.optBoolean(2)) } ?: listOf(true, false, false)
            val mem = e.optJSONArray("memory")?.let { a -> List(3) { i -> a.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { p -> p.optDouble(0).toFloat().coerceIn(Seats.POSITION_MIN, Seats.POSITION_MAX) to p.optDouble(1).toFloat().coerceIn(Seats.RECLINE_MIN, Seats.RECLINE_MAX) } } } ?: List(3) { null }
            val ty = e.optJSONArray("tyres")?.let { a -> Tyres(a.optDouble(0, 2.9).toFloat(), a.optDouble(1, 2.9).toFloat(), a.optDouble(2, 2.9).toFloat(), a.optDouble(3, 2.9).toFloat()) } ?: d.tyres
            return d.copy(
                comfort = Comfort(
                    heatDriver = heat[0], heatPassenger = heat[1], ventDriver = vent[0], ventPassenger = vent[1],
                    heatRear = ints("rearHeat", 3), steeringHeat = e.optBoolean("steeringHeat"), easyEntry = e.optBoolean("easyEntry", true), memory = mem,
                    auto = e.optBoolean("auto"), maxAc = e.optBoolean("maxAc"), airFace = air[0], airFeet = air[1], airWindshield = air[2], tempSync = e.optBoolean("sync"),
                ),
                lights = Lights(e.optBoolean("hazard"), runCatching { HeadlightMode.valueOf(e.optString("headlights")) }.getOrDefault(HeadlightMode.AUTO), e.optBoolean("highBeam")),
                childLock = e.optBoolean("childLock"),
                wipers = Wipers(fluidPct = e.optInt("fluid", 80).coerceIn(0, 100)),
                energy = Energy(batteryPct = e.optDouble("battery", 80.0).toFloat().coerceIn(0f, 100f), plugged = e.optBoolean("plugged") && d.body.chargePortOpen, chargeLimit = e.optInt("limit", 90).coerceIn(50, 100),
                    fast = e.optBoolean("fast"), amps = e.optInt("amps", Energy.AMPS_MAX).coerceIn(Energy.AMPS_MIN, Energy.AMPS_MAX), regen = e.optInt("regen", 2).coerceIn(1, 3), startAt = e.optInt("startAt", -1).takeIf { it in 0..1439 }, readyAt = e.optInt("readyAt", -1).takeIf { it in 0..1439 }),
                tyres = ty,
            )
        }

        fun prefsToJson(p: Map<String, Any>) = JSONObject().apply { p.forEach { (k, v) -> put(k, v) } }

        /** Only known settings are restored, each converted back to its default's type. */
        fun prefsFromJson(o: JSONObject?): Map<String, Any> {
            if (o == null) return emptyMap()
            val out = mutableMapOf<String, Any>()
            for ((k, def) in defaultPreferences) {
                if (!o.has(k)) continue
                val v: Any? = when (def) {
                    is Boolean -> o.optBoolean(k, def)
                    is Float -> o.optDouble(k, def.toDouble()).toFloat()
                    is Int -> o.optInt(k, def)
                    is String -> o.optString(k, def)
                    else -> null
                }
                if (v != null) out[k] = v
            }
            // Free text without a default: who and what SOS calls.
            for (k in listOf("sosNumber", "sosContact")) o.optString(k).takeIf { it.isNotBlank() }?.let { out[k] = it }
            return out
        }
    }
}
