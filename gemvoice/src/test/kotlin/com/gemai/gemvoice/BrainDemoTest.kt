package com.gemai.gemvoice

import org.junit.Test
import java.io.File

/** Prints a demo conversation to build/reports/brain-transcript.md so the replies can be read and judged. */
class BrainDemoTest {
    @Test fun transcript() {
        val lines = listOf(
            "Hey Gem", "who are you", "set the temperature to 22", "and the passenger side to 24", "make it warmer", "AC band karo", "AC 22 degree karo",
            "open the driver window", "and the rear left", "close all windows", "open the window", "passenger", "driver seat heat 2", "passenger seat ventilation on",
            "open the boot", "undo", "open the fuel door", "yes", "turn on the mood light", "make the mood light blue", "hazards on", "hazards off",
            "what's my tyre pressure", "what tyre pressure should I use", "what brake fluid does my car need", "brake pad minimum thickness", "and the rear",
            "how often should I change the brake fluid", "what is the wheel nut torque", "how do I open the boot", "my brakes are squealing", "steering wheel shakes when braking",
            "how long does fast charging take", "what does a green charge port light mean", "what is the battery capacity", "how much range do I have", "is any window open",
            "is the car locked", "lock the car", "what is the oil capacity", "engine oil kab change karna hai", "ब्रेक फ्लूइड कौन सा है", "टायर प्रेशर कितना है",
            "gaadi ka battery kitna hai", "play some music", "next song", "volume up", "navigate home", "find a petrol pump", "what's the time", "tell me a joke",
            "what is the meaning of life", "close the windows and turn on the AC", "thank you", "what warning lights mean stop", "what is the turning circle",
            "wading depth", "how much can it tow", "what tyres does it use", "where is the vin",
        )
        val b = brain()
        val sb = StringBuilder("# Gem brain transcript\n\n| You | Gem | tier | screen |\n|---|---|---|---|\n")
        for (l in lines) {
            val r = b.handle(l)
            sb.append("| $l | ${r.text.replace("|", "/")}${if (r.needsAi) " **[→AI]**" else ""} | ${r.tier} | ${r.screen ?: ""} |\n")
        }
        File("build/reports").mkdirs(); File("build/reports/brain-transcript.md").writeText(sb.toString())
        println(sb)
    }
}
