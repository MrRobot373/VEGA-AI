package com.vega.engine

/**
 * Checks a request against what this car has, before anything runs.
 *
 * The model is trained on every action, so it still recognises "seat garam karo" in a car without seat
 * heating. This gate then answers "this car doesn't have heated seats" instead of doing something else, and
 * when the model is unsure it only offers actions the car can actually do.
 */
class CapabilityGate(private val catalogue: CapabilityCatalogue, private val car: CarCapabilities) {

    sealed interface Result {
        /** Run it. [slots] may be filled or clamped by the gate; tell the driver each of [notes]. */
        data class Allowed(val action: String, val slots: Map<String, String>, val notes: List<Note> = emptyList()) : Result

        /** The car does not have this. Say [reply] and do nothing. */
        data class Unsupported(val action: String, val missing: CapabilitySwitch) : Result {
            fun reply(lang: Lang): String = Replies.missing(missing.label, lang)
        }
    }

    /** Something the driver should hear along with the result, in their language. */
    data class Note(val en: String, val hinglish: String, val hi: String) {
        fun get(lang: Lang) = when (lang) {
            Lang.EN -> en
            Lang.HINGLISH -> hinglish
            Lang.HI -> hi
        }
    }

    sealed interface Decision {
        data class Act(val allowed: Result.Allowed) : Decision
        data class Refuse(val unsupported: Result.Unsupported) : Decision
        /** Ask "Did you mean …?" before acting. Only actions this car can do are offered. */
        data class Confirm(val allowed: Result.Allowed, val probability: Float) : Decision
        data object NotUnderstood : Decision
    }

    data class Candidate(val action: String, val probability: Float)

    private val off: List<CapabilitySwitch> =
        catalogue.switches.filter { !car.isOn(catalogue, it.id) }

    /** Check one action with the details heard so far. Actions the catalogue doesn't know (e.g. "none") pass. */
    fun check(action: String, slots: Map<String, String> = emptyMap()): Result {
        val info = catalogue.actions[action] ?: return Result.Allowed(action, slots)
        val notes = mutableListOf<Note>()
        for (sw in off) for (rule in sw.blocks) {
            if (rule.action != action || !matches(rule, slots)) continue
            if (rule.partial) notes += Replies.partial(sw.label) else return Result.Unsupported(action, sw)
        }
        val filled = slots.toMutableMap()
        // A detail the driver left out, where this car allows only one choice: fill it in.
        // ("seat aage karo" in a car where only the driver seat is powered moves the driver seat.)
        for ((slot, _) in info.slots) {
            if (slot in filled) continue
            val values = info.values(slot) ?: continue
            val blockers = off.flatMap { sw -> sw.blocks.filter { !it.partial && it.action == action && slot in it.whenSlots }.map { sw to it } }
            if (blockers.isEmpty()) continue
            val blocked = blockers.flatMap { it.second.whenSlots.getValue(slot) }.toSet()
            val left = values.filter { it !in blocked && it !in GENERIC }
            when {
                left.size == 1 -> filled[slot] = left.single()
                // Nothing specific left, and no real "all" choice either: the car can't do this at all.
                left.isEmpty() && values.none { it in GENERIC && it != "unspecified" && it !in blocked } ->
                    return Result.Unsupported(action, blockers.first().first)
            }
        }
        for (r in catalogue.ranges) {
            if (r.action != action) continue
            val v = filled[r.slot]?.toIntOrNull() ?: continue
            val range = car.range(catalogue, r.id) ?: continue
            if (v !in range) {
                val c = v.coerceIn(range)
                filled[r.slot] = c.toString()
                notes += Replies.clamped(r.label, range, c)
            }
        }
        return Result.Allowed(action, filled, notes)
    }

    /** Check a VEGA catalogue command name (e.g. "seat.driver.heat.on"), with any extra details. */
    fun checkCatalogue(intentKey: String, extra: Map<String, String> = emptyMap()): Result {
        val entry = catalogue.catalogue[intentKey] ?: return Result.Allowed(intentKey, extra)
        return when (val r = check(entry.action, entry.slots + extra)) {
            is Result.Allowed -> r
            is Result.Unsupported -> r
        }
    }

    /**
     * Pick what to do from the model's top guesses (highest first).
     * - Sure enough ([actAt]): do it, or say the car doesn't have it.
     * - Less sure: offer the most likely action this car CAN do, as a question. Actions the car lacks are skipped,
     *   which is where the car's settings make the assistant more accurate.
     */
    fun decide(candidates: List<Candidate>, slots: Map<String, String> = emptyMap(),
               actAt: Float = 0.7f, askAt: Float = 0.3f): Decision {
        val top = candidates.firstOrNull() ?: return Decision.NotUnderstood
        val first = check(top.action, slots)
        if (top.probability >= actAt) return when (first) {
            is Result.Allowed -> Decision.Act(first)
            is Result.Unsupported -> Decision.Refuse(first)
        }
        for (c in candidates) {
            if (c.probability < askAt) break
            val r = check(c.action, slots)
            if (r is Result.Allowed) return Decision.Confirm(r, c.probability)
        }
        return if (first is Result.Unsupported && top.probability >= askAt) Decision.Refuse(first) else Decision.NotUnderstood
    }

    /** Whether this car has the switch on (its profile value, else the default). */
    fun isOn(id: String) = car.isOn(catalogue, id)

    private fun matches(rule: BlockRule, slots: Map<String, String>): Boolean =
        rule.whenSlots.all { (slot, values) -> slots[slot]?.let { it in values } == true }

    private companion object {
        /** Values that mean "not specific": never filled in automatically. */
        val GENERIC = setOf("all", "unspecified", "front", "rear", "both", "any", "auto")
    }
}

/** The assistant's words for the gate's answers. Hinglish is written in Roman letters, like Gem's replies. */
object Replies {
    fun missing(label: Label, lang: Lang) = when (lang) {
        Lang.EN -> "This car doesn't have ${label.en}."
        Lang.HINGLISH -> "Is gaadi mein ${label.hinglish} nahi hai."
        Lang.HI -> "इस गाड़ी में ${label.hi} नहीं है।"
    }

    fun partial(label: Label) = CapabilityGate.Note(
        "This car doesn't have ${label.en}, so I did the rest.",
        "Is gaadi mein ${label.hinglish} nahi hai, baaki kar diya.",
        "इस गाड़ी में ${label.hi} नहीं है, बाकी कर दिया।",
    )

    fun clamped(label: Label, range: IntRange, used: Int) = CapabilityGate.Note(
        "This car's ${label.en} is ${range.first} to ${range.last}, so I used $used.",
        "Is gaadi ki ${label.hinglish} ${range.first} se ${range.last} tak hai, isliye $used kiya.",
        "इस गाड़ी की ${label.hi} ${range.first} से ${range.last} तक है, इसलिए $used किया।",
    )
}
