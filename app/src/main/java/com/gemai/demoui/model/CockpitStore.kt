package com.gemai.demoui.model

import android.content.Context
import com.gemai.gemcar.Body
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Climate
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
    fun write(doc: JSONObject) { sp.edit().putString(KEY, doc.toString()).apply() }

    companion object {
        private const val KEY = "state.v1"

        fun carToJson(c: CarState) = JSONObject().apply {
            put("body", JSONObject().apply {
                put("locked", c.body.locked); put("doorsOpen", c.body.doorsOpen); put("frunkOpen", c.body.frunkOpen)
                put("trunkOpen", c.body.trunkOpen); put("chargePortOpen", c.body.chargePortOpen); put("sunroofOpen", c.body.sunroofOpen)
            })
            put("climate", JSONObject().apply {
                put("on", c.climate.on); put("driverTemp", c.climate.driverTemp.toDouble()); put("passengerTemp", c.climate.passengerTemp.toDouble())
                put("fan", c.climate.fan); put("ac", c.climate.ac); put("recirculate", c.climate.recirculate)
                put("frontDefrost", c.climate.frontDefrost); put("rearDefrost", c.climate.rearDefrost)
            })
            put("seats", JSONArray(listOf(c.seats.driverPosition, c.seats.driverRecline, c.seats.passengerPosition, c.seats.passengerRecline).map { it.toDouble() }))
            put("mood", JSONObject().apply { put("on", c.mood.on); put("color", c.mood.colorIndex) })
        }

        /** Missing or damaged fields fall back to the car's defaults. Gear and speed are not restored: the car wakes in Park. */
        fun carFromJson(o: JSONObject?): CarState {
            val d = CarState()
            if (o == null) return d
            val b = o.optJSONObject("body"); val c = o.optJSONObject("climate"); val s = o.optJSONArray("seats"); val m = o.optJSONObject("mood")
            fun f(a: JSONArray?, i: Int, def: Float) = a?.optDouble(i, def.toDouble())?.toFloat() ?: def
            return d.copy(
                body = if (b == null) d.body else Body(
                    locked = b.optBoolean("locked", true), doorsOpen = b.optBoolean("doorsOpen"), frunkOpen = b.optBoolean("frunkOpen"),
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
                ),
                mood = if (m == null) d.mood else MoodLight(m.optBoolean("on"), m.optInt("color", 0).coerceIn(0, MoodLight.COLORS - 1)),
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
            return out
        }
    }
}
