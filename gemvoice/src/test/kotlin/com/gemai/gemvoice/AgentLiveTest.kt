package com.gemai.gemvoice

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Live conversations through the real AI model and the real car simulator. Runs only when build/live.flag exists
 * (the network and a key are needed); writes the transcript to build/live-out.txt for review.
 */
class AgentLiveTest {
    @Test fun live() {
        val flag = File("build/live.flag")
        assumeTrue(flag.exists())
        val key = System.getenv("GEM_AI_KEY") ?: "proxy"
        val model = flag.readText().trim().ifBlank { CloudAi.NVIDIA_MODELS.first().id }
        val scenarios = File("build/live-scenarios.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        val out = StringBuilder()
        for (sc in scenarios) {
            val env = AppsEnv()
            val b = brain(env)
            val cloud = CloudAi(models = { (listOf(model) + CloudAi.NVIDIA_MODELS.map { it.id }).distinct() }, key = { key })
            val agent = GemAgent(b, env, ToolChat { m, t -> cloud.chat(m, t) })
            val gem = GemAssistant(b) { agent }
            gem.mode = if (sc.startsWith("H:")) GemMode.HYBRID else GemMode.AI
            out.append("=== ${gem.mode}\n")
            for (u in sc.removePrefix("H:").split(" || ")) {
                val t0 = System.currentTimeMillis()
                val r = gem.respond(u)
                out.append("U: $u\nG: ${r.text}   [${gem.lastSource} ${r.kind} ${r.intent} ${System.currentTimeMillis() - t0}ms${if (r.expectReply) " listening" else ""}]\n")
                agent.lastTrace.forEach { out.append("     · $it\n") }
                if (env.log.isNotEmpty()) out.append("     env: ${env.log}\n"); env.log.clear()
            }
        }
        File("build/live-out.txt").writeText(out.toString())
    }
}
