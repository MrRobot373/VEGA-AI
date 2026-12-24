package com.gemai.demoui.model

/** settingsData.ts */
val pageNames = listOf("Controls", "Autopilot", "Lights", "Locks", "Display", "Dynamics", "Safety", "Service", "Comfort", "Windows", "Energy", "Monitor", "CAN bus")

enum class FieldKind { Toggle, Select, Range, Action, Info }

data class SettingField(
    val id: String,
    val label: String,
    val kind: FieldKind,
    val initial: Any? = null,
    val description: String? = null,
    val options: List<String> = emptyList(),
    val min: Float = 0f,
    val max: Float = 0f,
    val unit: String = "",
    val requires: String? = null,
)

data class SettingSection(val title: String, val fields: List<SettingField>)

private fun toggle(id: String, label: String, initial: Boolean, description: String? = null, requires: String? = null) =
    SettingField(id, label, FieldKind.Toggle, initial, description, requires = requires)
private fun select(id: String, label: String, options: List<String>, initial: String, description: String? = null) =
    SettingField(id, label, FieldKind.Select, initial, description, options)
private fun range(id: String, label: String, initial: Int, min: Int, max: Int, unit: String, description: String? = null, requires: String? = null) =
    SettingField(id, label, FieldKind.Range, initial.toFloat(), description, min = min.toFloat(), max = max.toFloat(), unit = unit, requires = requires)
private fun action(id: String, label: String, description: String? = null) = SettingField(id, label, FieldKind.Action, null, description)

private fun info(id: String, label: String, description: String? = null) = SettingField(id, label, FieldKind.Info, null, description)

private val exteriorLights = select("headlights", "Exterior lights", listOf("Off", "Parking", "On", "Auto"), "Auto")
private val brightness = range("brightness", "Screen brightness", 80, 20, 100, "%")

