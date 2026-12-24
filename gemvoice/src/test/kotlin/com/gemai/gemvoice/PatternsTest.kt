package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Patterns
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android reads patterns more strictly than desktop Java, where these tests run, and is slow in making them. */
class PatternsTest {
    /** "\b?" (a word edge, or not) means nothing, and Android stops the app over it. Quantifiers after an anchor, all of them. */
    @Test fun `no pattern that only desktop Java accepts`() {
        val bad = listOf("engine" to "src/main/kotlin", "app" to "../app/src/main/java", "second app" to "../ivi2/src/main/java").flatMap { (_, dir) ->
            File(dir).walk().filter { it.extension == "kt" }.flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (Regex("""\\\\?[bB](?:[?*+]|\{\d)""").containsMatchIn(l) && "Regex" + "Test" !in l) "${f.name}:${i + 1} ${l.trim().take(120)}" else null } }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun `a pattern is made once`() {
        assertSame(Regex("ab+c"), Regex("ab+c")); assertSame(Regex("ab+c", RegexOption.IGNORE_CASE), Patterns.of("ab+c", true))
        assertTrue(Regex("AB", RegexOption.IGNORE_CASE).matches("ab")); assertTrue(!Regex("AB").matches("ab"))
        repeat(7000) { Regex("name $it") }; assertTrue(Regex("name 1").matches("name 1"))
    }
}
