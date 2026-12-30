package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Weak moments of a rehearsal with the real AI, now handled in the car. */
class RehearsalTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private val env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet())).also { it.features += "mood_zones" }
    private val b = GemBrain(nlu, env, clock = { 1_000_000L })
    private val climate get() = env.car.state.value.climate

    @Test fun `a little more goes on cooling after I'm hot`() {
        b.handle("I'm feeling a bit hot"); val t = climate.driverTemp
        assertTrue(b.knowsBest("a little more")); b.handle("a little more"); assertTrue(climate.driverTemp < t)
    }
    @Test fun `in Hindi and Hinglish too`() {
        b.handle("bahut garmi hai"); var t = climate.driverTemp
        for (x in listOf("thoda aur", "थोड़ा और")) { assertTrue(x, b.knowsBest(x)); val r = b.handle(x); assertTrue("$x $t $r", climate.driverTemp < t); t = climate.driverTemp }
    }
    @Test fun `and on warming after I'm cold`() { b.handle("I'm cold"); val t = climate.driverTemp; b.handle("a little more"); assertTrue(climate.driverTemp > t) }
    @Test fun `after cooler comes cooler`() { b.handle("make it cooler"); val t = climate.driverTemp; b.handle("a little more"); assertTrue("$t ${climate.driverTemp}", climate.driverTemp < t) }
    @Test fun `make it multicolour means the mood light just changed`() {
        b.handle("mood light ko neela kar do"); assertTrue(b.knowsBest("make it multicolour")); assertEquals("cabin.color.ambient.set", b.handle("make it multicolour").intent)
        assertTrue(env.car.state.value.toString().contains("flow=true"))
    }
    @Test fun `a joke in the language asked for`() { assertEquals(Lang.HI, b.handle("tell me a short joke in Hindi").lang); assertEquals(Lang.EN, b.handle("tell me a joke").lang) }
    @Test fun `but nothing on its own`() { assertNotEquals("cabin.color.ambient.set", b.handle("make it multicolour").intent) }
}
