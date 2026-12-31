package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.Text
import org.junit.Assert.*
import org.junit.Test

/** What Gem makes of the words the recogniser on the unit wrote; most of these went wrong on the head unit. */
class ReadingsTest {
    private fun r(t: String) = AsrRepair.readings(t)
    @Test fun `a name in an English sentence stays a name`() {
        assertEquals("Play hanuman chalisa on YouTube", r("Play हनुमान चालीसा on YouTube.")[0]); assertEquals("Can I reach priya mehta", r("Can I reach प्रिया मेहता?")[0]); assertEquals("play kishore kumar song", r("Player किशोर कुमार song.")[0])
        assertTrue(r("ऑफिस ले चलो").none { "lay" in it }); assertTrue(r("पास का charging station दिखाओ").none { "key" in it || "dicky" in it })
    }
    @Test fun `Hindi also comes as people type it`() {
        assertEquals("saamne ki batti jala do", Text.hinglish("सामने की बत्ती जला दो")); assertEquals("pankha tez karo", Text.hinglish("पंखा तेज़ करो")); assertEquals("gaadi charge pe lagi hai kya", r("गाड़ी चर्च पे लगी है क्या?").last())
        assertEquals("one reading of English is enough", 1, r("Open the rear windows.").size)
    }
    @Test fun `numbers and sentences written twice`() {
        assertEquals("Set the temperature to 22", r("Set the temperature to twenty-to.")[0]); assertEquals("Stop charging once we hit 75", r("Stop charging once we hit seventy-five.")[0]); assertEquals("Will you marry me", r("Will you marry me? 168? Will you marry me?")[0])
        assertEquals("turn on the fan and the lights", r("turn on the fan and the lights")[0]); assertEquals("I want to go to twenty", r("I want to go to twenty")[0])
    }
    @Test fun `one word for another, only where a car leaves no doubt`() {
        for ((a, b) in listOf("Open the rare windows." to "Open the rear windows", "Seat reminder for Saturday" to "set reminder for Saturday", "Did I log the car?" to "Did I lock the car", "सिर्फ़ मेरी साइड 24 करोड़ रुपये" to "सिर्फ़ मेरी साइड 24 करो", "खाना सुनाई नहीं दे रहा" to "गाना सुनाई नहीं दे रहा")) assertEquals(a, b, r(a)[0])
        for (t in listOf("that is a rare bird", "seat heating on", "log the trip", "खाना खाने जाना है", "मुझे 24 करोड़ मिले")) assertEquals(t, r(t)[0])
    }
    @Test fun `and is not or`() { assertTrue(r("वाइपर फास्ट और वॉशर")[0], " or " !in r("वाइपर फास्ट और वॉशर")[0]) }
}
