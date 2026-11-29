package com.vega.ivi.voice

import com.vega.ivi.voice.Endpoint.Decision.COMMIT
import com.vega.ivi.voice.Endpoint.Decision.WAIT
import org.junit.Assert.assertEquals
import org.junit.Test

class EndpointTest {
    private fun e(t: String, ms: Long = 500, understood: Boolean = false) = Endpoint.evaluate(t, ms) { understood }

    @Test fun hindiCommandsEndInTheVerb() {
        assertEquals(COMMIT, e("AC band karo"))
        assertEquals(COMMIT, e("window thoda khol do"))
        assertEquals(COMMIT, e("Arijit Singh ke gaane bajao"))
        assertEquals(COMMIT, e("डिक्की खोलो"))
        assertEquals(COMMIT, e("तापमान बाईस डिग्री कर दो"))
        assertEquals(COMMIT, e("kitna petrol bacha hai"))
    }

    @Test fun fillersAndConnectorsMeanMoreIsComing() {
        assertEquals(WAIT, e("AC band karo aur"))
        assertEquals(WAIT, e("Yash ko message bhejo ki"))
        assertEquals(WAIT, e("matlab"))
        assertEquals(WAIT, e("close the windows and", understood = true))
        assertEquals(WAIT, e("seat thoda"))
        assertEquals(WAIT, e("umm"))
    }

    @Test fun waitsForTheTranscriptToSettle() {
        assertEquals(WAIT, e("AC band karo", ms = 150))
        assertEquals(WAIT, e("", ms = 2000))
    }

    @Test fun englishCommitsWhenAlreadyUnderstood() {
        assertEquals(WAIT, e("open the driver door"))
        assertEquals(COMMIT, e("open the driver door", understood = true))
        assertEquals(WAIT, e("karo")) // a lone verb is not a command
    }
}
