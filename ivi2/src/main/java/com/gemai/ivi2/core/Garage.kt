package com.gemai.ivi2.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gemai.demoui.apps.ManualStore
import com.gemai.demoui.model.VehicleProfile
import com.gemai.gemcar.Energy
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * The car this unit sits in, as it was ordered: petrol or electric, its name, its figures and the options it has.
 *
 * Everything else follows from here: which buttons there are, what Gem says and refuses, which pictures are shown, what
 * the manual tells, what the warnings watch. Each of the two cars keeps its own choices, so one can change over and back.
 */
class Garage(app: Context) {
    enum class Kind(val id: String, val title: String, val code: String) { PETROL("gms-se-pet", "Petrol", "GMS SE PET"), ELECTRIC("gms-se-ev-b", "Electric", "GMS SE EV") }

    /** Something a car can be ordered with. [parts]: its names in the car's profile; [only]: just for this kind of car. */
    class Option(val id: String, val name: String, val group: String, val hint: String = "", val only: Kind? = null, val standard: Boolean = true, val parts: List<Pair<String, Int>> = emptyList())
    /** A number of the car, chosen in steps. */
    class Figure(val id: String, val name: String, val unit: String, val from: Int, val to: Int, val step: Int, val start: Int, val only: Kind, val needs: String? = null)

    private val store = app.getSharedPreferences("garage", Context.MODE_PRIVATE)
    /** Counts every change, so that screens which read a choice are drawn again. */
    private var turn by mutableIntStateOf(0)

    var kind: Kind
        get() { turn; return if (store.getString("kind", null) == Kind.ELECTRIC.name) Kind.ELECTRIC else Kind.PETROL }
        internal set(v) { store.edit().putString("kind", v.name).apply(); turn++ }
    val electric get() = kind == Kind.ELECTRIC

    private fun key(k: Kind, id: String) = "${k.name}.$id"
    fun has(id: String, k: Kind = kind): Boolean { turn; val o = OPTIONS.firstOrNull { it.id == id } ?: return false; return (o.only == null || o.only == k) && store.getBoolean(key(k, id), o.standard || id == "rear_heat" && k == Kind.ELECTRIC) }
    fun figure(id: String, k: Kind = kind): Int { turn; val f = FIGURES.first { it.id == id }; return store.getInt(key(k, "n:$id"), f.start) }
    var name: String get() = nameOf(kind); internal set(v) { store.edit().putString(key(kind, "name"), v.trim().take(18).ifBlank { kind.code }).apply(); turn++ }
    fun nameOf(k: Kind): String { turn; return store.getString(key(k, "name"), null) ?: k.code }

    internal fun put(id: String, on: Boolean) { store.edit().putBoolean(key(kind, id), on).apply(); turn++ }
    internal fun put(id: String, value: Int) { val f = FIGURES.first { it.id == id }; store.edit().putInt(key(kind, "n:$id"), value.coerceIn(f.from, f.to)).apply(); turn++ }
    /** As it left the factory; the other car keeps its choices. */
    internal fun reset() { store.edit().apply { store.all.keys.filter { it.startsWith(kind.name + ".") }.forEach { remove(it) } }.apply(); turn++ }
    /** Something differs from the factory's list. */
    val changed: Boolean get() { turn; return store.all.keys.any { it.startsWith(kind.name + ".") } }

    fun options(): List<Pair<String, List<Option>>> = OPTIONS.filter { it.only == null || it.only == kind }.groupBy { it.group }.toList()
    fun figures(): List<Figure> = FIGURES.filter { it.only == kind && (it.needs == null || has(it.needs)) }

    /** The car's profile with this unit's choices in it. */
    private fun fit(id: String, j: JSONObject): JSONObject {
        val k = Kind.entries.firstOrNull { it.id == id } ?: return j
        j.put("name", nameOf(k))
        val e = j.optJSONObject("energy") ?: JSONObject().also { j.put("energy", it) }; e.put("range_km", figure(if (k == Kind.ELECTRIC) "range" else "tour", k))
        if (k == Kind.ELECTRIC) { e.put("battery_kwh", figure("kwh", k)); e.put("ac_charge_kw", 11); e.put("dc_charge_kw", figure("dc", k)) } else e.put("tank_l", figure("tank", k))
        val c = j.optJSONObject("app_controls") ?: JSONObject().also { j.put("app_controls", it) }
        for (o in OPTIONS) for ((part, level) in o.parts) if (!has(o.id, k)) c.put(part, if (level > 1) 0 else false) else if (!c.has(part) || c.opt(part) == false || c.optInt(part, 1) == 0) c.put(part, if (level > 1) level else true)
        return j
    }

