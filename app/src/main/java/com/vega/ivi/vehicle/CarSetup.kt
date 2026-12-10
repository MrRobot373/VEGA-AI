package com.vega.ivi.vehicle

import com.vega.engine.CapabilityCatalogue
import com.vega.engine.CapabilityGate
import com.vega.engine.CapabilitySwitch
import com.vega.engine.CarCapabilities

/**
 * Links VEGA's vehicle profile to the shared vega-engine capability switches (the list Gem uses too).
 *
 * Switches that match one of the Studio's older equipment chips ([CapabilitySwitch.vega]) follow that chip, and
 * the powertrain decides the CNG, EV, hybrid, diesel, engine and charging-flap switches, so nothing is set twice.
 * Every other switch is on until the installer switches it off.
 */
object CarSetup {
    val catalogue: CapabilityCatalogue by lazy { CapabilityCatalogue.bundled() }

    private fun feature(sw: CapabilitySwitch) = sw.vega?.let { n -> Feature.entries.firstOrNull { it.name == n } }

    /** Switches the powertrain decides; the menu shows them as set by the powertrain. */
    fun fromPowertrain(id: String) = id.startsWith("powertrain.") || id == "doors.charge_flap"

    fun capabilities(p: VehicleProfile): CarCapabilities {
        var c = p.capabilities
        for (sw in catalogue.switches) {
            val f = feature(sw)
            // VEGA's simulator always had everything the equipment chips don't cover, so a switch the installer never
            // touched stays on here (the engine's own defaults describe a basic car and are what Gem starts from).
            c = if (f != null) c.with(sw.id, p.has(f)) else if (sw.id !in c.switches) c.with(sw.id, true) else c
        }
        val pt = p.powertrain
        return c.with("powertrain.cng", pt.hasCng)
            .with("powertrain.ev", pt.hasHvBattery)
            .with("powertrain.hybrid", pt == Powertrain.HEV || pt == Powertrain.PHEV)
            .with("powertrain.diesel", pt == Powertrain.DIESEL)
            .with("powertrain.engine", pt.hasEngine)
            .with("doors.charge_flap", pt.plugIn)
    }

    fun isOn(p: VehicleProfile, id: String) = capabilities(p).isOn(catalogue, id)

    /** A switch changed in the installer menu. Linked switches change the matching Studio equipment chip. */
    fun set(p: VehicleProfile, id: String, on: Boolean): VehicleProfile {
        val sw = catalogue.switch(id) ?: return p
        if (fromPowertrain(id)) return p
        val f = feature(sw)
        return if (f != null) p.copy(features = if (on) p.features + f else p.features - f)
        else p.copy(capabilities = p.capabilities.with(id, on))
    }

    fun setRange(p: VehicleProfile, id: String, lo: Int, hi: Int) = p.copy(capabilities = p.capabilities.withRange(id, lo, hi))

    fun gate(p: VehicleProfile) = CapabilityGate(catalogue, capabilities(p))

    /**
     * Checks one VEGA command: its catalogue name plus the zone VEGA resolved ("driver", "rear_left", ...).
     * Null when the engine doesn't know the command, so VEGA's own handling decides.
     */
    fun check(p: VehicleProfile, key: String?, zone: String?): CapabilityGate.Result? {
        val entry = key?.let { catalogue.catalogue[it] } ?: return null
        val slots = entry.slots.toMutableMap()
        if (zone != null) {
            val z = when (zone) { "front_passenger" -> "passenger"; "rear_all", "rear_both" -> "rear"; else -> zone }
            val info = catalogue.actions[entry.action]
            ZONE_SLOTS.firstOrNull { info?.values(it)?.contains(z) == true }?.let { slots[it] = z }
        }
        return gate(p).check(entry.action, slots)
    }

    private val ZONE_SLOTS = listOf("pos", "seat", "zone", "side", "target")
}
