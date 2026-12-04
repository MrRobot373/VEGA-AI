package com.gemai.demoui.model

import org.json.JSONObject

enum class Overlay { None, Climate, DriverSeat, PassengerSeat, Settings, Music, Apps }

enum class NavMode { Idle, Search, Preview, Navigating }

data class Track(val title: String, val artist: String, val seconds: Int, val color: Long)

val playlist = listOf(
    Track("Under Mount Fuji", "Eason Chan", 259, 0xFF856747),
    Track("Sunny Day", "Jay Chou", 269, 0xFF557B89),
    Track("The Meaning of Travel", "Cheer Chen", 257, 0xFF7D8870),
    Track("Brightest Star in the Night Sky", "Escape Plan", 252, 0xFF575777),
    Track("Sunset Boulevard", "Liang Bo", 284, 0xFFA66951),
)

data class Place(
    val id: String,
    val name: String,
    val detail: String,
    val x: Float,
    val y: Float,
    val kind: String,
)

val places = listOf(
    Place("home", "Home", "Northside · Residential area", 1110f, 1180f, "home"),
    Place("work", "Work", "Midtown · Technology park", 1350f, 1830f, "work"),
    Place("river-park", "Riverside Park", "Northside Park · South entrance", 1260f, 1180f, "park"),
    Place("plaza", "City Plaza", "Atlantic Station · Parking", 1260f, 1530f, "shopping"),
    Place("gallery", "Arts Center", "Brookwood · East entrance", 1640f, 1280f, "culture"),
    Place("coffee", "Lakeside Cafe", "Piedmont Park · Lakeside", 1830f, 1690f, "coffee"),
    Place("charge-river", "Park Supercharger", "250 kW · 8 stalls available (demo)", 1880f, 1425f, "charging"),
    Place("charge-west", "Plaza Supercharger", "250 kW · 6 stalls available (demo)", 1265f, 1610f, "charging"),
    Place("charge-east", "Central Supercharger", "250 kW · 12 stalls available (demo)", 1550f, 2000f, "charging"),
)

val origin = Place("origin", "Current location", "Brookwood", 1500f, 1500f, "car")

data class DemoRoute(
    val label: String,
    val minutes: Int,
    val distanceKm: Float,
    val points: List<Pair<Float, Float>>,
    val street: String,
    val instruction: String,
)

fun routesFor(place: Place): List<DemoRoute> {
    val direct = routeBetween(origin, place, 1f, "Recommended", "Continue on the main road")
    val alternate = routeBetween(origin, place, 1.28f, "Alternative", "Longer route with fewer turns")
    return listOf(direct, alternate)
}

private fun routeBetween(from: Place, to: Place, stretch: Float, label: String, instruction: String): DemoRoute {
    val midX = (from.x + to.x) / 2f + (to.y - from.y) * 0.18f * (stretch - 1f) * 8f
    val midY = (from.y + to.y) / 2f - 80f * stretch
    val length = kotlin.math.hypot((to.x - from.x).toDouble(), (to.y - from.y).toDouble()).toFloat() * stretch
    val km = (kotlin.math.round(length * 0.006f * 10f) / 10f).coerceAtLeast(0.4f)
    val minutes = kotlin.math.max(3, kotlin.math.round(length / 80f + 2f).toInt())
    return DemoRoute(label, minutes, km, listOf(from.x to from.y, midX to midY, to.x to to.y), "Brookwood", instruction)
}

sealed class Field {
    abstract val id: String
    abstract val label: String
    data class Toggle(override val id: String, override val label: String, val initial: Boolean, val detail: String = "", val requires: String? = null) : Field()
    data class Choice(override val id: String, override val label: String, val options: List<String>, val initial: String, val detail: String = "") : Field()
    data class Range(override val id: String, override val label: String, val initial: Float, val min: Float, val max: Float, val unit: String, val detail: String = "", val requires: String? = null) : Field()
    data class Action(override val id: String, override val label: String, val detail: String = "") : Field()
}

data class Section(val title: String, val fields: List<Field>)
data class SettingsPage(val name: String, val blurb: String, val sections: List<Section>)

private fun t(id: String, label: String, initial: Boolean, detail: String = "", requires: String? = null) =
    Field.Toggle(id, label, initial, detail, requires)
private fun c(id: String, label: String, options: List<String>, initial: String, detail: String = "") =
    Field.Choice(id, label, options, initial, detail)