val settingsSections: Map<String, List<SettingSection>> = mapOf(
    "Controls" to listOf(
        SettingSection("Quick controls", listOf(brightness, exteriorLights)),
        SettingSection("Visibility & adjustment", listOf(
            action("mirrors", "Mirrors", "Adjust the left and right mirrors"), action("steering", "Steering wheel", "Adjust height and reach"),
            toggle("foldMirrors", "Fold mirrors", false), select("wipers", "Wipers", listOf("Off", "I", "II", "III", "IIII", "Auto"), "Auto"),
        )),
        SettingSection("Convenience", listOf(action("glovebox", "Glovebox"), toggle("windowLock", "Window lock", false, "Disable rear window switches"))),
    ),
    "Autopilot" to listOf(
        SettingSection("Driver assistance", listOf(
            select("autopilot", "Autopilot features", listOf("Traffic-Aware Cruise Control", "Autosteer"), "Traffic-Aware Cruise Control", "Stay attentive to the road and be ready to take over at all times."),
            range("followDistance", "Following distance", 4, 2, 7, "levels"),
            select("setSpeed", "Set speed", listOf("Current speed", "Speed limit"), "Speed limit"),
            range("speedOffset", "Speed offset", 0, -10, 10, "km/h"),
            toggle("greenChime", "Green light chime", true),
        )),
        SettingSection("Lanes & blind spots", listOf(
            select("laneDeparture", "Lane Departure Avoidance", listOf("Off", "Warning", "Assist"), "Assist"),
            toggle("emergencyLane", "Emergency Lane Departure Avoidance", true),
            toggle("blindCamera", "Blind spot camera", true, "Show the corresponding camera view when signaling."),
            toggle("blindChime", "Blind spot collision warning chime", true),
        )),
        SettingSection("Collision avoidance", listOf(
            select("collisionWarning", "Forward Collision Warning", listOf("Off", "Late", "Medium", "Early"), "Medium"),
            toggle("emergencyBraking", "Automatic Emergency Braking", true), toggle("obstacleAcceleration", "Obstacle-Aware Acceleration", true),
        )),
    ),
    "Lights" to listOf(
        SettingSection("Exterior lighting", listOf(
            exteriorLights,
            toggle("frontFog", "Front fog lights", false, "Available with low beams."), toggle("rearFog", "Rear fog lights", false),
            toggle("adaptiveLights", "Adaptive headlights", true, "Adjust high beams around other vehicles."),
            toggle("headlightExit", "Headlights after exit", true, "Keep the headlights on briefly after parking and exiting."), action("headlightAim", "Headlight adjustment"),
        )),
        SettingSection("Interior lighting", listOf(
            select("domeLights", "Dome lights", listOf("Off", "On", "Auto"), "Auto"),
            toggle("ambientLights", "Ambient lights", true), toggle("steeringLights", "Steering wheel lights", true),
        )),
    ),
    "Locks" to listOf(
        SettingSection("Doors", listOf(
            toggle("doorsLocked", "Lock doors", false),
            toggle("walkAway", "Walk-Away Door Lock", true), toggle("excludeHomeLock", "Exclude Home", false, "Do not lock automatically at the saved Home location.", "walkAway"),
            toggle("lockChime", "Lock confirmation sound", true), toggle("driverUnlock", "Driver Door Unlock Mode", false),
            toggle("parkUnlock", "Unlock on Park", true), toggle("closeWindows", "Close windows on lock", true),
        )),
        SettingSection("Passengers & reminders", listOf(
            select("childLock", "Child locks", listOf("Off", "Left", "Right", "Both"), "Off"), toggle("windowLock", "Window lock", false),
            select("openNotification", "Vehicle left open notification", listOf("Off", "Doors", "Doors & windows"), "Doors & windows"),
        )),
    ),
    "Display" to listOf(
        SettingSection("Screen", listOf(
            select("appearance", "Appearance", listOf("Auto", "Light", "Dark"), "Dark"), brightness,
            toggle("autoBrightness", "Auto brightness", true), toggle("reduceBlue", "Reduce blue light", false),
            select("textSize", "Text size", listOf("Standard", "Large"), "Standard"), action("cleanScreen", "Screen cleaning mode"),
        )),
        SettingSection("Formats & units", listOf(
            select("timeFormat", "Time format", listOf("12-hour", "24-hour"), "12-hour"),
            select("energyDisplay", "Energy display", listOf("Percentage", "Distance"), "Percentage"),
            select("distanceUnit", "Distance", listOf("Kilometers", "Miles"), "Kilometers"), select("temperatureUnit", " temperature", listOf("°C", "°F"), "°C"),
            select("pressureUnit", "Tire pressure", listOf("BAR", "PSI"), "BAR"),
        )),
        SettingSection("Language & shortcuts", listOf(
            select("voiceLanguage", "Voice recognition language", listOf("Mandarin", "English"), "English"),
            select("scrollAction", "Left scroll wheel long press", listOf(" temperature", "Fan speed", "Brightness", "Dashcam"), " temperature"),
        )),
    ),
    "Dynamics" to listOf(
        SettingSection("Driving feel", listOf(
            select("acceleration", "Acceleration", listOf("Chill", "Standard"), "Standard", "Chill mode gives the accelerator a gentler response."),
            select("steeringWeight", "Steering weight", listOf("Light", "Standard", "Heavy"), "Standard"),
        )),
        SettingSection("Deceleration & stopping", listOf(
            select("regeneration", "Regenerative braking", listOf("Low", "Standard"), "Standard"),
            select("stoppingMode", "Stopping mode", listOf("Creep", "Roll", "Hold"), "Hold", "Hold mode keeps the brakes applied after the vehicle stops."),
            toggle("brakeAssist", "Apply brakes when regen is limited", true, "Use the brakes to maintain consistent deceleration when battery regeneration is limited."),
        )),
        SettingSection("Traction", listOf(toggle("slipStart", "Slip Start", false, "Use when starting on snow, sand or mud."))),
    ),
    "Safety" to listOf(
        SettingSection("Parked protection", listOf(
            toggle("sentry", "Sentry Mode", false, "Monitor suspicious activity around the parked vehicle."),
            toggle("sentryHome", "Exclude Home", true, null, "sentry"), toggle("sentryWork", "Exclude Work", false, null, "sentry"),
            toggle("securityAlarm", "Security alarm", true),
        )),
        SettingSection("Video recording", listOf(
            select("dashcam", "Dashcam", listOf("Off", "Manual", "Auto"), "Auto"), toggle("saveOnHorn", "Save clips on honk", true),
            action("saveClip", "Save Dashcam clip"),
        )),
        SettingSection("Access & driving", listOf(
            toggle("mobileAccess", "Allow mobile access", true), toggle("joeMode", "Joe Mode", false, "Reduce the volume of some alerts."),
            action("drivePin", "PIN to Drive"), action("glovePin", "Glovebox PIN"),
            toggle("speedLimit", "Speed Limit Mode", false), range("maxSpeed", "Maximum speed", 120, 80, 193, "km/h", null, "speedLimit"),
            action("powerOff", "Power off"),
        )),
    ),
    "Comfort" to listOf(
        SettingSection("Seats", listOf(
            select("heatD", "Driver seat heater", listOf("Off", "1", "2", "3"), "Off"), select("heatP", "Passenger seat heater", listOf("Off", "1", "2", "3"), "Off"),
            select("ventD", "Driver seat ventilation", listOf("Off", "1", "2", "3"), "Off"), select("ventP", "Passenger seat ventilation", listOf("Off", "1", "2", "3"), "Off"),
            toggle("steeringHeat", "Heated steering wheel", false), toggle("easyEntry", "Easy entry", true, "Move the driver seat back when you park and open the door."),
        )),
        SettingSection("Driver seat memory", listOf(
            action("mem0", "Recall memory 1"), action("mem1", "Recall memory 2"), action("mem2", "Recall memory 3"),
            action("save0", "Save to memory 1"), action("save1", "Save to memory 2"), action("save2", "Save to memory 3"),
        )),
        SettingSection("Climate", listOf(
            toggle("climateAuto", "Auto climate", false, "Let the car choose the fan speed."), toggle("maxAc", "Max A/C", false, "Coldest setting, highest fan."),
            toggle("tempSync", "Sync temperatures", false, "Passenger follows the driver's setting."),
            toggle("airFace", "Air to face", true), toggle("airFeet", "Air to feet", false), toggle("airWindshield", "Air to windshield", false),
        )),
    ),
    "Windows" to listOf(
        SettingSection("Windows", listOf(
            range("winFL", "Front left", 0, 0, 100, "% open"), range("winFR", "Front right", 0, 0, 100, "% open"),
            range("winRL", "Rear left", 0, 0, 100, "% open"), range("winRR", "Rear right", 0, 0, 100, "% open"),
            action("winAll", "Close all windows"),
        )),
        SettingSection("Wipers & washer", listOf(
            select("wiperMode", "Wiper mode", listOf("Off", "Auto", "Low", "High"), "Off"), action("washer", "Spray washer fluid"),
        )),
        SettingSection("Signals", listOf(toggle("hazard", "Hazard lights", false))),
    ),
    "Energy" to listOf(
        SettingSection("Battery", listOf(info("iBattery", "Battery"), info("iRange", "Estimated range"), info("iCharge", "Charging"), info("iPort", "Charge port"))),
        SettingSection("Charging", listOf(
            range("chargeLimit", "Charge limit", 90, 50, 100, "%", "Charging stops at this level."), action("chargeToggle", "Start or stop charging"),
        )),
    ),
    "Monitor" to listOf(
        SettingSection("Warnings", listOf(info("iWarn", "Vehicle alerts"))),
        SettingSection("Tires", listOf(info("tFL", "Front left"), info("tFR", "Front right"), info("tRL", "Rear left"), info("tRR", "Rear right"))),
        SettingSection("Conditions", listOf(
            info("iOutside", "Outside temperature"), info("iCabin", "Cabin temperature"), info("iBelt", "Seat belts"), info("iFluid", "Washer fluid"),
        )),
    ),
    "Service" to listOf(
        SettingSection("Tires & maintenance", listOf(action("wheels", "Wheels & tires"), action("maintenance", "Maintenance guidance"))),
        SettingSection("Service tools", listOf(
            toggle("wiperService", "Wiper Service Mode", false, "Move the wipers into position for maintenance."),
            action("cameraCalibration", "Camera calibration"), action("washMode", "Car Wash Mode"), action("towing", "Tow Mode"),
        )),
        SettingSection("Help & data", listOf(action("manual", "Owner’s Manual"), action("browserData", "Clear browser data"), action("resetSettings", "Reset vehicle settings"))),
    ),
)

