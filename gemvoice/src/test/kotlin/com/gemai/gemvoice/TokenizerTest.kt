package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Lexicon
import com.gemai.gemvoice.nlu.Text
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
        strings(Json.parseToJsonElement(File("src/main/resources/nlu/catalogue.json").readText()), all)
        all += listOf("", "   ", "AC 22° pe", "50% fan", "Dr. Yash's car", "...", "'quoted'", "km/h 1.5", "तापमान बाईस डिग्री", "✓ ok 👍 done", "a़b")
        var n = 0
        for (s in all) for (v in listOf(s, Text.fold(s))) { assertEquals(v, old(v), Lexicon.tokenize(v)); n++ }
        println("TOKENIZER checked $n strings")
    }
}

/** Normalizer.clean must match the regex chain it replaced, except the old degree bug ("22° pe" -> "22 degreepe"). */
class CleanTest {
    private fun old(light: String) = light.replace(Regex("(\\d)\\s*%"), "$1 percent")
        .replace(Regex("(\\d)\\s*°\\s*c?"), "$1 degree")
        .replace(Regex("[?!,;:\"()।|]+"), " ")
        .replace(Regex("\\s+"), " ").trim()

    @Test fun matchesOldPipelineOnCatalogue() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement(java.io.File("src/main/resources/nlu/catalogue.json").readText())
        val all = mutableListOf<String>()
        fun walk(e: kotlinx.serialization.json.JsonElement) { when (e) {
            is kotlinx.serialization.json.JsonPrimitive -> if (e.isString) all += e.content
            is kotlinx.serialization.json.JsonArray -> e.forEach { walk(it) }
            is kotlinx.serialization.json.JsonObject -> e.values.forEach { walk(it) }
        } }
        walk(json)
        val diffs = all.map { com.gemai.gemvoice.nlu.Text.fold(it) }.filter { old(it) != com.gemai.gemvoice.nlu.Normalizer.clean(it) }
        println("CLEAN diffs=${diffs.size} ${diffs.take(5)}")
        org.junit.Assert.assertTrue(diffs.toString(), diffs.isEmpty())
    }

    @Test fun degreeAndPercentCases() {
        val c = com.gemai.gemvoice.nlu.Normalizer::clean
        org.junit.Assert.assertEquals("set 22 degree", c("set 22°c"))
        org.junit.Assert.assertEquals("set 22 degree", c("set 22 ° C"))
        org.junit.Assert.assertEquals("22 degree pe karo", c("22° pe karo"))     // old regex gave "22 degreepe karo"
        org.junit.Assert.assertEquals("22 degree cool", c("22° cool"))
        org.junit.Assert.assertEquals("fan 50 percent", c("fan 50 %"))
        org.junit.Assert.assertEquals("hello gem how are you", c("  hello, gem! (how are you?)  "))
    }
}
