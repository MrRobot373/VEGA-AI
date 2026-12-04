package com.vega.drive

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.vega.drive.state.Appearance
import com.vega.drive.state.Panel
import com.vega.drive.ui.Cockpit
import com.vega.drive.ui.DriveApp
import com.vega.drive.ui.previewTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * Every screen at the 1920x720 head-unit size. The 3D views cannot run on the JVM; they show the still images of the
 * same models (the app's own fallback), so the layout around them is what these pictures check.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h720dp-land-mdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, setup: (Cockpit) -> Unit = {}) {
        val c = Cockpit()
        setup(c)
        rule.setContent { DriveApp(c, synth = null, clock = { LocalTime.of(9, 41) }, animate = false) }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun home() = shoot("01-home") { it.media.playing = true; it.media.position = 64 }
    @Test fun homeLight() = shoot("02-home-light") { it.car.appearance = Appearance.LIGHT; it.car.portOpen = true }
    @Test fun routePreview() = shoot("03-route-preview") { previewTo(it.nav, it.camera, it.nav.city.pois.first { p -> p.name.startsWith("Office") }) }
    @Test fun navigating() = shoot("04-navigating") { c ->
        previewTo(c.nav, c.camera, c.nav.city.pois.first { p -> p.name == "City Mall" })
        c.nav.start(); c.nav.navigating = true
        c.nav.progress = 420f; val (p, h) = c.nav.route!!.at(420f); c.nav.position = p; c.nav.heading = h
        c.car.speedKmh = 42f; c.car.gear = com.vega.drive.state.Gear.D
        c.camera.center = p; c.camera.zoom = 1.1f; c.camera.rotation = (Math.PI / 2).toFloat() - h; c.camera.anchorY = 0.7f
    }
    @Test fun search() = shoot("05-search") { it.car.panel = Panel.NAV }
    @Test fun climate() = shoot("06-climate") { it.car.panel = Panel.CLIMATE; it.car.seatHeat[0] = 2 }
    @Test fun controls() = shoot("07-controls") { it.car.panel = Panel.CONTROLS }
    @Test fun music() = shoot("08-music") { it.car.panel = Panel.MUSIC; it.media.playing = true; it.media.index = 2; it.media.position = 80 }
    @Test fun phone() = shoot("09-phone") { it.car.panel = Panel.PHONE }
    @Test fun apps() = shoot("10-apps") { it.car.panel = Panel.APPS }
    @Test fun energy() = shoot("11-energy") { it.car.panel = Panel.ENERGY; it.car.portOpen = true; it.car.charging = true }
    @Test fun camera() = shoot("12-camera") { it.car.panel = Panel.CAMERA }
    @Test fun weather() = shoot("13-weather") { it.car.panel = Panel.WEATHER }
    @Test fun calendar() = shoot("14-calendar") { it.car.panel = Panel.CALENDAR }
}
