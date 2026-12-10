package com.vega.ivi.vehicle

import com.vega.engine.CarCapabilities
import com.vega.ivi.voice.nlu.SteeringSide
import kotlinx.serialization.Serializable

@Serializable
enum class Powertrain(val label: String, val tag: String) {
    BEV("Electric (BEV)", "BEV"),
    PETROL("Petrol", "Petrol"),
    DIESEL("Diesel", "Diesel"),
    CNG("CNG + Petrol (bi-fuel)", "CNG"),
    HEV("Hybrid (HEV)", "HEV"),
    PHEV("Plug-in hybrid (PHEV)", "PHEV");

    val hasHvBattery get() = this == BEV || this == HEV || this == PHEV
    val plugIn get() = this == BEV || this == PHEV
    val liquidFuel get() = this != BEV
    val hasEngine get() = this != BEV
    val hasCng get() = this == CNG
    val fuelName get() = when (this) { DIESEL -> "Diesel"; else -> "Petrol" }
}

@Serializable
enum class BodyType(val label: String) {
    HATCHBACK("Hatchback / small car"), COMPACT("Compact sedan"), SEDAN("Sedan"), SUV("SUV"),
    XUV("XUV / compact SUV"), MPV("MPV"), CONCEPT("Future / concept"),
}

@Serializable
enum class Feature(val label: String) {
    SUNROOF("Sunroof"), FRUNK("Front trunk"), POWER_TAILGATE("Powered tailgate"), AMBIENT("Ambient lighting"),
    SEAT_VENT("Ventilated seats"), SEAT_MASSAGE("Massage seats"), HEATED_STEERING("Heated steering"),
    REAR_CLIMATE("Rear climate zone"), REAR_WIPER("Rear wiper"), POWER_FOLD_MIRRORS("Power-fold mirrors"),
    AIR_PURIFIER("Air purifier"), REAR_SEAT_HEAT("Rear seat heating"), ADBLUE("AdBlue / SCR"), DPF("Diesel particulate filter"),
    POWERED_GLOVEBOX("Powered glovebox"), SENTRY("Sentry / camera monitoring"),
}

/** One client vehicle configuration. All numbers are demo values unless provenance says otherwise. */
@Serializable
data class VehicleProfile(
    val id: String,
    val name: String,
    val client: String = "VEGA Demo",
    val powertrain: Powertrain,
    val body: BodyType,
    val steering: SteeringSide = SteeringSide.RHD,
    val doors: Int = 4,
    val seats: Int = 5,
    val features: Set<Feature> = emptySet(),
    val batteryKwh: Double? = null,
    val tankL: Double? = null,
    val cngKg: Double? = null,
    val ratedRangeKm: Int = 450,
    val accentHex: String = "#64B6D9",
    val paintHex: String = "#8D949C",
    /** "placeholder", "reference" (owner GLB bundled locally) or "imported" (GLB in app storage). */
    val model: String = "reference",
    val provenance: String = "demo",
    /** Installer switches beyond the equipment chips (see vehicle/CarSetup.kt); only changes from defaults are stored. */
    val capabilities: CarCapabilities = CarCapabilities(),
) {
    fun has(f: Feature) = f in features
}

object SeedProfiles {
    private val all = Feature.entries.toSet()
    val list = listOf(
        VehicleProfile("demo-bev-suv", "VEGA E-SUV", powertrain = Powertrain.BEV, body = BodyType.SUV,
            features = all - Feature.ADBLUE - Feature.DPF, batteryKwh = 78.0, ratedRangeKm = 480, paintHex = "#2C4A6B"),
        VehicleProfile("demo-petrol-hatch", "VEGA Urban Hatch", powertrain = Powertrain.PETROL, body = BodyType.HATCHBACK,
            features = setOf(Feature.REAR_WIPER, Feature.POWER_FOLD_MIRRORS, Feature.AMBIENT), tankL = 37.0, ratedRangeKm = 610, paintHex = "#B23A3A"),
        VehicleProfile("demo-diesel-xuv", "VEGA Terra XUV", powertrain = Powertrain.DIESEL, body = BodyType.XUV,
            features = setOf(Feature.SUNROOF, Feature.REAR_WIPER, Feature.POWER_FOLD_MIRRORS, Feature.AMBIENT, Feature.SEAT_VENT,
                Feature.ADBLUE, Feature.DPF, Feature.POWER_TAILGATE), tankL = 57.0, ratedRangeKm = 780, paintHex = "#3A3F44"),
        VehicleProfile("demo-cng-sedan", "VEGA Metro CNG", powertrain = Powertrain.CNG, body = BodyType.COMPACT,
            features = setOf(Feature.POWER_FOLD_MIRRORS), tankL = 37.0, cngKg = 12.0, ratedRangeKm = 520, paintHex = "#E8E8E3"),
        VehicleProfile("demo-hev-sedan", "VEGA Hybrid Sedan", powertrain = Powertrain.HEV, body = BodyType.SEDAN,
            features = setOf(Feature.SUNROOF, Feature.AMBIENT, Feature.SEAT_VENT, Feature.POWER_FOLD_MIRRORS, Feature.HEATED_STEERING),
            batteryKwh = 1.6, tankL = 45.0, ratedRangeKm = 900, paintHex = "#6E7B85"),
        VehicleProfile("demo-phev-suv", "VEGA PHEV SUV", powertrain = Powertrain.PHEV, body = BodyType.SUV,
            features = all - Feature.ADBLUE - Feature.DPF - Feature.FRUNK, batteryKwh = 18.0, tankL = 55.0, ratedRangeKm = 850, paintHex = "#1F2E26"),
    )
}
