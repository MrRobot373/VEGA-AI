package com.vega.ivi.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import java.io.File

/**
 * Layout screenshots at the 1920×720 IVI canvas. WebGL scenes cannot run in the JVM; their bounds are written to
 * build/screens/<name>.scenes.json so a preview script can render the same bundled pages in Chromium.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h720dp-land-mdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, theme: ThemeMode = ThemeMode.DARK, setup: (VegaController) -> Unit = {}) {
        val vm = VegaController(ApplicationProvider.getApplicationContext())
        vm.store.updateUser { it.copy(theme = theme, wakeWord = false, speakReplies = false) }
        rule.setContent { VegaTheme(theme) { CompositionLocalProvider(LocalStaticRender provides true) { VegaRoot(vm) } } }
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        rule.waitUntil(30_000) { looper.idle(); vm.voiceReady.value }
        rule.runOnIdle { setup(vm) }
        rule.waitUntil(30_000) { looper.idle(); vm.chat.value.count { it.fromUser } == vm.chat.value.count { !it.fromUser } || vm.chat.value.isEmpty() }
        rule.mainClock.advanceTimeBy(2500)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
        val scenes = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("scene") { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("scene:") == true }).fetchSemanticsNodes()
        File("build/screens/$name.scenes.json").writeText(scenes.joinToString(",", "[", "]") { n ->
            val b = n.boundsInRoot
            val page = n.config[SemanticsProperties.TestTag].removePrefix("scene:")
            """{"page":"$page","x":${b.left},"y":${b.top},"w":${b.width},"h":${b.height},"state":${SceneDebug.last[page] ?: "{}"}}"""
        })
    }

    @Test fun home() = shoot("01-home") { vm -> vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("body.door.open", "driver")) }
    @Test fun assistant() = shoot("02-assistant") { vm ->
        vm.onUserText("AC 22 degree pe set karo", false)
        vm.onUserText("message Yash that I am on my way", false)
    }
    @Test fun controls() = shoot("03-controls") { it.request(route = "vehicle/controls") }
    @Test fun climate() = shoot("04-climate") { vm ->
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("hvac.temp.set", "all", listOf(com.vega.ivi.voice.nlu.Quantity(20.0, "degree"))))
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("hvac.fan.set", quantities = listOf(com.vega.ivi.voice.nlu.Quantity(5.0, null))))
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("hvac.mode.mixed"))
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("seat.heat.set", "driver", listOf(com.vega.ivi.voice.nlu.Quantity(2.0, null))))
        vm.request(route = "vehicle/climate")
    }
    @Test fun seats() = shoot("05-seats") { vm ->
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("seat.recline.set", "driver", listOf(com.vega.ivi.voice.nlu.Quantity(45.0, "percent"))))
        vm.sim.dispatch(com.vega.ivi.vehicle.VehicleCommand("seat.heat.set", "driver", listOf(com.vega.ivi.voice.nlu.Quantity(2.0, null))))
        vm.request(route = "vehicle/seats")
    }
    @Test fun music() = shoot("06-music") { it.request(route = "music") }
    @Test fun settings() = shoot("07-settings") { it.request(route = "settings") }
    @Test fun studio() = shoot("08-studio") { it.request(route = "studio") }
    @Test fun energyLight() = shoot("09-energy-light", ThemeMode.LIGHT) { it.request(route = "energy") }
    @Test fun phone() = shoot("10-phone") { it.request(route = "phone") }
    @Test fun homeLight() = shoot("11-home-light", ThemeMode.LIGHT)
}
