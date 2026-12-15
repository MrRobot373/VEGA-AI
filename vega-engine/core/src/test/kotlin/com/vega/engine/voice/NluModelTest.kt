package com.vega.engine.voice

import com.vega.engine.nlu.IntentModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Kotlin NLU must give PyTorch's answers (3,103 sentences, fixtures from nlu/export_kotlin.py). */
class NluModelTest {
    @Test fun sameAsPyTorch() {
        val model = File("../models/nlu-v3-deva/vega_nlu.f32.bin").inputStream().use { IntentModel(it) }
        val cases = Json.parseToJsonElement(javaClass.getResource("/voice/nlu_fixtures.json")!!.readText()).jsonArray
        var top1Diff = 0; var maxDiff = 0.0
        val t0 = System.nanoTime()
        for (c in cases) {
            val a = c.jsonArray
            val ids = a[0].jsonArray.map { it.jsonPrimitive.int }.toIntArray()
            val want = a[1].jsonArray.map { it.jsonPrimitive.int }; val wp = a[2].jsonArray.map { it.jsonPrimitive.double }
            val p = model.probabilities(ids)
            val top = p.indices.maxBy { p[it] }
            if (top != want[0]) top1Diff++
            for ((i, w) in want.zip(wp)) maxDiff = maxOf(maxDiff, abs(p[i] - w))
        }
        val ms = (System.nanoTime() - t0) / 1e6 / cases.size
        println("NLU parity: top-1 differs on $top1Diff of ${cases.size}; max probability difference $maxDiff; ${"%.2f".format(ms)} ms per sentence on this JVM")
        assertEquals(0, top1Diff)
        assertTrue(maxDiff < 1e-3, "max probability difference $maxDiff")
    }
}
