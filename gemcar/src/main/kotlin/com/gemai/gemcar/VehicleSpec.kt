package com.gemai.gemcar

enum class Powertrain { EV, PET, HEV }

/**
 * What a particular car is and has: its powertrain, range on a full battery or tank, and the
 * features its screens may offer (the profile's app_controls). [VehicleSim] refuses anything the car lacks.
 */
data class VehicleSpec(
    val id: String,
    val name: String,
    val powertrain: Powertrain,
    /** Range on a full battery or a full tank, in km. */
    val fullRangeKm: Int,
    /** Feature switches: a missing key or false / 0 / blank means the car does not have it. */
    val features: Map<String, Any?> = emptyMap(),
    /** An electric car's usable battery and its strongest charging, from a wall box (AC) and from a fast charger (DC). */
    val batteryKwh: Float = 75f, val acKw: Float = Energy.AC_KW, val dcKw: Float = 150f,
) {
    val electric get() = powertrain == Powertrain.EV

    fun has(feature: String): Boolean = when (val v = features[feature]) {
        is Boolean -> v; is Number -> v.toDouble() > 0; is String -> v.isNotBlank(); null -> false; else -> true
    }

    /** A number-valued feature such as seat heat levels; 0 when absent. */
    fun level(feature: String): Int = (features[feature] as? Number)?.toInt() ?: if (has(feature)) 1 else 0

    companion object {
        /** The car the app shipped with; everything on. */
        val DEFAULT = VehicleSpec("gms-se-ev", "GMS SE EV", Powertrain.EV, 440, features = mapOf(
            "frunk" to true, "trunk" to true, "charge_port" to true, "charging_card" to true, "charge_limit" to true,
            "sunroof" to true, "seat_heat_front_levels" to 3, "seat_heat_rear_levels" to 3, "seat_vent_front_levels" to 3,
            "steering_heat" to true, "seat_memory_slots" to 3, "easy_entry" to true, "mood_light" to true,
        ))

        fun powertrainOf(text: String): Powertrain = text.lowercase().let { p ->
            when { "hybrid" in p -> Powertrain.HEV; "electric" in p -> Powertrain.EV; else -> Powertrain.PET }
        }
    }
}
