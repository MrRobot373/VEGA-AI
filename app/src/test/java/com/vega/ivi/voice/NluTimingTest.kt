package com.vega.ivi.voice

import com.vega.ivi.voice.nlu.Nlu
import org.junit.Test
import java.io.File

class NluTimingTest {
    @Test fun loadTime() {
        val json = File("src/main/assets/nlu/catalogue.json").readText()
        val times = (1..3).map { val t = System.nanoTime(); Nlu.load(json); (System.nanoTime() - t) / 1_000_000 }
        val nlu = Nlu.load(json)
        val t = System.nanoTime(); repeat(100) { nlu.parse("driver ki seat aage karo") }
        println("NLU_TIMING load_ms=$times parse_avg_ms=${(System.nanoTime() - t) / 1_000_000.0 / 100}")
    }
}