private fun r(id: String, label: String, initial: Float, min: Float, max: Float, unit: String, detail: String = "", requires: String? = null) =
    Field.Range(id, label, initial, min, max, unit, detail, requires)
private fun a(id: String, label: String, detail: String = "") = Field.Action(id, label, detail)

val headlights = c("headlights", "Exterior lights", listOf("Off", "Parking", "On", "Auto"), "Auto")
val brightness = r("brightness", "Screen brightness", 80f, 20f, 100f, "%")

val settingsPages = listOf(
    SettingsPage("Controls", "Everyday controls within reach", listOf(
        Section("Quick controls", listOf(brightness, headlights)),
        Section("Visibility & adjustment", listOf(
            a("mirrors", "Mirrors", "Adjust the left and right mirrors"),
            a("steering", "Steering wheel", "Adjust height and reach"),
            t("foldMirrors", "Fold mirrors", false),
            c("wipers", "Wipers", listOf("Off", "I", "II", "III", "Auto"), "Auto"),
        )),
        Section("Convenience", listOf(
            a("glovebox", "Glovebox"),
            t("windowLock", "Window lock", false, "Disable rear window switches"),
        )),
    )),
    SettingsPage("Autopilot", "Set up assistance for the way you drive", listOf(
        Section("Driver assistance", listOf(
            c("autopilot", "Autopilot features", listOf("Traffic-Aware Cruise Control", "Autosteer"), "Traffic-Aware Cruise Control", "Stay attentive and be ready to take over."),
            r("followDistance", "Following distance", 4f, 2f, 7f, "levels"),
            c("setSpeed", "Set speed", listOf("Current speed", "Speed limit"), "Speed limit"),
            r("speedOffset", "Speed offset", 0f, -10f, 10f, "km/h"),
            t("greenChime", "Green light chime", true),
        )),
        Section("Lanes & blind spots", listOf(
            c("laneDeparture", "Lane Departure Avoidance", listOf("Off", "Warning", "Assist"), "Assist"),
            t("emergencyLane", "Emergency Lane Departure Avoidance", true),
            t("blindCamera", "Blind spot camera", true, "Show the camera when signaling."),
            t("blindChime", "Blind spot collision warning chime", true),
        )),
        Section("Collision avoidance", listOf(
            c("collisionWarning", "Forward Collision Warning", listOf("Off", "Late", "Medium", "Early"), "Medium"),
            t("emergencyBraking", "Automatic Emergency Braking", true),
            t("obstacleAcceleration", "Obstacle-Aware Acceleration", true),
        )),
    )),
    SettingsPage("Lights", "Exterior and cabin lighting", listOf(
        Section("Exterior lighting", listOf(
            headlights,
            t("frontFog", "Front fog lights", false, "Available with low beams."),
            t("rearFog", "Rear fog lights", false),
            t("adaptiveLights", "Adaptive headlights", true),
            t("headlightExit", "Headlights after exit", true),
            a("headlightAim", "Headlight adjustment"),
        )),
        Section("Interior lighting", listOf(
            c("domeLights", "Dome lights", listOf("Off", "On", "Auto"), "Auto"),
            t("ambientLights", "Ambient lights", true),
            t("steeringLights", "Steering wheel lights", true),
        )),
    )),
    SettingsPage("Locks", "Keys, doors and passenger protection", listOf(
        Section("Doors", listOf(
            t("doorsLocked", "Lock doors", false),
            t("walkAway", "Walk-Away Door Lock", true),
            t("excludeHomeLock", "Exclude Home", false, "Do not lock automatically at Home.", "walkAway"),
            t("lockChime", "Lock confirmation sound", true),
            t("driverUnlock", "Driver Door Unlock Mode", false),
            t("parkUnlock", "Unlock on Park", true),
            t("closeWindows", "Close windows on lock", true),
        )),
        Section("Passengers & reminders", listOf(
            c("childLock", "Child locks", listOf("Off", "Left", "Right", "Both"), "Off"),
            t("windowLock", "Window lock", false),
            c("openNotification", "Vehicle left open notification", listOf("Off", "Doors", "Doors & windows"), "Doors & windows"),
        )),
    )),
    SettingsPage("Display", "Adjust the display and information formats", listOf(
        Section("Screen", listOf(
            c("appearance", "Appearance", listOf("Auto", "Light", "Dark"), "Dark"),
            brightness,
            t("autoBrightness", "Auto brightness", true),
            t("reduceBlue", "Reduce blue light", false),
            c("textSize", "Text size", listOf("Standard", "Large"), "Standard"),
            a("cleanScreen", "Screen cleaning mode"),
        )),
        Section("Formats & units", listOf(
            c("timeFormat", "Time format", listOf("12-hour", "24-hour"), "12-hour"),
            c("energyDisplay", "Energy display", listOf("Percentage", "Distance"), "Percentage"),
            c("distanceUnit", "Distance", listOf("Kilometers", "Miles"), "Kilometers"),
            c("temperatureUnit", "Temperature", listOf("°C", "°F"), "°C"),
            c("pressureUnit", "Tire pressure", listOf("BAR", "PSI"), "BAR"),
        )),
        Section("Language & shortcuts", listOf(
            c("voiceLanguage", "Voice recognition language", listOf("English", "Mandarin"), "English"),
            c("scrollAction", "Left scroll wheel long press", listOf("Temperature", "Fan speed", "Brightness", "Dashcam"), "Temperature"),
        )),
    )),
    SettingsPage("Dynamics", "Customize the driving feel", listOf(
        Section("Driving feel", listOf(
            c("acceleration", "Acceleration", listOf("Chill", "Standard"), "Standard", "Chill mode softens the accelerator."),
            c("steeringWeight", "Steering weight", listOf("Light", "Standard", "Heavy"), "Standard"),
        )),
        Section("Deceleration & stopping", listOf(
            c("regeneration", "Regenerative braking", listOf("Low", "Standard"), "Standard"),
            c("stoppingMode", "Stopping mode", listOf("Creep", "Roll", "Hold"), "Hold"),
            t("brakeAssist", "Apply brakes when regen is limited", true),
        )),
        Section("Traction", listOf(t("slipStart", "Slip Start", false, "Use when starting on snow, sand or mud."))),
    )),
    SettingsPage("Safety", "Parked protection and vehicle access", listOf(
        Section("Parked protection", listOf(
            t("sentry", "Sentry Mode", false, "Monitor activity around the parked vehicle."),
            t("sentryHome", "Exclude Home", true, requires = "sentry"),
            t("sentryWork", "Exclude Work", false, requires = "sentry"),
            t("securityAlarm", "Security alarm", true),
        )),
        Section("Video recording", listOf(
            c("dashcam", "Dashcam", listOf("Off", "Manual", "Auto"), "Auto"),
            t("saveOnHorn", "Save clips on honk", true),
            a("saveClip", "Save Dashcam clip"),
        )),
        Section("Access & driving", listOf(
            t("mobileAccess", "Allow mobile access", true),
            t("joeMode", "Joe Mode", false, "Reduce the volume of some alerts."),
            a("drivePin", "PIN to Drive"),
            a("glovePin", "Glovebox PIN"),
            t("speedLimit", "Speed Limit Mode", false),
            r("maxSpeed", "Maximum speed", 120f, 80f, 193f, "km/h", requires = "speedLimit"),
            a("powerOff", "Power off"),
        )),
    )),
    SettingsPage("Service", "Vehicle status, maintenance and help", listOf(
        Section("Tires & maintenance", listOf(
            a("wheels", "Wheels & tires"),
            a("maintenance", "Maintenance guidance"),
        )),
        Section("Service tools", listOf(
            t("wiperService", "Wiper Service Mode", false, "Move the wipers into position for maintenance."),
            a("cameraCalibration", "Camera calibration"),
            a("washMode", "Car Wash Mode"),
            a("towing", "Tow Mode"),
        )),
        Section("Help & data", listOf(
            a("manual", "Owner's Manual"),
            a("browserData", "Clear browser data"),
            a("resetSettings", "Reset vehicle settings"),
        )),
    )),
)

