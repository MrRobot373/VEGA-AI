package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** English spoken to a Hindi recogniser comes back in Devanagari; it must still be understood, and answered in English. */
class LoanwordsTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())

    @Test fun englishWrittenInDevanagari() {
        val cases = mapOf(
            "ओपन द ड्राइवर डोर" to "body.door.open", "क्लोज़ ऑल विंडोज़" to "window.close", "टर्न ऑन द एसी" to "hvac.ac.on",
            "सेट टेम्परेचर टू 22" to "hvac.temp.set", "ओपन द सनरूफ" to "body.sunroof.open", "इंक्रीज़ द वॉल्यूम" to "media.volume_up",
            "नेविगेट टू रेलवे स्टेशन" to "ivi.destination", "लॉक द कार" to "body.lock.lock",
        )
        for ((t, intent) in cases) {
            val p = nlu.parse(t)
            assertEquals(t, intent, p.intent)
            assertEquals("$t should be answered in English", Lang.EN, p.lang)
        }
        assertEquals("railway station", nlu.parse("नेविगेट टू रेलवे स्टेशन").slots["place"])
    }

    @Test fun realHindiStaysHindi() {
        val p = nlu.parse("डिक्की खोलो")
        assertEquals("body.trunk.open", p.intent)
        assertEquals(Lang.HI, p.lang)
        assertEquals(Lang.HI, nlu.parse("ड्राइवर का दरवाज़ा खोलो").lang)
        assertTrue(nlu.parse("तापमान बाईस डिग्री कर दो").intent.startsWith("hvac.temp"))
    }
}
