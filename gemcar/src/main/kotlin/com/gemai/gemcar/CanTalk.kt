package com.gemai.gemcar

/**
 * The conversation between the screen and the car on the bus, whatever adapter carries it.
 *
 * A change on the screen goes out as one message per group of controls. The car answers with the same layout as a
 * report; until it does, the message is repeated, and older reports that are still under way don't undo the change.
 * If the car keeps saying something else, the car is right and the screen follows.
 */
class CanTalk(
    /** The car as the screen shows it now. */
    private val now: () -> BusCar,
    /** The car says it is like this. */
    private val take: (BusCar) -> Unit,
    private val put: (CanFrame) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Wait(var at: Long, var tries: Int = 1)
    private val waits = HashMap<Int, Wait>()
    private var told = now()
    private var count = 0
    private var heardAt = Long.MIN_VALUE / 2
    private var beatAt = Long.MIN_VALUE / 2
    private var toldAllAt = Long.MIN_VALUE / 2
    /** A car has been heard in the last moments. */
    val linked: Boolean get() = clock() - heardAt < SILENT

    private fun next() = count++ and 15
    private fun ask(f: CanFrame) { waits[f.id] = Wait(clock()); put(f) }

    /** Call after anything on the screen's car changed; it sends nothing when no control differs. */
    fun changed() {
        val s = now(); val out = CanMap.changes(told, s, ::next)
        told = s; out.forEach(::ask)
    }

    /** A message arrived. False when it is damaged or not ours. */
    fun heard(f: CanFrame): Boolean {
        if (!f.ok || f.id < CanMap.REPORT) return false
        if (f.id == CanMap.ALIVE + CanMap.REPORT) {
            heardAt = clock()
            if (f.data[0] and 1 == 1 && clock() - toldAllAt > 900) { toldAllAt = clock(); told = now(); CanMap.all(told, ::next).forEach(::ask) }
            return true
        }
        val m = CanMap.message(f.id) ?: return false
        heardAt = clock()
        // Something changed on the screen a moment ago and isn't out yet: first that, or this older report would undo it.
        changed()
        val said = f.data.copyOf(6)
        waits[m.id]?.let { w ->
            if (said.contentEquals(CanMap.payload(m, told))) waits.remove(m.id)
            else if (w.tries < TRIES || clock() - w.at < PATIENCE) return true
            else waits.remove(m.id)
        }
        told = CanMap.apply(told, f) ?: return false
        val s = now()
        if (!said.contentEquals(CanMap.payload(m, s))) CanMap.apply(s, f)?.let(take)
        return true
    }

    /** Call a few times a second: says "I am here" and repeats what the car hasn't answered. */
    fun tick() {
        val t = clock()
        if (t - beatAt >= 1000) { beatAt = t; put(CanFrame.of(CanMap.ALIVE, intArrayOf(0), next())) }
        if (linked) for ((id, w) in waits.toMap()) if (w.tries < TRIES && t - w.at >= 400 * w.tries) { w.at = t; w.tries++; put(CanFrame.of(id, CanMap.payload(CanMap.message(id)!!, told), next())) }
    }

    companion object {
        const val SILENT = 2500L
        /** A change is sent three times, with growing pauses; how long after the last one the car's own word counts. */
        const val TRIES = 3
        const val PATIENCE = 1800L
    }
}
