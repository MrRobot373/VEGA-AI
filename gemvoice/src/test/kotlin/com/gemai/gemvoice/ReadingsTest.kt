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

    // ---- what noise does to words, and what must not come of it
    @Test fun `car words that noise turns into others`() {
        for ((a, b) in listOf("मेरी सीट की meeting 3 पर करो" to "मेरी सीट की हीटिंग 3 पर करो", "Y पर शुरू कर दो" to "वाइपर शुरू कर दो", "मेरी खिड़की आदि खोलो" to "मेरी खिड़की आधी खोलो", "पीछे वाली फॉर्म लाइट चालू करो" to "पीछे वाली फॉग लाइट चालू करो", "नीले रंग की बूट लाइट लगाओ" to "नीले रंग की मूड लाइट लगाओ",
            "Play it on your day" to "Play it on YouTube", "My back is painting so much" to "my back is paining so much", "एक सीडेंट हो गया है" to "एक्सीडेंट हो गया है", "मेरे घर में चलो" to "मेरे घर चलो", "रास्ता बताएं" to "रास्ता बताओ", "खिड़की खोलिए" to "खिड़की खोलो")) assertTrue("$a: ${r(a)}", b in r(a))
        for (t in listOf("मंगलवार की मीटिंग कब है", "मुझे मीटिंग में जाना है", "घर में कौन है", "क्या करें", "मैं क्या करें", "open the front door", "I have a meeting", "बूट की लाइट चालू करो", "मुझे याद दिलाएं")) assertTrue("$t: ${r(t)}", t in r(t))
    }
    private class Talk(val people: List<String> = listOf("Priya Mehta", "Aarav Sharma", "Rahul Verma", "Mom")) : BrainEnv by FakeEnv() {
        val did = ArrayList<String>()
        override fun contact(spoken: String) = PeopleNames.find(spoken, people); override fun contactLike(spoken: String) = PeopleNames.near(spoken, people)
        override fun call(name: String): Boolean { did += "call $name"; return true }
        override fun sendMessage(name: String, body: String, app: String?): String { did += "send $name: $body"; return "sms" }
    }
    private fun say(env: Talk, b: GemBrain, t: String): Reply { val l = r(t); b.unsureHearing = true; b.alsoHeard = l; return b.handle(l[b.pick(l)]) }
    @Test fun `half of a request is never somebody's message`() {
        for (t in listOf("प्रिया को मैसेज भेजिए", "प्रिया को मैसेज भेजोगे", "प्रिया को message भेजो.")) { val e = Talk(); val a = say(e, brain(e), t); assertEquals("$t: ${a.en}", emptyList<String>(), e.did); assertTrue(a.en, "What should I tell Priya" in a.en) }
        val e = Talk(); val b = brain(e); assertTrue("Shall I send" in say(e, b, "माँ को मैसेज भुजोखी में पहुँच गया").en); assertTrue(e.did.isEmpty()); say(e, b, "नहीं"); assertTrue(e.did.isEmpty())
    }
    @Test fun `a name that is only nearly somebody's is asked about`() {
        val e = Talk(); val b = brain(e); assertEquals("Did you mean Aarav Sharma?", say(e, b, "RF को कॉल कर दो").en); assertTrue(e.did.isEmpty()); val yes = say(e, b, "हाँ"); assertEquals("${r("हाँ")} ${yes.en}", listOf("call Aarav Sharma"), e.did)
        val f = Talk(); say(f, brain(f), "राहुल से बात करनी है कॉल लगाओ"); assertEquals(listOf("call Rahul Verma"), f.did)
        assertNull(PeopleNames.near("Vikram", Talk().people)); assertEquals("Priya Mehta", PeopleNames.near("क्रिया", Talk().people))
    }
    @Test fun `in a loud car the advice is to come closer`() { val e = Talk(); val b = brain(e); b.loud = true; val a = say(e, b, "gargle the wompus sideways"); assertTrue(a.en, "loud" in a.en); b.loud = false; assertFalse("loud" in say(e, b, "gargle the wompus sideways").en) }
    @Test fun `a yes is a yes in either language`() {
        for (yes in listOf("हाँ", "हां.", "जी हाँ", "हाँ करो", "Yes.", "Haan", "ठीक है", "Okay.")) { val e = Talk(); val b = brain(e); say(e, b, "RF को कॉल कर दो"); say(e, b, yes); assertEquals("$yes ${r(yes)}", listOf("call Aarav Sharma"), e.did) }
        for (no in listOf("नहीं", "नहीं.", "No.", "रहने दो", "मत करो", "Cancel.")) { val e = Talk(); val b = brain(e); say(e, b, "RF को कॉल कर दो"); say(e, b, no); assertEquals("$no ${r(no)}", emptyList<String>(), e.did); assertEquals("hears the next command: $no", "Wipers on.", say(e, b, "वाइपर चालू करो").en) }
    }
    @Test fun `another command is no yes`() {
        for (t in listOf("वाइपर चालू करो", "wiper chalu karo", "Turn on the wipers please.", "गाने की आवाज़ कम कर दो")) { val e = Talk(); val b = brain(e); say(e, b, "RF को कॉल कर दो"); val a = say(e, b, t); assertEquals("$t ${a.en}", emptyList<String>(), e.did); assertTrue("$t ${a.en}", "Wipers" in a.en || "Volume" in a.en) }
    }
}
