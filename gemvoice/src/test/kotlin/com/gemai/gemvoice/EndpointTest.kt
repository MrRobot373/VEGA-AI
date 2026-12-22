package com.gemai.gemvoice

import com.gemai.gemvoice.Endpoint.Decision.COMMIT
import com.gemai.gemvoice.Endpoint.Decision.WAIT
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

    /** A Hindi command whose verb hasn't come is not finished, however clear its beginning is. */
    @Test fun hindiWithoutItsVerbIsNotFinished() {
        listOf("एसी का तापमान बाईस", "हेडलाइट बंद कर दो और फॉग लाइट", "सीट को थोड़ा पीछे कर दो ताकि मैं", "पीछे वाले दरवाज़े पर चाइल्ड", "टायर में हवा", "AC ka temperature 22", "gaane ki awaaz")
            .forEach { assertEquals(it, WAIT, e(it, understood = true)); assertEquals(it, true, Endpoint.unfinished(it)) }
        listOf("पीछे वाले दरवाज़े पर चाइल्ड लॉक लगा दो", "घर पहुँचने में कितना समय लगेगा", "अगला गाना", "AC ko band kar do", "volume thoda kam", "turn on the AC", "next song", "मुझे गाना सुनना है")
            .forEach { assertEquals(it, false, Endpoint.unfinished(it)) }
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
