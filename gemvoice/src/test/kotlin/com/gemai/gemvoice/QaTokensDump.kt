package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Normalizer
import org.junit.Test
import java.io.File

class QaTokensDump {
    @Test fun dump() {
        val f = File("build/qa/results.tsv"); if (!f.exists()) return
        val out = StringBuilder()
        f.readLines().drop(1).map { it.split('\t') }.filter { it[8] == "FAIL" }.forEach { r ->
            r[6].split(" >> ").forEach { t -> val n = Normalizer.normalize(t); out.append("${r[0]}\t$t\t${n.tokens.joinToString(" ")}\t${r[10]}\t${r[9]}\n") }
        }
        File("build/qa/tokens.tsv").writeText(out.toString())
    }
}
