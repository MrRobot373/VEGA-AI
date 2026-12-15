package com.vega.engine.voice

import com.vega.engine.nlu.TextNorm
import com.vega.engine.nlu.Tokenizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Kotlin text normalisation and tokenizer must give exactly what Python gives (fixtures from 3,100 sentences). */
class TokenizerTest {
    private val cases = Json.parseToJsonElement(javaClass.getResource("/voice/tokenizer.json")!!.readText()).jsonArray
    private val tok = Tokenizer.fromTsv(javaClass.getResource("/voice/vocab.tsv")!!.readText().lineSequence())

    @Test fun sameAsPython() {
        var normBad = 0; var idBad = 0; val examples = ArrayList<String>()
        for (c in cases) {
            val a = c.jsonArray
            val raw = a[0].jsonPrimitive.content; val norm = a[1].jsonPrimitive.content
            val ids = a[2].jsonArray.map { it.jsonPrimitive.int }
            val n = TextNorm.normalize(raw)
            if (n != norm) { normBad++; if (examples.size < 5) examples += "norm: '$raw' -> '$n' want '$norm'" }
            val got = tok.encode(norm).toList()
            if (got != ids) { idBad++; if (examples.size < 10) examples += "ids: '$norm' -> $got want $ids" }
        }
        assertEquals(0, normBad + idBad, "mismatches (norm $normBad, ids $idBad) of ${cases.size}:\n" + examples.joinToString("\n"))
    }
}
