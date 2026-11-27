package com.vega.ivi.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.vega.ivi.core.ThemeMode
import com.vega.ivi.core.VegaController
import com.vega.ivi.ui.theme.VegaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Layout screenshots at the target 1920×720 IVI canvas (map and WebGL are stand-ins in the JVM). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h720dp-land-mdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, theme: ThemeMode = ThemeMode.DARK, setup: (VegaController) -> Unit = {}) {
        val vm = VegaController(ApplicationProvider.getApplicationContext())
        vm.store.updateUser { it.copy(theme = theme, wakeWord = false, speakReplies = false) }
        rule.setContent { VegaTheme(theme) { CompositionLocalProvider(LocalStaticRender provides true) { VegaRoot(vm) } } }
        rule.runOnIdle { setup(vm) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun home() = shoot("01-home")
    @Test fun assistant() = shoot("02-assistant") { vm ->
        vm.onUserText("Hey Vega, open the driver door", false)
        vm.onUserText("AC 22 degree pe set karo", false)
        vm.onUserText("message Yash that I am on my way", false)
    }
    @Test fun vehicleQuick() = shoot("03-vehicle-quick") { it.request(route = "vehicle/quick") }
    @Test fun climate() = shoot("04-climate") { it.request(route = "vehicle/climate") }
    @Test fun seats() = shoot("05-seats") { it.request(route = "vehicle/seats") }
    @Test fun music() = shoot("06-music") { it.request(route = "music") }
    @Test fun settings() = shoot("07-settings") { it.request(route = "settings") }
    @Test fun studio() = shoot("08-studio") { it.request(route = "studio") }
    @Test fun energyLight() = shoot("09-energy-light", ThemeMode.LIGHT) { it.request(route = "energy") }
    @Test fun phone() = shoot("10-phone") { it.request(route = "phone") }
}