fun defaultPrefs(): MutableMap<String, String> {
    val map = linkedMapOf<String, String>()
    settingsPages.flatMap { it.sections }.flatMap { it.fields }.forEach { field ->
        when (field) {
            is Field.Toggle -> map[field.id] = field.initial.toString()
            is Field.Choice -> map[field.id] = field.initial
            is Field.Range -> map[field.id] = field.initial.toString()
            is Field.Action -> Unit
        }
    }
    return map
}

data class CabinState(
    val expanded: Boolean = false,
    val overlay: Overlay = Overlay.None,
    val driverTemp: Float = 20f,
    val passengerTemp: Float = 20f,
    val fanLevel: Int = 2,
    val climateOn: Boolean = true,
    val acOn: Boolean = true,
    val recirculate: Boolean = false,
    val frontDefrost: Boolean = false,
    val rearDefrost: Boolean = false,
    val volume: Int = 65,
    val gear: Char = 'P',
    val speed: Int = 0,
    val battery: Int = 100,
    val outsideTemp: Int = 17,
    val insideTemp: Int = 24,
    val locked: Boolean = true,
    val cardPage: Int = 0,
    val tires: List<Float> = listOf(2.4f, 2.4f, 2.4f, 2.4f),
    val trackIndex: Int = 0,
    val playing: Boolean = true,
    val progress: Float = 82f / 259f,
    val favorites: Set<Int> = emptySet(),
    val musicQuery: String = "",
    val musicSearch: Boolean = false,
    val driverSeatPos: Float = 0f,
    val driverRecline: Float = 0f,
    val passengerSeatPos: Float = 0f,
    val passengerRecline: Float = 0f,
    val settingsPage: Int = 0,
    val prefs: Map<String, String> = defaultPrefs(),
    val mapZoom: Float = 1f,
    val mapPanX: Float = 0f,
    val mapPanY: Float = 0f,
    val navQuery: String = "",
    val navMode: NavMode = NavMode.Idle,
    val destination: String? = null,
    val routeIndex: Int = 0,
    val showChargers: Boolean = false,
    val mapLabels: Boolean = true,
    val mapSettingsOpen: Boolean = false,
    val volumeOpen: Boolean = false,
    val dialogId: String? = null,
    val poweredOff: Boolean = false,
    val driverVentX: Float = 0f,
    val driverVentY: Float = 0f,
    val passengerVentX: Float = 0f,
    val passengerVentY: Float = 0f,
    val message: String? = null,
)

