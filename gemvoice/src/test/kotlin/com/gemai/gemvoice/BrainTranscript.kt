package com.gemai.gemvoice

import com.gemai.gemcar.GemCar
import com.gemai.gemcar.VehicleSim
import com.gemai.gemvoice.nlu.Nlu
import java.io.File

/** Fake app around the real simulator and the real GMS SE EV manual. */
class FakeEnv(override val powertrain: String = "EV", override val vehicleCode: String = "GMS SE EV") : BrainEnv {
    override val car: GemCar = VehicleSim()
    override val manual = ManualIndex(ManualIndex.parse(File("../vehicles/" + vehicleCode.lowercase().replace(' ', '-') + "/manual.txt").readText()))
    val features = mutableSetOf("frunk", "trunk", "charge_port", "sunroof", "child_lock", "seat_heat_front_levels", "seat_heat_rear_levels", "seat_vent_front_levels", "steering_heat", "mood_light", "front_fog", "rear_fog", "sentry", "dashcam")
    override fun has(feature: String) = feature in features
    var vol = 50
    val log = mutableListOf<String>()
    override fun media(action: String, value: Int?, query: String?): Boolean { log += "media:$action:${value ?: ""}:${query ?: ""}"; if (action == "volume" && value != null) vol = value; return true }
    override fun volume() = vol
    override fun nowPlaying() = "Under Mount Fuji"
    /** The settings screens, as the app keeps them. */
    val settings = mutableMapOf<String, Any>("sentry" to false, "dashcam" to "Auto", "securityAlarm" to true, "frontFog" to false, "rearFog" to false, "adaptiveLights" to true,
        "headlightExit" to true, "domeLights" to "Auto", "glovebox" to false, "foldMirrors" to false, "washMode" to false, "appearance" to "Dark", "brightness" to 80f, "profile" to "Driver 1")
    override fun setting(id: String): Any? = settings[id]
    override fun changeSetting(id: String, value: Any): Boolean { log += "set:$id:$value"; settings[id] = value; return true }
    override fun navigate(kind: String, query: String?): Boolean { log += "nav:$kind:${query ?: ""}"; return true }
}

fun brain(env: BrainEnv = FakeEnv()) = GemBrain(Nlu.load(File("src/main/resources/nlu/catalogue.json").readText()), env)
