package com.gemai.gemvoice

import com.gemai.gemcar.Seats
import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One command after another: a sentence that names its own action is that action, not the last one repeated. */
class NextActionTest {
    private val nlu = Nlu.load(GemBrain::class.java.getResourceAsStream("/nlu/catalogue.json")!!.bufferedReader().readText())
    private fun talk(vararg said: String): List<String> { val b = GemBrain(nlu, QaMatrixTest.QaEnv("Petrol", "GMS SE PET", QaMatrixTest().initial(emptySet()))); return said.map { b.handle(it).intent } }

    @Test fun `a different action for the same seat`() {
        assertEquals(listOf("seat.forward", "seat.recline_more"), talk("move my seat forward", "recline the driver seat"))
        assertEquals(listOf("seat.forward", "seat.recline_more", "seat.recline_more"), talk("move my seat forward", "recline my seat", "recline the driver seat"))
        assertEquals(listOf("seat.recline_more", "seat.forward"), talk("recline my seat", "move the driver seat forward"))
        assertEquals("seat.vent.on", talk("driver seat heating on", "cool the driver seat")[1])
    }

    @Test fun `the same action for another seat or window still needs only its name`() {
        for ((a, b, want) in listOf(Triple("driver seat heating on", "and the passenger seat", "seat.heat"), Triple("open the driver window", "passenger window too", "window."), Triple("driver seat heating on", "passenger side", "seat.heat"))) {
            val (x, y) = talk(a, b); assertTrue("$a, $b -> $y", y.startsWith(want) && y.substringBeforeLast('.') == x.substringBeforeLast('.'))
        }
    }
}