    /** The manual without the parts this car hasn't got, and with its own name and figures. */
    private fun edit(id: String, text: String): String {
        val k = Kind.entries.firstOrNull { it.id == id } ?: return text
        fun holds(tag: String) = if (tag.startsWith("!")) !has(tag.drop(1), k) else tag.split('|').any { has(it, k) }
        val out = StringBuilder(); var skip = false
        for (l in text.lines()) {
            val m = TAG.find(l); val stays = m == null || holds(m.groupValues[1]); val clean = if (m == null) l else l.removeRange(m.range).trimEnd()
            if (l.startsWith("# ")) skip = !stays
            if (!skip && stays) out.append(clean).append('\n')
        }
        var t = out.toString().replace("{name}", nameOf(k)).replace("{range}", "${figure(if (k == Kind.ELECTRIC) "range" else "tour", k)}")
        if (k == Kind.PETROL) t = t.replace("{tank}", "${figure("tank", k)}")
        else {
            val kwh = figure("kwh", k); val dc = figure("dc", k); fun h(kw: Float) = (kwh * 1.08f / kw * 60).roundToInt()
            val fast = Energy(batteryPct = 10f, kwh = kwh.toFloat(), dcKw = dc.toFloat(), fast = true).minutesTo(80); val wall = h(11f)
            t = t.replace("{kwh}", "$kwh").replace("{dc}", "$dc").replace("{ac}", "11").replace("{h3}", "${(h(3.3f) / 60f).roundToInt()}").replace("{h7}", "${(h(7.4f) / 60f).roundToInt()}").replace("{h11}", "${wall / 60} h ${wall % 60 / 5 * 5} min").replace("{m1080}", "$fast")
        }
        return t
    }

    /** From now on every car that is loaded is fitted as chosen here. */
    fun install() { VehicleProfile.adjust = ::fit; ManualStore.adjust = ::edit; VehicleProfile.start = kind.id }

    companion object {
        private val TAG = Regex(" \\{([!a-z_|]+)\\}$")
        private val EV = Kind.ELECTRIC; private val PET = Kind.PETROL
        val OPTIONS = listOf(
            Option("sunroof", "Sunroof", "Openings", parts = listOf("sunroof" to 1)),
            Option("boot", "Powered boot", "Openings", "Opens from the screen and by voice", parts = listOf("trunk" to 1)),
            Option("bonnet", "Powered bonnet", "Openings", "Opens from the screen and by voice"),
            Option("fuel_flap", "Powered fuel flap", "Openings", "Opens from the screen and by voice", PET),
            Option("glovebox", "Powered glovebox", "Openings"),
            Option("child_lock", "Electronic child lock", "Openings", parts = listOf("child_lock" to 1)),
            Option("seat_heat", "Heated front seats", "Comfort", parts = listOf("seat_heat_front_levels" to 3)),
            Option("seat_vent", "Cooled front seats", "Comfort", parts = listOf("seat_vent_front_levels" to 3)),
            Option("rear_heat", "Heated rear seats", "Comfort", standard = false, parts = listOf("seat_heat_rear_levels" to 3)),
            Option("seat_height", "Seat height", "Comfort", "Up and down by motor", parts = listOf("seat_height" to 1)),
            Option("steering_heat", "Heated steering", "Comfort", parts = listOf("steering_heat" to 1)),
            Option("zones", "2-zone climate", "Comfort", "Driver and passenger apart"),
            Option("fold_mirrors", "Folding mirrors", "Comfort"),
            Option("mood", "Mood light", "Light", parts = listOf("mood_light" to 1)),
            Option("mood_two", "Two mood colours", "Light", "Dashboard and doors apart", parts = listOf("mood_zones" to 1)),
            Option("front_fog", "Front fog lamps", "Light", parts = listOf("front_fog" to 1)),
            Option("rear_fog", "Rear fog lamp", "Light", parts = listOf("rear_fog" to 1)),
            Option("auto_high", "Automatic high beam", "Light"),
            Option("way_home", "Way home light", "Light"),
            Option("tpms", "Tyre pressure sensors", "Safety", "Gem says which tyre is low"),
            Option("belts", "Seat belt sensors", "Safety", "For all five seats"),
            Option("cabin_sensor", "Cabin sensor", "Safety", "Child or pet left behind"),
            Option("rain_sensor", "Rain and mist sensor", "Safety"),
            Option("alarm", "Alarm", "Safety"),
            Option("dc", "Fast charging (DC)", "Electric", "", EV, parts = listOf("dc_charging" to 1)),
            Option("timer", "Charging timer", "Electric", "Charge at night", EV, parts = listOf("charge_timer" to 1)),
            Option("departure", "Ready when you leave", "Electric", "Cool cabin at a set time", EV, parts = listOf("departure" to 1)),
            Option("amps", "Charging current", "Electric", "For weak house wiring", EV, parts = listOf("charge_amps" to 1)),
            Option("warming", "Battery preparation", "Electric", "Faster at the fast charger", EV, parts = listOf("battery_warming" to 1)),
            Option("regen", "Regen levels, one pedal", "Electric", "", EV, parts = listOf("regen_levels" to 1)),
            Option("power_out", "Power outlet (V2L)", "Electric", "Mains power from the car", EV, parts = listOf("power_out" to 1)),
        )
        val FIGURES = listOf(
            Figure("kwh", "Battery", "kWh", 20, 120, 5, 60, EV), Figure("range", "Range, full", "km", 150, 800, 10, 440, EV), Figure("dc", "Fast charging", "kW", 30, 350, 10, 170, EV, "dc"),
            Figure("tank", "Fuel tank", "litres", 30, 80, 5, 50, PET), Figure("tour", "Range, full", "km", 300, 1000, 25, 675, PET),
        )
    }
}
