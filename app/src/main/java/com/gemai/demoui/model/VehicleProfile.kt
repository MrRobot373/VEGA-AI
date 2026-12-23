package com.gemai.demoui.model

import android.content.Context
import com.gemai.gemcar.VehicleSpec
import org.json.JSONObject

/** One GMS car pack from assets/vehicles/<id>/: its profile (spec, features, credit) beside its manual. */
class VehicleProfile(val id: String, private val json: JSONObject) {
    val name: String = json.optString("name").ifBlank { id.uppercase() }
    val tagline: String = json.optString("tagline")
    val body: String = json.optString("body")
    val powertrainText: String = json.optString("powertrain", "Electric")
    private val controls: JSONObject = json.optJSONObject("app_controls") ?: JSONObject()
    val energy: JSONObject = json.optJSONObject("energy") ?: JSONObject()
    val spec = VehicleSpec(
        id = id, name = name, powertrain = VehicleSpec.powertrainOf(powertrainText),
        fullRangeKm = energy.optInt("range_km", 440).coerceAtLeast(50),
        features = controls.keys().asSequence().associateWith { controls.opt(it) },
    )
    val electric get() = spec.electric
    fun has(feature: String) = spec.has(feature)
    /** The 3D model's author, licence, source and note, for the credits page. */
    val credit: JSONObject? = json.optJSONObject("credit")

    companion object {
        const val DEFAULT = "gms-se-ev"
        /** The car to start as, before the driver picks one (a front end may ship with another car). */
        var start = DEFAULT
        fun ids(ctx: Context): List<String> = runCatching { ctx.assets.list("vehicles")?.toList() }.getOrNull().orEmpty()
            .map { it.substringBefore('/') }.filter { it.startsWith("gms-") }.distinct().sorted()
        fun load(ctx: Context, id: String): VehicleProfile = VehicleProfile(id,
            runCatching { JSONObject(ctx.assets.open("vehicles/$id/profile.json").bufferedReader().readText()) }.getOrDefault(JSONObject()))
    }
}