/** A fuel car's Energy page: fuel level and range in place of battery and charging. */
val fuelEnergySections = listOf(
    SettingSection("Fuel", listOf(info("iBattery", "Fuel level"), info("iRange", "Estimated range"), info("iTank", "Tank"), info("iFuel", "Fuel"))),
)

/** The page's sections for the active car. */
fun sectionsFor(page: String, electric: Boolean): List<SettingSection> =
    if (page == "Energy" && !electric) fuelEnergySections else settingsSections[page].orEmpty()

val pageDescriptions = mapOf(
    "Controls" to "Everyday controls within reach", "Autopilot" to "Set up assistance for the way you drive", "Lights" to "Exterior and cabin lighting", "Locks" to "Keys, doors and passenger protection",
    "Display" to "Adjust the display and information formats", "Dynamics" to "Customize the driving feel", "Safety" to "Parked protection and vehicle access", "Service" to "Vehicle status, maintenance and help",
    "Comfort" to "Seat heating, memory and climate options", "Windows" to "Windows, wipers and hazard lights", "Energy" to "Battery, range and charging", "Monitor" to "Alerts, tire pressure and conditions",
    "CAN bus" to "The connection to the car and its messages",
)

val dialogDefaults: Map<String, Any> = mapOf(
    "wheels" to "18-inch Aero", "tires" to "All-season", "drivePin" to false, "glovePin" to false,
    "mirrorLeftX" to 0, "mirrorLeftY" to 0, "mirrorRightX" to 0, "mirrorRightY" to 0, "steeringX" to 0, "steeringY" to 0, "headlightAimX" to 0, "headlightAimY" to 0,
)

val defaultPreferences: Map<String, Any> =
    settingsSections.values.flatten().flatMap { it.fields }.filter { it.initial != null }.associate { it.id to it.initial!! } + dialogDefaults


data class KeyEntry(val id: Long, val name: String, val type: String)

data class SettingsDialogState(val id: String, val title: String, val key: KeyEntry? = null)
