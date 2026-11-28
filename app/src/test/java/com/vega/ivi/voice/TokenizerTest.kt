package com.vega.ivi.voice

import com.vega.ivi.voice.nlu.Lexicon
import com.vega.ivi.voice.nlu.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The hand-written tokenizer must split exactly like the regex it replaced, on every catalogue phrase. */
class TokenizerTest {
    private val reference = Regex("[\\p{L}\\p{M}\\p{N}°%/'.]+")
    private fun old(s: String) = reference.findAll(s).map { it.value.trim('.', '\'') }.filter { it.isNotEmpty() }.toList()

    private fun strings(e: JsonElement, out: MutableList<String>) {
        when (e) {
            is JsonPrimitive -> if (e.isString) out += e.content
            is JsonArray -> e.forEach { strings(it, out) }
            is JsonObject -> e.values.forEach { strings(it, out) }
        }
    }

    @Test fun matchesRegexOnWholeCatalogue() {
        val all = mutableListOf<String>()
        strings(Json.parseToJsonElement(File("src/main/assets/nlu/catalogue.json").readText()), all)
        all += listOf("", "   ", "AC 22° pe", "50% fan", "Dr. Yash's car", "...", "'quoted'", "km/h 1.5", "तापमान बाईस डिग्री", "✓ ok 👍 done", "a़b")
        var n = 0
        for (s in all) for (v in listOf(s, Text.fold(s))) { assertEquals(v, old(v), Lexicon.tokenize(v)); n++ }
        println("TOKENIZER checked $n strings")
    }
}