fun CabinState.toJson(): String {
    val o = JSONObject()
    o.put("driverTemp", driverTemp)
    o.put("passengerTemp", passengerTemp)
    o.put("fanLevel", fanLevel)
    o.put("climateOn", climateOn)
    o.put("acOn", acOn)
    o.put("recirculate", recirculate)
    o.put("volume", volume)
    o.put("locked", locked)
    o.put("driverSeatPos", driverSeatPos)
    o.put("driverRecline", driverRecline)
    o.put("passengerSeatPos", passengerSeatPos)
    o.put("passengerRecline", passengerRecline)
    o.put("trackIndex", trackIndex)
    o.put("favorites", favorites.joinToString(","))
    o.put("progress", progress)
    o.put("prefs", JSONObject(prefs))
    return o.toString()
}

fun cabinFromJson(raw: String?): CabinState {
    if (raw.isNullOrBlank()) return CabinState()
    return try {
        val o = JSONObject(raw)
        val prefs = defaultPrefs()
        val stored = o.optJSONObject("prefs")
        if (stored != null) {
            val keys = stored.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                prefs[key] = stored.getString(key)
            }
        }
        CabinState(
            driverTemp = o.optDouble("driverTemp", 20.0).toFloat(),
            passengerTemp = o.optDouble("passengerTemp", 20.0).toFloat(),
            fanLevel = o.optInt("fanLevel", 2),
            climateOn = o.optBoolean("climateOn", true),
            acOn = o.optBoolean("acOn", true),
            recirculate = o.optBoolean("recirculate", false),
            volume = o.optInt("volume", 65),
            locked = o.optBoolean("locked", true),
            driverSeatPos = o.optDouble("driverSeatPos", 0.45).toFloat(),
            driverRecline = o.optDouble("driverRecline", 0.32).toFloat(),
            passengerSeatPos = o.optDouble("passengerSeatPos", 0.45).toFloat(),
            passengerRecline = o.optDouble("passengerRecline", 0.32).toFloat(),
            trackIndex = o.optInt("trackIndex", 0),
            progress = o.optDouble("progress", 82.0 / 259.0).toFloat(),
            favorites = o.optString("favorites").split(',').mapNotNull { it.toIntOrNull() }.toSet(),
            prefs = prefs,
        )
    } catch (_: Exception) {
        CabinState()
    }
}
