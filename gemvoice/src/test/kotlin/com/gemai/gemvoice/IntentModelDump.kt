package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.IntentModel
import com.gemai.gemvoice.nlu.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File

/**
 * Step 1 of training the intent model (see qa/train_intent.py): turns labelled sentences into the hashed features the
 * app computes, so training and the device see exactly the same input. Runs only when INTENT_TRAIN names the sentences file.
 */
class IntentModelDump {
    @Test fun dump() {
        val src = (System.getProperty("intent.train")?.takeIf { it.isNotBlank() } ?: System.getenv("INTENT_TRAIN"))?.takeIf { it.isNotBlank() } ?: return
        val dim = 1 shl 18
        val out = File(System.getProperty("intent.out")?.takeIf { it.isNotBlank() } ?: System.getenv("INTENT_OUT") ?: "build/intent-features.tsv").bufferedWriter()
        fun row(label: String, text: String, origin: String) {
            val f = IntentModel.features(Normalizer.normalize(text)).map { Math.floorMod(IntentModel.hash(it), dim) }.distinct()
            out.append(label).append('\t').append(origin).append('\t').append(f.joinToString(" ")).append('\t').append(text.replace('\t', ' ')).append('\n')
        }
        val cat = Json.parseToJsonElement(File("src/main/resources/nlu/catalogue.json").readText()).jsonObject["entries"]!!.jsonArray
        for (e in cat) {
            val o = e.jsonObject
            val intent = o["intent"]!!.jsonPrimitive.content
            for ((_, list) in o["ex"]!!.jsonObject) for (x in list.jsonArray) row(intent, x.jsonPrimitive.content.replace(Regex("\\{[^}]*\\}"), " "), "cat")
        }
        File(src).useLines { lines -> for (line in lines) {
            if (line.isBlank()) continue
            val o = Json.parseToJsonElement(line).jsonObject
            row(o["intent"]!!.jsonPrimitive.content, o["text"]!!.jsonPrimitive.content, o["origin"]?.jsonPrimitive?.content ?: "gen")
        } }
        out.close()
    }
}
