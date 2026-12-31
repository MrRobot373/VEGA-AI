package com.gemai.ivi2

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.voice.Mic
import com.gemai.demoui.voice.MicCheck
import com.gemai.demoui.voice.MicCheck.Trial
import com.gemai.gemvoice.nlu.Sound
import com.gemai.ivi2.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The microphone check: what it chooses, and that it changes nothing without a reason. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class MicTestTest {
    private fun t(m: Mic, vararg h: Double, db: Double = 5.0) = h.map { Trial(m, it, db) }
    @Test fun `only a clearly better way to record is taken`() {
        assertEquals(Mic.CALL, MicCheck.best(t(Mic.VOICE, .6, .7, .6) + t(Mic.CALL, .9, .95, .8), Mic.VOICE))
        assertEquals("chance", Mic.VOICE, MicCheck.best(t(Mic.VOICE, .85, .9, .8) + t(Mic.CALL, .9, .9, .85), Mic.VOICE))
        assertEquals("as good, far less noise", Mic.CALL, MicCheck.best(t(Mic.VOICE, .9, .9, .9, db = 2.0) + t(Mic.CALL, .9, .9, .9, db = 14.0), Mic.VOICE))
        assertEquals("quiet but unintelligible", Mic.VOICE, MicCheck.best(t(Mic.VOICE, .8, .8, .8, db = 2.0) + t(Mic.CALL, .5, .4, .5, db = 25.0), Mic.VOICE))
        assertEquals("nothing heard anywhere", Mic.VOICE, MicCheck.best(emptyList(), Mic.VOICE))
    }
    @Test fun `lines are compared by their sound`() {
        assertTrue(Sound.alike("Set the temperature to twenty two", "Set the temperature to 22") > .9); assertTrue(Sound.alike("पीछे की खिड़की आधी खोलो", "पीछे की खिड़की आदि खोलो") > .85); assertTrue(Sound.alike("पीछे की खिड़की आधी खोलो", "Turn on the radio") < .5)
    }
    @Test fun `the whole check keeps the best and says so`() {
        Ivi.forget(); val ivi = Ivi.get(ApplicationProvider.getApplicationContext<Application>()); val m = ivi.micTest; ivi.m.voice.mic = Mic.VOICE; var raw = 0
        m.hear = { mic, l -> if (mic == Mic.RAW) { raw++; null } else Trial(mic, if (mic == Mic.CALL) .95 else .7, 5.0, l) }
        m.start(); repeat(6) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS) }
        assertNull(m.at); assertEquals(Mic.CALL, ivi.m.voice.mic); assertTrue(m.note, "Phone call" in m.note); assertEquals("a setting this unit doesn't have isn't asked for ever", 2, raw); assertTrue("Phone call 95%" in ivi.words("micCheck"))
        m.hear = { _, _ -> null }; m.start(); repeat(6) { ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS) }; assertNull(m.at); assertEquals("nothing heard: nothing changed", Mic.CALL, ivi.m.voice.mic)
    }
}
