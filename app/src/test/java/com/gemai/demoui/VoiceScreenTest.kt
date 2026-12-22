package com.gemai.demoui

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.model.Cockpit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** A spoken command must change the car and show the screen where that change can be seen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceScreenTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun settle() { repeat(4) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS) } }

    private fun say(m: Cockpit, text: String) { m.voice.handle(text); settle() }

    @Test fun climateCommandOpensClimate() {
        val m = Cockpit(app)
        say(m, "set the temperature to 22")
        assertEquals(22f, m.driverTemp)
        assertTrue("climate panel shows the change", m.climateOpen)
        assertTrue(m.voice.reply!!.en.contains("22"))
    }

    @Test fun seatHeatOpensSeats() {
        val m = Cockpit(app)
        say(m, "mujhe thand lag rahi hai")
        assertTrue("an answer that says what was done", m.voice.reply!!.en.isNotBlank() && m.voice.reply!!.en.lowercase() != "okay.")
        assertTrue(m.climateOpen || m.seatOpen)
    }

    @Test fun reminderShowsInNotes() {
        val m = Cockpit(app)
        say(m, "remind me to buy milk at 5 pm")
        assertEquals(1, m.reminders.size)
        assertEquals("notes", m.builtInApp)
        assertEquals(1, m.notesTab)
    }

    @Test fun noteAndAppsOpenTheirScreens() {
        val m = Cockpit(app)
        say(m, "take a note: pick up the dry cleaning")
        assertEquals("Pick up the dry cleaning", m.notes.first().text)
        assertEquals("notes", m.builtInApp)
        say(m, "open the phone")
        assertEquals("phone", m.builtInApp)
        say(m, "open the car manual")
        assertEquals("manual", m.builtInApp)
    }

    @Test fun tappedOptionIsDone() {
        val m = Cockpit(app)
        val volume = m.volume; val fan = m.vehicle.state.value.climate.fan
        say(m, "make it lower")
        val options = m.voice.reply!!.choices
        assertTrue("two or three options to tap, got ${m.voice.reply!!.en}", options.size in 2..3)
        assertEquals("nothing changes before the driver has chosen", volume, m.volume)
        assertEquals(fan, m.vehicle.state.value.climate.fan)
        m.voice.choose(options.indexOfFirst { it.intent == "media.volume_down" }); settle()
        assertTrue("the tapped option is carried out: ${m.voice.reply!!.en}", m.volume < volume)
        assertEquals("and only that one", fan, m.vehicle.state.value.climate.fan)
    }

    @Test fun commandForLaterRunsLater() {
        val m = Cockpit(app)
        say(m, "turn on the ac")
        say(m, "turn off the ac in five minutes")
        assertTrue("still on while it waits", m.vehicle.state.value.climate.ac)
        ShadowLooper.idleMainLooper(6, TimeUnit.MINUTES); settle()
        assertTrue("off once the time is up", !m.vehicle.state.value.climate.ac)
    }

    @Test fun storiesMoveNothing() {
        val m = Cockpit(app)
        val before = m.vehicle.state.value.windows
        say(m, "my uncle opened the window and the dog jumped out")
        assertEquals(before, m.vehicle.state.value.windows)
    }
}
