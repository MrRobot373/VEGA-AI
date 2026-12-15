package com.vega.engine.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Kotlin must match the Python reference (`vega-engine/voice/decoder.py`) on fixtures made by `voice/make_parity.py`. */
class VoiceDecoderTest {
    private val fx = Json.parseToJsonElement(javaClass.getResource("/voice/parity.json")!!.readText()).jsonObject
    private val pool = fx.getValue("pool").jsonArray.map { val p = it.jsonArray; Triple(p[0].jsonPrimitive.content, p[1].jsonPrimitive.content, 1f) }
    private val actions = fx.getValue("actions").jsonArray.map { it.jsonPrimitive.content }
    private val index = SoundIndex.build(pool)
    private val stub = Nlu { text ->
        val v = FloatArray(actions.size) { 1f + ((it * 31 + text.length) % 13) }; val t = v.sum(); FloatArray(v.size) { v[it] / t }
    }
    private val noTranslit = ToDevanagari { it }
    private fun cases() = fx.getValue("cases").jsonArray.map { it.jsonObject }

    @Test fun phoneticKeyFoldsSpellings() {
        assertEquals(PhoneticKey.of("गियर बॉक्स"), PhoneticKey.of("गियर बोक्स"))
        assertEquals(PhoneticKey.of("खिड़की"), PhoneticKey.of("किडकी"))
    }

    @Test fun nearestSentencesMatchPython() {
        for (c in cases()) {
            val want = c.getValue("hits").jsonArray.map { it.jsonArray }
            val got = index.search(c.getValue("heard").jsonPrimitive.content, k = 5)
            assertEquals(want.size, got.size)
            for ((w, g) in want.zip(got)) assertTrue(abs(w[2].jsonPrimitive.double - g.similarity) < 1e-4, "similarity ${w} vs $g")
            assertEquals(want.map { it[0].jsonPrimitive.content }.toSet(), got.map { it.key }.toSet())
        }
    }

    @Test fun decisionsMatchPython() {
        val dec = VoiceDecoder(actions, stub, index, noTranslit)
        for (c in cases()) {
            val heard = c.getValue("heard").jsonPrimitive.content
            val whisper = c.getValue("whisper_dev").jsonPrimitive.content
            check(dec.decide(heard, { whisper }), c.getValue("plain").jsonArray)
            check(dec.decide(heard, null, VoiceContext(screen = VoiceContext.Screen.MEDIA, choicesShown = false)), c.getValue("media").jsonArray)
        }
    }

    private fun check(d: VoiceDecoder.Decision, want: JsonArray) {
        assertEquals(want[0].jsonPrimitive.content, d.kind.name)
        val ws = want[2].jsonArray.map { it.jsonPrimitive.double }
        for ((a, b) in ws.zip(d.scores)) assertTrue(abs(a - b) < 1e-6, "scores $ws vs ${d.scores}")
        assertEquals(want[1].jsonArray.first().jsonPrimitive.content, d.actions.first())
        if (want.size > 3) assertEquals(want[3].jsonPrimitive.boolean, d.usedSecondEar)
    }

    @Test fun ownerMemoryRemembersAConfirmedCommand() {
        val dec = VoiceDecoder(actions, stub, index, noTranslit, actAt = Tier.entries.associateWith { 0.6 })
        val heard = "गाड़ी वाला मेरा अपना अजीब सा कमांड"
        val target = actions[3]
        dec.confirm(heard, target)
        val d = dec.decide(heard)
        assertEquals(target, d.actions.first())
        assertEquals(VoiceDecoder.Decision.Kind.ACT, d.kind)
    }

    @Test fun riskTiers() {
        assertEquals(Tier.RISKY, tierOf("door.open"))
        assertEquals(Tier.INFO, tierOf("ev.status"))
        assertEquals(Tier.COMFORT, tierOf("volume.adjust"))
    }

    @Test fun chatHindiRules() {
        assertEquals("नीचे", Transliterator.hindi("neeche"))
        assertEquals("करो", Transliterator.hindi("karo"))
        assertEquals("बंद", Transliterator.hindi("band"))
        assertEquals("करना", Transliterator.hindi("karna"))
        val t = Transliterator(mapOf("window" to "विंडो"))
        assertEquals("विंडो नीचे करो", t.convert("Window neeche karo"))
    }
}
